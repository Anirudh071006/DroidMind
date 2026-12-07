
package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.AgentToolCall
import com.google.firebase.ai.type.FunctionCallPart

sealed interface GeminiFunctionParseResult {

    // Preserve original Gemini function call
    val source: FunctionCallPart

    // Successfully parsed and schema-validated call
    data class Accepted(

        override val source: FunctionCallPart,

        val call: AgentToolCall

    ) : GeminiFunctionParseResult

    // Invalid or unsupported function call
    data class Rejected(

        override val source: FunctionCallPart,

        val errors: List<String>

    ) : GeminiFunctionParseResult
}
