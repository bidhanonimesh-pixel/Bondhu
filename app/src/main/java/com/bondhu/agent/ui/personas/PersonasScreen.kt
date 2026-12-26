package com.bondhu.agent.ui.personas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhu.agent.R
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.persona.PersonaCatalog
import com.bondhu.agent.data.theme.ThemeConfig
import com.bondhu.agent.data.update.ChangeEntry
import com.bondhu.agent.data.update.CustomPersona
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.common.StatusPill
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonasScreen(
    settings: AppSettings,
    repository: SettingsRepository
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var selectedId by remember { mutableStateOf(settings.personaId) }
    val builtIn = PersonaCatalog.find(selectedId)
    val custom = settings.customPersonas.firstOrNull { it.id == selectedId }
    val storedPrompt = settings.personaPrompts[selectedId]
    var editor by remember(selectedId, storedPrompt, custom?.prompt) {
        mutableStateOf(storedPrompt ?: custom?.prompt ?: builtIn.defaultPrompt)
    }
    var savedFlash by remember(selectedId) { mutableStateOf(false) }
    var houseEditor by remember(settings.houseRules) { mutableStateOf(settings.houseRules) }
    var showNewPersona by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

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
                SectionTitle(stringResource(R.string.personas_pick))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PersonaCatalog.all.forEach { item ->
                        FilterChip(
                            selected = item.id == selectedId,
                            onClick = { selectedId = item.id },
                            label = { Text(stringResource(item.name)) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                    settings.customPersonas.forEach { item ->
                        FilterChip(
                            selected = item.id == selectedId,
                            onClick = { selectedId = item.id },
                            label = { Text(item.name) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
                Button(
                    onClick = { showNewPersona = true },
                    shape = RoundedCornerShape(50)
                ) {
                    Text(stringResource(R.string.personas_new))
                }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = custom?.name ?: stringResource(builtIn.name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    when {
                        settings.personaId == selectedId -> StatusPill(
                            text = stringResource(R.string.personas_active),
                            container = scheme.secondaryContainer,
                            content = scheme.onSecondaryContainer
                        )

                        storedPrompt != null -> StatusPill(
                            text = stringResource(R.string.personas_edited),
                            container = scheme.tertiaryContainer,
                            content = scheme.onTertiaryContainer
                        )

                        else -> StatusPill(
                            text = stringResource(R.string.personas_builtin),
                            container = scheme.surfaceVariant,
                            content = scheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = custom?.tagline?.takeIf { it.isNotBlank() }
                        ?: stringResource(builtIn.tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.personas_language_rule),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = { scope.launch { repository.setPersona(selectedId) } },
                    enabled = settings.personaId != selectedId,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(stringResource(R.string.personas_use))
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle(stringResource(R.string.personas_prompt))
                Text(
                    text = stringResource(R.string.personas_prompt_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = editor,
                    onValueChange = { editor = it; savedFlash = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp),
                    shape = RoundedCornerShape(18.dp),
                    textStyle = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val before = storedPrompt.orEmpty()
                            scope.launch {
                                repository.setPersonaPrompt(selectedId, editor)
                                repository.appendHistory(
                                    ChangeEntry(
                                        id = System.currentTimeMillis(),
                                        at = System.currentTimeMillis(),
                                        kind = "persona_prompt",
                                        target = selectedId,
                                        summary = "Changed the prompt of $selectedId",
                                        before = before
                                    )
                                )
                                savedFlash = true
                            }
                        },
                        enabled = editor.isNotBlank(),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.personas_save))
                    }
                    OutlinedButton(
                        onClick = {
                            val before = storedPrompt.orEmpty()
                            scope.launch {
                                repository.clearPersonaPrompt(selectedId)
                                repository.appendHistory(
                                    ChangeEntry(
                                        id = System.currentTimeMillis(),
                                        at = System.currentTimeMillis(),
                                        kind = "persona_prompt",
                                        target = selectedId,
                                        summary = "Reset the prompt of $selectedId",
                                        before = before
                                    )
                                )
                                editor = builtIn.defaultPrompt
                                savedFlash = false
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.personas_reset))
                    }
                }
                if (savedFlash) {
                    Text(
                        text = stringResource(R.string.personas_saved),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.secondary
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle(stringResource(R.string.personas_house_rules))
                Text(
                    text = stringResource(R.string.personas_house_rules_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = houseEditor,
                    onValueChange = { houseEditor = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp),
                    shape = RoundedCornerShape(18.dp),
                    textStyle = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val before = settings.houseRules
                            scope.launch {
                                repository.setHouseRules(houseEditor)
                                repository.appendHistory(
                                    ChangeEntry(
                                        id = System.currentTimeMillis(),
                                        at = System.currentTimeMillis(),
                                        kind = "house_rules",
                                        target = "shared",
                                        summary = "Changed the shared house rules",
                                        before = before
                                    )
                                )
                                notice = "Saved the shared house rules."
                            }
                        },
                        enabled = houseEditor.isNotBlank(),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.personas_house_rules_save))
                    }
                    OutlinedButton(
                        onClick = {
                            houseEditor = PersonaCatalog.DEFAULT_HOUSE_RULES
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.personas_reset))
                    }
                }
                notice?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.secondary)
                }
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
                SectionTitle(stringResource(R.string.personas_history))
                Text(
                    text = stringResource(R.string.personas_history_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                val history = settings.changeHistory
                if (history.isEmpty()) {
                    Text(
                        text = stringResource(R.string.personas_history_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                history.take(8).forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = entry.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurface
                        )
                        Text(
                            text = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
                                .format(Date(entry.at)),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant
                        )
                        if (entry.kind == "persona_prompt" ||
                            entry.kind == "house_rules" ||
                            entry.kind == "theme" ||
                            entry.kind == "persona"
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        when (entry.kind) {
                                            "persona_prompt" -> {
                                                if (entry.before.isBlank()) {
                                                    repository.clearPersonaPrompt(entry.target)
                                                } else {
                                                    repository.setPersonaPrompt(
                                                        entry.target,
                                                        entry.before
                                                    )
                                                }
                                            }

                                            "house_rules" -> repository.setHouseRules(
                                                entry.before.ifBlank {
                                                    PersonaCatalog.DEFAULT_HOUSE_RULES
                                                }
                                            )

                                            "theme" -> ThemeConfig.fromJson(entry.before)
                                                ?.let { repository.setTheme(it) }

                                            "persona" -> {
                                                repository.setCustomPersonas(
                                                    settings.customPersonas.filterNot {
                                                        it.id == entry.target
                                                    }
                                                )
                                                if (settings.personaId == entry.target) {
                                                    repository.setPersona("friend")
                                                }
                                            }
                                        }
                                        repository.appendHistory(
                                            ChangeEntry(
                                                id = System.currentTimeMillis(),
                                                at = System.currentTimeMillis(),
                                                kind = entry.kind,
                                                target = entry.target,
                                                summary = "Reverted: ${entry.summary}",
                                                before = entry.before
                                            )
                                        )
                                        notice = "Reverted: ${entry.summary}"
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
    }

    if (showNewPersona) {
        var name by remember { mutableStateOf("") }
        var tagline by remember { mutableStateOf("") }
        var prompt by remember { mutableStateOf("") }
        var dialogError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showNewPersona = false },
            title = { Text(stringResource(R.string.personas_new_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.personas_name)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = tagline,
                        onValueChange = { tagline = it },
                        label = { Text(stringResource(R.string.personas_tagline)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text(stringResource(R.string.personas_prompt)) },
                        modifier = Modifier.height(140.dp),
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                    dialogError?.let { Text(it, color = scheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isBlank() || prompt.isBlank()) {
                        dialogError = "A persona needs a name and a prompt."
                        return@TextButton
                    }
                    val id = cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                    val taken = settings.customPersonas.any { it.id == id } ||
                        PersonaCatalog.all.any { it.id == id }
                    if (taken) {
                        dialogError = "That name is already used by another persona."
                        return@TextButton
                    }
                    val created = CustomPersona(id, cleanName, tagline.trim(), prompt.trim())
                    scope.launch {
                        repository.setCustomPersonas(settings.customPersonas + created)
                        repository.appendHistory(
                            ChangeEntry(
                                id = System.currentTimeMillis(),
                                at = System.currentTimeMillis(),
                                kind = "persona",
                                target = id,
                                summary = "Added the persona $cleanName",
                                before = ""
                            )
                        )
                        selectedId = id
                        showNewPersona = false
                    }
                }) { Text(stringResource(R.string.personas_create)) }
            },
            dismissButton = {
                TextButton(onClick = { showNewPersona = false }) {
                    Text(stringResource(R.string.chat_dismiss))
                }
            }
        )
    }

}
