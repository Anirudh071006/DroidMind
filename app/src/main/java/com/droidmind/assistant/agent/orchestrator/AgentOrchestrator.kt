package com.droidmind.assistant.agent.orchestrator

import com.droidmind.assistant.domain.model.ChatMessage

interface AgentOrchestrator {
    suspend fun start(prompt: String, history: List<ChatMessage> = emptyList()): AgentRunResult
    /** Call only from a real user approval/denial event. Never from model text. */
    suspend fun respond(
        pending: AgentRunResult.AwaitingConfirmation,
        approvalId: String,
        approved: Boolean
    ): AgentRunResult
}
