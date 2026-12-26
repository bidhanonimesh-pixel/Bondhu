package com.bondhu.agent.ui.themes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bondhu.agent.R
import com.bondhu.agent.data.AppSettings
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.theme.BuiltInThemes
import com.bondhu.agent.data.theme.ThemeConfig
import com.bondhu.agent.data.theme.ThemeFont
import com.bondhu.agent.data.theme.ThemeMode
import com.bondhu.agent.data.theme.ThemePreset
import com.bondhu.agent.data.update.ChangeEntry
import com.bondhu.agent.ui.common.SectionTitle
import com.bondhu.agent.ui.theme.bondhuTypography
import com.bondhu.agent.ui.theme.contrastRatio
import com.bondhu.agent.ui.theme.ensureContrast
import com.bondhu.agent.ui.theme.readableOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Swatches: List<Pair<String, Long>> = listOf(
    "teal" to 0xFF00897B,
    "pink" to 0xFFE13B78,
    "orange" to 0xFFF08A00,
    "purple" to 0xFF6C4BFF,
    "blue" to 0xFF2F7FEA,
    "green" to 0xFF2E9E5B,
    "red" to 0xFFD9342B,
    "amber" to 0xFFFFB300,
    "ink" to 0xFF2D2D2D
)

private fun hexOf(value: Long): String = String.format("#%06X", value and 0xFFFFFF)

