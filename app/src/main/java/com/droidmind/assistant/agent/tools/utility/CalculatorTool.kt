
package com.droidmind.assistant.agent.tools.utility

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.validation.AgentArgumentValidator

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import java.math.BigDecimal
import java.math.MathContext

import javax.inject.Inject

class CalculatorTool @Inject constructor() : AgentTool {

    private val validator = AgentArgumentValidator()

    private val mathContext = MathContext.DECIMAL128

    // ========================================
    // TOOL DEFINITION
    // ========================================

    override val definition = AgentToolDefinition(

        name = "calculate",

        description =
            "Performs mathematical calculations using two numbers. " +
                    "Supported operations: add, subtract, multiply, " +
                    "divide, percent_of and modulo. " +
                    "For percent_of, left is the percentage and " +
                    "right is the base value.",

        parameters = listOf(

            AgentToolParameter(
                name = "operation",
                description =
                    "One of: add, subtract, multiply, " +
                            "divide, percent_of, modulo.",
                type = AgentParameterType.STRING
            ),

            AgentToolParameter(
                name = "left",
                description =
                    "First number or percentage.",
                type = AgentParameterType.NUMBER
            ),

            AgentToolParameter(
                name = "right",
                description =
                    "Second number or base value.",
                type = AgentParameterType.NUMBER
            )
        ),

        risk = AgentToolRisk.READ_ONLY,

        requiresConfirmation = false
    )

    // ========================================
    // EXECUTE CALCULATOR TOOL
    // ========================================

    override suspend fun execute(
        call: AgentToolCall
    ): AgentToolResult {

        // Validate request structure

        val validation =
            validator.validate(definition, call)

        if (!validation.isValid) {

            return failure(
                call = call,
                message =
                    validation.errors.joinToString("; "),
                status = AgentToolStatus.BLOCKED
            )
        }

        // Retrieve operation

        val operation =
            call.arguments.getValue("operation")
                .jsonPrimitive.content

        if (operation !in SUPPORTED_OPERATIONS) {

            return failure(
                call = call,
                message =
                    "Unsupported mathematical operation.",
                status = AgentToolStatus.BLOCKED
            )
        }

        // Retrieve numeric arguments safely

        val left = parseNumber(
            call.arguments.getValue("left")
                .jsonPrimitive.content
        ) ?: return failure(
            call = call,
            message = "First number is outside supported limits.",
            status = AgentToolStatus.BLOCKED
        )

        val right = parseNumber(
            call.arguments.getValue("right")
                .jsonPrimitive.content
        ) ?: return failure(
            call = call,
            message = "Second number is outside supported limits.",
            status = AgentToolStatus.BLOCKED
        )

        // Prevent division or modulo by zero

        if (
            operation in setOf("divide", "modulo") &&
            right.compareTo(BigDecimal.ZERO) == 0
        ) {

            return failure(
                call = call,
                message =
                    "Division or modulo by zero is undefined."
            )
        }

        // ====================================
        // PERFORM CALCULATION
        // ====================================

        val result = try {

            when (operation) {

                "add" ->
                    left.add(right, mathContext)

                "subtract" ->
                    left.subtract(right, mathContext)

                "multiply" ->
                    left.multiply(right, mathContext)

                "divide" ->
                    left.divide(right, mathContext)

                "percent_of" ->
                    left.movePointLeft(2)
                        .multiply(right, mathContext)

                "modulo" ->
                    left.remainder(right)

                else ->
                    error("Unsupported operation.")
            }

        } catch (e: ArithmeticException) {

            return failure(
                call = call,
                message =
                    "Unable to complete the calculation."
            )
        }

        // Format without unnecessary trailing zeros

        val formattedResult =
            result.stripTrailingZeros()
                .toPlainString()

        val expression = when (operation) {

            "add" ->
                "${format(left)} + ${format(right)}"

            "subtract" ->
                "${format(left)} - ${format(right)}"

            "multiply" ->
                "${format(left)} × ${format(right)}"

            "divide" ->
                "${format(left)} ÷ ${format(right)}"

            "percent_of" ->
                "${format(left)}% of ${format(right)}"

            "modulo" ->
                "${format(left)} mod ${format(right)}"

            else ->
                operation
        }

        // ====================================
        // STRUCTURED RESPONSE
        // ====================================

        return AgentToolResult(

            callId = call.id,

            toolName = definition.name,

            status = AgentToolStatus.COMPLETED,

            message =
                "$expression = $formattedResult",

            data = buildJsonObject {

                put("operation", operation)

                put("left", format(left))

                put("right", format(right))

                put("expression", expression)

                put("result", formattedResult)
            }
        )
    }

    // ========================================
    // SAFE NUMBER PARSING
    // ========================================

    private fun parseNumber(
        raw: String
    ): BigDecimal? {

        if (raw.length > 128) {
            return null
        }

        val number =
            raw.toBigDecimalOrNull()
                ?: return null

        if (number.scale() !in -100..100) {
            return null
        }

        if (number.precision() > 34) {
            return null
        }

        if (number.abs() > MAX_ABSOLUTE_VALUE) {
            return null
        }

        return number
    }

    private fun format(
        number: BigDecimal
    ): String {

        return number.stripTrailingZeros()
            .toPlainString()
    }

    // ========================================
    // FAILURE RESPONSE
    // ========================================

    private fun failure(

        call: AgentToolCall,

        message: String,

        status: AgentToolStatus =
            AgentToolStatus.FAILED

    ): AgentToolResult {

        return AgentToolResult(

            callId = call.id,

            toolName = call.toolName,

            status = status,

            message = message
        )
    }

    private companion object {

        val MAX_ABSOLUTE_VALUE =
            BigDecimal("1E+100")

        val SUPPORTED_OPERATIONS = setOf(

            "add",

            "subtract",

            "multiply",

            "divide",

            "percent_of",

            "modulo"
        )
    }
}
