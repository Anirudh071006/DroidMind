
package com.droidmind.assistant.domain.repository

import com.droidmind.assistant.agent.model.AgentAiResponse
import com.droidmind.assistant.agent.model.AgentToolResult

/**
 * Represents an isolated AI interaction that can contain
 * multiple rounds of function calls and function results.
 *
 * The implementation must preserve provider-specific
 * conversation metadata internally.
 *
 * This contract never executes Android tools directly.
 */
interface AgentAiSession {

    /**
     * Sends the initial user prompt.
     *
     * A session is intended for one user request and its
     * subsequent function-calling rounds.
     */
    suspend fun sendPrompt(

        prompt: String

    ): AgentAiResponse

    /**
     * Submits outcomes for the currently pending tool batch.
     *
     * Requirements:
     *
     * 1. The batch ID must match the pending batch.
     * 2. Every proposal must have exactly one result.
     * 3. Result call IDs and tool names must match.
     * 4. Rejected proposals must have BLOCKED results.
     * 5. A consumed batch must not be submitted again.
     *
     * Invalid submissions must be rejected before making
     * another provider request.
     *
     * The implementation must preserve provider call
     * identifiers, original content and required metadata.
     */
    suspend fun submitToolResults(

        batchId: String,

        results: List<AgentToolResult>

    ): AgentAiResponse
}
