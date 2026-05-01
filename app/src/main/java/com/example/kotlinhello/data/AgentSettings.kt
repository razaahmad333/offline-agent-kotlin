package com.example.kotlinhello.data

import android.content.Context
import com.example.kotlinhello.util.TimeUtils
import java.util.UUID

class AgentSettings(context: Context) {
    private val prefs = context.getSharedPreferences("agent_settings", Context.MODE_PRIVATE)

    fun getServerUrl(): String = prefs.getString(KEY_SERVER_URL, "") ?: ""
    fun setServerUrl(value: String) = prefs.edit().putString(KEY_SERVER_URL, value).apply()

    fun getPairingToken(): String = prefs.getString(KEY_PAIRING_TOKEN, "") ?: ""
    fun setPairingToken(value: String) = prefs.edit().putString(KEY_PAIRING_TOKEN, value).apply()

    fun getLastPairedAt(): String = prefs.getString(KEY_LAST_PAIRED_AT, "") ?: ""
    fun setLastPairedAt(value: String) = prefs.edit().putString(KEY_LAST_PAIRED_AT, value).apply()

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, "")?.trim().orEmpty()
        if (existing.isNotBlank()) return existing
        val generated = "android_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    fun clearPairing() {
        prefs.edit()
            .remove(KEY_SERVER_URL)
            .remove(KEY_PAIRING_TOKEN)
            .remove(KEY_LAST_PAIRED_AT)
            .apply()
    }

    fun isRequireConfirmation(): Boolean = prefs.getBoolean(KEY_REQUIRE_CONFIRMATION, true)
    fun setRequireConfirmation(value: Boolean) =
        prefs.edit().putBoolean(KEY_REQUIRE_CONFIRMATION, value).apply()

    fun isAutoSend(): Boolean = prefs.getBoolean(KEY_AUTO_SEND, false)
    fun setAutoSend(value: Boolean) = prefs.edit().putBoolean(KEY_AUTO_SEND, value).apply()

    fun getDailyLimit(): Int = prefs.getInt(KEY_DAILY_LIMIT, 20)
    fun setDailyLimit(value: Int) = prefs.edit().putInt(KEY_DAILY_LIMIT, value).apply()

    fun getDailyCount(): Int {
        resetIfNewDay()
        return prefs.getInt(KEY_DAILY_COUNT, 0)
    }

    fun incrementDailyCount() {
        resetIfNewDay()
        val current = prefs.getInt(KEY_DAILY_COUNT, 0)
        prefs.edit().putInt(KEY_DAILY_COUNT, current + 1).apply()
    }

    private fun resetIfNewDay() {
        val today = TimeUtils.todayKeyLocal()
        val savedDate = prefs.getString(KEY_COUNT_DATE, "")
        if (savedDate != today) {
            prefs.edit().putString(KEY_COUNT_DATE, today).putInt(KEY_DAILY_COUNT, 0).apply()
        }
    }

    companion object {
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_PAIRING_TOKEN = "pairing_token"
        private const val KEY_LAST_PAIRED_AT = "last_paired_at"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_REQUIRE_CONFIRMATION = "require_confirmation"
        private const val KEY_AUTO_SEND = "auto_send"
        private const val KEY_DAILY_LIMIT = "daily_limit"
        private const val KEY_DAILY_COUNT = "daily_count"
        private const val KEY_COUNT_DATE = "count_date"
    }
}
