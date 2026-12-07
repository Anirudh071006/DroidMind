
package com.droidmind.assistant.agent.model

import java.util.UUID

// ============================================
// AGENT AI FAILURE REASONS
// ============================================

enum class AgentAiFailureReason {

    INVALID_REQUEST,

    AUTHENTICATION,

    RATE_LIMITED,

    SERVICE_UNAVAILABLE,

    NETWORK,

    EMPTY_RESPONSE,

    PROTOCOL_ERROR,

    UNKNOWN
}

// ============================================
// AGENT AI RESPONSE
// ============================================

sealed interface AgentAiResponse {

    // ========================================
    // NORMAL TEXT RESPONSE
    // ========================================

    data class Text(

        val content: String

    ) : AgentAiResponse {

        init {

            require(content.isNotBlank()) {
                "AI text response cannot be blank."
            }
        }
    }

    // ========================================
    // STRUCTURED TOOL CALL RESPONSE
    // ========================================

    data class ToolCalls(

        val proposals: List<AgentAiToolProposal>,

        val intermediateText: String? = null,

        val batchId: String =
            UUID.randomUUID().toString()

    ) : AgentAiResponse {

        init {

            require(batchId.isNotBlank()) {
                "Tool call batch ID cannot be blank."
            }

            require(proposals.isNotEmpty()) {
                "Tool call batch cannot be empty."
            }

            require(
                proposals.all { it.id.isNotBlank() }
            ) {
                "Proposal IDs cannot be blank."
            }

            require(
                proposals.map { it.id }
                    .distinct().size == proposals.size
            ) {
                "Duplicate proposal IDs are not allowed."
            }
        }

        // ====================================
        // ACCEPTED TOOL CALLS
        // ====================================

        val acceptedCalls: List<AgentToolCall>
            get() = proposals
                .filterIsInstance<
                        AgentAiToolProposal.Accepted
                        >()
                .map { it.call }

        // ====================================
        // REJECTED TOOL PROPOSALS
        // ====================================

        val rejectedProposals:
                List<AgentAiToolProposal.Rejected>
            get() = proposals
                .filterIsInstance<
                        AgentAiToolProposal.Rejected
                        >()

        val totalCalls: Int
            get() = proposals.size

        val hasAcceptedCalls: Boolean
            get() = acceptedCalls.isNotEmpty()

        val hasRejectedCalls: Boolean
            get() = rejectedProposals.isNotEmpty()

        // ====================================
        // RESULT CORRELATION VALIDATION
        // ====================================

        fun hasMatchingResults(
            results: List<AgentToolResult>
        ): Boolean {

            // Require one result for every proposal

            if (results.size != proposals.size) {
                return false
            }

            val resultsById =
                results.associateBy { it.callId }

            // Reject duplicate result IDs

            if (resultsById.size != results.size) {
                return false
            }

            return proposals.all { proposal ->

                val result =
                    resultsById[proposal.id]
                        ?: return@all false

                // Verify result belongs to correct tool

                if (result.toolName != proposal.toolName) {

                    return@all false
                }

                // Rejected proposals must remain blocked

                when (proposal) {

                    is AgentAiToolProposal.Accepted -> {

                        true
                    }

                    is AgentAiToolProposal.Rejected -> {

                        result.status ==
                                AgentToolStatus.BLOCKED
                    }
                }
            }
        }
    }

    // ========================================
    // ERROR RESPONSE
    // ========================================

    data class Failure(

        val reason: AgentAiFailureReason,

        val message: String,

        val retryable: Boolean = false

    ) : AgentAiResponse {

        init {

            require(message.isNotBlank()) {
                "AI failure message cannot be blank."
            }
        }
    }
}
