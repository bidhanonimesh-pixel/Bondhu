package com.bondhu.agent.calls

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.content.ContextCompat
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.data.chat.CallEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Screens incoming calls. Bondhu can reject a blocked number or, if the user picked
 * that mode, a number that is not in the contacts. It never answers a call:
 * answering needs the default phone app, which Bondhu does not request.
 */
class BondhuCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        val app = applicationContext as? BondhuApplication
        if (app == null) {
            allow(callDetails)
            return
        }
        val settings = runBlocking { app.container.settingsRepository.settings.first() }
        val mode = settings.screeningMode

        if (mode == "off" || number.isBlank()) {
            allow(callDetails)
            return
        }

        val blocked = settings.blockedNumbers.any { matches(it, number) }
        val unknown = mode == "unknown" && !isInContacts(number)
        val shouldReject = blocked || unknown
        if (!shouldReject) {
            allow(callDetails)
            return
        }

        reject(callDetails)

        val reason = if (blocked) "blocked number" else "unknown number"
        runBlocking {
            runCatching {
                app.container.database.chatDao().insertCall(
                    CallEntity(number = number, at = System.currentTimeMillis(), action = "rejected: $reason")
                )
            }
        }

        if (settings.autoReplyEnabled && SmsSender.canSend(this)) {
            val result = SmsSender.send(this, number, settings.autoReplyText)
            runBlocking {
                runCatching {
                    app.container.database.chatDao().insertCall(
                        CallEntity(
                            number = number,
                            at = System.currentTimeMillis(),
                            action = "sms: $result"
                        )
                    )
                }
            }
        }
    }

    private fun allow(details: Call.Details) {
        respondToCall(details, CallResponse.Builder().setDisallowCall(false).build())
    }

    private fun reject(details: Call.Details) {
        respondToCall(
            details,
            CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSilenceCall(false)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build()
        )
    }

    private fun matches(blocked: String, number: String): Boolean {
        val a = blocked.filter { it.isDigit() }.takeLast(10)
        val b = number.filter { it.isDigit() }.takeLast(10)
        return a.isNotEmpty() && a == b
    }

    private fun isInContacts(number: String): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            // Without the contacts permission Bondhu cannot know if the number is known,
            // so it keeps the call instead of rejecting someone it cannot identify.
            return true
        }
        val digits = number.filter { it.isDigit() }.takeLast(10)
        if (digits.isEmpty()) return false
        return try {
            val uri = android.net.Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                android.net.Uri.encode(number)
            )
            contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
                ?.use { it.count > 0 } ?: true
        } catch (e: Exception) {
            true
        }
    }

    companion object {
        fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }
}
