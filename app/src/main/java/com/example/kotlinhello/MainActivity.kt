package com.example.kotlinhello

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.kotlinhello.data.AgentSettings
import com.example.kotlinhello.data.CommandLogStore
import com.example.kotlinhello.model.AgentCommand
import com.example.kotlinhello.model.CommandLogEntry
import com.example.kotlinhello.model.PairingInfo
import com.example.kotlinhello.network.AgentSocketClient
import com.example.kotlinhello.sms.SmsPermissionHelper
import com.example.kotlinhello.sms.SmsSender
import com.example.kotlinhello.util.QrPairingParser
import com.example.kotlinhello.util.ServerUrlUtils
import com.example.kotlinhello.util.TimeUtils
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Request
import okhttp3.Response
import okhttp3.MultipartBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity(), AgentSocketClient.Callback {
    private lateinit var rootContainer: LinearLayout
    private lateinit var topToolbar: Toolbar
    private lateinit var mainScroll: ScrollView
    private lateinit var toolbarSubtitle: TextView
    private lateinit var scanQrButton: Button
    private lateinit var pairedServerText: TextView
    private lateinit var tokenStatusText: TextView
    private lateinit var lastPairedTimeText: TextView
    private lateinit var pairingStatus: TextView
    private lateinit var connectButton: Button
    private lateinit var disconnectButton: Button
    private lateinit var clearPairingButton: Button
    private lateinit var connectionStatus: TextView
    private lateinit var permissionStatus: TextView
    private lateinit var cameraPermissionStatus: TextView
    private lateinit var smsPermissionHint: TextView
    private lateinit var requestPermissionButton: Button
    private lateinit var toggleAdvancedButton: Button
    private lateinit var advancedSection: LinearLayout
    private lateinit var serverUrlInput: EditText
    private lateinit var pairingTokenInput: EditText
    private lateinit var requireConfirmationSwitch: Switch
    private lateinit var autoSendSwitch: Switch
    private lateinit var dailyLimitInput: EditText
    private lateinit var dailyCountText: TextView
    private lateinit var commandLogText: TextView
    private lateinit var lastCommandStatus: TextView
    private lateinit var debugRawQrText: TextView
    private lateinit var debugParsedServerText: TextView
    private lateinit var debugMaskedTokenText: TextView
    private lateinit var debugHealthText: TextView
    private lateinit var debugSocketText: TextView
    private lateinit var debugTransportText: TextView
    private lateinit var debugErrorText: TextView
    private lateinit var retryConnectionButton: Button
    private lateinit var toggleDebugButton: Button
    private lateinit var debugSectionContainer: LinearLayout

    private lateinit var settings: AgentSettings
    private lateinit var socketClient: AgentSocketClient
    private val smsPermissionHelper = SmsPermissionHelper()
    private val smsSender = SmsSender()
    private val commandLogs = CommandLogStore()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val handler = Handler(Looper.getMainLooper())
    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            socketClient.sendHeartbeat(
                permissionGranted = smsPermissionHelper.isGranted(this@MainActivity),
                dailyCount = settings.getDailyCount()
            )
            updateDailyCountUI()
            handler.postDelayed(this, 5000)
        }
    }

    private var transportMode = AgentSocketClient.TransportMode.BOTH
    private var isRegistered = false
    private var isAdvancedVisible = false
    private var isDebugVisible = false
    private var lastRawQrPayload: String = ""
    private var pendingUploadCommandId: String? = null

    private val uploadPickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val commandId = pendingUploadCommandId
            if (commandId.isNullOrBlank()) return@registerForActivityResult

            if (uri == null) {
                failCommand(commandId, "Upload cancelled by user")
                return@registerForActivityResult
            }
            uploadSelectedFile(commandId, uri)
        }

    private val scanLauncher = registerForActivityResult(ScanContract()) { result ->
        val raw = result.contents
        if (raw.isNullOrBlank()) {
            pairingStatus.text = "Pairing status: Scan cancelled or failed"
            return@registerForActivityResult
        }
        lastRawQrPayload = raw.trim()
        debugRawQrText.text = "Raw QR: ${lastRawQrPayload.take(180)}"
        Log.d(TAG, "raw_qr_payload=$lastRawQrPayload")

        val parsed = QrPairingParser.parse(lastRawQrPayload)
        if (parsed.pairingInfo == null) {
            pairingStatus.text = "Pairing status: ${parsed.error ?: "Invalid QR payload"}"
            debugErrorText.text = "Last connection error: ${parsed.error ?: "Invalid QR payload"}"
            return@registerForActivityResult
        }
        savePairing(parsed.pairingInfo)
        pairingStatus.text = "Pairing status: Paired via QR"
        connectUsingSavedPairing()
    }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchQrScanner()
            } else {
                pairingStatus.text = "Pairing status: Camera permission denied"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)
        window.statusBarColor = ContextCompat.getColor(this, R.color.agent_status_bar)
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false

        settings = AgentSettings(this)
        socketClient = AgentSocketClient(this)

        bindViews()
        setSupportActionBar(topToolbar)
        topToolbar.setLogo(R.drawable.ic_app_logo)
        topToolbar.subtitle = "SMS Gateway for LocalNet Lab"
        applySystemBarInsets()
        loadSettingsToUI()
        bindActions()
        updatePermissionStatus()
        updateDailyCountUI()
        updatePairingCard()
        renderCommandLogs()
        updateTransportText()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopHeartbeat()
        socketClient.disconnect()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SMS_PERMISSION_REQUEST_CODE) {
            updatePermissionStatus()
        }
    }

    override fun onConnectionStateChanged(state: String, error: String?) {
        runOnUiThread {
            isRegistered = if (state == "Disconnected" || state == "Error") false else isRegistered
            connectionStatus.text = if (error.isNullOrBlank()) {
                "Connection: $state"
            } else {
                "Connection: $state ($error)"
            }
            debugSocketText.text = "Socket: $state"
            if (!error.isNullOrBlank()) {
                debugErrorText.text = "Last connection error: $error"
            } else if (state == "Connected") {
                debugErrorText.text = "Last connection error: -"
            }
            if (state == "Disconnected" || state == "Error") {
                stopHeartbeat()
            }
        }
    }

    override fun onRegistered(deviceId: String?) {
        runOnUiThread {
            isRegistered = true
            connectionStatus.text = "Connection: Connected (registered${if (deviceId.isNullOrBlank()) "" else ", $deviceId"})"
            debugSocketText.text = "Socket: Connected"
            debugErrorText.text = "Last connection error: -"
            startHeartbeat()
        }
    }

    override fun onCommandMessage(text: String) {
        runOnUiThread {
            handleIncomingCommand(text)
        }
    }

    override fun onSocketDebug(message: String) {
        Log.d(TAG, message)
        runOnUiThread {
            val lower = message.lowercase()
            val isError = lower.contains("error") ||
                lower.contains("exception") ||
                lower.contains("failed") ||
                lower.contains("unexpected end of stream")

            if (isError) {
                debugErrorText.text = "Last connection error: $message"
            } else {
                debugSocketText.text = "Socket: $message"
            }
        }
    }

    private fun bindViews() {
        rootContainer = findViewById(R.id.rootContainer)
        topToolbar = findViewById(R.id.topToolbar)
        mainScroll = findViewById(R.id.mainScroll)
        toolbarSubtitle = findViewById(R.id.toolbarSubtitle)
        scanQrButton = findViewById(R.id.scanQrButton)
        pairedServerText = findViewById(R.id.pairedServerText)
        tokenStatusText = findViewById(R.id.tokenStatusText)
        lastPairedTimeText = findViewById(R.id.lastPairedTimeText)
        pairingStatus = findViewById(R.id.pairingStatus)
        connectButton = findViewById(R.id.connectButton)
        disconnectButton = findViewById(R.id.disconnectButton)
        clearPairingButton = findViewById(R.id.clearPairingButton)
        connectionStatus = findViewById(R.id.connectionStatus)
        permissionStatus = findViewById(R.id.permissionStatus)
        cameraPermissionStatus = findViewById(R.id.cameraPermissionStatus)
        smsPermissionHint = findViewById(R.id.smsPermissionHint)
        requestPermissionButton = findViewById(R.id.requestPermissionButton)
        toggleAdvancedButton = findViewById(R.id.toggleAdvancedButton)
        advancedSection = findViewById(R.id.advancedSection)
        serverUrlInput = findViewById(R.id.serverUrlInput)
        pairingTokenInput = findViewById(R.id.pairingTokenInput)
        requireConfirmationSwitch = findViewById(R.id.requireConfirmationSwitch)
        autoSendSwitch = findViewById(R.id.autoSendSwitch)
        dailyLimitInput = findViewById(R.id.dailyLimitInput)
        dailyCountText = findViewById(R.id.dailyCountText)
        commandLogText = findViewById(R.id.commandLogText)
        lastCommandStatus = findViewById(R.id.lastCommandStatus)
        debugRawQrText = findViewById(R.id.debugRawQrText)
        debugParsedServerText = findViewById(R.id.debugParsedServerText)
        debugMaskedTokenText = findViewById(R.id.debugMaskedTokenText)
        debugHealthText = findViewById(R.id.debugHealthText)
        debugSocketText = findViewById(R.id.debugSocketText)
        debugTransportText = findViewById(R.id.debugTransportText)
        debugErrorText = findViewById(R.id.debugErrorText)
        retryConnectionButton = findViewById(R.id.retryConnectionButton)
        toggleDebugButton = findViewById(R.id.toggleDebugButton)
        debugSectionContainer = findViewById(R.id.debugSectionContainer)
    }

    private fun applySystemBarInsets() {
        val initialRootTop = rootContainer.paddingTop
        val initialScrollBottom = mainScroll.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            rootContainer.setPadding(
                rootContainer.paddingLeft,
                initialRootTop + bars.top,
                rootContainer.paddingRight,
                rootContainer.paddingBottom
            )
            mainScroll.setPadding(
                mainScroll.paddingLeft,
                mainScroll.paddingTop,
                mainScroll.paddingRight,
                initialScrollBottom + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(rootContainer)
    }

    private fun loadSettingsToUI() {
        serverUrlInput.setText(settings.getServerUrl())
        pairingTokenInput.setText(settings.getPairingToken())
        requireConfirmationSwitch.isChecked = settings.isRequireConfirmation()
        autoSendSwitch.isChecked = settings.isAutoSend()
        dailyLimitInput.setText(settings.getDailyLimit().toString())
    }

    private fun bindActions() {
        scanQrButton.setOnClickListener { ensureCameraPermissionAndScan() }

        connectButton.setOnClickListener {
            persistModesAndLimit()
            if (isAdvancedVisible) {
                val manualUrl = serverUrlInput.text.toString().trim()
                val manualToken = pairingTokenInput.text.toString().trim()
                if (manualUrl.isNotBlank() && manualToken.isNotBlank()) {
                    savePairing(PairingInfo(manualUrl, manualToken))
                }
            }
            connectUsingSavedPairing()
        }

        disconnectButton.setOnClickListener {
            socketClient.disconnect()
            isRegistered = false
            stopHeartbeat()
        }

        retryConnectionButton.setOnClickListener {
            advanceTransportMode()
            updateTransportText()
            connectUsingSavedPairing()
        }

        clearPairingButton.setOnClickListener {
            socketClient.disconnect()
            isRegistered = false
            stopHeartbeat()
            settings.clearPairing()
            serverUrlInput.setText("")
            pairingTokenInput.setText("")
            updatePairingCard()
            pairingStatus.text = "Pairing status: Unpaired"
            debugParsedServerText.text = "Parsed server URL: -"
            debugMaskedTokenText.text = "Masked token: -"
            debugHealthText.text = "HTTP health: -"
            debugSocketText.text = "Socket: -"
        }

        requestPermissionButton.setOnClickListener {
            smsPermissionHelper.request(this, SMS_PERMISSION_REQUEST_CODE)
        }

        toggleAdvancedButton.setOnClickListener {
            isAdvancedVisible = !isAdvancedVisible
            advancedSection.visibility = if (isAdvancedVisible) View.VISIBLE else View.GONE
            toggleAdvancedButton.text = if (isAdvancedVisible) {
                "Hide Manual Setup (Advanced)"
            } else {
                "Show Manual Setup (Advanced)"
            }
        }

        toggleDebugButton.setOnClickListener {
            isDebugVisible = !isDebugVisible
            debugSectionContainer.visibility = if (isDebugVisible) View.VISIBLE else View.GONE
            toggleDebugButton.text = if (isDebugVisible) "Hide Debug Panel" else "Show Debug Panel"
        }

        requireConfirmationSwitch.setOnCheckedChangeListener { _, isChecked ->
            settings.setRequireConfirmation(isChecked)
        }

        autoSendSwitch.setOnCheckedChangeListener { _, isChecked ->
            settings.setAutoSend(isChecked)
        }
    }

    private fun savePairing(info: PairingInfo) {
        val normalized = ServerUrlUtils.normalizeServerUrl(info.serverUrl)
        if (normalized.error != null || normalized.normalizedServerUrl.isNullOrBlank()) {
            pairingStatus.text = "Pairing status: ${normalized.error ?: "Invalid URL"}"
            debugErrorText.text = "Last connection error: ${normalized.error ?: "Invalid URL"}"
            return
        }
        val cleanUrl = normalized.normalizedServerUrl
        val cleanToken = info.pairingToken.trim()
        settings.setServerUrl(cleanUrl)
        settings.setPairingToken(cleanToken)
        settings.setLastPairedAt(TimeUtils.nowIsoUtc())
        serverUrlInput.setText(cleanUrl)
        pairingTokenInput.setText(cleanToken)
        updatePairingCard()
        debugParsedServerText.text = "Parsed server URL: $cleanUrl"
        debugMaskedTokenText.text = "Masked token: ${maskToken(cleanToken)}"
        Log.d(TAG, "parsed_server_url=$cleanUrl pairing_token=${maskToken(cleanToken)}")
    }

    private fun connectUsingSavedPairing() {
        val serverUrlRaw = settings.getServerUrl()
        val pairingToken = settings.getPairingToken().trim()
        val normalized = ServerUrlUtils.normalizeServerUrl(serverUrlRaw)
        if (normalized.error != null || normalized.normalizedServerUrl.isNullOrBlank()) {
            connectionStatus.text = "Connection: Error (${normalized.error ?: "Invalid server URL"})"
            pairingStatus.text = "Pairing status: Unpaired"
            debugErrorText.text = "Last connection error: ${normalized.error ?: "Invalid server URL"}"
            return
        }
        if (pairingToken.isBlank()) {
            connectionStatus.text = "Connection: Error (No pairing token)"
            pairingStatus.text = "Pairing status: Unpaired"
            return
        }

        val finalServerUrl = normalized.normalizedServerUrl
        debugParsedServerText.text = "Parsed server URL: $finalServerUrl"
        debugMaskedTokenText.text = "Masked token: ${maskToken(pairingToken)}"
        Log.d(TAG, "final_connection_server_url=$finalServerUrl")
        Log.d(TAG, "final_connection_pairing_token=${maskToken(pairingToken)}")

        runHealthCheck(
            finalServerUrl = finalServerUrl,
            onSuccess = {
                isRegistered = false
                pairingStatus.text = "Pairing status: Paired"
                socketClient.connect(
                    finalServerUrl,
                    pairingToken,
                    transportMode,
                    settings.getOrCreateDeviceId()
                )
            },
            onFailure = { message ->
                connectionStatus.text = "Connection: Error ($message)"
                debugSocketText.text = "Socket: Failed"
            }
        )
    }

    private fun runHealthCheck(
        finalServerUrl: String,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val healthUrl = "$finalServerUrl/health"
        debugHealthText.text = "HTTP health: Testing $healthUrl"
        val request = Request.Builder().url(healthUrl).get().build()
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                val error =
                    "HTTP health failed class=${e::class.java.simpleName} message=${e.message ?: "unknown"}"
                Log.e(TAG, error, e)
                runOnUiThread {
                    debugHealthText.text = "HTTP health: Failed ($error)"
                    debugErrorText.text = "Last connection error: HTTP health failed. Check cleartext config/server URL."
                    onFailure("HTTP health failed")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string().orEmpty()
                val preview = body.take(200)
                val ok = response.isSuccessful
                Log.d(TAG, "health_status=${response.code} body=$preview")
                runOnUiThread {
                    if (ok) {
                        debugHealthText.text = "HTTP health: OK (${response.code}) ${preview.ifBlank { "-" }}"
                        onSuccess()
                    } else {
                        debugHealthText.text = "HTTP health: Failed (${response.code}) ${preview.ifBlank { "-" }}"
                        debugErrorText.text = "Last connection error: HTTP health failed. Check server URL."
                        onFailure("HTTP ${response.code}")
                    }
                }
            }
        })
    }

    private fun advanceTransportMode() {
        transportMode = when (transportMode) {
            AgentSocketClient.TransportMode.BOTH -> AgentSocketClient.TransportMode.POLLING
            AgentSocketClient.TransportMode.POLLING -> AgentSocketClient.TransportMode.WEBSOCKET
            AgentSocketClient.TransportMode.WEBSOCKET -> AgentSocketClient.TransportMode.BOTH
        }
    }

    private fun updateTransportText() {
        debugTransportText.text = "Transport mode: ${transportMode.label}"
    }

    private fun ensureCameraPermissionAndScan() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchQrScanner()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchQrScanner() {
        val options = ScanOptions()
            .setPrompt("Scan LocalNet pairing QR")
            .setBeepEnabled(true)
            .setOrientationLocked(true)
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setCaptureActivity(com.journeyapps.barcodescanner.CaptureActivity::class.java)
        options.addExtra(Intents.Scan.MISSING_CAMERA_PERMISSION, true)
        scanLauncher.launch(options)
    }

    private fun updatePairingCard() {
        val server = settings.getServerUrl()
        val token = settings.getPairingToken()
        val lastPaired = settings.getLastPairedAt()
        pairedServerText.text = "Server: ${if (server.isBlank()) "-" else server}"
        tokenStatusText.text = "Token: ${if (token.isBlank()) "empty" else "saved (${maskToken(token)})"}"
        lastPairedTimeText.text = "Last paired: ${if (lastPaired.isBlank()) "-" else lastPaired}"
    }

    private fun maskToken(token: String): String {
        val clean = token.trim()
        if (clean.length <= 8) return "••••"
        return "${clean.take(4)}••••${clean.takeLast(4)}"
    }

    private fun persistModesAndLimit() {
        settings.setRequireConfirmation(requireConfirmationSwitch.isChecked)
        settings.setAutoSend(autoSendSwitch.isChecked)
        val parsedLimit = dailyLimitInput.text.toString().toIntOrNull() ?: 20
        settings.setDailyLimit(if (parsedLimit > 0) parsedLimit else 20)
        dailyLimitInput.setText(settings.getDailyLimit().toString())
    }

    private fun updatePermissionStatus() {
        val smsGranted = smsPermissionHelper.isGranted(this)
        val cameraGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        permissionStatus.text = "SMS Permission: ${if (smsGranted) "Granted" else "Not granted"}"
        cameraPermissionStatus.text = "Camera Permission: ${if (cameraGranted) "Granted" else "Not granted"}"
        smsPermissionHint.visibility = if (smsGranted) View.GONE else View.VISIBLE
    }

    private fun startHeartbeat() {
        stopHeartbeat()
        handler.post(heartbeatRunnable)
    }

    private fun stopHeartbeat() {
        handler.removeCallbacks(heartbeatRunnable)
    }

    private fun updateDailyCountUI() {
        val count = settings.getDailyCount()
        val limit = settings.getDailyLimit()
        dailyCountText.text = "Today's SMS usage: $count/$limit"
    }

    private fun handleIncomingCommand(raw: String) {
        val wrapped = parseWrappedMessage(raw) ?: return
        if (wrapped.first != "agent:command") return
        val payload = wrapped.second
        val command = parseCommand(payload)
        val commandId = command?.commandId ?: payload.optString("commandId", "")
        if (commandId.isNotBlank()) {
            socketClient.sendCommandReceivedAck(commandId)
            val receivedForLog = command ?: AgentCommand(
                commandId = commandId,
                type = payload.optString("type", "UNKNOWN"),
                to = payload.optJSONObject("payload")?.optString("to", "").orEmpty(),
                message = payload.optJSONObject("payload")?.optString("message", "").orEmpty()
            )
            addLog(receivedForLog, "received", null)
            lastCommandStatus.text = "Last command status: $commandId received"
        }
        if (command == null) {
            val id = if (commandId.isBlank()) "unknown" else commandId
            failCommand(id, "Invalid command payload")
            return
        }
        processCommand(command)
    }

    private fun parseWrappedMessage(raw: String): Pair<String, JSONObject>? {
        return try {
            val root = JSONObject(raw)
            val directType = root.optString("type")
            if (directType == "agent:command") {
                val payload = root.optJSONObject("payload") ?: JSONObject()
                Pair(directType, payload)
            } else if (root.has("commandId") && root.has("payload")) {
                Pair("agent:command", root)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCommand(payload: JSONObject): AgentCommand? {
        val commandId = payload.optString("commandId", "").trim()
        val type = payload.optString("type", "").trim()
        val body = payload.optJSONObject("payload") ?: return null
        val to = body.optString("to", "").trim()
        val message = body.optString("message", "").trim()
        if (commandId.isBlank()) return null
        return AgentCommand(commandId = commandId, type = type, to = to, message = message, payload = body)
    }

    private fun processCommand(command: AgentCommand) {
        when (command.type) {
            "VIBRATE" -> {
                executeVibrate(command)
                return
            }
            "PLAY_SOUND" -> {
                executePlaySound(command)
                return
            }
            "OPEN_UPLOAD_SCREEN", "OPEN_UPLOAD_SCREEN_PLACEHOLDER" -> {
                executeOpenUpload(command)
                return
            }
        }

        val validationError = validateCommand(command)
        if (validationError != null) {
            failCommand(command.commandId, validationError, command)
            return
        }
        val autoSend = settings.isAutoSend()
        val requireConfirmation = settings.isRequireConfirmation()
        val shouldConfirm = requireConfirmation || (!requireConfirmation && !autoSend)
        if (shouldConfirm) {
            showConfirmDialog(command)
            return
        }
        executeSmsSend(command)
    }

    private fun validateCommand(command: AgentCommand): String? {
        if (command.commandId.isBlank()) return "commandId missing"
        if (command.type != "SEND_SMS") return "Unknown or unsupported command type"
        if (command.to.isBlank()) return "Recipient number is required"
        if (command.message.isBlank()) return "Message is required"
        if (command.message.length > 320) return "Message exceeds 320 chars"
        if (!socketClient.isConnectedAndRegistered() || !isRegistered) return "Agent not connected/registered"
        if (settings.getPairingToken().isBlank()) return "Pairing token missing"
        if (!smsPermissionHelper.isGranted(this)) return "SEND_SMS permission not granted"
        if (settings.getDailyCount() >= settings.getDailyLimit()) return "Daily SMS limit reached"
        return null
    }

    private fun showConfirmDialog(command: AgentCommand) {
        AlertDialog.Builder(this)
            .setTitle("Send SMS?")
            .setMessage("To: ${command.to}\nMessage: ${command.message.take(120)}")
            .setPositiveButton("Send") { _, _ -> executeSmsSend(command) }
            .setNegativeButton("Cancel") { _, _ -> failCommand(command.commandId, "User cancelled", command) }
            .show()
    }

    private fun executeSmsSend(command: AgentCommand) {
        val result = smsSender.send(command.to, command.message)
        if (result.success) {
            settings.incrementDailyCount()
            updateDailyCountUI()
            socketClient.sendCommandSuccess(
                commandId = command.commandId,
                to = command.to,
                messageLength = command.message.length,
                parts = result.parts
            )
            addLog(command, "success", null)
            lastCommandStatus.text = "Last command status: ${command.commandId} success"
        } else {
            failCommand(command.commandId, result.error ?: "SMS failed", command)
        }
    }

    private fun executeVibrate(command: AgentCommand) {
        try {
            val pattern = command.payload?.optJSONArray("pattern")
            val vibrationPattern = if (pattern != null && pattern.length() > 0) {
                LongArray(pattern.length()) { idx -> pattern.optLong(idx, 0L).coerceIn(0L, 5000L) }
            } else {
                longArrayOf(300L, 150L, 300L)
            }
            val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(vibrationPattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(vibrationPattern, -1)
            }
            socketClient.sendCommandSuccess(command.commandId, JSONObject().put("type", "VIBRATE"))
            addLog(command, "success", null)
            lastCommandStatus.text = "Last command status: ${command.commandId} success"
        } catch (e: Exception) {
            failCommand(command.commandId, e.message ?: "VIBRATE failed", command)
        }
    }

    private fun executePlaySound(command: AgentCommand) {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 250)
            socketClient.sendCommandSuccess(command.commandId, JSONObject().put("type", "PLAY_SOUND"))
            addLog(command, "success", null)
            lastCommandStatus.text = "Last command status: ${command.commandId} success"
        } catch (e: Exception) {
            failCommand(command.commandId, e.message ?: "PLAY_SOUND failed", command)
        }
    }

    private fun executeOpenUpload(command: AgentCommand) {
        pendingUploadCommandId = command.commandId
        socketClient.sendUploadOpened(command.commandId)
        addLog(command, "received", null)
        lastCommandStatus.text = "Last command status: ${command.commandId} upload picker opened"
        uploadPickerLauncher.launch(arrayOf("image/*", "application/pdf"))
    }

    private fun uploadSelectedFile(commandId: String, uri: Uri) {
        val serverUrl = settings.getServerUrl().trim().trimEnd('/')
        val token = settings.getPairingToken().trim()
        val deviceId = socketClient.currentDeviceId().orEmpty()
        if (serverUrl.isBlank() || token.isBlank() || deviceId.isBlank()) {
            failCommand(commandId, "Missing server/token/device session for upload")
            return
        }

        val fileName = getDisplayName(uri) ?: "upload.bin"
        val mimeType = contentResolver.getType(uri) ?: "application/octet-stream"
        val tempFile = File(cacheDir, "upload_${System.currentTimeMillis()}_${fileName}")
        try {
            contentResolver.openInputStream(uri).use { input ->
                if (input == null) {
                    failCommand(commandId, "Unable to read selected file")
                    return
                }
                tempFile.outputStream().use { out -> input.copyTo(out) }
            }
        } catch (e: Exception) {
            failCommand(commandId, e.message ?: "File read failed")
            return
        }

        val fileBody = tempFile.asRequestBody(mimeType.toMediaTypeOrNull())
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("deviceId", deviceId)
            .addFormDataPart("token", token)
            .addFormDataPart("commandId", commandId)
            .addFormDataPart("file", fileName, fileBody)
            .build()

        val request = Request.Builder()
            .url("$serverUrl/api/uploads")
            .header("x-localnet-token", token)
            .header("x-localnet-device-id", deviceId)
            .post(requestBody)
            .build()

        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    failCommand(commandId, "Upload failed: ${e.message ?: "network error"}")
                }
                tempFile.delete()
            }

            override fun onResponse(call: Call, response: Response) {
                val body = response.body?.string().orEmpty()
                val ok = response.isSuccessful
                runOnUiThread {
                    if (ok) {
                        socketClient.sendCommandSuccess(
                            commandId,
                            JSONObject().put("type", "OPEN_UPLOAD_SCREEN").put("upload", "success")
                        )
                        addLog(
                            AgentCommand(commandId, "OPEN_UPLOAD_SCREEN", "", "", JSONObject()),
                            "success",
                            null
                        )
                        lastCommandStatus.text = "Last command status: $commandId success"
                    } else {
                        failCommand(commandId, "Upload failed: HTTP ${response.code} ${body.take(120)}")
                    }
                }
                tempFile.delete()
            }
        })
    }

    private fun getDisplayName(uri: Uri): String? {
        var result: String? = null
        val cursor: Cursor? = contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && it.moveToFirst()) {
                result = it.getString(nameIndex)
            }
        }
        return result
    }

    private fun failCommand(commandId: String, error: String, command: AgentCommand? = null) {
        socketClient.sendCommandFailed(commandId, error)
        addLog(
            command ?: AgentCommand(commandId = commandId, type = "UNKNOWN", to = "", message = ""),
            "failed",
            error
        )
        lastCommandStatus.text = "Last command status: $commandId failed ($error)"
    }

    private fun addLog(command: AgentCommand, status: String, error: String?) {
        commandLogs.add(
            CommandLogEntry(
                timestamp = TimeUtils.nowIsoUtc(),
                commandId = command.commandId,
                type = command.type,
                to = command.to,
                status = status,
                error = error
            )
        )
        renderCommandLogs()
    }

    private fun renderCommandLogs() {
        val content = commandLogs.all()
            .joinToString("\n\n") {
                "${it.timestamp}\n${it.commandId} ${it.type} to=${it.to}\nstatus=${it.status}${if (it.error.isNullOrBlank()) "" else ", error=${it.error}"}"
            }
        commandLogText.text = if (content.isBlank()) "No commands yet" else content
    }

    companion object {
        private const val SMS_PERMISSION_REQUEST_CODE = 1001
        private const val TAG = "MainActivity"
    }
}
