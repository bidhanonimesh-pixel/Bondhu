package com.bondhu.agent.data.update

import org.json.JSONArray
import org.json.JSONObject

/**
 * One self-update change. "before" keeps the old value so the user can revert it.
 */
data class ChangeEntry(
    val id: Long,
    val at: Long,
    /** theme, persona_prompt, person, house_rules, skill */
    val kind: String,
    val target: String,
    val summary: String,
    val before: String
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("at", at)
        .put("kind", kind)
        .put("target", target)
        .put("summary", summary)
        .put("before", before)

    companion object {
        fun fromJson(raw: String?): ChangeEntry? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                ChangeEntry(
                    id = obj.optLong("id"),
                    at = obj.optLong("at"),
                    kind = obj.optString("kind"),
                    target = obj.optString("target"),
                    summary = obj.optString("summary"),
                    before = obj.optString("before")
                )
            }.getOrNull()
        }

        fun encode(list: List<ChangeEntry>): String {
            val array = JSONArray()
            list.forEach { array.put(it.toJson()) }
            return array.toString()
        }

        fun decode(raw: String?): List<ChangeEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                    .mapNotNull { fromJson(it.toString()) }
                    .sortedByDescending { it.at }
            }.getOrDefault(emptyList())
        }
    }
}

data class CustomPersona(
    val id: String,
    val name: String,
    val tagline: String,
    val prompt: String
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("tagline", tagline)
        .put("prompt", prompt)

    companion object {
        fun fromJson(raw: String?): CustomPersona? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val id = obj.optString("id")
                if (id.isBlank()) return@runCatching null
                CustomPersona(
                    id = id,
                    name = obj.optString("name", id),
                    tagline = obj.optString("tagline"),
                    prompt = obj.optString("prompt")
                )
            }.getOrNull()
        }

        fun encode(list: List<CustomPersona>): String {
            val array = JSONArray()
            list.forEach { array.put(it.toJson()) }
            return array.toString()
        }

        fun decode(raw: String?): List<CustomPersona> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                    .mapNotNull { fromJson(it.toString()) }
            }.getOrDefault(emptyList())
        }
    }
}
