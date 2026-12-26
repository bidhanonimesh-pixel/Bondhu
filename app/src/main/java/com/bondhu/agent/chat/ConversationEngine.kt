package com.bondhu.agent.chat

import android.content.Context
import android.net.Uri
import com.bondhu.agent.AppContainer
import com.bondhu.agent.R
import com.bondhu.agent.agent.AgentRunState
import com.bondhu.agent.agent.AgentRunner
import com.bondhu.agent.agent.StepStatus
import com.bondhu.agent.agent.overlay.BondhuOverlay
import com.bondhu.agent.data.AppLanguage
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.chat.AttachmentEntity
import com.bondhu.agent.data.chat.ConversationEntity
import com.bondhu.agent.data.chat.MessageEntity
import com.bondhu.agent.data.chat.ToolStepEntity
import com.bondhu.agent.data.persona.PersonaCatalog
import com.bondhu.agent.data.provider.ChatRole
import com.bondhu.agent.data.provider.ChatTurn
import com.bondhu.agent.data.provider.ImagePart
import com.bondhu.agent.data.provider.ProviderConfig
import com.bondhu.agent.data.provider.ProviderId
import com.bondhu.agent.data.provider.ProviderRegistry
import com.bondhu.agent.data.provider.ProviderRequest
import com.bondhu.agent.data.provider.StreamEvent
import com.bondhu.agent.data.provider.ToolCallData
import com.bondhu.agent.data.provider.ToolResultData
import com.bondhu.agent.voice.TtsController
import com.bondhu.agent.voice.TtsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class ChatUiState(
    val conversations: List<ConversationEntity> = emptyList(),
    val activeId: Long? = null,
    val messages: List<MessageEntity> = emptyList(),
    val partial: String = "",
    val streaming: Boolean = false,
    val draft: String = "",
    val error: String? = null,
    val voiceError: String? = null,
    val listening: Boolean = false,
    val personaId: String = "friend",
    val provider: ProviderId = ProviderId.GEMINI,
    val model: String = "",
    val hasKey: Boolean = false,
    val autoSpeak: Boolean = false,
    val speaking: Boolean = false,
    val ttsError: String? = null,
    val sttLanguage: String = "en-US",
    val hasImage: Boolean = false,
    val attachments: List<AttachmentEntity> = emptyList(),
    val toolSteps: List<ToolStepEntity> = emptyList()
)

/**
 * One conversation engine for the app, the chat screen and the floating bubble.
 * It owns the streaming loop and the tool loop.
 */
