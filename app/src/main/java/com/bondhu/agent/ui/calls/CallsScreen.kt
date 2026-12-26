package com.bondhu.agent.ui.calls

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.calls.SmsSender
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.chat.CallEntity
import com.bondhu.agent.ui.common.SectionTitle
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallsScreen(
    settings: AppSettings,
    repository: SettingsRepository
) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BondhuApplication).container }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val calls by remember { container.database.chatDao().observeCalls() }
        .collectAsStateWithLifecycle(initialValue = emptyList<CallEntity>())

    var numberInput by remember { mutableStateOf("") }
    var replyText by remember { mutableStateOf(settings.autoReplyText) }
    var confirmAutoReply by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val smsPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) message = context.getString(R.string.calls_sms_permission)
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle(stringResource(R.string.calls_mode))
                Text(
                    text = stringResource(R.string.calls_no_answer_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "off" to R.string.calls_mode_off,
                        "blocklist" to R.string.calls_mode_blocklist,
                        "unknown" to R.string.calls_mode_unknown
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.screeningMode == mode,
                            onClick = { scope.launch { repository.setScreeningMode(mode) } },
                            label = { Text(stringResource(label)) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
                if (!Build.VERSION.SDK_INT.screeningSupported()) {
                    Text(
                        text = stringResource(R.string.calls_not_supported),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val roleManager = context.getSystemService(RoleManager::class.java)
                    val hasRole = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
                    Text(
                        text = stringResource(
                            if (hasRole) R.string.calls_role_on else R.string.calls_role_off
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasRole) scheme.secondary else scheme.error
                    )
                    OutlinedButton(
                        onClick = {
                            if (roleManager != null && !hasRole) {
                                context.startActivity(
                                    roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                                )
                            } else {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = android.net.Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.calls_give_role))
                    }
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
                SectionTitle(stringResource(R.string.calls_blocklist))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    settings.blockedNumbers.forEach { number ->
                        FilterChip(
                            selected = true,
                            onClick = {
                                scope.launch {
                                    repository.setBlockedNumbers(settings.blockedNumbers - number)
                                }
                            },
                            label = { Text("$number  ✕") },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = numberInput,
                        onValueChange = { numberInput = it },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.calls_number)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            val number = numberInput.trim()
                            if (number.isNotEmpty()) {
                                scope.launch {
                                    repository.setBlockedNumbers(settings.blockedNumbers + number)
                                }
                                numberInput = ""
                            }
                        }
                    ) { Text(stringResource(R.string.calls_add)) }
                }
                Text(
                    text = stringResource(R.string.calls_blocklist_note),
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionTitle(stringResource(R.string.calls_auto_reply))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.calls_auto_reply_enable),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.autoReplyEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                confirmAutoReply = true
                                if (!SmsSender.canSend(context)) {
                                    smsPermission.launch(Manifest.permission.SEND_SMS)
                                }
                            } else {
                                scope.launch { repository.setAutoReply(false, replyText) }
                            }
                        }
                    )
                }
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.calls_auto_reply_text)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp)
                )
                Text(
                    text = stringResource(R.string.calls_auto_reply_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { scope.launch { repository.setAutoReply(settings.autoReplyEnabled, replyText) } },
                    shape = RoundedCornerShape(50)
                ) {
                    Text(stringResource(R.string.personas_save))
                }
                message?.let { text ->
                    Text(text = text, style = MaterialTheme.typography.bodySmall, color = scheme.error)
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
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SectionTitle(stringResource(R.string.calls_log))
                if (calls.isEmpty()) {
                    Text(
                        text = stringResource(R.string.calls_log_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                calls.forEachIndexed { index, call ->
                    if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(
                            text = call.number,
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface
                        )
                        Text(
                            text = call.action,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                if (calls.isNotEmpty()) {
                    TextButton(onClick = { scope.launch { container.database.chatDao().clearCalls() } }) {
                        Text(stringResource(R.string.calls_clear))
                    }
                }
            }
        }
    }

    if (confirmAutoReply) {
        AlertDialog(
            onDismissRequest = { confirmAutoReply = false },
            title = { Text(stringResource(R.string.calls_auto_reply_confirm_title)) },
            text = { Text(stringResource(R.string.calls_auto_reply_confirm_body, replyText)) },
            confirmButton = {
                Button(onClick = {
                    confirmAutoReply = false
                    scope.launch { repository.setAutoReply(true, replyText) }
                    if (!SmsSender.canSend(context)) smsPermission.launch(Manifest.permission.SEND_SMS)
                }) { Text(stringResource(R.string.confirm_allow)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAutoReply = false }) {
                    Text(stringResource(R.string.chat_dismiss))
                }
            }
        )
    }
}

private fun Int.screeningSupported(): Boolean = this >= Build.VERSION_CODES.Q

private fun hasSms(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
        PackageManager.PERMISSION_GRANTED
