package com.bondhu.agent.data.provider

/**
 * The four AI providers Bondhu can talk to. The default is Gemini with gemini-2.5-flash.
 */
enum class ProviderId(
    val id: String,
    val label: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val needsBaseUrl: Boolean,
    val keyHint: String
) {
    GEMINI(
        id = "gemini",
        label = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "",
        needsBaseUrl = false,
        keyHint = "AI Studio API key"
    ),
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter",
        defaultModel = "openai/gpt-4o-mini",
        defaultBaseUrl = "",
        needsBaseUrl = false,
        keyHint = "sk-or-..."
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Anthropic",
        defaultModel = "claude-sonnet-4-5",
        defaultBaseUrl = "",
        needsBaseUrl = false,
        keyHint = "sk-ant-..."
    ),
    OPENAI_COMPATIBLE(
        id = "openai_compatible",
        label = "OpenAI-compatible",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1",
        needsBaseUrl = true,
        keyHint = "sk-..."
    );

    companion object {
        fun from(id: String?): ProviderId = entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

data class ProviderConfig(
    val provider: ProviderId,
    val apiKey: String,
    val model: String,
    val baseUrl: String
)
