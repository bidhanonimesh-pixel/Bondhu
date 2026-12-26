package com.bondhu.agent.data.provider

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject

private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

private fun geminiParts(turn: ChatTurn): JSONArray {
    val parts = JSONArray()
    if (turn.text.isNotBlank()) parts.put(JSONObject().put("text", turn.text))
    turn.images.forEach { image ->
        parts.put(
            JSONObject().put(
                "inline_data",
                JSONObject()
                    .put("mime_type", image.mimeType)
                    .put("data", b64(image.bytes))
            )
        )
    }
    turn.toolCalls.forEach { call ->
        val args = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }.getOrDefault(JSONObject())
        parts.put(
            JSONObject().put(
                "functionCall",
                JSONObject().put("name", call.name).put("args", args)
            )
        )
    }
    turn.toolResults.forEach { result ->
        parts.put(
            JSONObject().put(
                "functionResponse",
                JSONObject()
                    .put("name", result.name)
                    .put("response", JSONObject().put("result", result.content))
            )
        )
    }
    if (parts.length() == 0) parts.put(JSONObject().put("text", " "))
    return parts
}

class GeminiProvider : ChatProvider {
    override val id: ProviderId = ProviderId.GEMINI

    private fun body(request: ProviderRequest): JSONObject {
        val contents = JSONArray()
        request.turns.forEach { turn ->
            val role = when {
                turn.role == ChatRole.USER -> "user"
                else -> "model"
            }
            contents.put(JSONObject().put("role", role).put("parts", geminiParts(turn)))
        }
        val root = JSONObject()
        if (request.system.isNotBlank()) {
            root.put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", request.system)))
            )
        }
        root.put("contents", contents)
        root.put(
            "generationConfig",
            JSONObject()
                .put("temperature", request.temperature)
                .put("maxOutputTokens", request.maxTokens)
        )
        if (request.tools.isNotEmpty()) {
            val declarations = JSONArray()
            request.tools.forEach { tool ->
                declarations.put(
                    JSONObject()
                        .put("name", tool.name)
                        .put("description", tool.description)
                        .put("parameters", tool.parameters)
                )
            }
            root.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
        }
        return root
    }

    override fun stream(config: ProviderConfig, request: ProviderRequest): Flow<StreamEvent> = flow {
        val key = config.apiKey.trim()
        if (key.isEmpty()) {
            emit(StreamEvent.Failure("No Gemini API key saved. Add one in Providers & keys."))
            return@flow
        }
        val model = config.model.ifBlank { id.defaultModel }
        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse&key=$key"
        val response = Http.post(url, emptyMap(), body(request).toString())
        if (response.code !in 200..299) {
            emit(StreamEvent.Failure(JsonX.errorText(response.errorBody)))
            return@flow
        }
        val reader = response.reader ?: run {
            emit(StreamEvent.Failure("Gemini returned no response body."))
            return@flow
        }
        readSse(reader) { data ->
            val obj = runCatching { JSONObject(data) }.getOrNull() ?: return@readSse
            obj.optJSONObject("promptFeedback")?.optString("blockReason")
                ?.takeIf { it.isNotBlank() }
                ?.let { emit(StreamEvent.Failure("Gemini blocked this request: $it")) }
            val parts = obj.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts") ?: return@readSse
            for (index in 0 until parts.length()) {
                val part = parts.optJSONObject(index) ?: continue
                val text = part.optString("text")
                if (text.isNotEmpty()) emit(StreamEvent.Delta(text))
                part.optJSONObject("functionCall")?.let { call ->
                    emit(
                        StreamEvent.ToolCall(
                            name = call.optString("name"),
                            arguments = call.optJSONObject("args")?.toString() ?: "{}",
                            id = "gemini-${call.optString("name")}-$index"
                        )
                    )
                }
            }
        }
        emit(StreamEvent.Completed)
    }.flowOn(Dispatchers.IO)

    override suspend fun test(config: ProviderConfig): String {
        val key = config.apiKey.trim()
        if (key.isEmpty()) throw ProviderException("No Gemini API key saved.")
        val model = config.model.ifBlank { id.defaultModel }
        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", "Reply with the word OK.")))
                )
            )
            .put("generationConfig", JSONObject().put("maxOutputTokens", 16))
        val bodyText = Http.postJson(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key",
            emptyMap(),
            payload.toString()
        )
        val obj = JSONObject(bodyText)
        val text = obj.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
        return text?.takeIf { it.isNotBlank() } ?: bodyText
    }
}
