
package com.droidmind.assistant.agent.model

import kotlinx.serialization.json.JsonObject

// ============================================
// TOOL EXECUTION STATUS
// ============================================

enum class AgentToolStatus {

    COMPLETED,

    HANDED_OFF,

    FAILED,

    BLOCKED,

    CANCELLED
}

// ============================================
// TOOL EXECUTION RESULT
// ============================================

data class AgentToolResult(

    val callId: String,

    val toolName: String,

    val status: AgentToolStatus,

    val message: String,

    val data: JsonObject =
        JsonObject(emptyMap())

) {

    val isSuccessful: Boolean

        get() =
            status == AgentToolStatus.COMPLETED ||
                    status == AgentToolStatus.HANDED_OFF
}
