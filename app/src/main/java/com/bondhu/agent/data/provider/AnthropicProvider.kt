package com.bondhu.agent.data.provider

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject

class AnthropicProvider : ChatProvider {
    override val id: ProviderId = ProviderId.ANTHROPIC

    private fun content(turn: ChatTurn): Any? {
        val hasBlocks = turn.images.isNotEmpty() || turn.toolResults.isNotEmpty() || turn.toolCalls.isNotEmpty()
        if (!hasBlocks) return turn.text.ifBlank { null }
        val parts = JSONArray()
        if (turn.text.isNotBlank()) parts.put(JSONObject().put("type", "text").put("text", turn.text))
        turn.images.forEach { image ->
            parts.put(
                JSONObject()
                    .put("type", "image")
                    .put(
                        "source",
                        JSONObject()
                            .put("type", "base64")
                            .put("media_type", image.mimeType)
                            .put("data", Base64.encodeToString(image.bytes, Base64.NO_WRAP))
                    )
            )
        }
        turn.toolCalls.forEach { call ->
            val input = runCatching { JSONObject(call.arguments.ifBlank { "{}" }) }
                .getOrDefault(JSONObject())
            parts.put(
                JSONObject()
                    .put("type", "tool_use")
                    .put("id", call.id)
                    .put("name", call.name)
                    .put("input", input)
            )
        }
        turn.toolResults.forEach { result ->
            parts.put(
                JSONObject()
                    .put("type", "tool_result")
                    .put("tool_use_id", result.id)
                    .put("content", result.content)
                    .put("is_error", result.isError)
            )
        }
        return if (parts.length() == 0) " " else parts
    }

    private fun body(request: ProviderRequest, model: String, stream: Boolean): JSONObject {
        val messages = JSONArray()
        request.turns.forEach { turn ->
            messages.put(
                JSONObject()
                    .put("role", if (turn.role == ChatRole.USER) "user" else "assistant")
                    .put("content", content(turn) ?: "")
            )
        }
        val root = JSONObject()
            .put("model", model)
            .put("max_tokens", request.maxTokens)
            .put("temperature", request.temperature)
            .put("stream", stream)
            .put("messages", messages)
        if (request.system.isNotBlank()) root.put("system", request.system)
        if (request.tools.isNotEmpty()) {
            val tools = JSONArray()
            request.tools.forEach { tool ->
                tools.put(
                    JSONObject()
                        .put("name", tool.name)
                        .put("description", tool.description)
                        .put("input_schema", tool.parameters)
                )
            }
            root.put("tools", tools)
        }
        return root
    }

    private fun headers(key: String) = mapOf(
        "x-api-key" to key,
        "anthropic-version" to "2023-06-01"
    )

    override fun stream(config: ProviderConfig, request: ProviderRequest): Flow<StreamEvent> = flow {
        val key = config.apiKey.trim()
        if (key.isEmpty()) {
            emit(StreamEvent.Failure("No Anthropic API key saved. Add one in Providers & keys."))
            return@flow
        }
        val model = config.model.ifBlank { id.defaultModel }
        val response = Http.post(
            "https://api.anthropic.com/v1/messages",
            headers(key),
            body(request, model, stream = true).toString()
        )
        if (response.code !in 200..299) {
            emit(StreamEvent.Failure(JsonX.errorText(response.errorBody)))
            return@flow
        }
        val reader = response.reader ?: run {
            emit(StreamEvent.Failure("Anthropic returned no response body."))
            return@flow
        }
        readSse(reader) { data ->
            val obj = runCatching { JSONObject(data) }.getOrNull() ?: return@readSse
            when (obj.optString("type")) {
                "content_block_delta" -> {
                    obj.optJSONObject("delta")?.optString("text")
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { emit(StreamEvent.Delta(it)) }
                }

                "content_block_start" -> {
                    val block = obj.optJSONObject("content_block")
                    if (block?.optString("type") == "tool_use") {
                        emit(
                            StreamEvent.ToolCall(
                                name = block.optString("name"),
                                arguments = block.optJSONObject("input")?.toString() ?: "{}",
                                id = block.optString("id").ifBlank { "tool_${block.optString("name")}" }
                            )
                        )
                    }
                }

                "error" -> {
                    val message = obj.optJSONObject("error")?.optString("message")
                    emit(StreamEvent.Failure(message?.takeIf { it.isNotBlank() } ?: data))
                }

                "message_stop" -> emit(StreamEvent.Completed)
            }
        }
        emit(StreamEvent.Completed)
    }.flowOn(Dispatchers.IO)

    override suspend fun test(config: ProviderConfig): String {
        val key = config.apiKey.trim()
        if (key.isEmpty()) throw ProviderException("No Anthropic API key saved.")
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
            "https://api.anthropic.com/v1/messages",
            headers(key),
            body(request, model, stream = false).toString()
        )
        val obj = JSONObject(bodyText)
        val text = obj.optJSONArray("content")?.optJSONObject(0)?.optString("text")
        return text?.takeIf { it.isNotBlank() } ?: bodyText
    }
}

object ProviderRegistry {
    private val providers: Map<ProviderId, ChatProvider> = listOf(
        GeminiProvider(),
        OpenRouterProvider(),
        AnthropicProvider(),
        OpenAiCompatibleProvider()
    ).associateBy { it.id }

    fun get(id: ProviderId): ChatProvider =
        providers[id] ?: throw ProviderException("Provider ${id.label} is not available.")
}
