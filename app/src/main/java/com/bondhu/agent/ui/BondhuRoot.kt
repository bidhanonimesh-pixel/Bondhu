package com.bondhu.agent.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.changelog.Changelog
import com.bondhu.agent.ui.onboarding.OnboardingScreen
import com.bondhu.agent.ui.shell.BondhuShell
import kotlinx.coroutines.launch

@Composable
fun BondhuRoot(
    settings: AppSettings,
    repository: SettingsRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val container = remember { (context.applicationContext as BondhuApplication).container }
    val (_, installedCode) = remember { container.appVersion() }
    val changelogEntry = remember(installedCode) { Changelog.forCode(context, installedCode) }
    var showNote by remember {
        mutableStateOf(settings.lastSeenVersionCode in 1 until installedCode)
    }
    var wizardOverride by remember { mutableStateOf<Boolean?>(null) }
    val showWizard = wizardOverride ?: !settings.onboardingDone

    LaunchedEffect(installedCode) {
        // A fresh install has no earlier version, so it gets no note.
        if (settings.lastSeenVersionCode == 0 && installedCode > 0) {
            repository.setLastSeenVersionCode(installedCode)
        }
    }

    val closeWizard: () -> Unit = {
        scope.launch {
            repository.setOnboardingDone(true)
            wizardOverride = false
        }
    }

    if (showNote && changelogEntry != null) {
        AlertDialog(
            onDismissRequest = {
                showNote = false
                scope.launch { repository.setLastSeenVersionCode(installedCode) }
            },
            title = {
                Text(stringResource(R.string.update_note_title, changelogEntry.version))
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    changelogEntry.lines.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showNote = false
                    scope.launch { repository.setLastSeenVersionCode(installedCode) }
                }) {
                    Text(stringResource(R.string.update_note_ok))
                }
            }
        )
    }

    if (showWizard) {
        OnboardingScreen(
            savedPermissionStates = settings.permissionStates,
            onPermissionSeen = { key, granted ->
                scope.launch { repository.setPermissionState(key, granted) }
            },
            onDone = closeWizard
        )
    } else {
        BondhuShell(
            settings = settings,
            repository = repository,
            onOpenWizard = { wizardOverride = true }
        )
    }
}
