package com.droidmind.assistant.agent.planner

import com.droidmind.assistant.domain.model.ChatMessage

/** Plans one batch. Does not execute tools or submit tool results. */
interface AgentTaskPlanner {
    suspend fun plan(
        prompt: String,
        history: List<ChatMessage> = emptyList()
    ): AgentPlanningResult
}
