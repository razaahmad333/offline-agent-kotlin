package com.example.kotlinhello.network

import android.util.Log
import com.example.kotlinhello.util.TimeUtils
import io.socket.client.IO
import io.socket.client.Manager
import io.socket.client.Socket
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

class AgentSocketClient(
    private val callback: Callback
) {
    interface Callback {
        fun onConnectionStateChanged(state: String, error: String? = null)
        fun onRegistered(deviceId: String?)
        fun onCommandMessage(text: String)
        fun onSocketDebug(message: String)
    }

    enum class TransportMode(val label: String, val transports: Array<String>) {
        POLLING("polling", arrayOf("polling")),
        WEBSOCKET("websocket", arrayOf("websocket")),
        BOTH("websocket,polling", arrayOf("websocket", "polling"))
    }

    private var socket: Socket? = null
    private var connected = false
    private var registered = false
    private var lastTransportMode: TransportMode = TransportMode.BOTH
    private var lastServerUrl: String = ""
    private var lastPairingToken: String = ""
    private var persistentDeviceId: String = ""
    var deviceId: String? = null
        private set

    fun connect(serverUrl: String, pairingToken: String, transportMode: TransportMode, deviceId: String) {
        disconnect()
        callback.onConnectionStateChanged("Connecting")
        lastServerUrl = serverUrl
        lastPairingToken = pairingToken
        lastTransportMode = transportMode
        persistentDeviceId = deviceId.trim()

        try {
            if (persistentDeviceId.isBlank()) {
                persistentDeviceId = "android_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            }

            val opts = IO.Options().apply {
                transports = transportMode.transports
                reconnection = true
                reconnectionAttempts = 5
                reconnectionDelay = 1000
                timeout = 10000
                forceNew = true
                query =
                    "pairingToken=${URLEncoder.encode(pairingToken.trim(), "UTF-8")}&platform=android&deviceType=android-sms-agent"
                auth = mapOf(
                    "token" to pairingToken.trim(),
                    "deviceId" to persistentDeviceId,
                    "platform" to "android",
                    "userAgent" to "LocalNet SMS Agent Android"
                )
            }

            val deviceNamespaceUrl = "${serverUrl.trimEnd('/')}/device"
            callback.onSocketDebug("Socket connect url=$deviceNamespaceUrl transport=${transportMode.label}")
            val s = IO.socket(deviceNamespaceUrl, opts)
            socket = s

            s.on(Socket.EVENT_CONNECT) {
                connected = true
                registered = false
                callback.onSocketDebug("EVENT_CONNECT")
                callback.onConnectionStateChanged("Connected")
            }

            s.on(Socket.EVENT_CONNECT_ERROR) { args ->
                val detail = formatSocketError("EVENT_CONNECT_ERROR", args)
                connected = false
                registered = false
                callback.onSocketDebug(detail)
                callback.onConnectionStateChanged("Error", extractReadableError(args))
            }

            s.on(Socket.EVENT_DISCONNECT) { args ->
                connected = false
                registered = false
                callback.onSocketDebug("EVENT_DISCONNECT ${args.joinToString(" | ") { it.toString() }}")
                callback.onConnectionStateChanged("Disconnected")
            }

            s.io().on(Manager.EVENT_RECONNECT_ATTEMPT) { args ->
                callback.onSocketDebug("EVENT_RECONNECT_ATTEMPT ${args.joinToString(" | ") { it.toString() }}")
            }

            s.io().on(Manager.EVENT_RECONNECT_ERROR) { args ->
                if (connected || registered) {
                    callback.onSocketDebug("EVENT_RECONNECT_ERROR ignored (already connected)")
                } else {
                    callback.onSocketDebug(formatSocketError("EVENT_RECONNECT_ERROR", args))
                }
            }

            s.on("pair:ack") { args -> handleRegistered(args.firstOrNull(), "pair:ack") }

            s.on("device:command") { args ->
                val obj = args.firstOrNull() as? JSONObject ?: return@on
                callback.onCommandMessage(obj.toString())
            }

            s.connect()
        } catch (e: Exception) {
            connected = false
            registered = false
            callback.onSocketDebug(
                "connect_exception class=${e::class.java.name} message=${e.message} cause=${e.cause?.javaClass?.name}:${e.cause?.message}"
            )
            Log.e(TAG, "Socket connect exception", e)
            callback.onConnectionStateChanged("Error", e.message ?: "Socket setup failed")
        }
    }

    fun reconnect() {
        if (lastServerUrl.isBlank() || lastPairingToken.isBlank() || persistentDeviceId.isBlank()) return
        connect(lastServerUrl, lastPairingToken, lastTransportMode, persistentDeviceId)
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
        connected = false
        registered = false
        callback.onConnectionStateChanged("Disconnected")
    }

    fun isConnectedAndRegistered(): Boolean = connected && registered

    fun sendHeartbeat(permissionGranted: Boolean, dailyCount: Int) {
        if (!isConnectedAndRegistered()) return
        val payload = JSONObject()
            .put("deviceId", deviceId ?: JSONObject.NULL)
            .put("sentAt", TimeUtils.nowIsoUtc())
            .put("smsPermissionGranted", permissionGranted)
            .put("dailySmsSentCount", dailyCount)
        socket?.emit("device:heartbeat", payload)
    }

    fun sendCommandReceivedAck(commandId: String) {
        val body = JSONObject()
            .put("commandId", commandId)
        socket?.emit("device:command:received", body)
    }

    fun sendCommandSuccess(commandId: String, to: String, messageLength: Int, parts: Int) {
        val result = JSONObject()
            .put("to", to)
            .put("messageLength", messageLength)
            .put("parts", parts)
        sendCommandSuccess(commandId, result)
    }

    fun sendCommandSuccess(commandId: String, result: JSONObject?) {
        val body = JSONObject().put("commandId", commandId).put("ok", true)
        if (result != null) body.put("result", result)
        socket?.emit("device:command:result", body)
    }

    fun sendCommandFailed(commandId: String, error: String) {
        val body = JSONObject()
            .put("commandId", commandId)
            .put("ok", false)
            .put("error", error)
        socket?.emit("device:command:result", body)
    }

    fun sendUploadOpened(commandId: String?) {
        val body = JSONObject().put("commandId", commandId ?: JSONObject.NULL)
        socket?.emit("device:upload:opened", body)
    }

    fun currentDeviceId(): String? = deviceId

    private fun handleRegistered(data: Any?, eventName: String) {
        val payload = data as? JSONObject
        val receivedDeviceId = payload?.optString("deviceId")
        deviceId = if (receivedDeviceId.isNullOrBlank()) persistentDeviceId else receivedDeviceId
        registered = true
        callback.onSocketDebug("$eventName deviceId=$deviceId")
        callback.onRegistered(deviceId)
    }

    private fun extractReadableError(args: Array<out Any>): String {
        val first = args.firstOrNull()
        if (first is Throwable) return first.message ?: "Socket error"
        return first?.toString() ?: "Socket error"
    }

    private fun formatSocketError(tag: String, args: Array<out Any>): String {
        val first = args.firstOrNull()
        return when (first) {
            is Throwable -> {
                Log.e(TAG, tag, first)
                "$tag class=${first::class.java.name} message=${first.message} cause=${first.cause?.javaClass?.name}:${first.cause?.message}"
            }
            else -> "$tag data=${args.joinToString(" | ") { it.toString() }}"
        }
    }

    companion object {
        private const val TAG = "AgentSocketClient"
    }
}
