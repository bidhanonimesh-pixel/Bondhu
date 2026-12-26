package com.bondhu.agent.agent.selfupdate

import com.bondhu.agent.AppContainer
import com.bondhu.agent.agent.AgentRunner
import com.bondhu.agent.agent.ToolRegistry
import com.bondhu.agent.data.provider.ChatRole
import com.bondhu.agent.data.provider.ChatTurn
import com.bondhu.agent.data.provider.ProviderConfig
import com.bondhu.agent.data.provider.ProviderRegistry
import com.bondhu.agent.data.provider.ProviderRequest
import com.bondhu.agent.data.provider.StreamEvent
import com.bondhu.agent.data.provider.ToolCallData
import kotlinx.coroutines.flow.first

sealed interface SelfUpdateOutcome {
    /** Real changes that the tools reported. */
    data class Applied(val lines: List<String>) : SelfUpdateOutcome

    /** The request needs new app code. Nothing in the app was changed. */
    data class NeedsApk(val spec: String, val why: String) : SelfUpdateOutcome

    data class Failed(val message: String) : SelfUpdateOutcome
}

/**
 * Reads a plain-words request and applies it with the self-update tools when it can.
 * It never claims a code change. Code requests come back as NeedsApk.
 */
class SelfUpdateEngine(
    private val container: AppContainer,
    private val registry: ToolRegistry,
    private val runner: AgentRunner
) {

    private val systemPrompt = """
You are Bondhu's self-update helper. The user wants to change the app itself.
You can change only these things at runtime: the theme, persona prompts, new personas, the shared house rules, and skill packs.
Use the tools for that. Do not describe a change as done; the tool does the change.
If the request needs new app code, a new screen, a bigger bubble size in the chat layout, a new permission, or anything else that is not theme, persona, house rules or skills, then do not call a tool.
In that case reply with exactly one line that starts with APP_CODE: and then a short clear spec of the change, which screen it is for, and why it needs a new APK.
Never say you changed your own code. Never claim a tool result that did not happen.
"""

    suspend fun run(request: String): SelfUpdateOutcome {
        val text = request.trim()
        if (text.isBlank()) return SelfUpdateOutcome.Failed("Write what you want to change first.")

        val settings = container.settingsRepository.settings.first()
        val provider = settings.provider
        val apiKey = container.secureKeyStore.key(provider)
        if (apiKey.isBlank()) {
            return SelfUpdateOutcome.Failed(
                "There is no API key for ${provider.label}. Add one on the Providers screen."
            )
        }
        if (!settings.toolsEnabled) {
            return SelfUpdateOutcome.Failed(
                "Tools are switched off in Safety settings. Self-update needs them on."
            )
        }

        val schemas = registry.modelSchemas().filter { SelfUpdateTools.names.contains(it.name) }
        if (schemas.isEmpty()) {
            return SelfUpdateOutcome.Failed("No self-update tool is registered. Nothing changed.")
        }

        val config = ProviderConfig(
            provider = provider,
            apiKey = apiKey,
            model = settings.modelFor(provider),
            baseUrl = settings.baseUrlFor(provider)
        )
        val providerRequest = ProviderRequest(
            model = config.model,
            apiKey = apiKey,
            baseUrl = config.baseUrl,
            system = systemPrompt,
            turns = listOf(ChatTurn(role = ChatRole.USER, text = text)),
            temperature = 0.2,
            maxTokens = 900,
            tools = schemas
        )

        runner.startRun("Reading the request")
        val calls = mutableListOf<ToolCallData>()
        val answer = StringBuilder()
        var failure: String? = null
        try {
            ProviderRegistry.get(provider).stream(config, providerRequest).collect { event ->
                when (event) {
                    is StreamEvent.Delta -> answer.append(event.text)
                    is StreamEvent.ToolCall -> calls += ToolCallData(
                        id = event.id.ifBlank { "call_${calls.size}" },
                        name = event.name,
                        arguments = event.arguments
                    )
                    is StreamEvent.Failure -> failure = event.message
                    StreamEvent.Completed -> Unit
                }
            }
        } catch (e: Exception) {
            failure = e.message ?: e.javaClass.simpleName
        }

        if (failure != null) {
            runner.finish(failure)
            return SelfUpdateOutcome.Failed(failure ?: "The provider failed.")
        }

        if (calls.isEmpty()) {
            runner.finish()
            val reply = answer.toString().trim()
            if (reply.isBlank()) {
                return SelfUpdateOutcome.Failed("The model sent no answer and no change.")
            }
            val marker = reply.indexOf("APP_CODE:")
            if (marker >= 0) {
                val spec = reply.substring(marker + "APP_CODE:".length).trim()
                return SelfUpdateOutcome.NeedsApk(
                    spec = spec.ifBlank { text },
                    why = "This request needs new app code. Bondhu cannot rewrite its own installed code."
                )
            }
            return SelfUpdateOutcome.Failed(
                "The model did not call a self-update tool. It said: $reply"
            )
        }

        val lines = mutableListOf<String>()
        var denied = false
        calls.take(4).forEach { call ->
            if (!SelfUpdateTools.names.contains(call.name)) {
                lines += "Skipped ${call.name}: it is not a self-update tool."
                return@forEach
            }
            val result = runner.runTool(call)
            if (!result.ok && result.message.contains("denied", ignoreCase = true)) denied = true
            lines += if (result.ok) result.message else "Not applied: ${result.message}"
        }
        runner.finish(if (denied) "You said no to one step." else null)
        return SelfUpdateOutcome.Applied(lines)
    }
}
