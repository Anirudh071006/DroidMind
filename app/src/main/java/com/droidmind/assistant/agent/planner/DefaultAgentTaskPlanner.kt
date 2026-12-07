package com.droidmind.assistant.agent.planner

import com.droidmind.assistant.agent.model.AgentAiFailureReason
import com.droidmind.assistant.agent.model.AgentAiResponse
import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.router.IntentRouter
import com.droidmind.assistant.agent.router.IntentRoutingResult
import com.droidmind.assistant.agent.tools.AgentToolRegistry
import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.repository.AgentAiRepository
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/** Stateless planner. Every cloud request gets its own session. */
@Singleton
class DefaultAgentTaskPlanner @Inject constructor(
    private val router: IntentRouter,
    private val registry: AgentToolRegistry,
    private val repository: AgentAiRepository
) : AgentTaskPlanner {

    override suspend fun plan(
        prompt: String,
        history: List<ChatMessage>
    ): AgentPlanningResult {
        return when (val route = router.route(prompt)) {
            is IntentRoutingResult.Offline -> prepareBatch(
                prompt, AgentPlanSource.Offline, listOf(route.call)
            )
            is IntentRoutingResult.Agent -> planWithGemini(route.prompt, history)
            is IntentRoutingResult.Chat -> AgentPlanningResult.Chat(route.prompt)
            is IntentRoutingResult.Clarification -> AgentPlanningResult.Clarification(route.question)
            is IntentRoutingResult.Invalid -> AgentPlanningResult.Invalid(route.message)
        }
    }

    private suspend fun planWithGemini(
        prompt: String,
        history: List<ChatMessage>
    ): AgentPlanningResult {
        return try {
            val session = repository.createSession(history.toList())
            when (val response = session.sendPrompt(prompt)) {
                is AgentAiResponse.Text -> AgentPlanningResult.Reply(response.content)
                is AgentAiResponse.Failure -> AgentPlanningResult.Failure(
                    response.reason, response.message, response.retryable
                )
                is AgentAiResponse.ToolCalls -> {
                    // Fail closed: no partial execution of a rejected batch.
                    if (response.hasRejectedCalls || response.batchId.isBlank()) {
                        AgentPlanningResult.Blocked("The AI proposed an invalid tool batch. No action was authorized.")
                    } else {
                        prepareBatch(
                            prompt,
                            AgentPlanSource.Gemini(session, response),
                            response.acceptedCalls
                        )
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // Do not expose raw SDK exceptions or credentials.
            AgentPlanningResult.Failure(
                AgentAiFailureReason.UNKNOWN,
                "Unable to prepare the AI task plan."
            )
        }
    }

    private fun prepareBatch(
        prompt: String,
        source: AgentPlanSource,
        calls: List<AgentToolCall>
    ): AgentPlanningResult {
        if (calls.isEmpty() || calls.size > MAX_BATCH_SIZE ||
            calls.any { it.id.isBlank() || it.toolName.isBlank() } ||
            calls.map { it.id }.distinct().size != calls.size
        ) {
            return AgentPlanningResult.Blocked("The proposed action batch is invalid.")
        }

        val steps = ArrayList<PlannedAgentStep>(calls.size)
        for (call in calls) {
            val definition = registry.getDefinition(call.toolName)
                ?: return AgentPlanningResult.Blocked("A requested tool is unavailable.")
            if (!registry.validateCall(call).isValid) {
                return AgentPlanningResult.Blocked("A proposed tool has invalid arguments.")
            }
            if (definition.risk != AgentToolRisk.READ_ONLY && !definition.requiresConfirmation) {
                return AgentPlanningResult.Blocked("A requested tool has incompatible safety metadata.")
            }
            steps.add(PlannedAgentStep(call, definition.risk, definition.requiresConfirmation))
        }
        // This is an ordered proposal, not proof of semantic correctness or consent.
        return AgentPlanningResult.Ready(AgentExecutionPlan(prompt, source, steps))
    }

    private companion object {
        const val MAX_BATCH_SIZE = 8
    }
}
