package com.bondhu.agent.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.bondhu.agent.MainActivity
import com.bondhu.agent.R

object NotificationHelper {

    const val CHANNEL_REMINDERS = "bondhu_reminders"
    const val CHANNEL_PROACTIVE = "bondhu_proactive"
    const val CHANNEL_AGENT = "bondhu_agent"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDERS,
                context.getString(R.string.channel_reminders),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = context.getString(R.string.channel_reminders_note) }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_PROACTIVE,
                context.getString(R.string.channel_proactive),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.channel_proactive_note) }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_AGENT,
                context.getString(R.string.channel_agent),
                NotificationManager.IMPORTANCE_LOW
            )
        )
    }

    private fun openChatIntent(context: Context, text: String?, voiceMode: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!text.isNullOrBlank()) putExtra(MainActivity.EXTRA_REMINDER_TEXT, text)
            if (voiceMode) putExtra(MainActivity.EXTRA_VOICE_MODE, true)
        }
        return PendingIntent.getActivity(
            context,
            text?.hashCode() ?: 0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun notifyReminder(context: Context, notificationId: Int, title: String) {
        ensureChannels(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openChatIntent(context, title, voiceMode = false))
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun notifyProactive(context: Context, notificationId: Int, text: String) {
        ensureChannels(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_PROACTIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.channel_proactive_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openChatIntent(context, null, voiceMode = false))
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun notifyError(context: Context, text: String) {
        ensureChannels(context)
        val builder = NotificationCompat.Builder(context, CHANNEL_AGENT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
        runCatching {
            NotificationManagerCompat.from(context).notify(7001, builder.build())
        }
    }
}
