package com.bondhu.agent.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

object SmsSender {

    fun canSend(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED

    /** Sends one SMS and returns what Android reported. */
    fun send(context: Context, number: String, text: String): String {
        if (!canSend(context)) return "The SMS permission is not granted."
        if (number.isBlank()) return "The number is empty."
        if (text.isBlank()) return "The reply text is empty."
        return try {
            val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: return "Android has no SMS service."
            val parts = manager.divideMessage(text)
            manager.sendMultipartTextMessage(number, null, parts, null, null)
            "Android accepted the SMS for sending."
        } catch (e: SecurityException) {
            "Android denied the SMS: ${e.message}"
        } catch (e: Exception) {
            "The SMS could not be sent: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
