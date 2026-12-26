package com.bondhu.agent.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bondhu.agent.R
import com.bondhu.agent.permissions.BondhuPermission
import com.bondhu.agent.permissions.BondhuPermissions
import com.bondhu.agent.permissions.PermissionStatus
import com.bondhu.agent.ui.common.GradientIcon
import com.bondhu.agent.ui.common.rememberPermissionStatus
import com.bondhu.agent.ui.theme.LocalBondhuGradients
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    savedPermissionStates: Map<String, Boolean>,
    onPermissionSeen: (String, Boolean) -> Unit,
    onDone: () -> Unit
) {
    val pages = BondhuPermission.entries
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var refresh by remember { mutableIntStateOf(0) }
    var showCaptureInfo by remember { mutableStateOf(false) }

    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }
    BackHandler(enabled = pagerState.currentPage == 0) { onDone() }

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refresh++ }

    val currentPage = pagerState.currentPage
    val permission = pages[currentPage]
    val liveStatus = rememberPermissionStatus(permission)

    // Keep DataStore in step with the real Android state.
    androidx.compose.runtime.LaunchedEffect(permission, liveStatus) {
        val granted = liveStatus == PermissionStatus.GRANTED
        if ((savedPermissionStates[permission.key] ?: false) != granted) {
            onPermissionSeen(permission.key, granted)
        }
    }

    Scaffold(containerColor = scheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.wizard_header),
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onBackground
                    )
                    Text(
                        text = stringResource(
                            R.string.wizard_step,
                            currentPage + 1,
                            pages.size
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onDone) {
                    Text(stringResource(R.string.wizard_skip))
                }
            }

            LinearProgressIndicator(
                progress = { (currentPage + 1).toFloat() / pages.size.toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50)),
                color = scheme.primary,
                trackColor = scheme.surfaceVariant
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                pageSpacing = 16.dp
            ) { index ->
                PermissionPage(
                    permission = pages[index],
                    status = if (index == currentPage) liveStatus else PermissionStatus.NOT_GRANTED,
                    showLiveStatus = index == currentPage,
                    onOpenSettings = {
                        if (pages[index].consentAtUse) {
                            showCaptureInfo = true
                        } else {
                            BondhuPermissions.openSystemSettings(context, pages[index])
                            refresh++
                        }
                    },
                    onAllow = {
                        val runtime = pages[index].runtimePermission
                        if (runtime != null) {
                            runtimeLauncher.launch(runtime)
                        } else {
                            BondhuPermissions.openSystemSettings(context, pages[index])
                            refresh++
                        }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        if (currentPage == 0) {
                            onDone()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(currentPage - 1) }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wizard_back))
                }
                Button(
                    onClick = {
                        if (currentPage == pages.lastIndex) {
                            onDone()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(currentPage + 1) }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        stringResource(
                            if (currentPage == pages.lastIndex) R.string.wizard_finish
                            else R.string.wizard_next
                        )
                    )
                    if (currentPage != pages.lastIndex) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                pages.forEachIndexed { index, _ ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (index == currentPage) 9.dp else 7.dp)
                            .clip(CircleShape)
                            .background(
                                if (index == currentPage) scheme.primary
                                else scheme.outlineVariant
                            )
                    )
                }
            }
        }
    }

    if (showCaptureInfo) {
        AlertDialog(
            onDismissRequest = { showCaptureInfo = false },
            title = { Text(stringResource(R.string.wizard_ask_dialog_title)) },
            text = { Text(stringResource(R.string.wizard_ask_dialog_text)) },
            confirmButton = {
                TextButton(onClick = { showCaptureInfo = false }) {
                    Text(stringResource(R.string.wizard_ask_dialog_ok))
                }
            }
        )
    }
}

@Composable
private fun PermissionPage(
    permission: BondhuPermission,
    status: PermissionStatus,
    showLiveStatus: Boolean,
    onOpenSettings: () -> Unit,
    onAllow: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(LocalBondhuGradients.current.hero))
                .padding(22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientIcon(
                    icon = permission.icon,
                    size = 52,
                    gradient = listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.12f))
                )
                Text(
                    text = stringResource(permission.title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                if (showLiveStatus) {
                    val label = when (status) {
                        PermissionStatus.GRANTED -> stringResource(R.string.status_granted)
                        PermissionStatus.NOT_GRANTED -> stringResource(R.string.status_not_granted)
                        PermissionStatus.ASK_AT_USE -> stringResource(R.string.status_ask_at_use)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (status == PermissionStatus.GRANTED) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = scheme.surface),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.wizard_why_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.primary
                )
                Text(
                    text = stringResource(permission.purpose),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.wizard_breaks_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.tertiary
                )
                Text(
                    text = stringResource(permission.breaks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
                if (permission == BondhuPermission.ALL_FILES && BondhuPermissions.isAllFilesAccessGranted()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.wizard_all_files_legacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!permission.consentAtUse && status != PermissionStatus.GRANTED) {
                Button(onClick = onAllow, shape = RoundedCornerShape(50)) {
                    Text(
                        stringResource(
                            if (permission.runtimePermission != null) R.string.wizard_allow
                            else R.string.wizard_open_settings
                        )
                    )
                }
            }
            OutlinedButton(onClick = onOpenSettings, shape = RoundedCornerShape(50)) {
                Text(
                    stringResource(
                        if (permission.consentAtUse) R.string.wizard_ask_dialog_title
                        else R.string.wizard_open_settings
                    )
                )
            }
        }

        Text(
            text = stringResource(R.string.wizard_header_note),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Start
        )
        Spacer(Modifier.height(4.dp))
    }
}
