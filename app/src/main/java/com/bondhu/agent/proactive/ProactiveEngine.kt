package com.bondhu.agent.proactive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bondhu.agent.AppContainer
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.chat.ConversationEntity
import com.bondhu.agent.data.chat.FollowupEntity
import com.bondhu.agent.data.chat.MessageEntity
import com.bondhu.agent.data.chat.ReminderEntity
import com.bondhu.agent.data.persona.PersonaCatalog
import com.bondhu.agent.data.provider.ChatRole
import com.bondhu.agent.data.provider.ChatTurn
import com.bondhu.agent.data.provider.ProviderConfig
import com.bondhu.agent.data.provider.ProviderRegistry
import com.bondhu.agent.data.provider.ProviderRequest
import com.bondhu.agent.data.provider.StreamEvent
import com.bondhu.agent.notifications.NotificationHelper
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface ProactiveResult {
    data class Sent(val text: String) : ProactiveResult
    data class Skipped(val reason: String) : ProactiveResult
}

/**
 * The concern loop. It runs only when the user turned it on.
 * Guards: quiet hours, one message per interval, a daily cap, no message while the
 * user is active, and nothing at all without a provider key.
 */
class ProactiveEngine(
    private val context: Context,
    private val container: AppContainer
) {

    private val dailyCap = 4
    private val activeWindowMs = 10 * 60 * 1000L

    suspend fun maybeCheckIn(): ProactiveResult {
        val settings = container.settingsRepository.settings.first()
        if (!settings.proactiveEnabled) return ProactiveResult.Skipped("Check-ins are off.")
        val intervalHours = settings.proactiveIntervalHours
        if (intervalHours <= 0) return ProactiveResult.Skipped("No interval is set.")

        val now = LocalDateTime.now()
        if (inQuietHours(now.toLocalTime(), settings.quietStartHour, settings.quietEndHour)) {
            return ProactiveResult.Skipped("Quiet hours.")
        }

        val nowMs = System.currentTimeMillis()
        if (settings.lastProactiveAt > 0 &&
            nowMs - settings.lastProactiveAt < intervalHours * 60L * 60L * 1000L
        ) {
            return ProactiveResult.Skipped("The interval has not passed yet.")
        }

        val today = LocalDate.now().toString()
        val countToday = if (settings.proactiveCountDate == today) settings.proactiveCount else 0
        if (countToday >= dailyCap) return ProactiveResult.Skipped("The daily limit is reached.")

        val dao = container.database.chatDao()
        val lastActivity = dao.lastMessageAt()
        if (lastActivity != null && nowMs - lastActivity < activeWindowMs) {
            return ProactiveResult.Skipped("The user is chatting right now.")
        }

        val provider = settings.provider
        val key = container.secureKeyStore.key(provider)
        if (key.isBlank()) return ProactiveResult.Skipped("No ${provider.label} API key is saved.")

        val lastAssistant = dao.lastAssistantMessage()
        val previousQuestion = lastAssistant?.text
            ?.takeIf { it.trim().endsWith("?") }
            ?.take(200)
        val language = if (previousQuestion?.any { it.code in 0x0980..0x09FF } == true) {
            "Bangla"
        } else {
            "English"
        }

        val summary = buildSummary(
            settings = settings,
            reminders = dao.remindersOnce(),
            followups = dao.recentFollowups(),
            previousQuestion = previousQuestion,
            lastActivity = lastActivity,
            language = language
        )

        val systemPrompt = PersonaCatalog.promptFor(
            settings.personaId,
            settings.personaPrompts,
            settings.houseRules,
            settings.customPersonas
        ) + """

The user is quiet right now. Send ONE short check-in message of your own.
Rules for this message:
- Two sentences at most. Ask one small question, or show one small sign that you remembered something.
- No greetings like "hello dear user". No offer lists. No "how can I help".
- Write in ${summary.language} because that is the language the user writes in.
- Do not mention a timer, a schedule or that you are checking in automatically.
"""

        val config = ProviderConfig(
            provider = provider,
            apiKey = key,
            model = settings.modelFor(provider),
            baseUrl = settings.baseUrlFor(provider)
        )
        val request = ProviderRequest(
            model = config.model,
            apiKey = config.apiKey,
            baseUrl = config.baseUrl,
            system = systemPrompt,
            turns = listOf(ChatTurn(ChatRole.USER, summary.text)),
            temperature = 0.95,
            maxTokens = 200,
            tools = emptyList()
        )

        val builder = StringBuilder()
        var failure: String? = null
        runCatching {
            ProviderRegistry.get(provider).stream(config, request).collect { event ->
                when (event) {
                    is StreamEvent.Delta -> builder.append(event.text)
                    is StreamEvent.Failure -> failure = event.message
                    else -> Unit
                }
            }
        }.onFailure { failure = it.message ?: it.javaClass.simpleName }

        val text = builder.toString().trim()
        if (text.isEmpty()) {
            return ProactiveResult.Skipped(failure ?: "The model returned no text.")
        }

        var conversationId = dao.latestConversation()?.id
        if (conversationId == null) {
            conversationId = dao.insertConversation(
                ConversationEntity(
                    title = context.getString(R.string.proactive_conversation_title),
                    createdAt = nowMs,
                    updatedAt = nowMs
                )
            )
        }
        dao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = "assistant",
                text = text,
                createdAt = nowMs
            )
        )
        dao.touchConversation(conversationId, nowMs)
        NotificationHelper.notifyProactive(context, 6000 + countToday, text)

        if (settings.autoSpeak) {
            container.tts.speak(text, settings.ttsPitch, settings.ttsRate, settings.ttsVoice)
        }
        container.settingsRepository.markProactiveSent(today, countToday + 1, nowMs)
        return ProactiveResult.Sent(text)
    }

    private data class Summary(val text: String, val language: String)

    private fun buildSummary(
        settings: AppSettings,
        reminders: List<ReminderEntity>,
        followups: List<FollowupEntity>,
        previousQuestion: String?,
        lastActivity: Long?,
        language: String
    ): Summary {
        val now = LocalDateTime.now()
        val timeOfDay = when (now.hour) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..21 -> "evening"
            else -> "late night"
        }
        val upcoming = reminders.take(3).joinToString("; ") { reminder ->
            reminder.title + " at " + LocalDateTime.ofInstant(
                Instant.ofEpochMilli(reminder.triggerAt),
                ZoneId.systemDefault()
            ).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        }
        val notes = followups.take(3).joinToString("; ") { it.note }
        val lastActivityText = if (lastActivity == null) {
            "no messages yet"
        } else {
            val minutes = ((System.currentTimeMillis() - lastActivity) / 60_000L).coerceAtLeast(0)
            "$minutes minutes ago"
        }

        val text = buildString {
            append("Local time: ${now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))} ($timeOfDay).\n")
            append("Persona in use: ${settings.personaId}.\n")
            append("Last user activity: $lastActivityText.\n")
            previousQuestion?.let {
                append("Your last question that the user did not answer: \"$it\"\n")
            }
            if (notes.isNotBlank()) append("Things you wanted to follow up: $notes\n")
            if (upcoming.isNotBlank()) append("Upcoming reminders: $upcoming\n")
        }
        return Summary(text = text, language = language)
    }

    private fun inQuietHours(now: LocalTime, startHour: Int, endHour: Int): Boolean {
        if (startHour == endHour) return false
        val start = LocalTime.of(startHour, 0)
        val end = LocalTime.of(endHour, 0)
        return if (start < end) {
            now >= start && now < end
        } else {
            now >= start || now < end
        }
    }
}

class ProactiveWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BondhuApplication ?: return Result.success()
        runCatching {
            ProactiveEngine(applicationContext, app.container).maybeCheckIn()
        }
        return Result.success()
    }
}

object ProactiveScheduler {

    private const val WORK_NAME = "bondhu_proactive_checkin"

    fun apply(context: Context, settings: AppSettings) {
        val manager = WorkManager.getInstance(context)
        val hours = settings.proactiveIntervalHours
        if (!settings.proactiveEnabled || hours <= 0) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ProactiveWorker>(hours.toLong(), TimeUnit.HOURS)
            .setInitialDelay(hours.toLong(), TimeUnit.HOURS)
            .build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun intervalLabel(hours: Int): String = when (hours) {
        1 -> "1h"
        3 -> "3h"
        6 -> "6h"
        24 -> "daily"
        else -> String.format(Locale.US, "%dh", hours)
    }
}
