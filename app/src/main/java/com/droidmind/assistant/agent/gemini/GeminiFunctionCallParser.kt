
package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.AgentParameterType
import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolDefinition
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import com.google.firebase.ai.type.FunctionCallPart

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

import javax.inject.Inject

class GeminiFunctionCallParser @Inject constructor(

    private val registry: AgentToolRegistry

) {

    // ========================================
    // PARSE SINGLE GEMINI FUNCTION CALL
    // ========================================

    fun parse(
        functionCall: FunctionCallPart
    ): GeminiFunctionParseResult {

        // Retrieve trusted tool definition

        val definition =
            registry.getDefinition(functionCall.name)

                ?: return GeminiFunctionParseResult.Rejected(

                    source = functionCall,

                    errors = listOf(
                        "Unknown or unsupported tool: " +
                                functionCall.name
                    )
                )

        // Normalize compatible integer arguments

        val normalizedArguments =
            normalizeArguments(

                definition = definition,

                arguments = functionCall.args
            )

        // Create internal DroidMind tool call

        val call = AgentToolCall(

            toolName = definition.name,

            arguments = normalizedArguments
        )

        // Validate using existing registry

        val validation =
            registry.validateCall(call)

        if (!validation.isValid) {

            return GeminiFunctionParseResult.Rejected(

                source = functionCall,

                errors = validation.errors.toList()
            )
        }

        // Return validated proposal, not execution result

        return GeminiFunctionParseResult.Accepted(

            source = functionCall,

            call = call
        )
    }

    // ========================================
    // PARSE MULTIPLE FUNCTION CALLS
    // ========================================

    fun parseAll(
        functionCalls: List<FunctionCallPart>
    ): List<GeminiFunctionParseResult> {

        return functionCalls.map { functionCall ->

            parse(functionCall)
        }
    }

    // ========================================
    // NORMALIZE FUNCTION ARGUMENTS
    // ========================================

    private fun normalizeArguments(

        definition: AgentToolDefinition,

        arguments: Map<String, JsonElement>

    ): JsonObject {

        val parameters =
            definition.parameters.associateBy {
                it.name
            }

        val normalized =
            arguments.mapValues { (name, value) ->

                val parameter = parameters[name]

                if (
                    parameter?.type ==
                    AgentParameterType.INTEGER
                ) {

                    normalizeInteger(value)

                } else {

                    // Preserve all other arguments.
                    // Unknown arguments must remain present
                    // so registry validation can reject them.

                    value
                }
            }

        return JsonObject(normalized)
    }

    // ========================================
    // SAFE INTEGER NORMALIZATION
    // ========================================

    private fun normalizeInteger(
        value: JsonElement
    ): JsonElement {

        val primitive =
            value as? JsonPrimitive
                ?: return value

        // Never convert null or quoted strings

        if (
            primitive == JsonNull ||
            primitive.isString
        ) {

            return value
        }

        val raw = primitive.content

        // Limit numeric input size

        if (
            raw.length > MAX_NUMERIC_LENGTH ||
            !JSON_NUMBER_PATTERN.matches(raw)
        ) {

            return value
        }

        return try {

            val number =
                raw.toBigDecimal()
                    .stripTrailingZeros()

            // Positive scale means a fractional value

            if (number.scale() > 0) {

                return value
            }

            // Prevent expensive conversion of huge numbers

            val integerDigits =
                number.precision().toLong() -
                        number.scale().toLong()

            if (integerDigits > 10L) {

                return value
            }

            // Exact conversion rejects Int overflow

            val integer =
                number.intValueExact()

            JsonPrimitive(integer)

        } catch (e: NumberFormatException) {

            value

        } catch (e: ArithmeticException) {

            value
        }
    }

    // ========================================
    // CONSTANTS
    // ========================================

    private companion object {

        const val MAX_NUMERIC_LENGTH = 128

        val JSON_NUMBER_PATTERN = Regex(

            "-?(0|[1-9][0-9]*)" +

                    "(\\.[0-9]+)?" +

                    "([eE][+-]?[0-9]+)?"
        )
    }
}
