
package com.droidmind.assistant.agent.validation

data class AgentValidationResult(
    val errors: List<String> = emptyList()
) {

    val isValid: Boolean
        get() = errors.isEmpty()

    companion object {

        fun success(): AgentValidationResult {
            return AgentValidationResult()
        }

        fun failure(
            message: String
        ): AgentValidationResult {

            return AgentValidationResult(
                errors = listOf(message)
            )
        }
    }
}
