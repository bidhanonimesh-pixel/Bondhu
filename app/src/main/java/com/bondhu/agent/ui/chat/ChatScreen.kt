package com.bondhu.agent.ui.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.agent.AgentRunState
import com.bondhu.agent.agent.PendingConfirmation
import com.bondhu.agent.agent.ToolTier
import com.bondhu.agent.chat.ChatUiState
import com.bondhu.agent.data.chat.AttachmentEntity
import com.bondhu.agent.data.chat.MessageEntity
import com.bondhu.agent.data.chat.ToolStepEntity
import com.bondhu.agent.data.files.FileEntry
import com.bondhu.agent.data.files.FileStore
import com.bondhu.agent.data.persona.PersonaCatalog
import com.bondhu.agent.ui.files.FilePreviewDialog
import com.bondhu.agent.ui.files.formatSize
import com.bondhu.agent.ui.markdown.MarkdownText
import com.bondhu.agent.ui.theme.LocalBondhuGradients
import com.bondhu.agent.voice.SpeechController

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenPersonas: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val agent: AgentRunState by viewModel.agentRun.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    val speech = remember(context) { SpeechController(context) }
    DisposableEffect(speech) {
        onDispose { speech.release() }
    }
    val store = remember {
        (context.applicationContext as BondhuApplication).container.fileStore
    }
    var previewRef by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachImage(uri)
    }

    LaunchedEffect(state.messages.size, state.partial) {
        val total = state.messages.size + if (state.partial.isNotBlank()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    val personaName = stringResource(PersonaCatalog.find(state.personaId).name)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { menuOpen = true }) {
                    Text(
                        text = stringResource(R.string.chat_persona_label, personaName),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    state.conversations.forEach { conversation ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    conversation.title.ifBlank { stringResource(R.string.chat_new_chat) },
                                    maxLines = 1
                                )
                            },
                            onClick = {
                                viewModel.selectConversation(conversation.id)
                                menuOpen = false
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenPersonas) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = stringResource(R.string.chat_speak),
                    tint = scheme.primary
                )
            }
            IconButton(onClick = { viewModel.startNewConversation() }) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.chat_new_chat),
                    tint = scheme.primary
                )
            }
            IconButton(onClick = { state.activeId?.let { viewModel.deleteConversation(it) } }) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.chat_delete_chat),
                    tint = scheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.messages.isEmpty() && state.partial.isBlank()) {
                item { EmptyChatCard(personaName = personaName, state = state) }
            }
            items(state.messages, key = { it.id }) { message ->
                MessageBubble(
                    message = message,
                    attachments = state.attachments.filter { it.messageId == message.id },
                    store = store,
                    onOpenFile = { previewRef = it.ref },
                    onCopy = { clipboard.setText(AnnotatedString(message.text)) },
                    onSpeak = { viewModel.speak(message.text) }
                )
            }
            if (state.toolSteps.isNotEmpty()) {
                item { ToolStepsCard(steps = state.toolSteps.takeLast(8)) }
            }
            if (agent.active && agent.narration.isNotBlank()) {
                item { NarrationLine(text = agent.narration) }
            }
            if (state.partial.isNotBlank()) {
                item { StreamingBubble(text = state.partial) }
            }
        }

        agent.pending?.let { pending ->
            ConfirmationCard(
                pending = pending,
                onAnswer = { approved, remember -> viewModel.answerConfirmation(approved, remember) }
            )
        }

        state.error?.let { error ->
            ErrorCard(
                message = error,
                onRetry = { viewModel.retry() },
                onDismiss = { viewModel.dismissError() }
            )
        }
        state.voiceError?.let { voice ->
            ErrorCard(
                message = voice,
                onRetry = null,
                onDismiss = { viewModel.setVoiceError(null) }
            )
        }

        if (state.hasImage) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, tint = scheme.primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.chat_image_attached),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
                IconButton(onClick = { viewModel.clearImage() }, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.chat_image_remove),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            IconButton(
                onClick = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = stringResource(R.string.chat_add_image),
                    tint = scheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(4.dp))
            val listeningColor = if (state.listening) scheme.primaryContainer else scheme.surfaceVariant
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(listeningColor)
                    .pointerInput(state.sttLanguage) {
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
                    contentDescription = stringResource(R.string.chat_mic_hold),
                    tint = if (state.listening) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(
                value = state.draft,
                onValueChange = viewModel::setDraft,
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.chat_input_hint)) },
                shape = RoundedCornerShape(24.dp),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { viewModel.sendDraft() })
            )
            Spacer(Modifier.width(6.dp))
            if (state.streaming) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.errorContainer),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = { viewModel.stopStreaming() }) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.chat_stop),
                            tint = scheme.onErrorContainer
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.linearGradient(LocalBondhuGradients.current.hero)),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = { viewModel.sendDraft() },
                        enabled = state.draft.isNotBlank()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = stringResource(R.string.chat_send),
                            tint = Color.White
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }

    previewRef?.let { ref ->
        val entry = remember(ref) { store.entryOf(ref) }
        if (entry != null) {
            FilePreviewDialog(store = store, entry = entry, onDismiss = { previewRef = null })
        }
    }
}

