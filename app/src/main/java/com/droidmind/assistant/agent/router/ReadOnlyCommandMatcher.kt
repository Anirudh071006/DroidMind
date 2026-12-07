
package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import java.math.BigDecimal

import javax.inject.Inject

/**
 * Recognizes supported read-only commands locally.
 *
 * This matcher does not execute tools, access device
 * information or initiate network requests.
 */
class ReadOnlyCommandMatcher @Inject constructor(

    private val registry: AgentToolRegistry

) {

    // ========================================
    // MAIN COMMAND MATCHING
    // ========================================

    fun match(
        input: NormalizedIntentInput
    ): IntentRoutingResult? {

        val signals =
            IntentCommandPatterns.inspect(input)

        // Skip ambiguous, negated, educational,
        // quoted and multiple-action requests.

        if (!signals.allowsSingleCommandMatching) {
            return null
        }

        val text = input.matchingText

        // ====================================
        // BATTERY STATUS
        // ====================================

        if (BATTERY_PATTERNS.any { it.matches(text) }) {

            return createProposal(
                toolName = "get_battery_status"
            )
        }

        // ====================================
        // DATE AND TIME
        // ====================================

        if (DATE_TIME_PATTERNS.any { it.matches(text) }) {

            return createProposal(
                toolName = "get_date_time"
            )
        }

        // ====================================
        // CALCULATOR
        // ====================================

        return matchCalculator(text)
    }

    // ========================================
    // CALCULATOR COMMAND MATCHING
    // ========================================

    private fun matchCalculator(
        text: String
    ): IntentRoutingResult? {

        // Explicit percentage calculations.
        // Example: Calculate 20% of 250.

        val percentageMatch =
            PERCENTAGE_PATTERN.matchEntire(text)

        if (percentageMatch != null) {

            val left =
                percentageMatch.groupValues[1]

            val right =
                percentageMatch.groupValues[2]

            return createCalculatorProposal(

                operation = "percent_of",

                leftText = left,

                rightText = right
            )
        }

        // Standard two-operand arithmetic.

        val arithmeticMatch =
            ARITHMETIC_PATTERN.matchEntire(text)
                ?: return null

        val left =
            arithmeticMatch.groupValues[1]

        val operator =
            arithmeticMatch.groupValues[2]

        val right =
            arithmeticMatch.groupValues[3]

        // "%" can represent modulo or percentage.
        // Do not guess the intended meaning.

        if (operator == "%") {

            return IntentRoutingResult.Clarification(

                question =
                    "Do you mean $left modulo $right " +
                        "or $left percent of $right?"
            )
        }

        val operation = when (operator) {

            "+", "plus" ->
                "add"

            "-", "minus" ->
                "subtract"

            "*", "×", "x", "times",
            "multiplied by" ->
                "multiply"

            "/", "÷", "divided by" ->
                "divide"

            "mod", "modulo" ->
                "modulo"

            else -> return null
        }

        return createCalculatorProposal(

            operation = operation,

            leftText = left,

            rightText = right
        )
    }

    // ========================================
    // CREATE CALCULATOR PROPOSAL
    // ========================================

    private fun createCalculatorProposal(

        operation: String,

        leftText: String,

        rightText: String

    ): IntentRoutingResult {

        val left = parseNumber(leftText)

            ?: return invalid(
                "The first number is outside the supported range."
            )

        val right = parseNumber(rightText)

            ?: return invalid(
                "The second number is outside the supported range."
            )

        // Prevent invalid division and modulo requests.

        if (
            operation in setOf("divide", "modulo") &&
            right.signum() == 0
        ) {

            return invalid(

                if (operation == "divide") {

                    "Division by zero is undefined."

                } else {

                    "Modulo by zero is undefined."
                }
            )
        }

        // Preserve numeric precision.
        // Do not convert operands to Double.

        val arguments = buildJsonObject {

            put("operation", operation)

            put("left", JsonPrimitive(left))

            put("right", JsonPrimitive(right))
        }

        return createProposal(

            toolName = "calculate",

            arguments = arguments
        )
    }

    // ========================================
    // SAFE NUMERIC CONVERSION
    // ========================================

    private fun parseNumber(
        raw: String
    ): BigDecimal? {

        if (raw.length > MAX_NUMBER_LENGTH) {
            return null
        }

        val number =
            raw.toBigDecimalOrNull()
                ?: return null

        if (
            number.precision() > MAX_PRECISION ||
            number.scale() !in -MAX_SCALE..MAX_SCALE ||
            number.abs() > MAX_ABSOLUTE_VALUE
        ) {

            return null
        }

        return number
    }

    // ========================================
    // VALIDATE AND CREATE OFFLINE PROPOSAL
    // ========================================

    private fun createProposal(

        toolName: String,

        arguments: JsonObject =
            JsonObject(emptyMap())

    ): IntentRoutingResult {

        val definition =
            registry.getDefinition(toolName)

                ?: return invalid(
                    "The requested tool is unavailable."
                )

        // Ensure this matcher only proposes
        // the expected read-only tools.

        if (
            definition.risk != AgentToolRisk.READ_ONLY ||
            definition.requiresConfirmation
        ) {

            return invalid(
                "The tool is unavailable for read-only routing."
            )
        }

        val call = AgentToolCall(

            toolName = toolName,

            arguments = arguments
        )

        val validation =
            registry.validateCall(call)

        if (!validation.isValid) {

            return invalid(
                "Unable to prepare a valid tool request."
            )
        }

        // This is a validated proposal only.
        // No tool execution occurs here.

        return IntentRoutingResult.Offline(call)
    }

    private fun invalid(
        message: String
    ): IntentRoutingResult.Invalid {

        return IntentRoutingResult.Invalid(
            message = message
        )
    }

    // ========================================
    // COMMAND PATTERNS AND LIMITS
    // ========================================

    private companion object {

        const val MAX_NUMBER_LENGTH = 128

        const val MAX_PRECISION = 34

        const val MAX_SCALE = 100

        val MAX_ABSOLUTE_VALUE =
            BigDecimal("1E100")

        // ------------------------------------
        // BATTERY PATTERNS
        // ------------------------------------

        val BATTERY_PATTERNS = listOf(

            Regex(
                "(?:check|show|tell me) " +
                    "(?:my |the )?" +
                    "battery(?: (?:status|level|percentage))?"
            ),

            Regex(
                "what(?:'s| is) " +
                    "(?:my |the )?" +
                    "(?:current )?" +
                    "battery(?: (?:status|level|percentage))?"
            ),

            Regex(
                "how much (?:battery|charge) " +
                    "(?:is )?(?:left|remaining)"
            )
        )

        // ------------------------------------
        // DATE AND TIME PATTERNS
        // ------------------------------------

        val DATE_TIME_PATTERNS = listOf(

            Regex(
                "what(?:'s| is) " +
                    "(?:the |my )?" +
                    "(?:current )?" +
                    "(?:time|date|day)"
            ),

            Regex(
                "what (?:time|day) is it"
            ),

            Regex(
                "(?:check|show|tell me) " +
                    "(?:the |my )?" +
                    "(?:current )?" +
                    "(?:time|date|day|date and time)"
            ),

            Regex(
                "(?:show|tell me) today's date"
            )
        )

        // ------------------------------------
        // CALCULATOR PATTERNS
        // ------------------------------------

        const val NUMBER_PATTERN =
            "[+-]?\\d+(?:\\.\\d+)?"

        val PERCENTAGE_PATTERN = Regex(

            "(?:calculate\\s+)?" +

                "($NUMBER_PATTERN)" +

                "\\s*(?:%|percent)\\s+of\\s+" +

                "($NUMBER_PATTERN)"
        )

        val ARITHMETIC_PATTERN = Regex(

            "(?:calculate\\s+)?" +

                "($NUMBER_PATTERN)" +

                "\\s*" +

                "(\\+|-|\\*|/|×|÷|%|x|" +

                "plus|minus|times|" +

                "multiplied by|divided by|" +

                "modulo|mod)" +

                "\\s*" +

                "($NUMBER_PATTERN)"
        )
    }
}
