package com.bondhu.agent.data.provider

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject

/** OpenAI chat-completions shape, used by OpenRouter and by any OpenAI-compatible endpoint. */
internal object OpenAiShape {

    fun content(turn: ChatTurn): Any? {
        if (turn.images.isEmpty()) return turn.text.ifBlank { null }
        val parts = JSONArray()
        if (turn.text.isNotBlank()) {
            parts.put(JSONObject().put("type", "text").put("text", turn.text))
        }
        turn.images.forEach { image ->
            val dataUrl = "data:${image.mimeType};base64," +
                Base64.encodeToString(image.bytes, Base64.NO_WRAP)
            parts.put(
                JSONObject().put("type", "image_url")
                    .put("image_url", JSONObject().put("url", dataUrl))
            )
        }
        return parts
    }

    fun body(request: ProviderRequest, model: String, stream: Boolean): JSONObject {
        val messages = JSONArray()
        if (request.system.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", request.system))
        }
        request.turns.forEach { turn ->
            when {
                turn.toolResults.isNotEmpty() -> {
                    turn.toolResults.forEach { result ->
                        messages.put(
                            JSONObject()
                                .put("role", "tool")
                                .put("tool_call_id", result.id)
                                .put("content", result.content)
                        )
                    }
                }

                turn.role == ChatRole.ASSISTANT -> {
                    val message = JSONObject().put("role", "assistant")
                    val content = content(turn)
                    if (content != null) message.put("content", content)
                    if (turn.toolCalls.isNotEmpty()) {
                        val calls = JSONArray()
                        turn.toolCalls.forEach { call ->
                            calls.put(
                                JSONObject()
                                    .put("id", call.id)
                                    .put("type", "function")
                                    .put(
                                        "function",
                                        JSONObject()
                                            .put("name", call.name)
                                            .put("arguments", call.arguments.ifBlank { "{}" })
                                    )
                            )
                        }
                        message.put("tool_calls", calls)
                    }
                    messages.put(message)
                }

                else -> messages.put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", content(turn) ?: "")
                )
            }
        }
        val root = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("stream", stream)
            .put("temperature", request.temperature)
            .put("max_tokens", request.maxTokens)
        if (request.tools.isNotEmpty()) {
            val tools = JSONArray()
            request.tools.forEach { tool ->
                tools.put(
                    JSONObject().put("type", "function").put(
                        "function",
                        JSONObject()
                            .put("name", tool.name)
                            .put("description", tool.description)
                            .put("parameters", tool.parameters)
                    )
                )
            }
            root.put("tools", tools)
        }
        return root
    }

    fun extractText(bodyText: String): String? {
        val obj = runCatching { JSONObject(bodyText) }.getOrNull() ?: return null
        return obj.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            ?.takeIf { it.isNotBlank() && it != "null" }
    }
}

/** Collects streamed OpenAI deltas. Tool arguments arrive in pieces, so they are buffered. */
internal class OpenAiStreamAccumulator {
    private class PendingCall(val id: String, var name: String, val args: StringBuilder)

    private val calls = LinkedHashMap<Int, PendingCall>()

    fun feed(data: String): String? {
        val obj = runCatching { JSONObject(data) }.getOrNull() ?: return null
        val delta = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: return null
        val toolCalls = delta.optJSONArray("tool_calls")
        if (toolCalls != null) {
            for (index in 0 until toolCalls.length()) {
                val call = toolCalls.optJSONObject(index) ?: continue
                val position = call.optInt("index", index)
                val function = call.optJSONObject("function")
                val existing = calls.getOrPut(position) {
                    PendingCall(
                        id = call.optString("id").ifBlank { "call_$position" },
                        name = function?.optString("name").orEmpty(),
                        args = StringBuilder()
                    )
                }
                if (existing.name.isBlank()) existing.name = function?.optString("name").orEmpty()
                function?.optString("arguments")?.let { existing.args.append(it) }
            }
        }
        return delta.optString("content").takeIf { it.isNotEmpty() }
    }

    fun finish(): List<StreamEvent.ToolCall> = calls.values
        .filter { it.name.isNotBlank() }
        .map {
            StreamEvent.ToolCall(
                name = it.name,
                arguments = it.args.toString().ifBlank { "{}" },
                id = it.id
            )
        }
}

