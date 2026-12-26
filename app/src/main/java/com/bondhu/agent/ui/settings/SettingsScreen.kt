package com.bondhu.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.ui.unit.dp
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.BuildConfig
import com.bondhu.agent.R
import com.bondhu.agent.data.chat.ReminderEntity
import com.bondhu.agent.proactive.ProactiveScheduler
import com.bondhu.agent.data.AppLanguage
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.permissions.BondhuPermission
import com.bondhu.agent.permissions.BondhuPermissions
import com.bondhu.agent.permissions.PermissionStatus
import com.bondhu.agent.ui.common.InfoRow
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.common.StatusPill
import com.bondhu.agent.ui.common.rememberPermissionStatus
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    repository: SettingsRepository,
    onOpenWizard: () -> Unit,
    onOpenCalls: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BondhuApplication).container }
    val reminders by remember { container.database.chatDao().observeReminders() }
        .collectAsStateWithLifecycle(initialValue = emptyList<ReminderEntity>())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SettingsCard {
            SectionTitle(stringResource(R.string.settings_language_title))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_language_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LanguageChip(
                    label = stringResource(R.string.language_system),
                    selected = settings.language == AppLanguage.SYSTEM,
                    onClick = { scope.launch { repository.setLanguage(AppLanguage.SYSTEM) } }
                )
                LanguageChip(
                    label = stringResource(R.string.language_english),
                    selected = settings.language == AppLanguage.ENGLISH,
                    onClick = { scope.launch { repository.setLanguage(AppLanguage.ENGLISH) } }
                )
                LanguageChip(
                    label = stringResource(R.string.language_bangla),
                    selected = settings.language == AppLanguage.BANGLA,
                    onClick = { scope.launch { repository.setLanguage(AppLanguage.BANGLA) } }
                )
            }
        }

        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(
                    text = stringResource(R.string.settings_permissions_title),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenWizard) {
                    Text(stringResource(R.string.settings_open_wizard))
                }
            }
            Text(
                text = stringResource(R.string.settings_permissions_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            BondhuPermission.entries.forEachIndexed { index, permission ->
                val status = rememberPermissionStatus(permission)
                if (index > 0) {
                    HorizontalDivider(color = scheme.outlineVariant)
                }
                InfoRow(
                    icon = permission.icon,
                    title = stringResource(permission.title),
                    subtitle = statusLabel(status),
                    trailing = {
                        if (permission.consentAtUse) {
                            Text(
                                text = stringResource(R.string.status_ask_at_use),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                        } else {
                            OutlinedButton(
                                onClick = {
                                    BondhuPermissions.openSystemSettings(context, permission)
                                },
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(stringResource(R.string.settings_open_settings))
                            }
                        }
                    }
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_manual_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }

        SettingsCard {
            SectionTitle(stringResource(R.string.reminders_title))
            Text(
                text = stringResource(R.string.reminders_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            if (reminders.isEmpty()) {
                Text(
                    text = stringResource(R.string.reminders_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            } else {
                reminders.forEach { reminder ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = reminder.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface
                            )
                            Text(
                                text = formatReminderTime(reminder.triggerAt) + " · " + reminder.repeatRule.lowercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                container.reminderScheduler.cancel(reminder.id)
                                scope.launch {
                                    container.database.chatDao().deleteReminder(reminder.id)
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.reminders_delete),
                                tint = scheme.error
                            )
                        }
                    }
                }
            }
        }

        SettingsCard {
            SectionTitle(stringResource(R.string.proactive_title))
            Text(
                text = stringResource(R.string.proactive_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.proactive_enable),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = settings.proactiveEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            repository.setProactiveEnabled(enabled)
                            val updated = settings.copy(proactiveEnabled = enabled)
                            ProactiveScheduler.apply(context, updated)
                        }
                    }
                )
            }
            if (settings.proactiveEnabled) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.proactive_interval),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 3, 6, 24).forEach { hours ->
                        FilterChip(
                            selected = settings.proactiveIntervalHours == hours,
                            onClick = {
                                scope.launch {
                                    repository.setProactiveInterval(hours)
                                    ProactiveScheduler.apply(
                                        context,
                                        settings.copy(
                                            proactiveEnabled = true,
                                            proactiveIntervalHours = hours
                                        )
                                    )
                                }
                            },
                            label = { Text(ProactiveScheduler.intervalLabel(hours)) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.quiet_hours_value,
                        settings.quietStartHour,
                        settings.quietEndHour
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                repository.setQuietHours(
                                    (settings.quietStartHour + 1) % 24,
                                    settings.quietEndHour
                                )
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.quiet_start)) }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                repository.setQuietHours(
                                    settings.quietStartHour,
                                    (settings.quietEndHour + 1) % 24
                                )
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) { Text(stringResource(R.string.quiet_end)) }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.proactive_limits),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        SettingsCard {
            SectionTitle(stringResource(R.string.calls_title))
            Text(
                text = stringResource(R.string.calls_summary_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onOpenCalls) {
                Text(stringResource(R.string.calls_open))
            }
        }

        SettingsCard {
            SectionTitle(stringResource(R.string.settings_about_title))
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface
            )
            Text(
                text = stringResource(R.string.settings_about_package, BuildConfig.APPLICATION_ID),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            StatusPill(
                text = stringResource(R.string.settings_about_stage),
                container = scheme.secondaryContainer,
                content = scheme.onSecondaryContainer
            )
        }
    }
}

private fun formatReminderTime(triggerAt: Long): String {
    val dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(triggerAt), ZoneId.systemDefault())
    return dateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
}

@Composable
private fun statusLabel(status: PermissionStatus): String = when (status) {
    PermissionStatus.GRANTED -> stringResource(R.string.status_granted)
    PermissionStatus.NOT_GRANTED -> stringResource(R.string.status_not_granted)
    PermissionStatus.ASK_AT_USE -> stringResource(R.string.status_ask_at_use)
}

@Composable
private fun LanguageChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(50)
    )
}

@Composable
private fun SettingsCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), content = content)
    }
}
