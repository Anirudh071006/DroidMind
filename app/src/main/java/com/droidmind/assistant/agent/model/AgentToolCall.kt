
package com.droidmind.assistant.agent.model

import kotlinx.serialization.json.JsonObject
import java.util.UUID

// ============================================
// STRUCTURED AGENT TOOL CALL
// ============================================

data class AgentToolCall(

    val id: String =
        UUID.randomUUID().toString(),

    val toolName: String,

    val arguments: JsonObject =
        JsonObject(emptyMap())
)
