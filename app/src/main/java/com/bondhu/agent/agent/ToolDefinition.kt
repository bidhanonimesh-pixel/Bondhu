package com.bondhu.agent.agent

import org.json.JSONObject

enum class ToolTier { SAFE, SENSITIVE, DESTRUCTIVE }

data class ToolResult(val ok: Boolean, val message: String)

class ToolDefinition(
    val name: String,
    val modelDescription: String,
    parameters: JSONObject,
    val tier: ToolTier,
    required: List<String> = emptyList(),
    val executor: suspend (JSONObject) -> ToolResult
) {
    /** "required" is added here so a tool can name its required arguments. */
    val parameters: JSONObject = if (required.isEmpty()) {
        parameters
    } else {
        JSONObject(parameters.toString()).put("required", org.json.JSONArray(required))
    }
}

object ToolSchemas {
    fun objectSchema(vararg properties: Pair<String, JSONObject>, required: List<String> = emptyList()): JSONObject {
        val props = JSONObject()
        properties.forEach { (key, value) -> props.put(key, value) }
        val schema = JSONObject()
            .put("type", "object")
            .put("properties", props)
        if (required.isNotEmpty()) schema.put("required", org.json.JSONArray(required))
        return schema
    }

    fun string(description: String): JSONObject =
        JSONObject().put("type", "string").put("description", description)

    fun integer(description: String): JSONObject =
        JSONObject().put("type", "integer").put("description", description)

    fun boolean(description: String): JSONObject =
        JSONObject().put("type", "boolean").put("description", description)
}
