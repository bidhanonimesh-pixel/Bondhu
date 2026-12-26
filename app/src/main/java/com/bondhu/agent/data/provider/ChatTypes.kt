package com.bondhu.agent.data.provider

import org.json.JSONObject

enum class ChatRole { USER, ASSISTANT }

/** One image sent with a turn, already decoded. */
class ImagePart(val mimeType: String, val bytes: ByteArray)

/** A tool call that the model asked for. */
data class ToolCallData(
    val id: String,
    val name: String,
    val arguments: String
)

/** The result of a tool call, sent back to the model. */
data class ToolResultData(
    val id: String,
    val name: String,
    val content: String,
    val isError: Boolean
)

data class ChatTurn(
    val role: ChatRole,
    val text: String,
    val images: List<ImagePart> = emptyList(),
    val toolCalls: List<ToolCallData> = emptyList(),
    val toolResults: List<ToolResultData> = emptyList()
)

/** A tool the model may call. */
data class ToolSchema(
    val name: String,
    val description: String,
    val parameters: JSONObject
)

data class ProviderRequest(
    val model: String,
    val apiKey: String,
    val baseUrl: String,
    val system: String,
    val turns: List<ChatTurn>,
    val temperature: Double = 0.9,
    val maxTokens: Int = 1024,
    val tools: List<ToolSchema> = emptyList()
)

sealed interface StreamEvent {
    data class Delta(val text: String) : StreamEvent
    data class ToolCall(val name: String, val arguments: String, val id: String) : StreamEvent
    data class Failure(val message: String) : StreamEvent
    data object Completed : StreamEvent
}

interface ChatProvider {
    val id: ProviderId

    fun stream(config: ProviderConfig, request: ProviderRequest): kotlinx.coroutines.flow.Flow<StreamEvent>

    suspend fun test(config: ProviderConfig): String
}
