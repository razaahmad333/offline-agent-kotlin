package com.example.kotlinhello.sms

import android.os.Build
import android.telephony.SmsManager

class SmsSender {
    data class SendResult(
        val success: Boolean,
        val parts: Int = 0,
        val error: String? = null
    )

    fun send(to: String, message: String): SendResult {
        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SmsManager.getDefault()
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(to, null, parts, null, null)
            SendResult(success = true, parts = parts.size)
        } catch (e: Exception) {
            SendResult(success = false, error = e.message ?: "SMS send failed")
        }
    }
}