@Composable
private fun ToolStepsCard(steps: List<ToolStepEntity>) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(R.string.chat_steps_summary, steps.size))
            }
            if (expanded) {
                steps.forEach { step ->
                    Row(
                        modifier = Modifier.padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (step.ok) "OK" else "FAIL",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (step.ok) scheme.secondary else scheme.error
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${step.tool}  ${step.arguments.take(60)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    if (step.result.isNotBlank()) {
                        Text(
                            text = step.result.take(160),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatCard(personaName: String, state: ChatUiState) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.chat_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.chat_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.chat_provider_line,
                    state.provider.label,
                    state.model
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.chat_persona_label, personaName),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NarrationLine(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.agent_narration_prefix),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun toolActionText(tool: String): String = stringResource(
    when (tool) {
        "read_screen" -> R.string.confirm_action_read_screen
        "tap" -> R.string.confirm_action_tap
        "long_press" -> R.string.confirm_action_long_press
        "type_text" -> R.string.confirm_action_type_text
        "clear_text" -> R.string.confirm_action_clear_text
        "scroll" -> R.string.confirm_action_scroll
        "swipe" -> R.string.confirm_action_swipe
        "back" -> R.string.confirm_action_back
        "home" -> R.string.confirm_action_home
        "recents" -> R.string.confirm_action_recents
        "open_app" -> R.string.confirm_action_open_app
        "wait" -> R.string.confirm_action_wait
        else -> R.string.confirm_action_unknown
    }
)

@Composable
private fun ConfirmationCard(
    pending: PendingConfirmation,
    onAnswer: (Boolean, Boolean) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var remember by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.tertiaryContainer),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.confirm_title),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onTertiaryContainer
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = toolActionText(pending.tool),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onTertiaryContainer
            )
            if (pending.argumentsPreview.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pending.argumentsPreview,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = scheme.onTertiaryContainer
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (pending.tier == ToolTier.DESTRUCTIVE) R.string.confirm_tier_destructive
                    else R.string.confirm_tier_sensitive
                ),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onTertiaryContainer
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = remember, onCheckedChange = { remember = it })
                Text(
                    text = stringResource(R.string.confirm_remember),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onTertiaryContainer
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAnswer(true, remember) }) {
                    Text(stringResource(R.string.confirm_allow))
                }
                OutlinedButton(onClick = { onAnswer(false, false) }) {
                    Text(stringResource(R.string.confirm_deny))
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: MessageEntity,
    attachments: List<AttachmentEntity>,
    store: FileStore,
    onOpenFile: (FileEntry) -> Unit,
    onCopy: () -> Unit,
    onSpeak: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val isUser = message.role == "user"
    val bubbleColor = if (isUser) scheme.primaryContainer else scheme.surface
    val textColor = if (isUser) scheme.onPrimaryContainer else scheme.onSurface

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .heightIn(max = 2000.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 22.dp,
                        topEnd = 22.dp,
                        bottomStart = if (isUser) 22.dp else 6.dp,
                        bottomEnd = if (isUser) 6.dp else 22.dp
                    )
                )
                .background(bubbleColor)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (isUser) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = textColor
                )
            } else {
                MarkdownText(text = message.text, color = textColor)
            }
        }
        attachments.forEach { attachment ->
            val entry = remember(attachment.ref) { store.entryOf(attachment.ref) }
            Spacer(Modifier.height(6.dp))
            if (attachment.kind == "image") {
                val bitmap = remember(attachment.ref) {
                    store.readBytes(attachment.ref)?.let { bytes ->
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = attachment.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .heightIn(max = 260.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { entry?.let(onOpenFile) }
                    )
                }
            } else {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .clickable { entry?.let(onOpenFile) },
                    colors = CardDefaults.cardColors(containerColor = scheme.secondaryContainer),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = attachment.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSecondaryContainer,
                            maxLines = 1
                        )
                        Text(
                            text = "${formatSize(attachment.size)} · ${attachment.mime}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSecondaryContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.chat_file_open),
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.primary
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(R.string.chat_copy),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            if (!isUser) {
                IconButton(onClick = onSpeak, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.chat_speak),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingBubble(text: String) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .clip(
                RoundedCornerShape(
                    topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 22.dp
                )
            )
            .background(scheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column {
            MarkdownText(text = text, color = scheme.onSurface)
            Text(text = "▍", style = MaterialTheme.typography.bodyLarge, color = scheme.primary)
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: (() -> Unit)?, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.errorContainer),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.chat_error_title),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onErrorContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onErrorContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onRetry != null) {
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.chat_retry)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.chat_dismiss)) }
            }
        }
    }
}
