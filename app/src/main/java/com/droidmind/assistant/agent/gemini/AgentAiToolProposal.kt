
package com.droidmind.assistant.agent.model

import java.util.UUID

sealed interface AgentAiToolProposal {

    val id: String

    val toolName: String

    // ========================================
    // SCHEMA-VALIDATED TOOL PROPOSAL
    // ========================================

    data class Accepted(

        val call: AgentToolCall

    ) : AgentAiToolProposal {

        override val id: String
            get() = call.id

        override val toolName: String
            get() = call.toolName
    }

    // ========================================
    // INVALID OR UNSUPPORTED TOOL PROPOSAL
    // ========================================

    data class Rejected(

        override val toolName: String,

        val errors: List<String>,

        override val id: String =
            UUID.randomUUID().toString()

    ) : AgentAiToolProposal {

        init {

            require(id.isNotBlank()) {
                "Proposal ID cannot be blank."
            }

            require(
                errors.isNotEmpty() &&
                        errors.all { it.isNotBlank() }
            ) {
                "Rejected proposal must contain validation errors."
            }
        }
    }
}
