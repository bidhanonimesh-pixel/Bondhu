package com.bondhu.agent.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bondhu.agent.BondhuApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Android drops alarms on reboot, so they are set again here. */
class ReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val app = context.applicationContext as? BondhuApplication ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val dao = app.container.database.chatDao()
                val scheduler = ReminderScheduler(context)
                dao.remindersOnce().forEach { reminder ->
                    if (!reminder.enabled) return@forEach
                    val next = if (reminder.triggerAt <= System.currentTimeMillis()) {
                        scheduler.nextTrigger(reminder.triggerAt, reminder.repeatRule)
                    } else {
                        reminder.triggerAt
                    }
                    if (next != null) {
                        dao.updateReminderTime(reminder.id, next)
                        scheduler.schedule(reminder.copy(triggerAt = next))
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
