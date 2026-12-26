package com.bondhu.agent.permissions

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import com.bondhu.agent.R

enum class PermissionStatus { GRANTED, NOT_GRANTED, ASK_AT_USE }

/**
 * One entry per permission page in the wizard. Each entry explains why Bondhu
 * needs the permission and what breaks without it.
 */
enum class BondhuPermission(
    val key: String,
    @StringRes val title: Int,
    @StringRes val purpose: Int,
    @StringRes val breaks: Int,
    val icon: ImageVector,
    /** Runtime dialog permission, requested with a normal permission request. */
    val runtimePermission: String? = null,
    /** Android has no settings screen; consent is asked while the feature runs. */
    val consentAtUse: Boolean = false
) {
    ACCESSIBILITY(
        key = "accessibility",
        title = R.string.perm_accessibility_title,
        purpose = R.string.perm_accessibility_why,
        breaks = R.string.perm_accessibility_breaks,
        icon = Icons.Rounded.Accessibility
    ),
    OVERLAY(
        key = "overlay",
        title = R.string.perm_overlay_title,
        purpose = R.string.perm_overlay_why,
        breaks = R.string.perm_overlay_breaks,
        icon = Icons.Rounded.Layers
    ),
    NOTIFICATIONS(
        key = "notifications",
        title = R.string.perm_notifications_title,
        purpose = R.string.perm_notifications_why,
        breaks = R.string.perm_notifications_breaks,
        icon = Icons.Rounded.NotificationsActive,
        runtimePermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        }
    ),
    MICROPHONE(
        key = "microphone",
        title = R.string.perm_microphone_title,
        purpose = R.string.perm_microphone_why,
        breaks = R.string.perm_microphone_breaks,
        icon = Icons.Rounded.Mic,
        runtimePermission = Manifest.permission.RECORD_AUDIO
    ),
    ALL_FILES(
        key = "all_files",
        title = R.string.perm_all_files_title,
        purpose = R.string.perm_all_files_why,
        breaks = R.string.perm_all_files_breaks,
        icon = Icons.Rounded.Folder
    ),
    INSTALL_APPS(
        key = "install_apps",
        title = R.string.perm_install_apps_title,
        purpose = R.string.perm_install_apps_why,
        breaks = R.string.perm_install_apps_breaks,
        icon = Icons.Rounded.InstallMobile
    ),
    SCREEN_CAPTURE(
        key = "screen_capture",
        title = R.string.perm_screen_capture_title,
        purpose = R.string.perm_screen_capture_why,
        breaks = R.string.perm_screen_capture_breaks,
        icon = Icons.Rounded.PhotoCamera,
        consentAtUse = true
    )
}

object BondhuPermissions {

    fun status(context: Context, permission: BondhuPermission): PermissionStatus {
        if (permission.consentAtUse) return PermissionStatus.ASK_AT_USE
        val granted = when (permission) {
            BondhuPermission.ACCESSIBILITY -> isAccessibilityServiceEnabled(context)
            BondhuPermission.OVERLAY -> Settings.canDrawOverlays(context)
            BondhuPermission.NOTIFICATIONS -> NotificationManagerCompat.from(context).areNotificationsEnabled()
            BondhuPermission.MICROPHONE -> ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            BondhuPermission.ALL_FILES -> isAllFilesAccessGranted()
            BondhuPermission.INSTALL_APPS -> context.packageManager.canRequestPackageInstalls()
            BondhuPermission.SCREEN_CAPTURE -> true
        }
        return if (granted) PermissionStatus.GRANTED else PermissionStatus.NOT_GRANTED
    }

    /**
     * True when access to "all files" is allowed.
     * Android 11 (API 30) and newer use MANAGE_EXTERNAL_STORAGE.
     * Below that, the older storage model gives shared folders to the app already.
     */
    fun isAllFilesAccessGranted(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expectedPrefix = "${context.packageName}/"
        return enabled.split(':').any { it.startsWith(expectedPrefix) }
    }

    /** Opens the correct system screen. Returns false when no screen exists. */
    fun openSystemSettings(context: Context, permission: BondhuPermission): Boolean {
        val intent: Intent = when (permission) {
            BondhuPermission.ACCESSIBILITY ->
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

            BondhuPermission.OVERLAY ->
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )

            BondhuPermission.NOTIFICATIONS ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${context.packageName}"))
                }

            BondhuPermission.MICROPHONE ->
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.parse("package:${context.packageName}"))

            BondhuPermission.ALL_FILES ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${context.packageName}"))
                }

            BondhuPermission.INSTALL_APPS ->
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )

            BondhuPermission.SCREEN_CAPTURE -> return false
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Used only to build the component name string for logging and later milestones. */
    fun componentName(context: Context, className: String): ComponentName =
        ComponentName(context.packageName, className)
}
