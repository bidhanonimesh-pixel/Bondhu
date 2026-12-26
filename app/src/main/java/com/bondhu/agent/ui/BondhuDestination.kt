package com.bondhu.agent.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.ui.graphics.vector.ImageVector
import com.bondhu.agent.R

enum class BondhuDestination(
    val route: String,
    @StringRes val title: Int,
    @StringRes val description: Int,
    val milestone: Int,
    val icon: ImageVector,
    val showInBottomBar: Boolean
) {
    CHAT("chat", R.string.nav_chat, R.string.desc_chat, 2, Icons.Rounded.ChatBubble, true),
    VOICE("voice", R.string.nav_voice, R.string.desc_voice, 2, Icons.Rounded.Mic, true),
    AGENT_RUN("agent_run", R.string.nav_agent_run, R.string.desc_agent_run, 3, Icons.Rounded.Bolt, false),
    ACCESSIBILITY("accessibility_setup", R.string.nav_accessibility, R.string.desc_accessibility, 3, Icons.Rounded.Accessibility, false),
    FILES("files", R.string.nav_files, R.string.desc_files, 4, Icons.Rounded.Folder, true),
    SKILLS("skills", R.string.nav_skills, R.string.desc_skills, 6, Icons.Rounded.Extension, true),
    PERSONAS("personas", R.string.nav_personas, R.string.desc_personas, 2, Icons.Rounded.RecordVoiceOver, false),
    PROVIDERS("providers", R.string.nav_providers, R.string.desc_providers, 2, Icons.Rounded.VpnKey, false),
    SAFETY("safety", R.string.nav_safety, R.string.desc_safety, 3, Icons.Rounded.Security, false),
    CALLS("calls", R.string.nav_calls, R.string.desc_calls, 5, Icons.Rounded.Phone, false),
    THEMES("themes", R.string.nav_themes, R.string.desc_themes, 6, Icons.Rounded.Palette, false),
    SELF_UPDATE("self_update", R.string.nav_self_update, R.string.desc_self_update, 6, Icons.Rounded.SystemUpdate, false),
    SETTINGS("settings", R.string.nav_settings, R.string.desc_settings, 1, Icons.Rounded.Settings, true)
}
