package com.droidmind.assistant.agent.planner

import com.droidmind.assistant.agent.model.AgentAiResponse
import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.domain.repository.AgentAiSession
import java.util.Collections
import java.util.UUID

/** Metadata for a proposed step, not a grant of authorization. */
data class PlannedAgentStep internal constructor(
    val call: AgentToolCall,
    val risk: AgentToolRisk,
    val requiresConfirmation: Boolean
)

/** Retains the exact session/batch for future tool result correlation. */
sealed interface AgentPlanSource {
    object Offline : AgentPlanSource
    class Gemini internal constructor(
        val session: AgentAiSession,
        val batch: AgentAiResponse.ToolCalls
    ) : AgentPlanSource
}

/** In-memory plan of one batch only. Never persist the live session. */
class AgentExecutionPlan internal constructor(
    val userPrompt: String,
    val source: AgentPlanSource,
    steps: List<PlannedAgentStep>
) {
    val id: String = UUID.randomUUID().toString()
    val steps: List<PlannedAgentStep> = Collections.unmodifiableList(steps.toList())
    val requiresConfirmation: Boolean get() = steps.any { it.requiresConfirmation }
    val totalSteps: Int get() = steps.size

    init {
        require(userPrompt.isNotBlank())
        require(this.steps.isNotEmpty())
        require(this.steps.all { it.call.id.isNotBlank() && it.call.toolName.isNotBlank() })
        require(this.steps.map { it.call.id }.distinct().size == this.steps.size)
        require(this.steps.all { it.risk == AgentToolRisk.READ_ONLY || it.requiresConfirmation })
        when (source) {
            AgentPlanSource.Offline -> require(this.steps.size == 1)
            is AgentPlanSource.Gemini -> {
                require(source.batch.batchId.isNotBlank())
                require(!source.batch.hasRejectedCalls)
                require(source.batch.acceptedCalls == this.steps.map { it.call })
            }
        }
    }
}
