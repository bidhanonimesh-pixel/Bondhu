package com.bondhu.agent.ui.chat

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.agent.AgentRunState
import com.bondhu.agent.chat.ChatUiState
import com.bondhu.agent.chat.ConversationEngine
import com.bondhu.agent.voice.TtsController
import com.bondhu.agent.voice.TtsState
import kotlinx.coroutines.flow.StateFlow

/** Thin screen wrapper. The work lives in the shared ConversationEngine. */
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val engine: ConversationEngine = (application as BondhuApplication).container.engine

    val uiState: StateFlow<ChatUiState> = engine.uiState
    val agentRun: StateFlow<AgentRunState> = engine.agentRun
    val ttsState: StateFlow<TtsState> = engine.ttsState
    val ttsController: TtsController get() = engine.ttsController

    fun setDraft(text: String) = engine.setDraft(text)
    fun setVoiceError(message: String?) = engine.setVoiceError(message)
    fun setListening(listening: Boolean) = engine.setListening(listening)
    fun dismissError() = engine.dismissError()
    fun startNewConversation() = engine.startNewConversation()
    fun selectConversation(id: Long) = engine.selectConversation(id)
    fun deleteConversation(id: Long) = engine.deleteConversation(id)
    fun sendDraft() = engine.sendDraft()
    fun send(text: String) = engine.send(text)
    fun retry() = engine.retry()
    fun stopStreaming() = engine.stopStreaming()
    fun stopRun() = engine.stopRun()
    fun speak(text: String) = engine.speak(text)
    fun stopSpeaking() = engine.stopSpeaking()
    fun attachImage(uri: Uri) = engine.attachImage(uri)
    fun clearImage() = engine.clearImage()
    fun answerConfirmation(approved: Boolean, remember: Boolean) =
        engine.answerConfirmation(approved, remember)
}