class ConversationEngine(
    private val context: Context,
    private val container: AppContainer
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dao = container.database.chatDao()
    private val agentRunner = AgentRunner(context, container.settingsRepository, container.tools)

    private val _ui = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _ui.asStateFlow()

    val agentRun: StateFlow<AgentRunState> = agentRunner.state
    val ttsState: StateFlow<TtsState> get() = container.tts.state
    val ttsController: TtsController get() = container.tts

    private val attachedImage = MutableStateFlow<ImagePart?>(null)
    private val activeId = MutableStateFlow<Long?>(null)
    private var latestSettings = AppSettings()
    private var job: Job? = null

    private val maxSteps = 6

    init {
        container.tts.ensureStarted()
        scope.launch {
            dao.observeConversations().collect { list -> _ui.update { it.copy(conversations = list) } }
        }
        scope.launch {
            activeId.collect { id -> _ui.update { it.copy(activeId = id) } }
        }
        scope.launch {
            activeId.flatMapLatest { id ->
                if (id == null) flowOf(emptyList()) else dao.observeMessages(id)
            }.collect { messages -> _ui.update { it.copy(messages = messages) } }
        }
        scope.launch {
            activeId.flatMapLatest { id ->
                if (id == null) flowOf(emptyList()) else dao.observeAttachments(id)
            }.collect { list -> _ui.update { it.copy(attachments = list) } }
        }
        scope.launch {
            activeId.flatMapLatest { id ->
                if (id == null) flowOf(emptyList()) else dao.observeToolSteps(id)
            }.collect { list -> _ui.update { it.copy(toolSteps = list) } }
        }
        scope.launch {
            container.settingsRepository.settings.collect { settings ->
                latestSettings = settings
                _ui.update {
                    it.copy(
                        personaId = settings.personaId,
                        provider = settings.provider,
                        model = settings.modelFor(settings.provider),
                        hasKey = container.secureKeyStore.hasKey(settings.provider),
                        autoSpeak = settings.autoSpeak,
                        sttLanguage = when (settings.language) {
                            AppLanguage.BANGLA -> "bn-BD"
                            AppLanguage.ENGLISH -> "en-US"
                            AppLanguage.SYSTEM -> Locale.getDefault().toLanguageTag()
                        }
                    )
                }
            }
        }
        scope.launch {
            container.tts.state.collect { tts ->
                _ui.update { it.copy(speaking = tts.speaking, ttsError = tts.error) }
            }
        }
        scope.launch {
            val latest = dao.latestConversation()
            if (latest != null) activeId.value = latest.id else startNewConversation()
        }
    }

    fun sttLanguage(): String = _ui.value.sttLanguage

    fun setDraft(text: String) = _ui.update { it.copy(draft = text) }

    fun setVoiceError(message: String?) = _ui.update { it.copy(voiceError = message) }

    fun setListening(listening: Boolean) = _ui.update { it.copy(listening = listening) }

    fun dismissError() = _ui.update { it.copy(error = null) }

    fun startNewConversation() {
        scope.launch {
            val now = System.currentTimeMillis()
            val id = dao.insertConversation(ConversationEntity(title = "", createdAt = now, updatedAt = now))
            activeId.value = id
        }
    }

    fun selectConversation(id: Long) {
        activeId.value = id
    }

    fun deleteConversation(id: Long) {
        scope.launch {
            dao.deleteConversation(id)
            if (activeId.value == id) {
                val next = dao.latestConversation()
                if (next != null) activeId.value = next.id else startNewConversation()
            }
        }
    }

    fun attachImage(uri: Uri) {
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("The image could not be read.")
                    if (bytes.size > 6_000_000) error("The image is larger than 6 MB.")
                    ImagePart(mime, bytes)
                }
            }
            outcome.fold(
                onSuccess = {
                    attachedImage.value = it
                    _ui.update { state -> state.copy(hasImage = true) }
                },
                onFailure = {
                    _ui.update { state ->
                        state.copy(error = it.message ?: "The image could not be read.")
                    }
                }
            )
        }
    }

    fun clearImage() {
        attachedImage.value = null
        _ui.update { it.copy(hasImage = false) }
    }

    fun answerConfirmation(approved: Boolean, remember: Boolean) {
        agentRunner.answerConfirmation(approved, remember)
    }

    fun sendDraft() = send(_ui.value.draft)

    fun send(text: String) {
        if (text.isBlank() || _ui.value.streaming) return
        job = scope.launch { runTurn(text, retry = false) }
    }

    fun retry() {
        if (_ui.value.streaming) return
        job = scope.launch { runTurn(null, retry = true) }
    }

    fun stopStreaming() {
        job?.cancel()
        agentRunner.stop()
        BondhuOverlay.hideCursor()
    }

    fun stopRun() {
        stopStreaming()
    }

    fun speak(text: String) {
        val settings = latestSettings
        container.tts.speak(text, settings.ttsPitch, settings.ttsRate, settings.ttsVoice)
    }

    fun stopSpeaking() = container.tts.stop()

    /** Called when the user taps a reminder notification. */
    fun onReminderTriggered(text: String) {
        scope.launch {
            val conversationId = activeId.value ?: run {
                startNewConversation()
                return@launch
            }
            val message = "⏰ $text"
            dao.insertMessage(
                MessageEntity(
                    conversationId = conversationId,
                    role = "assistant",
                    text = message,
                    createdAt = System.currentTimeMillis()
                )
            )
            dao.touchConversation(conversationId, System.currentTimeMillis())
            if (latestSettings.autoSpeak) {
                container.tts.speak(
                    text,
                    latestSettings.ttsPitch,
                    latestSettings.ttsRate,
                    latestSettings.ttsVoice
                )
            }
        }
    }

    private suspend fun runTurn(text: String?, retry: Boolean) {
        val conversationId = activeId.value ?: run {
            startNewConversation()
            return
        }
        val settings = latestSettings
        val providerId = settings.provider
        val apiKey = container.secureKeyStore.key(providerId)
        val image = attachedImage.value

        if (!retry) {
            val trimmed = text?.trim().orEmpty()
            if (trimmed.isEmpty()) return
            val now = System.currentTimeMillis()
            val userMessageId = dao.insertMessage(
                MessageEntity(conversationId = conversationId, role = "user", text = trimmed, createdAt = now)
            )
            dao.touchConversation(conversationId, now)
            if (dao.countMessages(conversationId) <= 1) {
                dao.renameConversation(conversationId, trimmed.take(40), now)
            }
            if (image != null) {
                val extension = when {
                    image.mimeType.contains("png") -> "png"
                    image.mimeType.contains("webp") -> "webp"
                    else -> "jpg"
                }
                val saved = container.fileStore.saveBytes(
                    "chat_images",
                    "image_$now.$extension",
                    image.bytes
                )
                saved.entry?.let { entry ->
                    dao.insertAttachment(
                        AttachmentEntity(
                            messageId = userMessageId,
                            ref = entry.ref,
                            name = entry.name,
                            mime = image.mimeType,
                            size = entry.size,
                            kind = "image"
                        )
                    )
                }
                // The chat image is not an agent output, so it is not attached again later.
                container.fileStore.drainCreated()
            }
        }

        _ui.update {
            it.copy(
                draft = if (retry) it.draft else "",
                error = null,
                voiceError = null,
                partial = "",
                streaming = true
            )
        }
        clearImage()

        if (apiKey.isBlank()) {
            _ui.update {
                it.copy(
                    streaming = false,
                    error = context.getString(R.string.chat_no_key, providerId.label)
                )
            }
            return
        }

        val config = ProviderConfig(
            provider = providerId,
            apiKey = apiKey,
            model = settings.modelFor(providerId),
            baseUrl = settings.baseUrlFor(providerId)
        )
        val systemPrompt = PersonaCatalog.promptFor(
            settings.personaId,
            settings.personaPrompts,
            settings.houseRules,
            settings.customPersonas
        )
        val tools = if (settings.toolsEnabled) container.tools.modelSchemas() else emptyList()

        // Images that are still in the conversation go with their own turn again, so the
        // model can still see a photo the user sent a few messages ago. Only the two
        // newest images are sent, to keep the request small.
        val history = ArrayList<ChatTurn>()
        dao.messagesOnce(conversationId).forEach { row ->
            var images: List<ImagePart> = emptyList()
            if (row.role == "user") {
                images = withContext(Dispatchers.IO) {
                    dao.attachmentsOnce(row.id)
                        .filter { it.kind == "image" }
                        .mapNotNull { attachment ->
                            val bytes = container.fileStore.readBytes(attachment.ref)
                                ?: return@mapNotNull null
                            ImagePart(attachment.mime, bytes)
                        }
                }
            }
            history += ChatTurn(
                role = if (row.role == "user") ChatRole.USER else ChatRole.ASSISTANT,
                text = row.text,
                images = images
            )
        }
        val totalImages = history.sumOf { it.images.size }
        if (totalImages > 2) {
            var toDrop = totalImages - 2
            for (index in history.indices) {
                if (history[index].images.isEmpty()) continue
                if (toDrop <= 0) break
                val keepAll = history[index].images.size <= toDrop
                if (keepAll) {
                    toDrop -= history[index].images.size
                    history[index] = history[index].copy(images = emptyList())
                }
            }
        }
        if (image != null && !retry) {
            val lastIndex = history.indexOfLast { it.role == ChatRole.USER }
            if (lastIndex >= 0 && history[lastIndex].images.isEmpty()) {
                history[lastIndex] = history[lastIndex].copy(images = listOf(image))
            }
        }

        val combined = StringBuilder()
        var failure: String? = null
        agentRunner.startRun("Working on it…")
        BondhuOverlay.showStop()

        try {
            var step = 0
            while (step < maxSteps) {
                step++
                val stepText = StringBuilder()
                val calls = ArrayList<ToolCallData>()

                ProviderRegistry.get(providerId).stream(
                    config,
                    ProviderRequest(
                        model = config.model,
                        apiKey = config.apiKey,
                        baseUrl = config.baseUrl,
                        system = systemPrompt,
                        turns = history.toList(),
                        temperature = 0.9,
                        maxTokens = 1024,
                        tools = tools
                    )
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Delta -> {
                            stepText.append(event.text)
                            _ui.update { it.copy(partial = stepText.toString()) }
                        }

                        is StreamEvent.ToolCall -> calls += ToolCallData(
                            id = event.id,
                            name = event.name,
                            arguments = event.arguments
                        )

                        is StreamEvent.Failure -> failure = event.message
                        StreamEvent.Completed -> Unit
                    }
                }

                if (failure != null) break

                combined.append(stepText)
                if (calls.isEmpty()) break

                history += ChatTurn(
                    role = ChatRole.ASSISTANT,
                    text = stepText.toString(),
                    toolCalls = calls
                )

                calls.forEachIndexed { index, call ->
                    agentRunner.narrate("Step ${step}.${index + 1}: ${call.name}")
                    val result = agentRunner.runTool(call)
                    history += ChatTurn(
                        role = ChatRole.USER,
                        text = "",
                        toolResults = listOf(
                            ToolResultData(
                                id = call.id,
                                name = call.name,
                                content = result.message,
                                isError = !result.ok
                            )
                        )
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            failure = e.message ?: e.javaClass.simpleName
        } finally {
            withContext(NonCancellable) {
                _ui.update { it.copy(streaming = false, partial = "") }
                val finalText = combined.toString().trim()
                val created = container.fileStore.drainCreated()
                val steps = agentRunner.state.value.steps
                val now = System.currentTimeMillis()
                if (finalText.isNotEmpty() || created.isNotEmpty()) {
                    val assistantId = dao.insertMessage(
                        MessageEntity(
                            conversationId = conversationId,
                            role = "assistant",
                            text = finalText,
                            createdAt = now
                        )
                    )
                    dao.touchConversation(conversationId, now)
                    created.forEach { entry ->
                        dao.insertAttachment(
                            AttachmentEntity(
                                messageId = assistantId,
                                ref = entry.ref,
                                name = entry.name,
                                mime = entry.mime,
                                size = entry.size,
                                kind = if (entry.mime.startsWith("image/")) "image" else "file"
                            )
                        )
                    }
                }
                steps.forEach { step ->
                    dao.insertToolStep(
                        ToolStepEntity(
                            conversationId = conversationId,
                            tool = step.tool,
                            arguments = step.argumentsPreview,
                            result = step.result,
                            ok = step.status == StepStatus.OK,
                            createdAt = now
                        )
                    )
                }
                failure?.let { message -> _ui.update { it.copy(error = message) } }
                agentRunner.finish(failure)
                BondhuOverlay.hideCursor()
            }
            val spoken = combined.toString().trim()
            if (spoken.isNotEmpty() && latestSettings.autoSpeak) {
                container.tts.speak(
                    spoken,
                    latestSettings.ttsPitch,
                    latestSettings.ttsRate,
                    latestSettings.ttsVoice
                )
            }
        }
    }
}
