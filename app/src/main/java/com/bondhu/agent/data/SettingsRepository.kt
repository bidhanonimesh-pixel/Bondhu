package com.bondhu.agent.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bondhu.agent.data.provider.ProviderId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.bondhuDataStore: DataStore<Preferences> by preferencesDataStore(name = "bondhu_settings")

/** Supported app languages. Bondhu still answers in the language the user writes in. */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    BANGLA("bn");

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: SYSTEM
    }
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val onboardingDone: Boolean = false,
    val permissionStates: Map<String, Boolean> = emptyMap(),
    val providerId: String = ProviderId.GEMINI.id,
    val providerModels: Map<String, String> = emptyMap(),
    val providerBaseUrls: Map<String, String> = emptyMap(),
    val personaId: String = "friend",
    val personaPrompts: Map<String, String> = emptyMap(),
    val autoSpeak: Boolean = false,
    val ttsPitch: Float = 1.0f,
    val ttsRate: Float = 1.0f,
    val ttsVoice: String = "",
    val trustedTools: Set<String> = emptySet(),
    val toolsEnabled: Boolean = true,
    val proactiveEnabled: Boolean = false,
    val proactiveIntervalHours: Int = 3,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 8,
    val lastProactiveAt: Long = 0L,
    val proactiveCountDate: String = "",
    val proactiveCount: Int = 0,
    val screeningMode: String = "off",
    val blockedNumbers: Set<String> = emptySet(),
    val autoReplyEnabled: Boolean = false,
    val autoReplyText: String = "I cannot take this call right now. I will call you back soon.",
    val safRoots: Map<String, String> = emptyMap(),
    val themeConfig: com.bondhu.agent.data.theme.ThemeConfig =
        com.bondhu.agent.data.theme.ThemeConfig(),
    val themePresets: List<com.bondhu.agent.data.theme.ThemePreset> = emptyList(),
    val houseRules: String = com.bondhu.agent.data.persona.PersonaCatalog.DEFAULT_HOUSE_RULES,
    val customPersonas: List<com.bondhu.agent.data.update.CustomPersona> = emptyList(),
    val changeHistory: List<com.bondhu.agent.data.update.ChangeEntry> = emptyList(),
    val lastSeenVersionCode: Int = 0
) {
    val provider: ProviderId get() = ProviderId.from(providerId)

    fun modelFor(provider: ProviderId): String =
        providerModels[provider.id]?.takeIf { it.isNotBlank() } ?: provider.defaultModel

    fun baseUrlFor(provider: ProviderId): String =
        providerBaseUrls[provider.id]?.takeIf { it.isNotBlank() } ?: provider.defaultBaseUrl
}

class SettingsRepository(context: Context) {

