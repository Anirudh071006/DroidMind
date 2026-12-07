package com.droidmind.assistant.agent.planner

import com.droidmind.assistant.agent.model.AgentAiFailureReason

sealed interface AgentPlanningResult {
    data class Ready(val plan: AgentExecutionPlan) : AgentPlanningResult
    data class Chat(val prompt: String) : AgentPlanningResult
    data class Reply(val text: String) : AgentPlanningResult
    data class Clarification(val question: String) : AgentPlanningResult
    data class Invalid(val message: String) : AgentPlanningResult
    data class Blocked(val message: String) : AgentPlanningResult
    data class Failure(
        val reason: AgentAiFailureReason,
        val message: String,
        val retryable: Boolean = false
    ) : AgentPlanningResult
}
