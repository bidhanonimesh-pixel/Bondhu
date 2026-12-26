package com.bondhu.agent.ui.skills

import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.agent.AgentRunner
import com.bondhu.agent.data.provider.ToolCallData
import com.bondhu.agent.data.skills.SkillInfo
import com.bondhu.agent.data.skills.SkillStore
import com.bondhu.agent.ui.common.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The only way a skill UI can reach the phone. Only tools named in the manifest work,
 * and every call is written to skills/<id>/calls.log.
 */
private class SkillBridge(
    private val skillId: String,
    private val declared: List<String>,
    private val runner: AgentRunner,
    private val store: SkillStore
) {
    @JavascriptInterface
    fun call(tool: String, argsJson: String): String {
        if (!declared.contains(tool)) {
            store.logCall(skillId, tool, "refused: not in the manifest")
            return "refused: the manifest does not declare $tool"
        }
        val arguments = argsJson.ifBlank { "{}" }
        val result = runBlocking {
            withTimeoutOrNull(120_000) {
                runner.runTool(
                    ToolCallData(
                        id = "skill_${System.currentTimeMillis()}",
                        name = tool,
                        arguments = arguments
                    )
                )
            }
        }
        val text = when {
            result == null -> "error: no answer from the tool in 120 seconds"
            result.ok -> result.message
            else -> "error: ${result.message}"
        }
        store.logCall(skillId, tool, text)
        return text
    }

    @JavascriptInterface
    fun log(message: String) {
        store.logCall(skillId, "log", message)
    }

    @JavascriptInterface
    fun tools(): String = declared.joinToString(",")
}

@Composable
fun SkillsScreen() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BondhuApplication).container }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var skills by remember { mutableStateOf<List<SkillInfo>>(emptyList()) }
    var openSkill by remember { mutableStateOf<SkillInfo?>(null) }
    var editing by remember { mutableStateOf<SkillInfo?>(null) }
    var deleting by remember { mutableStateOf<SkillInfo?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val openRequest by container.openSkill.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = null
    )
    val runner = remember { AgentRunner(context, container.settingsRepository, container.tools) }

    fun refresh() {
        skills = container.skillStore.list()
    }

    LaunchedEffect(Unit) { refresh() }
    LaunchedEffect(openRequest) {
        openRequest?.let { id ->
            container.skillStore.read(id)?.let { openSkill = it }
            container.openSkill.value = null
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                error = "Android did not let Bondhu read that file."
                return@launch
            }
            container.skillStore.importZip(bytes).fold(
                onSuccess = {
                    refresh()
                    message = "Imported the skill ${it.manifest.name}."
                },
                onFailure = { error = "The import failed: ${it.message}" }
            )
        }
    }

    val viewer = openSkill
    if (viewer != null) {
        SkillViewer(
            skill = viewer,
            runner = runner,
            store = container.skillStore,
            onClose = {
                openSkill = null
                refresh()
            }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.skills_title))
                Text(
                    text = stringResource(R.string.skills_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            error = null
                            importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.skills_import))
                    }
                    OutlinedButton(onClick = { refresh() }, shape = RoundedCornerShape(50)) {
                        Text(stringResource(R.string.skills_refresh))
                    }
                }
                message?.let { Text(it, color = scheme.secondary, style = MaterialTheme.typography.bodySmall) }
                error?.let { Text(it, color = scheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }

        val skillHistory = settings?.changeHistory?.filter { it.kind == "skill" }?.take(6).orEmpty()
        if (skillHistory.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionTitle(stringResource(R.string.skills_history))
                    Text(
                        text = stringResource(R.string.skills_history_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                    skillHistory.forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = entry.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface
                            )
                            OutlinedButton(
                                onClick = {
                                    val result = container.skillStore.delete(entry.target)
                                    if (result.isSuccess) {
                                        scope.launch {
                                            container.settingsRepository.appendHistory(
                                                com.bondhu.agent.data.update.ChangeEntry(
                                                    id = System.currentTimeMillis(),
                                                    at = System.currentTimeMillis(),
                                                    kind = "skill",
                                                    target = entry.target,
                                                    summary = "Reverted: ${entry.summary}",
                                                    before = ""
                                                )
                                            )
                                        }
                                        message = "Removed the skill ${entry.target}."
                                        refresh()
                                    } else {
                                        error = "Not reverted: ${result.exceptionOrNull()?.message}"
                                    }
                                },
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(stringResource(R.string.personas_revert))
                            }
                        }
                    }
                }
            }
        }

        if (skills.isEmpty()) {
            Text(
                text = stringResource(R.string.skills_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )
        }

        skills.forEach { skill ->
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = skill.manifest.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "v${skill.manifest.version}",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = skill.manifest.description.ifBlank {
                            stringResource(R.string.skills_no_description)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(
                            R.string.skills_tools,
                            skill.manifest.tools.joinToString(", ").ifBlank { "none" }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                    if (skill.manifest.permissions.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.skills_permissions,
                                skill.manifest.permissions.joinToString(", ")
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.tertiary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { openSkill = skill },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(stringResource(R.string.skills_open))
                        }
                        OutlinedButton(
                            onClick = { editing = skill },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(stringResource(R.string.skills_edit))
                        }
                        OutlinedButton(
                            onClick = { deleting = skill },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(stringResource(R.string.skills_delete))
                        }
                    }
                }
            }
        }
    }

    editing?.let { skill ->
        var text by remember(skill) { mutableStateOf(skill.manifest.toJson()) }
        var editorError by remember(skill) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(R.string.skills_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.height(260.dp),
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                    editorError?.let { Text(it, color = scheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    container.skillStore.updateManifest(skill.id, text).fold(
                        onSuccess = {
                            editing = null
                            refresh()
                            message = "Saved the manifest of ${it.manifest.name}."
                        },
                        onFailure = { editorError = "Not saved: ${it.message}" }
                    )
                }) { Text(stringResource(R.string.skills_save)) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) {
                    Text(stringResource(R.string.chat_dismiss))
                }
            }
        )
    }

    deleting?.let { skill ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.skills_delete_title)) },
            text = { Text(stringResource(R.string.skills_delete_body, skill.manifest.name)) },
            confirmButton = {
                TextButton(onClick = {
                    container.skillStore.delete(skill.id).fold(
                        onSuccess = {
                            deleting = null
                            refresh()
                            message = it
                        },
                        onFailure = {
                            deleting = null
                            error = "Not deleted: ${it.message}"
                        }
                    )
                }) { Text(stringResource(R.string.skills_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.chat_dismiss))
                }
            }
        )
    }
}

