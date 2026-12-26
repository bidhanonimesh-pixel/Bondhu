package com.bondhu.agent.ui.accessibility

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bondhu.agent.R
import com.bondhu.agent.agent.accessibility.BondhuAccessibilityService
import com.bondhu.agent.permissions.BondhuPermission
import com.bondhu.agent.permissions.BondhuPermissions
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.common.StatusPill
import com.bondhu.agent.ui.common.rememberPermissionStatus
import com.bondhu.agent.permissions.PermissionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AccessibilitySetupScreen() {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val bound by BondhuAccessibilityService.connected.collectAsStateWithLifecycle()
    val enabledStatus = rememberPermissionStatus(BondhuPermission.ACCESSIBILITY)
    var testResult by remember { mutableStateOf<String?>(null) }
    var testRunning by remember { mutableStateOf(false) }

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
                SectionTitle(stringResource(R.string.accessibility_status_title))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        text = stringResource(
                            if (enabledStatus == PermissionStatus.GRANTED) R.string.status_granted
                            else R.string.status_not_granted
                        ),
                        container = if (enabledStatus == PermissionStatus.GRANTED) scheme.secondaryContainer
                        else scheme.errorContainer,
                        content = if (enabledStatus == PermissionStatus.GRANTED) scheme.onSecondaryContainer
                        else scheme.onErrorContainer
                    )
                    StatusPill(
                        text = stringResource(
                            if (bound) R.string.accessibility_bound else R.string.accessibility_not_bound
                        ),
                        container = if (bound) scheme.primaryContainer else scheme.surfaceVariant,
                        content = if (bound) scheme.onPrimaryContainer else scheme.onSurfaceVariant
                    )
                }
                Text(
                    text = stringResource(R.string.accessibility_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            BondhuPermissions.openSystemSettings(context, BondhuPermission.ACCESSIBILITY)
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.accessibility_open_settings))
                    }
                    OutlinedButton(
                        onClick = { testRunning = true; testResult = null },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.accessibility_self_test))
                    }
                }
                Text(
                    text = stringResource(R.string.accessibility_self_test_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                if (testRunning) {
                    Text(
                        text = stringResource(R.string.accessibility_self_test_running),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        testResult?.let { result ->
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.surface),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionTitle(stringResource(R.string.accessibility_test_result))
                    Text(
                        text = result,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurface
                    )
                }
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(testRunning) {
        if (!testRunning) return@LaunchedEffect
        delay(150)
        val result = withContext(Dispatchers.Main) {
            val service = BondhuAccessibilityService.instance
            if (service == null) {
                "The accessibility service is not bound, so Bondhu cannot read this screen."
            } else {
                service.readScreen(maxNodes = 40, maxChars = 2500).let { toolResult ->
                    val header = if (toolResult.ok) "Screen read OK.\n\n" else "Screen read failed.\n\n"
                    header + toolResult.message
                }
            }
        }
        testResult = result
        testRunning = false
    }
    Spacer(Modifier.height(2.dp))
}
