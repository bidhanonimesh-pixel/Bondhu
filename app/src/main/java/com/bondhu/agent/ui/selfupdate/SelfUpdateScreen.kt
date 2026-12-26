package com.bondhu.agent.ui.selfupdate

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.agent.selfupdate.SelfUpdateOutcome
import com.bondhu.agent.agent.selfupdate.SelfUpdateTools
import com.bondhu.agent.data.changelog.Changelog
import com.bondhu.agent.data.files.FileEntry
import com.bondhu.agent.ui.common.SectionTitle
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun SelfUpdateScreen() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BondhuApplication).container }
    var tab by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(stringResource(R.string.update_tab_words)) }
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text(stringResource(R.string.update_tab_version)) }
            )
        }
        if (tab == 0) {
            WordsTab()
        } else {
            NewVersionTab()
        }
    }
}

@Composable
private fun WordsTab() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BondhuApplication).container }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val runnerState by container.updateRunner.state.collectAsStateWithLifecycle()
    var request by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<SelfUpdateOutcome?>(null) }
    var fileNote by remember { mutableStateOf<String?>(null) }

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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle(stringResource(R.string.selfupdate_title))
                Text(
                    text = stringResource(R.string.selfupdate_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = request,
                    onValueChange = { request = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp),
                    label = { Text(stringResource(R.string.selfupdate_hint)) },
                    shape = RoundedCornerShape(18.dp)
                )
                Button(
                    onClick = {
                        if (request.isBlank()) return@Button
                        busy = true
                        outcome = null
                        fileNote = null
                        scope.launch {
                            outcome = container.selfUpdate.run(request)
                            busy = false
                        }
                    },
                    enabled = !busy && request.isNotBlank(),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(stringResource(R.string.selfupdate_apply))
                }
                if (busy) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator()
                        Text(
                            text = runnerState.narration.ifBlank {
                                stringResource(R.string.selfupdate_reading)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        runnerState.pending?.let { pending ->
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.tertiaryContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.selfupdate_confirm, pending.tool),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onTertiaryContainer
                    )
                    Text(
                        text = pending.argumentsPreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onTertiaryContainer
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { container.updateRunner.answerConfirmation(true, false) }) {
                            Text(stringResource(R.string.skills_allow))
                        }
                        OutlinedButton(onClick = { container.updateRunner.answerConfirmation(false, false) }) {
                            Text(stringResource(R.string.skills_deny))
                        }
                    }
                }
            }
        }

        runnerState.steps.takeLast(4).forEach { step ->
            Text(
                text = "${step.tool}: ${step.result.ifBlank { step.status.name.lowercase() }}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }

        when (val result = outcome) {
            is SelfUpdateOutcome.Applied -> Card(
                colors = CardDefaults.cardColors(containerColor = scheme.secondaryContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.selfupdate_changed),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSecondaryContainer
                    )
                    result.lines.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSecondaryContainer
                        )
                    }
                    Text(
                        text = stringResource(R.string.selfupdate_no_code),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSecondaryContainer
                    )
                }
            }

            is SelfUpdateOutcome.NeedsApk -> Card(
                colors = CardDefaults.cardColors(containerColor = scheme.tertiaryContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.selfupdate_needs_apk),
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onTertiaryContainer
                    )
                    Text(
                        text = result.why,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onTertiaryContainer
                    )
                    Text(
                        text = result.spec,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onTertiaryContainer
                    )
                    Button(
                        onClick = {
                            fileNote = container.writeChangeRequest(request, result.spec)
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.selfupdate_prepare))
                    }
                    fileNote?.let {
                        Text(
                            text = stringResource(R.string.selfupdate_request_written, it),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onTertiaryContainer
                        )
                    }
                }
            }

            is SelfUpdateOutcome.Failed -> Text(
                text = stringResource(R.string.selfupdate_failed, result.message),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.error
            )

            null -> Unit
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.selfupdate_can))
                Text(
                    text = stringResource(R.string.selfupdate_can_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.selfupdate_cannot_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.selfupdate_safety),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(
                        R.string.selfupdate_tools,
                        SelfUpdateTools.names.sorted().joinToString(", ")
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NewVersionTab() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BondhuApplication).container }
    val scheme = MaterialTheme.colorScheme
    val (versionName, versionCode) = remember { container.appVersion() }
    val changelog = remember { Changelog.read(context) }
    var requests by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Pair<String, String>?>(null) }
    var deleting by remember { mutableStateOf<FileEntry?>(null) }

    fun startInstaller(file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            message = context.getString(R.string.update_allow_installs)
            val openSettings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
            runCatching { context.startActivity(openSettings) }.onFailure {
                error = "Android did not open the settings: ${it.message}"
            }
            return
        }
        runCatching {
            val shared = FileProvider.getUriForFile(context, "com.bondhu.agent.files", file)
            val install = Intent(Intent.ACTION_VIEW)
                .setDataAndType(shared, "application/vnd.android.package-archive")
                .addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
                )
            context.startActivity(install)
            message = context.getString(R.string.update_installer_open)
        }.onFailure {
            error = "Android did not open the package installer: ${it.message}"
        }
    }

    fun refresh() {
        val result = container.fileStore.list("app:change-requests")
        requests = result.entries.filter { !it.isDirectory }
        if (!result.ok) {
            requests = emptyList()
            error = result.message
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val apkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val copied = runCatching {
            val dir = File(context.cacheDir, "install").apply { mkdirs() }
            val target = File(dir, "bondhu-picked.apk")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Android did not open the file.")
            target
        }
        copied.fold(
            onSuccess = { file -> startInstaller(file) },
            onFailure = { error = "The file could not be copied: ${it.message}" }
        )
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
                SectionTitle(stringResource(R.string.update_current))
                Text(
                    text = stringResource(R.string.update_version, versionName, versionCode),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = stringResource(R.string.update_built_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.update_how))
                Text(
                    text = stringResource(R.string.update_loop_en),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.update_loop_bn),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.update_no_self_build),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.update_requests))
                Text(
                    text = stringResource(R.string.update_requests_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                if (requests.isEmpty()) {
                    Text(
                        text = stringResource(R.string.update_requests_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                requests.forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val read = container.fileStore.readText(entry.ref)
                                    if (read.ok) preview = entry.name to read.message
                                    else error = read.message
                                },
                                shape = RoundedCornerShape(50)
                            ) { Text(stringResource(R.string.update_open)) }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val file = File(
                                            container.fileStore.appRoot,
                                            entry.ref.removePrefix("app:")
                                        )
                                        val shared = FileProvider.getUriForFile(
                                            context,
                                            "com.bondhu.agent.files",
                                            file
                                        )
                                        val send = Intent(Intent.ACTION_SEND)
                                            .setType("text/markdown")
                                            .putExtra(Intent.EXTRA_STREAM, shared)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        context.startActivity(
                                            Intent.createChooser(send, entry.name)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }.onFailure {
                                        error = "Android did not share the file: ${it.message}"
                                    }
                                },
                                shape = RoundedCornerShape(50)
                            ) { Text(stringResource(R.string.update_share)) }
                            OutlinedButton(
                                onClick = { deleting = entry },
                                shape = RoundedCornerShape(50)
                            ) { Text(stringResource(R.string.skills_delete)) }
                        }
                    }
                }
                message?.let { Text(it, color = scheme.secondary, style = MaterialTheme.typography.bodySmall) }
                error?.let { Text(it, color = scheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.update_install))
                Text(
                    text = stringResource(R.string.update_install_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        message = null
                        error = null
                        apkLauncher.launch(
                            arrayOf(
                                "application/vnd.android.package-archive",
                                "application/octet-stream"
                            )
                        )
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Text(stringResource(R.string.update_install_button))
                }
                Text(
                    text = stringResource(R.string.update_install_truth),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.update_changelog))
                if (changelog.isEmpty()) {
                    Text(
                        text = stringResource(R.string.update_changelog_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                changelog.take(4).forEach { entry ->
                    Text(
                        text = "${entry.version} (${entry.code})",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface
                    )
                    entry.lines.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    preview?.let { (name, text) ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(name) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { preview = null }) {
                    Text(stringResource(R.string.skills_close))
                }
            }
        )
    }

    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.update_delete_title)) },
            text = { Text(stringResource(R.string.update_delete_body, entry.name)) },
            confirmButton = {
                TextButton(onClick = {
                    val result = container.fileStore.delete(entry.ref)
                    deleting = null
                    if (result.ok) {
                        message = result.message
                        refresh()
                    } else {
                        error = result.message
                    }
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