    private val store = context.applicationContext.bondhuDataStore

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        AppSettings(
            language = AppLanguage.fromTag(prefs[KEY_LANGUAGE]),
            onboardingDone = prefs[KEY_ONBOARDING_DONE] ?: false,
            permissionStates = PERMISSION_KEYS.associateWith { key ->
                prefs[permissionKey(key)] ?: false
            },
            providerId = prefs[KEY_PROVIDER_ID] ?: ProviderId.GEMINI.id,
            providerModels = readJsonMap(prefs[KEY_PROVIDER_MODELS]),
            providerBaseUrls = readJsonMap(prefs[KEY_PROVIDER_BASE_URLS]),
            personaId = prefs[KEY_PERSONA_ID] ?: "friend",
            personaPrompts = readJsonMap(prefs[KEY_PERSONA_PROMPTS]),
            autoSpeak = prefs[KEY_AUTO_SPEAK] ?: false,
            ttsPitch = prefs[KEY_TTS_PITCH] ?: 1.0f,
            ttsRate = prefs[KEY_TTS_RATE] ?: 1.0f,
            ttsVoice = prefs[KEY_TTS_VOICE] ?: "",
            trustedTools = prefs[KEY_TRUSTED_TOOLS]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: emptySet(),
            toolsEnabled = prefs[KEY_TOOLS_ENABLED] ?: true,
            proactiveEnabled = prefs[KEY_PROACTIVE_ENABLED] ?: false,
            proactiveIntervalHours = prefs[KEY_PROACTIVE_INTERVAL] ?: 3,
            quietStartHour = prefs[KEY_QUIET_START] ?: 22,
            quietEndHour = prefs[KEY_QUIET_END] ?: 8,
            lastProactiveAt = prefs[KEY_LAST_PROACTIVE] ?: 0L,
            proactiveCountDate = prefs[KEY_PROACTIVE_DATE] ?: "",
            proactiveCount = prefs[KEY_PROACTIVE_COUNT] ?: 0,
            screeningMode = prefs[KEY_SCREENING_MODE] ?: "off",
            blockedNumbers = prefs[KEY_BLOCKED]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: emptySet(),
            autoReplyEnabled = prefs[KEY_AUTO_REPLY] ?: false,
            autoReplyText = prefs[KEY_AUTO_REPLY_TEXT]
                ?: "I cannot take this call right now. I will call you back soon.",
            safRoots = readJsonMap(prefs[KEY_SAF_ROOTS]),
            themeConfig = com.bondhu.agent.data.theme.ThemeConfig(
                accent = prefs[KEY_THEME_ACCENT] ?: 0xFFE13B78,
                secondary = prefs[KEY_THEME_SECONDARY] ?: 0xFF00998A,
                surface = prefs[KEY_THEME_SURFACE] ?: 0xFFFFFFFF,
                background = prefs[KEY_THEME_BACKGROUND] ?: 0xFFFFF8FC,
                cornerRadiusDp = prefs[KEY_THEME_RADIUS] ?: 22,
                gradientEnabled = prefs[KEY_THEME_GRADIENT] ?: true,
                font = runCatching {
                    com.bondhu.agent.data.theme.ThemeFont.valueOf(
                        prefs[KEY_THEME_FONT] ?: "ROUND"
                    )
                }.getOrDefault(com.bondhu.agent.data.theme.ThemeFont.ROUND),
                mode = runCatching {
                    com.bondhu.agent.data.theme.ThemeMode.valueOf(
                        prefs[KEY_THEME_MODE] ?: "SYSTEM"
                    )
                }.getOrDefault(com.bondhu.agent.data.theme.ThemeMode.SYSTEM)
            ),
            themePresets = com.bondhu.agent.data.theme.decodePresets(prefs[KEY_THEME_PRESETS]),
            houseRules = prefs[KEY_HOUSE_RULES]
                ?: com.bondhu.agent.data.persona.PersonaCatalog.DEFAULT_HOUSE_RULES,
            customPersonas = com.bondhu.agent.data.update.CustomPersona.decode(
                prefs[KEY_CUSTOM_PERSONAS]
            ),
            changeHistory = com.bondhu.agent.data.update.ChangeEntry.decode(
                prefs[KEY_CHANGE_HISTORY]
            ),
            lastSeenVersionCode = prefs[KEY_LAST_SEEN_VERSION] ?: 0
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        store.edit { it[KEY_LANGUAGE] = language.tag }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        store.edit { it[KEY_ONBOARDING_DONE] = done }
    }

    suspend fun setPermissionState(key: String, granted: Boolean) {
        store.edit { it[permissionKey(key)] = granted }
    }

    suspend fun setProvider(provider: ProviderId) {
        store.edit { it[KEY_PROVIDER_ID] = provider.id }
    }

    suspend fun setProviderModel(provider: ProviderId, model: String) {
        store.edit {
            val map = readJsonMap(it[KEY_PROVIDER_MODELS]).toMutableMap()
            map[provider.id] = model.trim()
            it[KEY_PROVIDER_MODELS] = writeJsonMap(map)
        }
    }

    suspend fun setProviderBaseUrl(provider: ProviderId, baseUrl: String) {
        store.edit {
            val map = readJsonMap(it[KEY_PROVIDER_BASE_URLS]).toMutableMap()
            map[provider.id] = baseUrl.trim()
            it[KEY_PROVIDER_BASE_URLS] = writeJsonMap(map)
        }
    }

    suspend fun setPersona(id: String) {
        store.edit { it[KEY_PERSONA_ID] = id }
    }

