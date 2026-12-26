package com.bondhu.agent.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.bondhu.agent.permissions.BondhuPermission
import com.bondhu.agent.permissions.BondhuPermissions
import com.bondhu.agent.permissions.PermissionStatus
import kotlinx.coroutines.delay

/**
 * Live permission state. The value refreshes while the screen is visible,
 * so a change in the Android settings screen shows up when the user returns.
 */
@Composable
fun rememberPermissionStatus(permission: BondhuPermission): PermissionStatus {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(permission) {
        while (true) {
            delay(1200)
            tick++
        }
    }
    return remember(permission, tick) {
        BondhuPermissions.status(context, permission)
    }
}
