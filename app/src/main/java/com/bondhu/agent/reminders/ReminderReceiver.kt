package com.bondhu.agent.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.data.chat.ReminderEntity
import com.bondhu.agent.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (id < 0 || title.isBlank()) return

        NotificationHelper.notifyReminder(context, id.toInt(), title)

        val pendingResult = goAsync()
        val app = context.applicationContext as? BondhuApplication ?: run {
            pendingResult.finish()
            return
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val dao = app.container.database.chatDao()
                val reminder = dao.reminderById(id) ?: return@launch
                if (!reminder.enabled) return@launch
                val scheduler = ReminderScheduler(context)
                val next = scheduler.nextTrigger(reminder.triggerAt, reminder.repeatRule)
                    ?: return@launch
                dao.updateReminderTime(reminder.id, next)
                scheduler.schedule(reminder.copy(triggerAt = next))
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "reminder_id"
        const val EXTRA_TITLE = "reminder_title"
    }
}
