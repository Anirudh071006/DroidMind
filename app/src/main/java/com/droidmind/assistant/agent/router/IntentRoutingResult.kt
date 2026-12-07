
package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.AgentToolCall

/**
 * Represents the routing decision for a user request.
 *
 * Routing only determines how a request should be processed.
 * It never executes or authorizes a native action.
 */
sealed interface IntentRoutingResult {

    // ========================================
    // OFFLINE NATIVE TOOL PROPOSAL
    // ========================================

    data class Offline(

        val call: AgentToolCall

    ) : IntentRoutingResult {

        init {

            require(call.id.isNotBlank()) {
                "Tool call ID cannot be blank."
            }

            require(call.toolName.isNotBlank()) {
                "Tool name cannot be blank."
            }
        }
    }

    // ========================================
    // GEMINI AGENT ROUTE
    // ========================================

    data class Agent(

        val prompt: String

    ) : IntentRoutingResult {

        init {

            require(prompt.isNotBlank()) {
                "Agent prompt cannot be blank."
            }
        }
    }

    // ========================================
    // NORMAL CHATBOT ROUTE
    // ========================================

    data class Chat(

        val prompt: String

    ) : IntentRoutingResult {

        init {

            require(prompt.isNotBlank()) {
                "Chat prompt cannot be blank."
            }
        }
    }

    // ========================================
    // MISSING OR AMBIGUOUS INFORMATION
    // ========================================

    data class Clarification(

        val question: String

    ) : IntentRoutingResult {

        init {

            require(question.isNotBlank()) {
                "Clarification question cannot be blank."
            }
        }
    }

    // ========================================
    // INVALID USER INPUT
    // ========================================

    data class Invalid(

        val message: String

    ) : IntentRoutingResult {

        init {

            require(message.isNotBlank()) {
                "Validation message cannot be blank."
            }
        }
    }
}
