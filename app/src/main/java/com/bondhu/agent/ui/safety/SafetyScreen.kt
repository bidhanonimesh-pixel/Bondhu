package com.bondhu.agent.ui.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.bondhu.agent.BondhuApplication
import com.bondhu.agent.R
import com.bondhu.agent.agent.ToolTier
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.common.StatusPill
import kotlinx.coroutines.launch

@Composable
fun SafetyScreen(
    settings: AppSettings,
    repository: SettingsRepository
) {
    val context = LocalContext.current
    val container = (context.applicationContext as BondhuApplication).container
    val tools = container.tools.all()
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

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
                SectionTitle(stringResource(R.string.safety_master_title))
                Text(
                    text = stringResource(R.string.safety_master_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.safety_tools_enabled),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.toolsEnabled,
                        onCheckedChange = { scope.launch { repository.setToolsEnabled(it) } }
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                SectionTitle(stringResource(R.string.safety_tools_title))
                Text(
                    text = stringResource(R.string.safety_tools_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.safety_trusted_count, settings.trustedTools.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                    modifier = Modifier.padding(top = 6.dp)
                )
                tools.forEachIndexed { index, tool ->
                    if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tool.name,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = scheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    when (tool.tier) {
                                        ToolTier.SAFE -> R.string.tier_safe
                                        ToolTier.SENSITIVE -> R.string.tier_sensitive
                                        ToolTier.DESTRUCTIVE -> R.string.tier_destructive
                                    }
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = when (tool.tier) {
                                    ToolTier.SAFE -> scheme.secondary
                                    ToolTier.SENSITIVE -> scheme.tertiary
                                    ToolTier.DESTRUCTIVE -> scheme.error
                                }
                            )
                        }
                        val trusted = settings.trustedTools.contains(tool.name)
                        if (trusted) {
                            StatusPill(
                                text = stringResource(R.string.safety_trusted),
                                container = scheme.secondaryContainer,
                                content = scheme.onSecondaryContainer
                            )
                        } else if (tool.tier != ToolTier.SAFE) {
                            StatusPill(
                                text = stringResource(R.string.safety_asks),
                                container = scheme.surfaceVariant,
                                content = scheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = trusted,
                            enabled = tool.tier != ToolTier.SAFE,
                            onCheckedChange = { checked ->
                                scope.launch { repository.setToolTrusted(tool.name, checked) }
                            }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.safety_safe_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}
