package com.droidmind.assistant.agent.orchestrator

import com.droidmind.assistant.agent.executor.AgentToolExecutor
import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.planner.*
import com.droidmind.assistant.agent.tools.AgentToolRegistry
import com.droidmind.assistant.domain.model.ChatMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonObject
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

/** Executes one approved step at a time; never automatically retries native actions. */
@Singleton
class DefaultAgentOrchestrator @Inject constructor(
    private val planner: AgentTaskPlanner,
    private val registry: AgentToolRegistry,
    private val executor: AgentToolExecutor
) : AgentOrchestrator {
    private val owner = Any()

    override suspend fun start(prompt: String, history: List<ChatMessage>): AgentRunResult {
        val planned = try {
            planner.plan(prompt, history)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return AgentRunResult.Routed(AgentPlanningResult.Failure(
                AgentAiFailureReason.UNKNOWN, "Unable to prepare the task."
            ))
        }
        if (planned !is AgentPlanningResult.Ready) return AgentRunResult.Routed(planned)
        return advance(ExecutionCursor(planned.plan), approved = false)
    }

    override suspend fun respond(
        pending: AgentRunResult.AwaitingConfirmation,
        approvalId: String,
        approved: Boolean
    ): AgentRunResult {
        if (pending.owner !== owner || pending.approval.id != approvalId || !pending.consume()) {
            return AgentRunResult.Ignored("This approval is no longer valid.")
        }
        val cursor = pending.cursor
        if (!approved || pending.expired()) {
            return stop(cursor, AgentRunStatus.CANCELLED,
                if (approved) "Approval expired. No further actions were executed."
                else "Action declined. No further actions were executed.", AgentToolStatus.CANCELLED)
        }
        // Bind approval to exact step and argument values (not just a tool name).
        val step = cursor.plan.steps[cursor.index]
        if (step.call.toolName != pending.approval.toolName ||
            step.call.arguments != pending.approval.arguments || step.risk != pending.approval.risk) {
            return stop(cursor, AgentRunStatus.BLOCKED, "The proposed action changed.")
        }
        return advance(cursor, approved = true)
    }

    private suspend fun advance(initial: ExecutionCursor, approved: Boolean): AgentRunResult {
        var cursor = initial
        var permit = approved
        while (true) {
            currentCoroutineContext().ensureActive()
            val plan = cursor.plan
            val cloud = plan.source is AgentPlanSource.Gemini
            if (cursor.index == 0) {
                if (plan.steps.size !in 1..MAX_BATCH_SIZE) {
                    return stop(cursor, AgentRunStatus.BLOCKED, "Invalid batch size.")
                }
                // Validate the entire batch before any step is performed.
                for (step in plan.steps) {
                    safeRejection(step)?.let { return stop(cursor, AgentRunStatus.BLOCKED, it) }
                }
            }
            if (cursor.index < plan.steps.size) {
                val step = plan.steps[cursor.index]
                safeRejection(step)?.let { return stop(cursor, AgentRunStatus.BLOCKED, it) }
                // Each cloud step needs consent, including read-only results sent to Gemini.
                val needsApproval = step.requiresConfirmation || cloud
                if (needsApproval && !permit) {
                    val preview = AgentApprovalPreview(
                        id = approvalId(), userPrompt = plan.userPrompt,
                        toolName = step.call.toolName,
                        arguments = JsonObject(Collections.unmodifiableMap(step.call.arguments.toMap())),
                        risk = step.risk, round = cursor.round, stepNumber = cursor.index + 1,
                        batchSize = plan.steps.size, sharesResultWithGemini = cloud
                    )
                    return AgentRunResult.AwaitingConfirmation(preview, cursor.allResults, cursor, owner)
                }
                val result = executor.execute(step, approved = permit)
                permit = false // Never reuse consent for another step or batch.
                cursor = cursor.copy(index = cursor.index + 1,
                    allResults = cursor.allResults + result, batchResults = cursor.batchResults + result)
                if (result.status != AgentToolStatus.COMPLETED && result.status != AgentToolStatus.HANDED_OFF) {
                    val status = when (result.status) {
                        AgentToolStatus.BLOCKED -> AgentRunStatus.BLOCKED
                        AgentToolStatus.CANCELLED -> AgentRunStatus.CANCELLED
                        else -> AgentRunStatus.FAILED
                    }
                    return stop(cursor, status, "A tool did not complete. Remaining actions were stopped.")
                }
                continue
            }
            val source = plan.source
            if (source !is AgentPlanSource.Gemini) return success(cursor)
            // Do not submit cancelled or failed batches. Submit successful outcomes exactly once.
            if (!source.batch.hasMatchingResults(cursor.batchResults)) {
                return stop(cursor, AgentRunStatus.FAILED, "Unable to correlate tool results.")
            }
            val response = try {
                source.session.submitToolResults(source.batch.batchId, cursor.batchResults)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return stop(cursor, AgentRunStatus.FAILED, "AI continuation failed. Completed actions will not be retried.")
            }
            when (response) {
                is AgentAiResponse.Text -> return success(cursor, response.content)
                is AgentAiResponse.Failure -> return stop(cursor, AgentRunStatus.FAILED,
                    "AI continuation failed. Completed actions will not be retried.")
                is AgentAiResponse.ToolCalls -> {
                    if (cursor.round >= MAX_ROUNDS) return stop(cursor, AgentRunStatus.BLOCKED, "Maximum tool rounds reached.")
                    val next = prepareNext(plan.userPrompt, AgentPlanSource.Gemini(source.session, response), cursor.seenCallIds)
                        ?: return stop(cursor, AgentRunStatus.BLOCKED, "The AI proposed an invalid continuation batch.")
                    cursor = ExecutionCursor(next, cursor.round + 1, allResults = cursor.allResults,
                        seenCallIds = cursor.seenCallIds + next.steps.map { it.call.id })
                }
            }
        }
    }

    private fun prepareNext(prompt: String, source: AgentPlanSource.Gemini, seen: Set<String>): AgentExecutionPlan? {
        val batch = source.batch
        val calls = batch.acceptedCalls
        if (batch.hasRejectedCalls || batch.batchId.isBlank() || calls.size !in 1..MAX_BATCH_SIZE ||
            calls.any { it.id.isBlank() || it.id in seen || it.toolName.isBlank() } ||
            calls.map { it.id }.distinct().size != calls.size) return null
        val steps = calls.map { call ->
            val definition = registry.getDefinition(call.toolName) ?: return null
            if (definition.risk != AgentToolRisk.READ_ONLY && !definition.requiresConfirmation) return null
            val step = PlannedAgentStep(call, definition.risk, definition.requiresConfirmation)
            if (safeRejection(step) != null) return null
            step
        }
        return AgentExecutionPlan(prompt, source, steps)
    }

    private fun safeRejection(step: PlannedAgentStep): String? = try {
        executor.rejection(step)
    } catch (_: Exception) {
        "Unable to validate the requested action."
    }

    private fun success(cursor: ExecutionCursor, reply: String? = null): AgentRunResult.Finished {
        val handedOff = cursor.allResults.any { it.status == AgentToolStatus.HANDED_OFF }
        return AgentRunResult.Finished(
            if (handedOff) AgentRunStatus.HANDED_OFF else AgentRunStatus.COMPLETED,
            cursor.allResults,
            if (handedOff) "Requested action handed off to Android. External completion is not verified."
            else "All tool steps completed.", reply
        )
    }

    private fun stop(cursor: ExecutionCursor, status: AgentRunStatus, message: String,
                     skippedStatus: AgentToolStatus = AgentToolStatus.BLOCKED): AgentRunResult.Finished {
        val skipped = cursor.plan.steps.drop(cursor.index).map { step ->
            AgentToolResult(callId = step.call.id, toolName = step.call.toolName,
                status = skippedStatus, message = "Action not executed.")
        }
        val previousSuccess = cursor.allResults.any {
            it.status == AgentToolStatus.COMPLETED || it.status == AgentToolStatus.HANDED_OFF
        }
        return AgentRunResult.Finished(if (previousSuccess) AgentRunStatus.PARTIAL else status,
            cursor.allResults + skipped, message)
    }

    private companion object {
        const val MAX_ROUNDS = 4
        const val MAX_BATCH_SIZE = 8
    }
}
