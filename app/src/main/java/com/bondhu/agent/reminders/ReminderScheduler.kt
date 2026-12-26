package com.bondhu.agent.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.bondhu.agent.data.chat.ReminderEntity
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Local reminder alarms. Exact when Android allows it, inexact otherwise.
 * The fallback is reported in the UI, never hidden.
 */
class ReminderScheduler(private val context: Context) {

    fun canUseExact(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }

    fun schedule(reminder: ReminderEntity): String {
        val manager = context.getSystemService(AlarmManager::class.java)
            ?: return "Android has no alarm service."
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_ID, reminder.id)
            putExtra(ReminderReceiver.EXTRA_TITLE, reminder.title)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            reminder.id.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return try {
            if (canUseExact()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pending)
                "Reminder set for the exact time."
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pending)
                "Reminder set, but Android does not allow exact alarms, so it may fire a few minutes late."
            }
        } catch (e: SecurityException) {
            runCatching {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pending)
            }
            "Exact alarm was refused by Android (${e.message}). Bondhu used an inexact alarm instead."
        } catch (e: Exception) {
            "Could not set the reminder: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun cancel(id: Long) {
        val intent = Intent(context, ReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            id.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        runCatching {
            context.getSystemService(AlarmManager::class.java)?.cancel(pending)
        }
    }

    fun nextTrigger(triggerAt: Long, repeatRule: String): Long? {
        val zone = ZoneId.systemDefault()
        val current = LocalDateTime.ofInstant(Instant.ofEpochMilli(triggerAt), zone)
        val next = when (repeatRule.uppercase()) {
            "DAILY" -> current.plusDays(1)
            "WEEKLY" -> current.plusWeeks(1)
            "MONTHLY" -> current.plusMonths(1)
            else -> return null
        }
        var candidate = next
        // If the app was asleep for days, move forward past the current time.
        val now = LocalDateTime.now(zone)
        var guard = 0
        while (candidate.isBefore(now) && guard < 400) {
            candidate = when (repeatRule.uppercase()) {
                "DAILY" -> candidate.plusDays(1)
                "WEEKLY" -> candidate.plusWeeks(1)
                else -> candidate.plusMonths(1)
            }
            guard++
        }
        return candidate.atZone(zone).toInstant().toEpochMilli()
    }
}
