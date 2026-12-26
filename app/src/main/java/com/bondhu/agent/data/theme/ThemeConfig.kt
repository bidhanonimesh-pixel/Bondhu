package com.bondhu.agent.data.theme

import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class ThemeFont { ROUND, SANS, SYSTEM }

/**
 * Everything the app can change about its own look while it runs.
 * Colours are stored as ARGB longs.
 */
data class ThemeConfig(
    val accent: Long = 0xFFE13B78,
    val secondary: Long = 0xFF00998A,
    val surface: Long = 0xFFFFFFFF,
    val background: Long = 0xFFFFF8FC,
    val cornerRadiusDp: Int = 22,
    val gradientEnabled: Boolean = true,
    val font: ThemeFont = ThemeFont.ROUND,
    val mode: ThemeMode = ThemeMode.SYSTEM
) {
    fun toJson(): String = JSONObject()
        .put("accent", accent)
        .put("secondary", secondary)
        .put("surface", surface)
        .put("background", background)
        .put("radius", cornerRadiusDp)
        .put("gradient", gradientEnabled)
        .put("font", font.name)
        .put("mode", mode.name)
        .toString()

    companion object {
        fun fromJson(raw: String?): ThemeConfig? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                ThemeConfig(
                    accent = obj.optLong("accent", 0xFFE13B78),
                    secondary = obj.optLong("secondary", 0xFF00998A),
                    surface = obj.optLong("surface", 0xFFFFFFFF),
                    background = obj.optLong("background", 0xFFFFF8FC),
                    cornerRadiusDp = obj.optInt("radius", 22).coerceIn(0, 40),
                    gradientEnabled = obj.optBoolean("gradient", true),
                    font = runCatching { ThemeFont.valueOf(obj.optString("font", "ROUND")) }
                        .getOrDefault(ThemeFont.ROUND),
                    mode = runCatching { ThemeMode.valueOf(obj.optString("mode", "SYSTEM")) }
                        .getOrDefault(ThemeMode.SYSTEM)
                )
            }.getOrNull()
        }
    }
}

data class ThemePreset(val name: String, val config: ThemeConfig)

fun encodePresets(presets: List<ThemePreset>): String {
    val array = JSONArray()
    presets.forEach { preset ->
        array.put(
            JSONObject()
                .put("name", preset.name)
                .put("config", preset.config.toJson())
        )
    }
    return array.toString()
}

fun decodePresets(raw: String?): List<ThemePreset> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val config = ThemeConfig.fromJson(obj.optString("config")) ?: return@mapNotNull null
            ThemePreset(name = obj.optString("name", "Preset"), config = config)
        }
    }.getOrDefault(emptyList())
}

/** Built-in looks the user can apply with one tap. */
object BuiltInThemes {

    val presets: List<ThemePreset> = listOf(
        ThemePreset(
            "Bondhu Pink",
            ThemeConfig(
                accent = 0xFFE13B78,
                secondary = 0xFF00998A,
                surface = 0xFFFFFFFF,
                background = 0xFFFFF8FC,
                cornerRadiusDp = 22
            )
        ),
        ThemePreset(
            "Teal Calm",
            ThemeConfig(
                accent = 0xFF00897B,
                secondary = 0xFFF08A00,
                surface = 0xFFFFFFFF,
                background = 0xFFF2FBFA,
                cornerRadiusDp = 16
            )
        ),
        ThemePreset(
            "Midnight Violet",
            ThemeConfig(
                accent = 0xFF8C7BFF,
                secondary = 0xFF00D4B8,
                surface = 0xFF1B1420,
                background = 0xFF120D18,
                cornerRadiusDp = 28,
                mode = ThemeMode.DARK
            )
        ),
        ThemePreset(
            "Round Amber",
            ThemeConfig(
                accent = 0xFFF08A00,
                secondary = 0xFF6C4BFF,
                surface = 0xFFFFFDF7,
                background = 0xFFFFF6E6,
                cornerRadiusDp = 34,
                font = ThemeFont.ROUND
            )
        ),
        ThemePreset(
            "Plain Ink",
            ThemeConfig(
                accent = 0xFF2D2D2D,
                secondary = 0xFF6B6B6B,
                surface = 0xFFFFFFFF,
                background = 0xFFF7F7F7,
                cornerRadiusDp = 8,
                gradientEnabled = false,
                font = ThemeFont.SYSTEM
            )
        )
    )
}
