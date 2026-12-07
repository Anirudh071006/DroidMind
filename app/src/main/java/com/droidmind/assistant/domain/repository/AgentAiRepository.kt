
package com.droidmind.assistant.domain.repository

import com.droidmind.assistant.domain.model.ChatMessage

/**
 * Provider-independent entry point for agentic AI.
 *
 * Unlike AiRepository, this repository supports
 * structured function-calling interactions through
 * isolated AgentAiSession instances.
 */
interface AgentAiRepository {

    /**
     * Creates a new isolated agent session.
     *
     * Conversation history supplies optional context
     * from previous messages.
     *
     * Creating a session must not execute any tool
     * or initiate an AI network request.
     */
    fun createSession(

        history: List<ChatMessage> = emptyList()

    ): AgentAiSession
}