private fun parseHex(raw: String): Long? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6) return null
    return clean.toLongOrNull(16)?.let { 0xFF000000 or it }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemesScreen(
    settings: AppSettings,
    repository: SettingsRepository
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val stored = settings.themeConfig
    var draft by remember(stored) { mutableStateOf(stored) }
    var accentText by remember(stored) { mutableStateOf(hexOf(stored.accent)) }
    var secondaryText by remember(stored) { mutableStateOf(hexOf(stored.secondary)) }
    var backgroundText by remember(stored) { mutableStateOf(hexOf(stored.background)) }
    var surfaceText by remember(stored) { mutableStateOf(hexOf(stored.surface)) }
    var presetName by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun applyNow(next: ThemeConfig, summary: String) {
        error = null
        scope.launch {
            val before = repository.settings.first().themeConfig
            repository.setTheme(next)
            repository.appendHistory(
                ChangeEntry(
                    id = System.currentTimeMillis(),
                    at = System.currentTimeMillis(),
                    kind = "theme",
                    target = "app",
                    summary = summary,
                    before = before.toJson()
                )
            )
            notice = summary
        }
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
                SectionTitle(stringResource(R.string.themes_preview))
                ThemePreview(draft)
                Text(
                    text = stringResource(R.string.themes_live_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        val previewBackground = Color(draft.background)
        val previewSurface = Color(draft.surface)
        val contrastIssues = buildList {
            val accentRatio = contrastRatio(Color(draft.accent), previewBackground)
            val secondaryRatio = contrastRatio(Color(draft.secondary), previewBackground)
            if (accentRatio < 3f) {
                add(stringResource(R.string.themes_contrast_accent, accentRatio))
            }
            if (secondaryRatio < 3f) {
                add(stringResource(R.string.themes_contrast_secondary, secondaryRatio))
            }
            if (contrastRatio(previewSurface, previewBackground) < 1.12f) {
                add(stringResource(R.string.themes_contrast_surface))
            }
        }
        if (contrastIssues.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.errorContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.themes_contrast_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onErrorContainer
                    )
                    contrastIssues.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onErrorContainer
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val bg = Color(draft.background)
                            val fixedAccent = ensureContrast(Color(draft.accent), bg, 3f)
                            val fixedSecondary = ensureContrast(Color(draft.secondary), bg, 3f)
                            val fixedSurface = ensureContrast(Color(draft.surface), bg, 1.12f)
                            draft = draft.copy(
                                accent = fixedAccent.toArgb().toLong() and 0xFFFFFFFFL,
                                secondary = fixedSecondary.toArgb().toLong() and 0xFFFFFFFFL,
                                surface = fixedSurface.toArgb().toLong() and 0xFFFFFFFFL
                            )
                            accentText = hexOf(draft.accent)
                            secondaryText = hexOf(draft.secondary)
                            surfaceText = hexOf(draft.surface)
                            notice = "Adjusted the colours for contrast. Press Apply to save them."
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(stringResource(R.string.themes_contrast_fix))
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
                SectionTitle(stringResource(R.string.themes_colours))
                Text(stringResource(R.string.themes_accent), style = MaterialTheme.typography.labelLarge)
                SwatchRow(draft.accent) { colour ->
                    draft = draft.copy(accent = colour)
                    accentText = hexOf(colour)
                }
                OutlinedTextField(
                    value = accentText,
                    onValueChange = { accentText = it },
                    label = { Text("#RRGGBB") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
                Text(stringResource(R.string.themes_secondary), style = MaterialTheme.typography.labelLarge)
                SwatchRow(draft.secondary) { colour ->
                    draft = draft.copy(secondary = colour)
                    secondaryText = hexOf(colour)
                }
                OutlinedTextField(
                    value = secondaryText,
                    onValueChange = { secondaryText = it },
                    label = { Text("#RRGGBB") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
                Text(stringResource(R.string.themes_background), style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = backgroundText,
                    onValueChange = { backgroundText = it },
                    label = { Text("#RRGGBB") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
                Text(stringResource(R.string.themes_surface), style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(
                    value = surfaceText,
                    onValueChange = { surfaceText = it },
                    label = { Text("#RRGGBB") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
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
                SectionTitle(stringResource(R.string.themes_shape_font))
                Text(
                    text = stringResource(R.string.themes_radius, draft.cornerRadiusDp),
                    style = MaterialTheme.typography.labelLarge
                )
                var radius by remember(draft.cornerRadiusDp) { mutableFloatStateOf(draft.cornerRadiusDp.toFloat()) }
                Slider(
                    value = radius,
                    onValueChange = {
                        radius = it
                        draft = draft.copy(cornerRadiusDp = it.toInt())
                    },
                    valueRange = 0f..40f,
                    steps = 7
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.themes_gradient), style = MaterialTheme.typography.labelLarge)
                    Switch(
                        checked = draft.gradientEnabled,
                        onCheckedChange = { draft = draft.copy(gradientEnabled = it) }
                    )
                }
                Text(stringResource(R.string.themes_font), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontChip(stringResource(R.string.themes_font_round), draft.font == ThemeFont.ROUND) {
                        draft = draft.copy(font = ThemeFont.ROUND)
                    }
                    FontChip(stringResource(R.string.themes_font_sans), draft.font == ThemeFont.SANS) {
                        draft = draft.copy(font = ThemeFont.SANS)
                    }
                    FontChip(stringResource(R.string.themes_font_system), draft.font == ThemeFont.SYSTEM) {
                        draft = draft.copy(font = ThemeFont.SYSTEM)
                    }
                }
                Text(stringResource(R.string.themes_mode), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontChip(stringResource(R.string.themes_mode_light), draft.mode == ThemeMode.LIGHT) {
                        draft = draft.copy(mode = ThemeMode.LIGHT)
                    }
                    FontChip(stringResource(R.string.themes_mode_dark), draft.mode == ThemeMode.DARK) {
                        draft = draft.copy(mode = ThemeMode.DARK)
                    }
                    FontChip(stringResource(R.string.themes_mode_system), draft.mode == ThemeMode.SYSTEM) {
                        draft = draft.copy(mode = ThemeMode.SYSTEM)
                    }
                }
                Text(
                    text = stringResource(R.string.themes_dark_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }

        error?.let { message ->
            Text(message, color = scheme.error, style = MaterialTheme.typography.bodySmall)
        }
        notice?.let { message ->
            Text(message, color = scheme.secondary, style = MaterialTheme.typography.bodySmall)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val accent = parseHex(accentText)
                    val secondary = parseHex(secondaryText)
                    val background = parseHex(backgroundText)
                    val surface = parseHex(surfaceText)
                    if (accent == null || secondary == null || background == null || surface == null) {
                        error = "A colour is not a #RRGGBB value. Fix it and press Apply again."
                        return@Button
                    }
                    val next = draft.copy(
                        accent = accent,
                        secondary = secondary,
                        background = background,
                        surface = surface
                    )
                    draft = next
                    applyNow(
                        next,
                        "Saved and applied: accent ${hexOf(next.accent)}, radius ${next.cornerRadiusDp}dp."
                    )
                },
                shape = RoundedCornerShape(50)
            ) {
                Text(stringResource(R.string.themes_apply))
            }
            OutlinedButton(
                onClick = {
                    val next = ThemeConfig()
                    draft = next
                    accentText = hexOf(next.accent)
                    secondaryText = hexOf(next.secondary)
                    backgroundText = hexOf(next.background)
                    surfaceText = hexOf(next.surface)
                    applyNow(next, "Reset to the default look.")
                },
                shape = RoundedCornerShape(50)
            ) {
                Text(stringResource(R.string.themes_reset))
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
                SectionTitle(stringResource(R.string.themes_presets))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (settings.themePresets + BuiltInThemes.presets).forEach { preset ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                scope.launch {
                                    val before = repository.settings.first().themeConfig
                                    repository.setTheme(preset.config)
                                    repository.appendHistory(
                                        ChangeEntry(
                                            id = System.currentTimeMillis(),
                                            at = System.currentTimeMillis(),
                                            kind = "theme",
                                            target = "app",
                                            summary = "Applied the preset ${preset.name}",
                                            before = before.toJson()
                                        )
                                    )
                                    draft = preset.config
                                    accentText = hexOf(preset.config.accent)
                                    secondaryText = hexOf(preset.config.secondary)
                                    backgroundText = hexOf(preset.config.background)
                                    surfaceText = hexOf(preset.config.surface)
                                    notice = "Applied the preset ${preset.name}."
                                }
                            },
                            label = { Text(preset.name) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text(stringResource(R.string.themes_preset_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
                Button(
                    onClick = {
                        val name = presetName.trim()
                        if (name.isBlank()) {
                            error = "Give the preset a name first."
                            return@Button
                        }
                        error = null
                        val next = settings.themePresets.filterNot { it.name.equals(name, true) } +
                            ThemePreset(name, stored)
                        scope.launch {
                            repository.setThemePresets(next)
                            presetName = ""
                            notice = "Saved the preset \"$name\"."
                        }
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Text(stringResource(R.string.themes_save_preset))
                }
            }
        }
    }
}

@Composable
private fun SwatchRow(selected: Long, onPick: (Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Swatches.forEach { (_, colour) ->
            val isSelected = (colour and 0xFFFFFF) == (selected and 0xFFFFFF)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(colour))
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) scheme.primary else scheme.outlineVariant,
                        shape = CircleShape
                    )
                    .clickable { onPick(colour) }
            )
        }
    }
}

@Composable
private fun FontChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(50)
    )
}

@Composable
private fun ThemePreview(config: ThemeConfig) {
    val background = Color(config.background)
    val surface = Color(config.surface)
    val accent = Color(config.accent)
    val secondary = Color(config.secondary)
    val onBg = readableOn(background)
    val onSurface = readableOn(surface)
    val typography = bondhuTypography(config.font)
    val shape = RoundedCornerShape(config.cornerRadiusDp.dp)
    val gradient = if (config.gradientEnabled) listOf(accent, secondary) else listOf(accent)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape((config.cornerRadiusDp + 6).coerceAtMost(40).dp))
            .background(background)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.themes_preview_title),
                style = typography.titleLarge,
                color = onBg
            )
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(gradient))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.themes_preview_bubble),
                    style = typography.bodyMedium,
                    color = readableOn(accent)
                )
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = surface),
                shape = shape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.themes_preview_card),
                        style = typography.bodySmall,
                        color = onSurface
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .height(6.dp)
                            .fillMaxWidth(0.6f)
                            .clip(RoundedCornerShape(50))
                            .background(secondary)
                    )
                }
            }
        }
    }
}