    suspend fun setPersonaPrompt(id: String, prompt: String) {
        store.edit {
            val map = readJsonMap(it[KEY_PERSONA_PROMPTS]).toMutableMap()
            map[id] = prompt
            it[KEY_PERSONA_PROMPTS] = writeJsonMap(map)
        }
    }

    suspend fun clearPersonaPrompt(id: String) {
        store.edit {
            val map = readJsonMap(it[KEY_PERSONA_PROMPTS]).toMutableMap()
            map.remove(id)
            it[KEY_PERSONA_PROMPTS] = writeJsonMap(map)
        }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        store.edit { it[KEY_AUTO_SPEAK] = enabled }
    }

    suspend fun setTtsPitch(value: Float) {
        store.edit { it[KEY_TTS_PITCH] = value.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setTtsRate(value: Float) {
        store.edit { it[KEY_TTS_RATE] = value.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setTtsVoice(name: String) {
        store.edit { it[KEY_TTS_VOICE] = name }
    }

    suspend fun setToolTrusted(tool: String, trusted: Boolean) {
        store.edit { prefs ->
            val current = prefs[KEY_TRUSTED_TOOLS]
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (trusted) current.add(tool) else current.remove(tool)
            prefs[KEY_TRUSTED_TOOLS] = current.joinToString(",")
        }
    }

    suspend fun setToolsEnabled(enabled: Boolean) {
        store.edit { it[KEY_TOOLS_ENABLED] = enabled }
    }

    suspend fun setProactiveEnabled(enabled: Boolean) {
        store.edit { it[KEY_PROACTIVE_ENABLED] = enabled }
    }

    suspend fun setProactiveInterval(hours: Int) {
        store.edit { it[KEY_PROACTIVE_INTERVAL] = hours }
    }

    suspend fun setQuietHours(startHour: Int, endHour: Int) {
        store.edit {
            it[KEY_QUIET_START] = startHour.coerceIn(0, 23)
            it[KEY_QUIET_END] = endHour.coerceIn(0, 23)
        }
    }

    suspend fun markProactiveSent(dateKey: String, count: Int, at: Long) {
        store.edit {
            it[KEY_PROACTIVE_DATE] = dateKey
            it[KEY_PROACTIVE_COUNT] = count
            it[KEY_LAST_PROACTIVE] = at
        }
    }

    suspend fun setScreeningMode(mode: String) {
        store.edit { it[KEY_SCREENING_MODE] = mode }
    }

    suspend fun setBlockedNumbers(numbers: Set<String>) {
        store.edit { it[KEY_BLOCKED] = numbers.joinToString(",") }
    }

    suspend fun setAutoReply(enabled: Boolean, text: String) {
        store.edit {
            it[KEY_AUTO_REPLY] = enabled
            it[KEY_AUTO_REPLY_TEXT] = text
        }
    }

    suspend fun setSafRoots(roots: Map<String, String>) {
        store.edit { it[KEY_SAF_ROOTS] = writeJsonMap(roots) }
    }

    suspend fun setTheme(config: com.bondhu.agent.data.theme.ThemeConfig) {
        store.edit {
            it[KEY_THEME_ACCENT] = config.accent
            it[KEY_THEME_SECONDARY] = config.secondary
            it[KEY_THEME_SURFACE] = config.surface
            it[KEY_THEME_BACKGROUND] = config.background
            it[KEY_THEME_RADIUS] = config.cornerRadiusDp
            it[KEY_THEME_GRADIENT] = config.gradientEnabled
            it[KEY_THEME_FONT] = config.font.name
            it[KEY_THEME_MODE] = config.mode.name
        }
    }

    suspend fun setThemePresets(presets: List<com.bondhu.agent.data.theme.ThemePreset>) {
        store.edit {
            it[KEY_THEME_PRESETS] = com.bondhu.agent.data.theme.encodePresets(presets)
        }
    }

    suspend fun setLastSeenVersionCode(code: Int) {
        store.edit { it[KEY_LAST_SEEN_VERSION] = code }
    }

    suspend fun setHouseRules(text: String) {
        store.edit { it[KEY_HOUSE_RULES] = text }
    }

    suspend fun setCustomPersonas(list: List<com.bondhu.agent.data.update.CustomPersona>) {
        store.edit {
            it[KEY_CUSTOM_PERSONAS] = com.bondhu.agent.data.update.CustomPersona.encode(list)
        }
    }

    suspend fun appendHistory(entry: com.bondhu.agent.data.update.ChangeEntry) {
        store.edit { prefs ->
            val current = com.bondhu.agent.data.update.ChangeEntry.decode(
                prefs[KEY_CHANGE_HISTORY]
            )
            val updated = (listOf(entry) + current).take(40)
            prefs[KEY_CHANGE_HISTORY] = com.bondhu.agent.data.update.ChangeEntry.encode(updated)
        }
    }

    private fun permissionKey(key: String) = booleanPreferencesKey("permission_$key")

    private fun readJsonMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { key -> obj.optString(key) }
        }.getOrDefault(emptyMap())
    }

    private fun writeJsonMap(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (key, value) -> obj.put(key, value) }
        return obj.toString()
    }

    private companion object {
        val KEY_LANGUAGE = stringPreferencesKey("language")
        val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val KEY_PROVIDER_ID = stringPreferencesKey("provider_id")
        val KEY_PROVIDER_MODELS = stringPreferencesKey("provider_models")
        val KEY_PROVIDER_BASE_URLS = stringPreferencesKey("provider_base_urls")
        val KEY_PERSONA_ID = stringPreferencesKey("persona_id")
        val KEY_PERSONA_PROMPTS = stringPreferencesKey("persona_prompts")
        val KEY_AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val KEY_TTS_PITCH = floatPreferencesKey("tts_pitch")
        val KEY_TTS_RATE = floatPreferencesKey("tts_rate")
        val KEY_TTS_VOICE = stringPreferencesKey("tts_voice")
        val KEY_TRUSTED_TOOLS = stringPreferencesKey("trusted_tools")
        val KEY_TOOLS_ENABLED = booleanPreferencesKey("tools_enabled")
        val KEY_PROACTIVE_ENABLED = booleanPreferencesKey("proactive_enabled")
        val KEY_PROACTIVE_INTERVAL = intPreferencesKey("proactive_interval_hours")
        val KEY_QUIET_START = intPreferencesKey("quiet_start_hour")
        val KEY_QUIET_END = intPreferencesKey("quiet_end_hour")
        val KEY_LAST_PROACTIVE = longPreferencesKey("last_proactive_at")
        val KEY_PROACTIVE_DATE = stringPreferencesKey("proactive_date")
        val KEY_PROACTIVE_COUNT = intPreferencesKey("proactive_count")
        val KEY_SCREENING_MODE = stringPreferencesKey("screening_mode")
        val KEY_BLOCKED = stringPreferencesKey("blocked_numbers")
        val KEY_AUTO_REPLY = booleanPreferencesKey("auto_reply_enabled")
        val KEY_AUTO_REPLY_TEXT = stringPreferencesKey("auto_reply_text")
        val KEY_SAF_ROOTS = stringPreferencesKey("saf_roots")
        val KEY_THEME_ACCENT = longPreferencesKey("theme_accent")
        val KEY_THEME_SECONDARY = longPreferencesKey("theme_secondary")
        val KEY_THEME_SURFACE = longPreferencesKey("theme_surface")
        val KEY_THEME_BACKGROUND = longPreferencesKey("theme_background")
        val KEY_THEME_RADIUS = intPreferencesKey("theme_radius")
        val KEY_THEME_GRADIENT = booleanPreferencesKey("theme_gradient")
        val KEY_THEME_FONT = stringPreferencesKey("theme_font")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_THEME_PRESETS = stringPreferencesKey("theme_presets")
        val KEY_HOUSE_RULES = stringPreferencesKey("house_rules")
        val KEY_CUSTOM_PERSONAS = stringPreferencesKey("custom_personas")
        val KEY_CHANGE_HISTORY = stringPreferencesKey("change_history")
        val KEY_LAST_SEEN_VERSION = intPreferencesKey("last_seen_version")
        val PERMISSION_KEYS = listOf(
            "accessibility",
            "overlay",
            "notifications",
            "microphone",
            "all_files",
            "install_apps",
            "screen_capture"
        )
    }
}