internal fun streamOpenAi(
    url: String,
    headers: Map<String, String>,
    body: String,
    emptyMessage: String
): Flow<StreamEvent> = flow {
    val response = Http.post(url, headers, body)
    if (response.code !in 200..299) {
        emit(StreamEvent.Failure(JsonX.errorText(response.errorBody)))
        return@flow
    }
    val reader = response.reader ?: run {
        emit(StreamEvent.Failure(emptyMessage))
        return@flow
    }
    val accumulator = OpenAiStreamAccumulator()
    readSse(reader) { data ->
        if (data == "[DONE]") return@readSse
        val obj = runCatching { JSONObject(data) }.getOrNull() ?: return@readSse
        obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }?.let {
            emit(StreamEvent.Failure(it))
        }
        accumulator.feed(data)?.let { emit(StreamEvent.Delta(it)) }
    }
    accumulator.finish().forEach { emit(it) }
    emit(StreamEvent.Completed)
}.flowOn(Dispatchers.IO)

class OpenRouterProvider : ChatProvider {
    override val id: ProviderId = ProviderId.OPENROUTER

    private fun headers(key: String) = mapOf(
        "Authorization" to "Bearer $key",
        "HTTP-Referer" to "https://bondhu.local",
        "X-Title" to "Bondhu"
    )

    override fun stream(config: ProviderConfig, request: ProviderRequest): Flow<StreamEvent> {
        val key = config.apiKey.trim()
        if (key.isEmpty()) {
            return flowOfFailure("No OpenRouter API key saved. Add one in Providers & keys.")
        }
        val model = config.model.ifBlank { id.defaultModel }
        return streamOpenAi(
            url = "https://openrouter.ai/api/v1/chat/completions",
            headers = headers(key),
            body = OpenAiShape.body(request, model, stream = true).toString(),
            emptyMessage = "OpenRouter returned no response body."
        )
    }

    override suspend fun test(config: ProviderConfig): String {
        val key = config.apiKey.trim()
        if (key.isEmpty()) throw ProviderException("No OpenRouter API key saved.")
        val model = config.model.ifBlank { id.defaultModel }
        val request = ProviderRequest(
            model = model,
            apiKey = key,
            baseUrl = "",
            system = "",
            turns = listOf(ChatTurn(ChatRole.USER, "Reply with the word OK.")),
            temperature = 0.0,
            maxTokens = 16
        )
        val bodyText = Http.postJson(
            "https://openrouter.ai/api/v1/chat/completions",
            headers(key),
            OpenAiShape.body(request, model, stream = false).toString()
        )
        return OpenAiShape.extractText(bodyText) ?: bodyText
    }
}

class OpenAiCompatibleProvider : ChatProvider {
    override val id: ProviderId = ProviderId.OPENAI_COMPATIBLE

    private fun endpoint(baseUrl: String): String {
        val base = baseUrl.ifBlank { id.defaultBaseUrl }.trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    override fun stream(config: ProviderConfig, request: ProviderRequest): Flow<StreamEvent> {
        val key = config.apiKey.trim()
        if (key.isEmpty()) {
            return flowOfFailure("No API key saved for this endpoint. Add one in Providers & keys.")
        }
        val model = config.model.ifBlank { id.defaultModel }
        return streamOpenAi(
            url = endpoint(config.baseUrl),
            headers = mapOf("Authorization" to "Bearer $key"),
            body = OpenAiShape.body(request, model, stream = true).toString(),
            emptyMessage = "The endpoint returned no response body."
        )
    }

    override suspend fun test(config: ProviderConfig): String {
        val key = config.apiKey.trim()
        if (key.isEmpty()) throw ProviderException("No API key saved for this endpoint.")
        val model = config.model.ifBlank { id.defaultModel }
        val request = ProviderRequest(
            model = model,
            apiKey = key,
            baseUrl = config.baseUrl,
            system = "",
            turns = listOf(ChatTurn(ChatRole.USER, "Reply with the word OK.")),
            temperature = 0.0,
            maxTokens = 16
        )
        val bodyText = Http.postJson(
            endpoint(config.baseUrl),
            mapOf("Authorization" to "Bearer $key"),
            OpenAiShape.body(request, model, stream = false).toString()
        )
        return OpenAiShape.extractText(bodyText) ?: bodyText
    }
}

internal fun flowOfFailure(message: String): Flow<StreamEvent> = flow {
    emit(StreamEvent.Failure(message))
    emit(StreamEvent.Completed)
}
