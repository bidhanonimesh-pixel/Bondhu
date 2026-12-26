package com.bondhu.agent.agent

import android.content.Context
import com.bondhu.agent.data.SettingsRepository
import com.bondhu.agent.data.provider.ToolCallData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import org.json.JSONObject

enum class StepStatus { WAITING_CONFIRM, RUNNING, OK, FAILED, DENIED }

data class AgentStep(
    val index: Int,
    val tool: String,
    val argumentsPreview: String,
    val status: StepStatus,
    val result: String = ""
)

data class PendingConfirmation(
    val tool: String,
    val tier: ToolTier,
    val argumentsPreview: String
)

data class AgentRunState(
    val active: Boolean = false,
    val narration: String = "",
    val steps: List<AgentStep> = emptyList(),
    val pending: PendingConfirmation? = null,
    val failure: String? = null,
    val finished: Boolean = false
)

private data class ConfirmationAnswer(val approved: Boolean, val remember: Boolean)

/**
 * Runs tool calls. Sensitive and destructive tools stop here until the user says yes,
 * unless the user already trusted that tool in Safety settings.
 */
class AgentRunner(
    context: Context,
    private val settings: SettingsRepository,
    private val registry: ToolRegistry
) {

    private val _state = MutableStateFlow(AgentRunState())
    val state: StateFlow<AgentRunState> = _state.asStateFlow()

    private var confirmation: CompletableDeferred<ConfirmationAnswer>? = null
    private var counter = 0
    private val maxSteps = 12

    fun startRun(narration: String) {
        counter = 0
        _state.value = AgentRunState(active = true, narration = narration)
    }

    fun narrate(text: String) {
        _state.update { it.copy(narration = text) }
    }

    fun finish(failure: String? = null) {
        confirmation?.cancel()
        confirmation = null
        _state.update {
            it.copy(active = false, finished = true, failure = failure, pending = null)
        }
    }

    fun stop() {
        confirmation?.complete(ConfirmationAnswer(false, false))
        confirmation = null
        _state.update { it.copy(active = false, pending = null) }
    }

    fun clear() {
        _state.value = AgentRunState()
    }

    fun answerConfirmation(approved: Boolean, remember: Boolean) {
        val pending = _state.value.pending ?: return
        _state.update { it.copy(pending = null) }
        confirmation?.complete(ConfirmationAnswer(approved, remember && approved))
        confirmation = null
        if (!approved) {
            _state.update { state ->
                state.copy(
                    steps = state.steps.map {
                        if (it.status == StepStatus.WAITING_CONFIRM) it.copy(status = StepStatus.DENIED, result = "You said no.")
                        else it
                    }
                )
            }
        }
        if (pending.tool.isNotBlank() && approved) {
            _state.update { it.copy(narration = "You approved ${pending.tool}.") }
        }
    }

    suspend fun runTool(call: ToolCallData): ToolResult {
        val definition = registry.find(call.name)
            ?: return ToolResult(false, "There is no tool named ${call.name}.")

        if (counter >= maxSteps) {
            return ToolResult(false, "The step limit of $maxSteps is reached. Stop here and tell the user what is left.")
        }
        counter++

        val currentSettings = settings.settings.first()
        if (!currentSettings.toolsEnabled) {
            return ToolResult(false, "Tools are switched off in Safety settings, so nothing was done.")
        }

        val arguments = call.arguments.ifBlank { "{}" }
        val preview = call.arguments.take(300)
        val needsConfirmation = definition.tier != ToolTier.SAFE &&
            !currentSettings.trustedTools.contains(definition.name)

        val stepIndex = _state.value.steps.size
        _state.update {
            it.copy(
                steps = it.steps + AgentStep(
                    index = stepIndex,
                    tool = definition.name,
                    argumentsPreview = preview,
                    status = if (needsConfirmation) StepStatus.WAITING_CONFIRM else StepStatus.RUNNING
                )
            )
        }

        if (needsConfirmation) {
            val answer = awaitConfirmation(definition, preview)
            if (!answer.approved) {
                return ToolResult(
                    false,
                    "The user denied this action. Do not repeat it. Ask the user what to do instead."
                )
            }
            if (answer.remember) {
                settings.setToolTrusted(definition.name, true)
            }
            _state.update { state ->
                state.copy(
                    steps = state.steps.map {
                        if (it.index == stepIndex) it.copy(status = StepStatus.RUNNING) else it
                    }
                )
            }
        }

        val parsed = runCatching { JSONObject(arguments) }.getOrElse {
            val message = "The tool arguments were not valid JSON: ${it.message}"
            updateStep(stepIndex, StepStatus.FAILED, message)
            return ToolResult(false, message)
        }

        val result = try {
            definition.executor(parsed)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            ToolResult(false, "The tool failed: ${e.message ?: e.javaClass.simpleName}")
        }

        updateStep(
            stepIndex,
            if (result.ok) StepStatus.OK else StepStatus.FAILED,
            result.message
        )
        return result
    }

    private fun updateStep(index: Int, status: StepStatus, message: String) {
        _state.update { state ->
            state.copy(
                steps = state.steps.map {
                    if (it.index == index) it.copy(status = status, result = message) else it
                }
            )
        }
    }

    private suspend fun awaitConfirmation(
        definition: ToolDefinition,
        preview: String
    ): ConfirmationAnswer {
        val deferred = CompletableDeferred<ConfirmationAnswer>()
        confirmation = deferred
        _state.update {
            it.copy(
                pending = PendingConfirmation(
                    tool = definition.name,
                    tier = definition.tier,
                    argumentsPreview = preview
                )
            )
        }
        return deferred.await()
    }
}
