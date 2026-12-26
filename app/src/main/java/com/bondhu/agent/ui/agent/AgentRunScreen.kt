package com.bondhu.agent.ui.agent

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bondhu.agent.R
import com.bondhu.agent.agent.StepStatus
import com.bondhu.agent.agent.overlay.BubbleOverlayService
import com.bondhu.agent.ui.chat.ChatViewModel
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.common.StatusPill
import com.bondhu.agent.ui.theme.LocalBondhuGradients

@Composable
fun AgentRunScreen(viewModel: ChatViewModel) {
    val run by viewModel.agentRun.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(LocalBondhuGradients.current.night))
                .padding(20.dp)
        ) {
            Column {
                Text(
                    text = stringResource(R.string.nav_agent_run),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        run.active -> stringResource(R.string.agent_running)
                        run.finished && run.failure != null -> stringResource(R.string.agent_failed)
                        run.finished -> stringResource(R.string.agent_done)
                        else -> stringResource(R.string.agent_idle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f)
                )
            }
        }

        if (run.narration.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SectionTitle(stringResource(R.string.agent_narration))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = run.narration,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface
                    )
                }
            }
        }

        run.failure?.let { failure ->
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.errorContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = failure,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onErrorContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        if (run.steps.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.agent_no_steps),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        run.steps.forEach { step ->
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${step.index + 1}. ${step.tool}",
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            text = stepStatusText(step.status),
                            container = when (step.status) {
                                StepStatus.OK -> scheme.secondaryContainer
                                StepStatus.FAILED, StepStatus.DENIED -> scheme.errorContainer
                                StepStatus.WAITING_CONFIRM -> scheme.tertiaryContainer
                                StepStatus.RUNNING -> scheme.primaryContainer
                            },
                            content = when (step.status) {
                                StepStatus.OK -> scheme.onSecondaryContainer
                                StepStatus.FAILED, StepStatus.DENIED -> scheme.onErrorContainer
                                StepStatus.WAITING_CONFIRM -> scheme.onTertiaryContainer
                                StepStatus.RUNNING -> scheme.onPrimaryContainer
                            }
                        )
                    }
                    if (step.argumentsPreview.isNotBlank()) {
                        Text(
                            text = step.argumentsPreview,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onSurfaceVariant
                        )
                    }
                    if (step.result.isNotBlank()) {
                        Text(
                            text = step.result,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (step.status == StepStatus.OK) scheme.onSurface else scheme.error
                        )
                    }
                }
            }
        }

        if (run.active) {
            OutlinedButton(
                onClick = { viewModel.stopRun() },
                shape = RoundedCornerShape(50)
            ) {
                Text(stringResource(R.string.agent_stop))
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionTitle(stringResource(R.string.agent_bubble_title))
                Text(
                    text = stringResource(R.string.agent_bubble_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (Settings.canDrawOverlays(context)) {
                                BubbleOverlayService.start(context)
                            } else {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.agent_bubble_show))
                    }
                    OutlinedButton(
                        onClick = { BubbleOverlayService.stop(context) },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.agent_bubble_hide))
                    }
                }
                if (!Settings.canDrawOverlays(context)) {
                    Text(
                        text = stringResource(R.string.agent_bubble_no_permission),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.agent_provider_line, state.provider.label, state.model),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
    }
}

@Composable
private fun stepStatusText(status: StepStatus): String = stringResource(
    when (status) {
        StepStatus.WAITING_CONFIRM -> R.string.step_waiting
        StepStatus.RUNNING -> R.string.step_running
        StepStatus.OK -> R.string.step_ok
        StepStatus.FAILED -> R.string.step_failed
        StepStatus.DENIED -> R.string.step_denied
    }
)
