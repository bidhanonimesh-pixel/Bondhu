package com.bondhu.agent.agent.selfupdate

import com.bondhu.agent.agent.ToolDefinition
import com.bondhu.agent.agent.ToolResult
import com.bondhu.agent.agent.ToolSchemas
import com.bondhu.agent.agent.ToolTier
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.persona.PersonaCatalog
import com.bondhu.agent.data.skills.SkillStore
import com.bondhu.agent.data.theme.BuiltInThemes
import com.bondhu.agent.data.theme.ThemeConfig
import com.bondhu.agent.data.theme.ThemeFont
import com.bondhu.agent.data.theme.ThemeMode
import com.bondhu.agent.data.theme.ThemePreset
import com.bondhu.agent.data.update.ChangeEntry
import com.bondhu.agent.data.update.CustomPersona
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.json.JSONObject

/**
 * Tools that change the app's own look, personas and skills while it runs.
 * They never touch API keys and they never change the confirmation gate.
 */
class SelfUpdateTools(
    private val repository: SettingsRepository,
    private val skills: SkillStore,
    private val openSkill: MutableStateFlow<String?>
) {

    private suspend fun settings() = repository.settings.first()

    private suspend fun log(kind: String, target: String, summary: String, before: String) {
        val now = System.currentTimeMillis()
        repository.appendHistory(
            ChangeEntry(
                id = now,
                at = now,
                kind = kind,
                target = target,
                summary = summary,
                before = before
            )
        )
    }

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "get_theme",
            modelDescription = "Read the current app theme: accent, secondary, surface, background colours, corner radius, gradient on or off, font and light/dark mode.",
            parameters = ToolSchemas.objectSchema(),
            tier = ToolTier.SAFE
        ) { _ ->
            val theme = settings().themeConfig
            ToolResult(
                true,
                buildString {
                    append("accent=#${hex(theme.accent)} secondary=#${hex(theme.secondary)} ")
                    append("surface=#${hex(theme.surface)} background=#${hex(theme.background)} ")
                    append("corner_radius=${theme.cornerRadiusDp}dp gradient=${theme.gradientEnabled} ")
                    append("font=${theme.font.name.lowercase()} mode=${theme.mode.name.lowercase()}")
                }
            )
        },
        ToolDefinition(
            name = "set_theme",
            modelDescription = "Change the app look right now. Pass only the parts to change. Colours accept #RRGGBB or a name like teal, pink, orange, purple, green, blue, red, amber, grey, black or white. corner_radius is 0 to 40. font is round, sans or system. mode is light, dark or system.",
            parameters = ToolSchemas.objectSchema(
                "accent" to ToolSchemas.string("New accent colour."),
                "secondary" to ToolSchemas.string("New secondary colour."),
                "surface" to ToolSchemas.string("New card and panel colour."),
                "background" to ToolSchemas.string("New page background colour."),
                "corner_radius" to ToolSchemas.integer("Corner radius in dp, 0 to 40."),
                "gradient" to ToolSchemas.boolean("Show gradients (true) or solid colour (false)."),
                "font" to ToolSchemas.string("round, sans or system."),
                "mode" to ToolSchemas.string("light, dark or system.")
            ),
            tier = ToolTier.SAFE
        ) { args ->
            val old = settings().themeConfig
            var next = old
            val changes = mutableListOf<String>()

            fun colour(key: String): Long? = parseColour(args.optString(key).takeIf { it.isNotBlank() })
            colour("accent")?.let { next = next.copy(accent = it); changes += "accent #${hex(it)}" }
            colour("secondary")?.let { next = next.copy(secondary = it); changes += "secondary #${hex(it)}" }
            colour("surface")?.let { next = next.copy(surface = it); changes += "surface #${hex(it)}" }
            colour("background")?.let { next = next.copy(background = it); changes += "background #${hex(it)}" }
            if (args.has("corner_radius")) {
                val radius = args.optInt("corner_radius", old.cornerRadiusDp).coerceIn(0, 40)
                next = next.copy(cornerRadiusDp = radius)
                changes += "corner radius ${radius}dp"
            }
            if (args.has("gradient")) {
                val on = args.optBoolean("gradient", old.gradientEnabled)
                next = next.copy(gradientEnabled = on)
                changes += if (on) "gradients on" else "gradients off"
            }
            args.optString("font").takeIf { it.isNotBlank() }?.let { raw ->
                val font = runCatching { ThemeFont.valueOf(raw.trim().uppercase()) }.getOrNull()
                if (font == null) {
                    return@ToolDefinition ToolResult(
                        false,
                        "The font must be round, sans or system. Nothing changed."
                    )
                }
                next = next.copy(font = font)
                changes += "font ${font.name.lowercase()}"
            }
            args.optString("mode").takeIf { it.isNotBlank() }?.let { raw ->
                val mode = runCatching { ThemeMode.valueOf(raw.trim().uppercase()) }.getOrNull()
                if (mode == null) {
                    return@ToolDefinition ToolResult(
                        false,
                        "The mode must be light, dark or system. Nothing changed."
                    )
                }
                next = next.copy(mode = mode)
                changes += "mode ${mode.name.lowercase()}"
            }

            if (next == old) {
                return@ToolDefinition ToolResult(
                    false,
                    "No valid change was given, so the theme stayed the same."
                )
            }
            repository.setTheme(next)
            log("theme", "app", "Theme changed: ${changes.joinToString(", ")}", old.toJson())
            ToolResult(true, "Theme changed: ${changes.joinToString(", ")}. It is on screen now.")
        },
        ToolDefinition(
            name = "save_theme_preset",
            modelDescription = "Save the current theme under a name, so the user can apply it again later.",
            parameters = ToolSchemas.objectSchema(
                "name" to ToolSchemas.string("Preset name.")
            ),
            required = listOf("name"),
            tier = ToolTier.SAFE
        ) { args ->
            val name = args.optString("name").trim()
            if (name.isBlank()) {
                return@ToolDefinition ToolResult(false, "The preset needs a name.")
            }
            val current = settings()
            val preset = ThemePreset(name, current.themeConfig)
            val updated = current.themePresets.filterNot { it.name.equals(name, true) } + preset
            repository.setThemePresets(updated)
            ToolResult(true, "Saved the preset \"$name\".")
        },
        ToolDefinition(
            name = "list_theme_presets",
            modelDescription = "List the built-in and saved theme presets with their colours.",
            parameters = ToolSchemas.objectSchema(),
            tier = ToolTier.SAFE
        ) { _ ->
            val saved = settings().themePresets
            val text = buildString {
                append("Built in: ")
                append(BuiltInThemes.presets.joinToString("; ") { preset ->
                    "${preset.name} (accent #${hex(preset.config.accent)}, radius ${preset.config.cornerRadiusDp})"
                })
                append("\nSaved by the user: ")
                append(
                    if (saved.isEmpty()) "none"
                    else saved.joinToString("; ") { "${it.name} (accent #${hex(it.config.accent)})" }
                )
            }
            ToolResult(true, text)
        },
        ToolDefinition(
            name = "apply_theme_preset",
            modelDescription = "Apply a built-in or saved theme preset by its name.",
            parameters = ToolSchemas.objectSchema(
                "name" to ToolSchemas.string("Preset name, for example Teal Calm.")
            ),
            required = listOf("name"),
            tier = ToolTier.SAFE
        ) { args ->
            val wanted = args.optString("name").trim()
            val current = settings()
            val preset = (current.themePresets + BuiltInThemes.presets)
                .firstOrNull { it.name.equals(wanted, ignoreCase = true) }
                ?: return@ToolDefinition ToolResult(
                    false,
                    "There is no preset named \"$wanted\". Use list_theme_presets to see them."
                )
            repository.setTheme(preset.config)
            log(
                "theme",
                "app",
                "Applied the preset ${preset.name}",
                current.themeConfig.toJson()
            )
            ToolResult(true, "Applied the preset ${preset.name}.")
        },
        ToolDefinition(
            name = "list_personas",
            modelDescription = "List the persona ids and custom personas, and the active persona.",
            parameters = ToolSchemas.objectSchema(),
            tier = ToolTier.SAFE
        ) { _ ->
            val current = settings()
            val builtIns = PersonaCatalog.all.joinToString(", ") { it.id }
            val custom = current.customPersonas.joinToString(", ") { "${it.id} (${it.name})" }
            ToolResult(
                true,
                "Active persona: ${current.personaId}\nBuilt in: $builtIns\nCustom: ${custom.ifBlank { "none" }}"
            )
        },
        ToolDefinition(
            name = "update_persona_prompt",
            modelDescription = "Replace the system prompt of a persona. persona_id is one of the built-in ids or a custom id.",
            parameters = ToolSchemas.objectSchema(
                "persona_id" to ToolSchemas.string("Persona id, for example friend or sister."),
                "prompt" to ToolSchemas.string("The new prompt. Write it as instructions to Bondhu.")
            ),
            required = listOf("persona_id", "prompt"),
            tier = ToolTier.SAFE
        ) { args ->
            val id = args.optString("persona_id").trim()
            val prompt = args.optString("prompt").trim()
            if (id.isBlank() || prompt.isBlank()) {
                return@ToolDefinition ToolResult(false, "Both persona_id and prompt are needed.")
            }
            val current = settings()
            val known = PersonaCatalog.all.any { it.id == id } ||
                current.customPersonas.any { it.id == id }
            if (!known) {
                return@ToolDefinition ToolResult(
                    false,
                    "There is no persona with id \"$id\". Use list_personas first. Nothing changed."
                )
            }
            val before = current.personaPrompts[id].orEmpty()
            repository.setPersonaPrompt(id, prompt)
            log(
                "persona_prompt",
                id,
                "Changed the prompt of persona $id",
                before
            )
            ToolResult(true, "Saved the new prompt for persona $id. It applies from the next reply.")
        },
        ToolDefinition(
            name = "create_persona",
            modelDescription = "Add a new persona with a name, a short tagline and a real system prompt.",
            parameters = ToolSchemas.objectSchema(
                "name" to ToolSchemas.string("Shown name, for example Sister."),
                "tagline" to ToolSchemas.string("One short line about the persona."),
                "prompt" to ToolSchemas.string("The system prompt for this persona.")
            ),
            required = listOf("name", "prompt"),
            tier = ToolTier.SAFE
        ) { args ->
            val name = args.optString("name").trim()
            val prompt = args.optString("prompt").trim()
            if (name.isBlank() || prompt.isBlank()) {
                return@ToolDefinition ToolResult(false, "A persona needs a name and a prompt.")
            }
            val current = settings()
            val id = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                .ifBlank { "persona_${System.currentTimeMillis()}" }
            if (current.customPersonas.any { it.id == id }) {
                return@ToolDefinition ToolResult(
                    false,
                    "A persona with id $id already exists. Nothing changed."
                )
            }
            val created = CustomPersona(
                id = id,
                name = name,
                tagline = args.optString("tagline").trim(),
                prompt = prompt
            )
            repository.setCustomPersonas(current.customPersonas + created)
            log("persona", id, "Added the persona $name", "")
            ToolResult(true, "Added the persona $name with id $id. It is on the Personas screen.")
        },
        ToolDefinition(
            name = "set_house_rules",
            modelDescription = "Replace the shared house rules that are added to every persona prompt.",
            parameters = ToolSchemas.objectSchema(
                "rules" to ToolSchemas.string("The new shared rules.")
            ),
            required = listOf("rules"),
            tier = ToolTier.SAFE
        ) { args ->
            val rules = args.optString("rules").trim()
            if (rules.length < 20) {
                return@ToolDefinition ToolResult(
                    false,
                    "The rules are too short to be useful. Nothing changed."
                )
            }
            val before = settings().houseRules
            repository.setHouseRules(rules)
            log("house_rules", "shared", "Changed the shared house rules", before)
            ToolResult(true, "Saved the shared house rules. They apply from the next reply.")
        },
        ToolDefinition(
            name = "list_skills",
            modelDescription = "List the installed skill packs with their id, version and declared tools.",
            parameters = ToolSchemas.objectSchema(),
            tier = ToolTier.SAFE
        ) { _ ->
            val list = skills.list()
            if (list.isEmpty()) {
                return@ToolDefinition ToolResult(true, "No skill packs are installed yet.")
            }
            ToolResult(
                true,
                list.joinToString("\n") {
                    "${it.id}: ${it.manifest.name} v${it.manifest.version} — " +
                        "${it.manifest.description.ifBlank { "no description" }} " +
                        "tools: ${it.manifest.tools.joinToString(",").ifBlank { "none" }}"
                }
            )
        },
        ToolDefinition(
            name = "read_skill",
            modelDescription = "Read a skill pack: its manifest and its HTML size.",
            parameters = ToolSchemas.objectSchema(
                "skill_id" to ToolSchemas.string("The skill id.")
            ),
            required = listOf("skill_id"),
            tier = ToolTier.SAFE
        ) { args ->
            val skill = skills.read(args.optString("skill_id").trim())
                ?: return@ToolDefinition ToolResult(false, "There is no skill with that id.")
            ToolResult(
                true,
                "id=${skill.id}\n${skill.manifest.toJson()}\nUI size: ${skill.html?.length ?: 0} characters"
            )
        },
        ToolDefinition(
            name = "create_skill",
            modelDescription = "Create a real skill pack folder with a manifest and an HTML+JS UI. The UI may call only the tools in the manifest.",
            parameters = ToolSchemas.objectSchema(
                "name" to ToolSchemas.string("Skill name."),
                "description" to ToolSchemas.string("What the skill does."),
                "html" to ToolSchemas.string("Full HTML with JS. Leave empty to use the built-in template."),
                "version" to ToolSchemas.string("Version, default 1.0.")
            ),
            required = listOf("name", "description"),
            tier = ToolTier.SENSITIVE
        ) { args ->
            val name = args.optString("name").trim()
            val description = args.optString("description").trim()
            if (name.isBlank() || description.isBlank()) {
                return@ToolDefinition ToolResult(false, "A skill needs a name and a description.")
            }
            val result = skills.create(
                name = name,
                description = description,
                html = args.optString("html").takeIf { it.isNotBlank() },
                version = args.optString("version", "1.0")
            )
            result.fold(
                onSuccess = { skill ->
                    log("skill", skill.id, "Created the skill ${skill.manifest.name}", "")
                    ToolResult(true, "Created the skill ${skill.manifest.name} as ${skill.id}.")
                },
                onFailure = { error ->
                    ToolResult(false, "The skill was not created: ${error.message}")
                }
            )
        },
        ToolDefinition(
            name = "delete_skill",
            modelDescription = "Delete a skill pack folder and everything in it.",
            parameters = ToolSchemas.objectSchema(
                "skill_id" to ToolSchemas.string("The skill id to delete.")
            ),
            required = listOf("skill_id"),
            tier = ToolTier.DESTRUCTIVE
        ) { args ->
            skills.delete(args.optString("skill_id").trim()).fold(
                onSuccess = { message -> ToolResult(true, message) },
                onFailure = { error -> ToolResult(false, "Not deleted: ${error.message}") }
            )
        },
        ToolDefinition(
            name = "run_skill",
            modelDescription = "Open a skill pack on screen so the user can use its UI.",
            parameters = ToolSchemas.objectSchema(
                "skill_id" to ToolSchemas.string("The skill id to open.")
            ),
            required = listOf("skill_id"),
            tier = ToolTier.SAFE
        ) { args ->
            val id = args.optString("skill_id").trim()
            val skill = skills.read(id)
                ?: return@ToolDefinition ToolResult(false, "There is no skill with that id.")
            if (skill.html == null) {
                return@ToolDefinition ToolResult(
                    false,
                    "The skill ${skill.manifest.name} has no UI file, so nothing opened."
                )
            }
            openSkill.value = skill.id
            ToolResult(true, "Opened the skill ${skill.manifest.name} on screen.")
        }
    )

    companion object {
        val names: Set<String> = setOf(
            "get_theme", "set_theme", "save_theme_preset", "list_theme_presets",
            "apply_theme_preset", "list_personas", "update_persona_prompt",
            "create_persona", "set_house_rules", "list_skills", "read_skill",
            "create_skill", "delete_skill", "run_skill"
        )

        fun parseColour(raw: String?): Long? {
            if (raw.isNullOrBlank()) return null
            val named = mapOf(
                "teal" to 0xFF00998A, "pink" to 0xFFE13B78, "orange" to 0xFFF08A00,
                "purple" to 0xFF6C4BFF, "violet" to 0xFF6C4BFF, "green" to 0xFF2E9E5B,
                "blue" to 0xFF2F7FEA, "red" to 0xFFD9342B, "amber" to 0xFFFFB300,
                "grey" to 0xFF7A7A7A, "gray" to 0xFF7A7A7A, "black" to 0xFF111111,
                "white" to 0xFFFFFFFF, "cream" to 0xFFFFF7E6
            )
            val key = raw.trim().lowercase().removePrefix("0x").removePrefix("#")
            named[key]?.let { return it }
            return runCatching {
                when (key.length) {
                    3 -> {
                        val r = key[0].toString().repeat(2)
                        val g = key[1].toString().repeat(2)
                        val b = key[2].toString().repeat(2)
                        0xFF000000 or ("$r$g$b").toLong(16)
                    }
                    6 -> 0xFF000000 or key.toLong(16)
                    8 -> key.toLong(16)
                    else -> null
                }
            }.getOrNull()
        }

        fun hex(value: Long): String = String.format("%06X", value and 0xFFFFFF)
    }
}

/** Small JSON helper for the theme screen. */
fun ThemeConfig.describe(): String =
    "accent #${SelfUpdateTools.hex(accent)}, secondary #${SelfUpdateTools.hex(secondary)}, " +
        "radius ${cornerRadiusDp}dp, font ${font.name.lowercase()}, mode ${mode.name.lowercase()}"

fun themeJsonDescription(raw: JSONObject): String = raw.toString()
