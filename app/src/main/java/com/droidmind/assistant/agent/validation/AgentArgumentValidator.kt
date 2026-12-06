
package com.droidmind.assistant.agent.validation

import com.droidmind.assistant.agent.model.AgentParameterType
import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolDefinition

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.doubleOrNull

class AgentArgumentValidator {

    fun validate(
        definition: AgentToolDefinition,
        call: AgentToolCall
    ): AgentValidationResult {

        val errors = mutableListOf<String>()

        // Verify tool name

        if (call.toolName != definition.name) {

            return AgentValidationResult.failure(
                "Tool name does not match its definition."
            )
        }

        val parameters =
            definition.parameters.associateBy {
                it.name
            }

        // Reject unknown arguments

        call.arguments.keys.forEach { argumentName ->

            if (argumentName !in parameters) {

                errors.add(
                    "Unknown argument: $argumentName"
                )
            }
        }

        // Validate declared parameters

        definition.parameters.forEach { parameter ->

            val value =
                call.arguments[parameter.name]

            when {

                value == null -> {

                    if (parameter.required) {

                        errors.add(
                            "Missing required argument: " +
                                    parameter.name
                        )
                    }
                }

                value == JsonNull -> {

                    errors.add(
                        "Argument '${parameter.name}' " +
                                "cannot be null."
                    )
                }

                !matchesType(value, parameter.type) -> {

                    errors.add(
                        "Invalid type for argument " +
                                "'${parameter.name}'. " +
                                "Expected ${parameter.type.name}."
                    )
                }
            }
        }

        return AgentValidationResult(
            errors = errors.toList()
        )
    }

    // Strict JSON type validation

    private fun matchesType(
        value: JsonElement,
        expectedType: AgentParameterType
    ): Boolean {

        val primitive =
            value as? JsonPrimitive
                ?: return false

        if (primitive == JsonNull) {
            return false
        }

        return when (expectedType) {

            AgentParameterType.STRING -> {

                primitive.isString
            }

            AgentParameterType.INTEGER -> {

                !primitive.isString &&
                        INTEGER_PATTERN.matches(
                            primitive.content
                        ) &&
                        primitive.intOrNull != null
            }

            AgentParameterType.NUMBER -> {

                !primitive.isString &&
                        NUMBER_PATTERN.matches(
                            primitive.content
                        ) &&
                        primitive.doubleOrNull
                            ?.isFinite() == true
            }

            AgentParameterType.BOOLEAN -> {

                !primitive.isString &&
                        (
                                primitive.content == "true" ||
                                        primitive.content == "false"
                                )
            }
        }
    }

    private companion object {

        val INTEGER_PATTERN =
            Regex("-?(0|[1-9][0-9]*)")

        val NUMBER_PATTERN =
            Regex(
                "-?(0|[1-9][0-9]*)" +
                        "(\\.[0-9]+)?" +
                        "([eE][+-]?[0-9]+)?"
            )
    }
}
