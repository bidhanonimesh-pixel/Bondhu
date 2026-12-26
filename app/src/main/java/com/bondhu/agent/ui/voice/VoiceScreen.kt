package com.bondhu.agent.ui.voice

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bondhu.agent.R
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.ui.chat.ChatViewModel
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.common.StatusPill
import com.bondhu.agent.ui.theme.LocalBondhuGradients
import com.bondhu.agent.voice.BanglaVoiceStatus
import com.bondhu.agent.voice.SpeechController
import kotlinx.coroutines.launch
import java.util.Locale

private enum class VoiceSession { OFF, LISTENING, THINKING, SPEAKING }

@Composable
fun VoiceScreen(
    viewModel: ChatViewModel,
    settings: AppSettings,
    repository: SettingsRepository
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tts by viewModel.ttsState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val speech = remember(context) { SpeechController(context) }
    DisposableEffect(speech) {
        onDispose { speech.release() }
    }

    var pitch by remember { mutableFloatStateOf(settings.ttsPitch) }
    var rate by remember { mutableFloatStateOf(settings.ttsRate) }
    LaunchedEffect(settings.ttsPitch) { pitch = settings.ttsPitch }
    LaunchedEffect(settings.ttsRate) { rate = settings.ttsRate }

    val languageLabel = when (settings.language) {
        com.bondhu.agent.data.AppLanguage.BANGLA -> "Bangla (bn-BD)"
        com.bondhu.agent.data.AppLanguage.ENGLISH -> "English (en-US)"
        com.bondhu.agent.data.AppLanguage.SYSTEM -> Locale.getDefault().toLanguageTag()
    }
    val lastReply = state.messages.lastOrNull { it.role == "assistant" }
    val container = remember { (context.applicationContext as com.bondhu.agent.BondhuApplication).container }
    val voiceModeRequested by container.startVoiceMode.collectAsStateWithLifecycle()
    var session by remember { mutableStateOf(VoiceSession.OFF) }
    var sawStreaming by remember { mutableStateOf(false) }
    var heard by remember { mutableStateOf("") }

    fun stopSession() {
        session = VoiceSession.OFF
        speech.stop()
        viewModel.setListening(false)
        viewModel.stopSpeaking()
    }

    fun listen() {
        viewModel.setVoiceError(null)
        viewModel.setListening(true)
        speech.start(
            languageTag = state.sttLanguage,
            onPartial = { heard = it },
            onFinal = { text ->
                viewModel.setListening(false)
                heard = text
                if (text.isBlank()) {
                    viewModel.setVoiceError(context.getString(R.string.voice_nothing_heard))
                    session = VoiceSession.OFF
                } else {
                    sawStreaming = false
                    viewModel.setDraft(text)
                    viewModel.sendDraft()
                    session = VoiceSession.THINKING
                }
            },
            onError = { error ->
                viewModel.setListening(false)
                viewModel.setVoiceError(error)
                session = VoiceSession.OFF
            }
        )
    }

    LaunchedEffect(voiceModeRequested) {
        if (voiceModeRequested) {
            container.startVoiceMode.value = false
            session = VoiceSession.LISTENING
            listen()
        }
    }

    LaunchedEffect(state.streaming) {
        if (session == VoiceSession.THINKING) {
            if (state.streaming) {
                sawStreaming = true
            } else if (sawStreaming) {
                val reply = state.messages.lastOrNull { it.role == "assistant" }?.text.orEmpty()
                if (reply.isNotBlank()) {
                    viewModel.speak(reply)
                    session = VoiceSession.SPEAKING
                } else {
                    session = VoiceSession.OFF
                }
            }
        }
    }

    LaunchedEffect(tts.speaking) {
        if (session == VoiceSession.SPEAKING && !tts.speaking) {
            kotlinx.coroutines.delay(500)
            if (session == VoiceSession.SPEAKING) {
                session = VoiceSession.LISTENING
                listen()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.voice_shared_note),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.voice_mode_title))
                Text(
                    text = stringResource(R.string.voice_mode_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(
                        when (session) {
                            VoiceSession.OFF -> R.string.voice_mode_off
                            VoiceSession.LISTENING -> R.string.voice_mode_listening
                            VoiceSession.THINKING -> R.string.voice_mode_thinking
                            VoiceSession.SPEAKING -> R.string.voice_mode_speaking
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.primary
                )
                if (heard.isNotBlank()) {
                    Text(
                        text = heard,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        if (session == VoiceSession.OFF) {
                            session = VoiceSession.LISTENING
                            listen()
                        } else {
                            stopSession()
                        }
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        stringResource(
                            if (session == VoiceSession.OFF) R.string.voice_mode_start
                            else R.string.voice_mode_stop
                        )
                    )
                }
                if (session == VoiceSession.SPEAKING) {
                    OutlinedButton(
                        onClick = {
                            viewModel.stopSpeaking()
                            session = VoiceSession.LISTENING
                            listen()
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.voice_mode_barge_in))
                    }
                }
                Text(
                    text = stringResource(R.string.voice_wake_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        // Speech input
        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle(stringResource(R.string.voice_stt_title))
                Text(
                    text = stringResource(
                        if (speech.available) R.string.voice_stt_available
                        else R.string.voice_stt_unavailable
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (speech.available) scheme.onSurfaceVariant else scheme.error
                )
                Text(
                    text = stringResource(R.string.voice_stt_lang_note, languageLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (state.listening) Brush.linearGradient(LocalBondhuGradients.current.hero)
                                else Brush.linearGradient(
                                    listOf(scheme.surfaceVariant, scheme.surfaceVariant)
                                )
                            )
                            .pointerInput(speech.available, state.sttLanguage) {
                                if (!speech.available) return@pointerInput
                                detectTapGestures(
                                    onPress = {
                                        viewModel.setVoiceError(null)
                                        viewModel.setListening(true)
                                        speech.start(
                                            languageTag = state.sttLanguage,
                                            onPartial = { viewModel.setDraft(it) },
                                            onFinal = { viewModel.setDraft(it) },
                                            onError = {
                                                viewModel.setVoiceError(it)
                                                viewModel.setListening(false)
                                            }
                                        )
                                        tryAwaitRelease()
                                        speech.stop()
                                        viewModel.setListening(false)
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = stringResource(R.string.voice_mic_hold),
                            tint = if (state.listening) Color.White else scheme.onSurfaceVariant
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(
                                if (state.listening) R.string.chat_listening else R.string.voice_mic_hold
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.voice_partial_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(
                    value = state.draft,
                    onValueChange = viewModel::setDraft,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.chat_input_hint)) },
                    shape = RoundedCornerShape(20.dp),
                    maxLines = 4
                )
                Button(
                    onClick = { viewModel.sendDraft() },
                    enabled = !state.streaming && state.draft.isNotBlank(),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(
                        Icons.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.voice_send))
                }
                state.voiceError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
                state.error?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
            }
        }

        // Last reply
        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.voice_last_reply))
                if (lastReply == null) {
                    Text(
                        text = stringResource(R.string.voice_no_reply),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = lastReply.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        maxLines = 6
                    )
                    OutlinedButton(
                        onClick = { viewModel.speak(lastReply.text) },
                        shape = RoundedCornerShape(50)
                    ) {
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.chat_speak))
                    }
                }
            }
        }

        // Voice output
        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle(stringResource(R.string.voice_tts_title))

                when {
                    tts.error != null && !tts.ready -> Text(
                        text = stringResource(R.string.voice_tts_failed, tts.error ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )

                    tts.ready -> {
                        Text(
                            text = stringResource(R.string.voice_tts_engine, tts.engine ?: "—"),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.voice_tts_voices, tts.voices.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                        when (tts.banglaStatus) {
                            BanglaVoiceStatus.AVAILABLE -> StatusPill(
                                text = stringResource(R.string.voice_bangla_available),
                                container = scheme.secondaryContainer,
                                content = scheme.onSecondaryContainer
                            )

                            BanglaVoiceStatus.MISSING -> StatusPill(
                                text = stringResource(R.string.voice_bangla_missing),
                                container = scheme.errorContainer,
                                content = scheme.onErrorContainer
                            )

                            BanglaVoiceStatus.UNKNOWN -> Unit
                        }
                    }

                    else -> Text(
                        text = stringResource(R.string.voice_tts_starting),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }

                // Voice choice
                var voiceMenu by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.voice_voice_choice),
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface
                        )
                        Text(
                            text = settings.ttsVoice.ifBlank { stringResource(R.string.voice_default_voice) },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Box {
                        OutlinedButton(
                            onClick = { voiceMenu = true },
                            enabled = tts.voices.isNotEmpty(),
                            shape = RoundedCornerShape(50)
                        ) {
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = voiceMenu, onDismissRequest = { voiceMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.voice_default_voice)) },
                                onClick = {
                                    scope.launch { repository.setTtsVoice("") }
                                    voiceMenu = false
                                }
                            )
                            tts.voices.forEach { voice ->
                                DropdownMenuItem(
                                    text = {
                                        val suffix = if (voice.isBangla) " • বাংলা" else ""
                                        Text("${voice.locale} — ${voice.name}$suffix", maxLines = 1)
                                    },
                                    onClick = {
                                        scope.launch { repository.setTtsVoice(voice.name) }
                                        voiceMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "${stringResource(R.string.voice_pitch)}: ${"%.2f".format(pitch)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
                Slider(
                    value = pitch,
                    onValueChange = { pitch = it },
                    onValueChangeFinished = { scope.launch { repository.setTtsPitch(pitch) } },
                    valueRange = 0.5f..2.0f
                )

                Text(
                    text = "${stringResource(R.string.voice_rate)}: ${"%.2f".format(rate)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
                Slider(
                    value = rate,
                    onValueChange = { rate = it },
                    onValueChangeFinished = { scope.launch { repository.setTtsRate(rate) } },
                    valueRange = 0.5f..2.0f
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.voice_auto_speak),
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface
                        )
                    }
                    Switch(
                        checked = settings.autoSpeak,
                        onCheckedChange = { scope.launch { repository.setAutoSpeak(it) } }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.ttsController.speakSample(
                                pitch = pitch,
                                rate = rate,
                                voiceName = settings.ttsVoice,
                                bangla = false
                            )
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.voice_test_speak))
                    }
                    OutlinedButton(
                        onClick = {
                            viewModel.ttsController.speakSample(
                                pitch = pitch,
                                rate = rate,
                                voiceName = settings.ttsVoice,
                                bangla = true
                            )
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.voice_test_speak_bangla))
                    }
                }

                if (tts.speaking) {
                    Button(
                        onClick = { viewModel.stopSpeaking() },
                        shape = RoundedCornerShape(50)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.voice_stop))
                    }
                }
            }
        }

        tts.error?.let { message ->
            if (tts.ready) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error
                )
            }
        }
    }
}
