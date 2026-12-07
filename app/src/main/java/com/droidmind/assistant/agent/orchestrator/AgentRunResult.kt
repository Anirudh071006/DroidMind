package com.droidmind.assistant.agent.orchestrator

import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.planner.AgentExecutionPlan
import com.droidmind.assistant.agent.planner.AgentPlanningResult
import kotlinx.serialization.json.JsonObject
import java.util.Collections
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** UI-facing snapshot, not an executable capability. Display every argument before approval. */
data class AgentApprovalPreview internal constructor(
    val id: String,
    val userPrompt: String,
    val toolName: String,
    val arguments: JsonObject,
    val risk: AgentToolRisk,
    val round: Int,
    val stepNumber: Int,
    val batchSize: Int,
    val sharesResultWithGemini: Boolean
)

enum class AgentRunStatus { COMPLETED, HANDED_OFF, PARTIAL, BLOCKED, FAILED, CANCELLED }

sealed interface AgentRunResult {
    /** Chat/Reply/Clarification/Invalid/Blocked/Failure, never Ready. */
    data class Routed(val result: AgentPlanningResult) : AgentRunResult
    class AwaitingConfirmation internal constructor(
        val approval: AgentApprovalPreview,
        previousResults: List<AgentToolResult>,
        internal val cursor: ExecutionCursor,
        internal val owner: Any,
        internal val createdNanos: Long = System.nanoTime()
    ) : AgentRunResult {
        val previousResults: List<AgentToolResult> = immutable(previousResults)
        private val consumed = AtomicBoolean(false)
        internal fun consume(): Boolean = consumed.compareAndSet(false, true)
        internal fun expired(): Boolean = System.nanoTime() - createdNanos >= 300_000_000_000L
    }
    class Finished internal constructor(
        val status: AgentRunStatus,
        results: List<AgentToolResult>,
        val message: String,
        /** Optional model-generated wording; actual tool outcomes remain authoritative. */
        val aiReply: String? = null
    ) : AgentRunResult {
        val results: List<AgentToolResult> = immutable(results)
    }
    /** A stale, duplicate or mismatched approval. Does not change the active run. */
    data class Ignored(val message: String) : AgentRunResult
}

internal fun <T> immutable(values: List<T>): List<T> = Collections.unmodifiableList(values.toList())

/** Private run state passed between approval boundaries; not stored in a singleton map. */
internal data class ExecutionCursor(
    val plan: AgentExecutionPlan,
    val round: Int = 1,
    val index: Int = 0,
    val allResults: List<AgentToolResult> = emptyList(),
    val batchResults: List<AgentToolResult> = emptyList(),
    val seenCallIds: Set<String> = plan.steps.map { it.call.id }.toSet()
)

internal fun approvalId(): String = UUID.randomUUID().toString()
