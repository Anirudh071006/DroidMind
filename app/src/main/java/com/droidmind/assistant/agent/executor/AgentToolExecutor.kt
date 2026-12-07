package com.droidmind.assistant.agent.executor

import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.agent.model.AgentToolStatus
import com.droidmind.assistant.agent.planner.PlannedAgentStep
import com.droidmind.assistant.agent.tools.AgentToolRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AgentMainDispatcher

/** Internal execution boundary. No public raw-tool execution method. */
class AgentToolExecutor @Inject constructor(
    private val registry: AgentToolRegistry,
    private val guard: AgentExecutionGuard,
    @AgentMainDispatcher private val dispatcher: CoroutineDispatcher
) {
    internal fun rejection(step: PlannedAgentStep): String? = guard.rejection(step)

    internal suspend fun execute(step: PlannedAgentStep, approved: Boolean): AgentToolResult {
        val call = step.call
        fun result(status: AgentToolStatus, message: String) =
            AgentToolResult(callId = call.id, toolName = call.toolName, status = status, message = message)
        if (step.requiresConfirmation && !approved) {
            return result(AgentToolStatus.BLOCKED, "Explicit confirmation is required.")
        }
        return try {
            withTimeoutOrNull(15_000L) {
                withContext(dispatcher) {
                    guard.rejection(step)?.let { return@withContext result(AgentToolStatus.BLOCKED, it) }
                    val tool = registry.getTool(call.toolName)
                        ?: return@withContext result(AgentToolStatus.BLOCKED, "Tool unavailable.")
                    val actual = tool.execute(call)
                    if (actual.callId != call.id || actual.toolName != call.toolName) {
                        result(AgentToolStatus.FAILED, "Tool returned an invalid result. Action outcome is uncertain.")
                    } else actual
                }
            } ?: result(AgentToolStatus.FAILED, "Tool timed out. Action outcome may be uncertain; do not automatically retry.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SecurityException) {
            result(AgentToolStatus.BLOCKED, "Android denied access to the requested action.")
        } catch (_: Exception) {
            result(AgentToolStatus.FAILED, "Tool execution failed. Action outcome may be uncertain.")
        }
    }
}
