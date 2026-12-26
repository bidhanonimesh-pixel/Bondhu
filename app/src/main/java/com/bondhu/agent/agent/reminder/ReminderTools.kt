package com.bondhu.agent.agent.reminder

import com.bondhu.agent.agent.ToolDefinition
import com.bondhu.agent.agent.ToolResult
import com.bondhu.agent.agent.ToolSchemas
import com.bondhu.agent.agent.ToolTier
import com.bondhu.agent.data.chat.ChatDao
import com.bondhu.agent.data.chat.FollowupEntity
import com.bondhu.agent.data.chat.ReminderEntity
import com.bondhu.agent.reminders.ReminderScheduler
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Reminder and follow-up tools. All times use the phone's own time zone. */
class ReminderTools(
    private val dao: ChatDao,
    private val scheduler: ReminderScheduler
) {

    private fun format(triggerAt: Long): String {
        val zone = ZoneId.systemDefault()
        val dateTime = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(triggerAt), zone)
        return dateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }

    private fun parseWhen(date: String, time: String): LocalDateTime? {
        return runCatching {
            val localDate = LocalDate.parse(date.trim())
            val localTime = LocalTime.parse(time.trim())
            LocalDateTime.of(localDate, localTime)
        }.getOrNull()
    }

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "set_reminder",
            modelDescription = "Set a real local reminder. Give the date as YYYY-MM-DD and the time as HH:MM in the " +
                "phone's local time zone. repeat is none, daily, weekly or monthly.",
            parameters = ToolSchemas.objectSchema(
                "title" to ToolSchemas.string("What to remind the user about. Write it in the user's language."),
                "date" to ToolSchemas.string("Date as YYYY-MM-DD."),
                "time" to ToolSchemas.string("Time as HH:MM, 24 hour clock."),
                "repeat" to ToolSchemas.string("none, daily, weekly or monthly. Default none.")
            , required = listOf("title", "date", "time")),
            tier = ToolTier.SENSITIVE
        ) { args ->
            val title = args.optString("title").trim()
            if (title.isEmpty()) return@ToolDefinition ToolResult(false, "The reminder title is empty.")
            val whenDateTime = parseWhen(args.optString("date"), args.optString("time"))
                ?: return@ToolDefinition ToolResult(
                    false,
                    "The date or time is not valid. Use YYYY-MM-DD for the date and HH:MM for the time."
                )
            val triggerAt = whenDateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (triggerAt <= System.currentTimeMillis()) {
                return@ToolDefinition ToolResult(false, "That time is in the past, so no reminder was set.")
            }
            val repeat = args.optString("repeat", "none").lowercase().let {
                if (it in listOf("daily", "weekly", "monthly")) it.uppercase() else "NONE"
            }
            val reminder = ReminderEntity(
                title = title,
                triggerAt = triggerAt,
                repeatRule = repeat,
                enabled = true,
                createdAt = System.currentTimeMillis()
            )
            val id = dao.insertReminder(reminder)
            val scheduleMessage = scheduler.schedule(reminder.copy(id = id))
            ToolResult(
                true,
                "Reminder $id saved for ${format(triggerAt)} with repeat $repeat. $scheduleMessage"
            )
        },

        ToolDefinition(
            name = "list_reminders",
            modelDescription = "List the saved reminders with their ids and next time.",
            parameters = ToolSchemas.objectSchema(),
            tier = ToolTier.SAFE
        ) { _ ->
            val reminders = dao.remindersOnce()
            if (reminders.isEmpty()) {
                ToolResult(true, "There are no reminders.")
            } else {
                val lines = reminders.joinToString("\n") { reminder ->
                    "id=${reminder.id}  ${format(reminder.triggerAt)}  repeat=${reminder.repeatRule}  \"${reminder.title}\""
                }
                ToolResult(true, "${reminders.size} reminders:\n$lines")
            }
        },

        ToolDefinition(
            name = "cancel_reminder",
            modelDescription = "Cancel one reminder by id, or by a part of its title.",
            parameters = ToolSchemas.objectSchema(
                "id" to ToolSchemas.integer("Reminder id from list_reminders."),
                "title" to ToolSchemas.string("Part of the reminder title, when the id is not known.")
            ),
            tier = ToolTier.SENSITIVE
        ) { args ->
            val reminders = dao.remindersOnce()
            val target = when {
                args.has("id") -> reminders.firstOrNull { it.id == args.optLong("id") }
                args.optString("title").isNotBlank() -> reminders.firstOrNull {
                    it.title.contains(args.optString("title"), ignoreCase = true)
                }

                else -> null
            } ?: return@ToolDefinition ToolResult(false, "No reminder matched, so nothing was cancelled.")
            scheduler.cancel(target.id)
            dao.deleteReminder(target.id)
            ToolResult(true, "Cancelled reminder ${target.id} \"${target.title}\".")
        },

        ToolDefinition(
            name = "save_followup",
            modelDescription = "Remember something to ask the user about later, for example \"ask how the interview went\". " +
                "The check-in loop may use it.",
            parameters = ToolSchemas.objectSchema(
                "note" to ToolSchemas.string("Short note in the user's language.")
            , required = listOf("note")),
            tier = ToolTier.SAFE
        ) { args ->
            val note = args.optString("note").trim()
            if (note.isEmpty()) {
                ToolResult(false, "The note is empty, so nothing was saved.")
            } else {
                val id = dao.insertFollowup(FollowupEntity(note = note, createdAt = System.currentTimeMillis()))
                ToolResult(true, "Saved follow-up $id: $note")
            }
        }
    )

    companion object {
        fun summarise(reminder: ReminderEntity): String = "${reminder.title} (${reminder.repeatRule})"
    }
}
