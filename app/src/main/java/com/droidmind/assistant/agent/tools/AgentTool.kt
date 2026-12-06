
package com.droidmind.assistant.agent.tools

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolDefinition
import com.droidmind.assistant.agent.model.AgentToolResult

// ============================================
// COMMON AGENT TOOL CONTRACT
// ============================================

interface AgentTool {

    // Tool metadata and requirements

    val definition: AgentToolDefinition

    /**
     * Executes a validated and authorized tool call.
     *
     * The executor must verify tool arguments,
     * permissions and required user confirmation
     * before invoking this function.
     */

    suspend fun execute(

        call: AgentToolCall

    ): AgentToolResult
}