@Composable
private fun SkillViewer(
    skill: SkillInfo,
    runner: AgentRunner,
    store: SkillStore,
    onClose: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val state by runner.state.collectAsStateWithLifecycle()
    val html = skill.html

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = skill.manifest.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(
                        R.string.skills_declared,
                        skill.manifest.tools.joinToString(", ").ifBlank { "none" }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = onClose, shape = RoundedCornerShape(50)) {
                Text(stringResource(R.string.skills_close))
            }
        }
        state.pending?.let { pending ->
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.tertiaryContainer),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.skills_confirm, pending.tool),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onTertiaryContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { runner.answerConfirmation(true, false) }) {
                            Text(stringResource(R.string.skills_allow))
                        }
                        OutlinedButton(onClick = { runner.answerConfirmation(false, false) }) {
                            Text(stringResource(R.string.skills_deny))
                        }
                    }
                }
            }
        }
        if (html == null) {
            Text(
                text = stringResource(R.string.skills_no_ui),
                modifier = Modifier.padding(20.dp),
                color = scheme.error
            )
        } else {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(560.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.setGeolocationEnabled(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.blockNetworkLoads =
                            !skill.manifest.permissions.contains("network")
                        addJavascriptInterface(
                            SkillBridge(skill.id, skill.manifest.tools, runner, store),
                            "bondhu"
                        )
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                url: String?
                            ): Boolean = true
                        }
                        loadDataWithBaseURL(
                            "https://skill.bondhu.local/",
                            html,
                            "text/html",
                            "utf-8",
                            null
                        )
                    }
                }
            )
        }
        Text(
            text = stringResource(R.string.skills_network_note),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
    }
}
