
package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import kotlinx.serialization.json.jsonPrimitive

import java.math.BigDecimal

import org.junit.Assert.*
import org.junit.Test

class ReadOnlyCommandMatcherTest {

    private val normalizer =
        IntentInputNormalizer()

    // ========================================
    // FAKE TOOL
    // ========================================

    private class FakeTool(

        override val definition: AgentToolDefinition

    ) : AgentTool {

        override suspend fun execute(

            call: AgentToolCall

        ): AgentToolResult {

            error(
                "Command matching must never execute tools."
            )
        }
    }

    // ========================================
    // SAMPLE TOOL DEFINITIONS
    // ========================================

    private val batteryDefinition =
        AgentToolDefinition(

            name = "get_battery_status",

            description =
                "Retrieves battery information.",

            parameters = emptyList(),

            risk = AgentToolRisk.READ_ONLY,

            requiresConfirmation = false
        )

    private val dateTimeDefinition =
        AgentToolDefinition(

            name = "get_date_time",

            description =
                "Retrieves current date and time.",

            parameters = emptyList(),

            risk = AgentToolRisk.READ_ONLY,

            requiresConfirmation = false
        )

    private val calculatorDefinition =
        AgentToolDefinition(

            name = "calculate",

            description =
                "Performs arithmetic calculations.",

            parameters = listOf(

                AgentToolParameter(

                    name = "operation",

                    description =
                        "Arithmetic operation",

                    type = AgentParameterType.STRING
                ),

                AgentToolParameter(

                    name = "left",

                    description =
                        "First operand",

                    type = AgentParameterType.NUMBER
                ),

                AgentToolParameter(

                    name = "right",

                    description =
                        "Second operand",

                    type = AgentParameterType.NUMBER
                )
            ),

            risk = AgentToolRisk.READ_ONLY,

            requiresConfirmation = false
        )

    // ========================================
    // CREATE TEST REGISTRY
    // ========================================

    private val registry = AgentToolRegistry(

        tools = listOf(

            FakeTool(batteryDefinition),

            FakeTool(dateTimeDefinition),

            FakeTool(calculatorDefinition)
        )
    )

    private val matcher =
        ReadOnlyCommandMatcher(registry)

    // ========================================
    // HELPER FUNCTIONS
    // ========================================

    private fun match(

        prompt: String,

        commandMatcher: ReadOnlyCommandMatcher =
            matcher

    ): IntentRoutingResult? {

        val input =
            normalizer.normalize(prompt)

                ?: throw AssertionError(
                    "Expected valid normalized input."
                )

        return commandMatcher.match(input)
    }

    private fun requireOffline(

        prompt: String

    ): AgentToolCall {

        val result = match(prompt)

        assertTrue(

            "Expected offline route for: $prompt",

            result is IntentRoutingResult.Offline
        )

        return (
            result as IntentRoutingResult.Offline
        ).call
    }

    private fun verifyCalculation(

        prompt: String,

        operation: String,

        left: String,

        right: String

    ) {

        val call = requireOffline(prompt)

        assertEquals(
            "calculate",
            call.toolName
        )

        assertEquals(

            operation,

            call.arguments
                .getValue("operation")
                .jsonPrimitive.content
        )

        val actualLeft =
            call.arguments
                .getValue("left")
                .jsonPrimitive

        val actualRight =
            call.arguments
                .getValue("right")
                .jsonPrimitive

        // Operands must remain numeric JSON values.

        assertFalse(actualLeft.isString)

        assertFalse(actualRight.isString)

        assertEquals(

            0,

            BigDecimal(left).compareTo(
                actualLeft.content.toBigDecimal()
            )
        )

        assertEquals(

            0,

            BigDecimal(right).compareTo(
                actualRight.content.toBigDecimal()
            )
        )

        assertTrue(
            registry.validateCall(call).isValid
        )
    }

    // ========================================
    // TC01: BATTERY COMMANDS
    // ========================================

    @Test
    fun batteryCommands_generateOfflineProposals() {

        val prompts = listOf(

            "Check my battery",

            "Check battery status",

            "Show my battery percentage",

            "What's my battery level?",

            "What is my battery percentage?",

            "How much battery is left?",

            "Could you please check my battery?"
        )

        prompts.forEach { prompt ->

            val call =
                requireOffline(prompt)

            assertEquals(

                "get_battery_status",

                call.toolName
            )

            assertTrue(
                call.arguments.isEmpty()
            )
        }
    }

    // ========================================
    // TC02: DATE AND TIME COMMANDS
    // ========================================

    @Test
    fun dateTimeCommands_generateOfflineProposals() {

        val prompts = listOf(

            "What time is it?",

            "What day is it?",

            "What is the current time?",

            "What is the current date?",

            "Show date and time",

            "Tell me today's date",

            "Check the current time"
        )

        prompts.forEach { prompt ->

            val call =
                requireOffline(prompt)

            assertEquals(

                "get_date_time",

                call.toolName
            )

            assertTrue(
                call.arguments.isEmpty()
            )
        }
    }

    // ========================================
    // TC03: WORD-BASED MULTIPLICATION
    // ========================================

    @Test
    fun multiplicationWords_areRecognized() {

        verifyCalculation(

            prompt =
                "Calculate 125 multiplied by 8",

            operation = "multiply",

            left = "125",

            right = "8"
        )

        verifyCalculation(

            prompt = "Calculate 125 times 8",

            operation = "multiply",

            left = "125",

            right = "8"
        )
    }

    // ========================================
    // TC04: ARITHMETIC OPERATORS
    // ========================================

    @Test
    fun arithmeticSymbols_areMappedCorrectly() {

        verifyCalculation(
            "25 + 15",
            "add",
            "25",
            "15"
        )

        verifyCalculation(
            "100 - 25",
            "subtract",
            "100",
            "25"
        )

        verifyCalculation(
            "125 * 8",
            "multiply",
            "125",
            "8"
        )

        verifyCalculation(
            "125 × 8",
            "multiply",
            "125",
            "8"
        )

        verifyCalculation(
            "100 / 4",
            "divide",
            "100",
            "4"
        )

        verifyCalculation(
            "100 ÷ 4",
            "divide",
            "100",
            "4"
        )
    }

    // ========================================
    // TC05: DECIMALS AND NEGATIVE NUMBERS
    // ========================================

    @Test
    fun decimalsAndNegativeNumbers_arePreserved() {

        verifyCalculation(

            "Calculate -12.5 multiplied by 2.4",

            "multiply",

            "-12.5",

            "2.4"
        )

        verifyCalculation(

            "0.1 + 0.2",

            "add",

            "0.1",

            "0.2"
        )

        verifyCalculation(

            "Calculate -10 minus -5",

            "subtract",

            "-10",

            "-5"
        )
    }

    // ========================================
    // TC06: SYMBOL-BASED PERCENTAGE
    // ========================================

    @Test
    fun percentageSymbol_mapsToPercentOf() {

        verifyCalculation(

            "Calculate 20% of 250",

            "percent_of",

            "20",

            "250"
        )
    }

    // ========================================
    // TC07: WORD-BASED PERCENTAGE
    // ========================================

    @Test
    fun percentageWords_mapToPercentOf() {

        verifyCalculation(

            "Calculate 15 percent of 800",

            "percent_of",

            "15",

            "800"
        )
    }

    // ========================================
    // TC08: MODULO
    // ========================================

    @Test
    fun explicitModulo_isRecognized() {

        verifyCalculation(

            "Calculate 17 modulo 5",

            "modulo",

            "17",

            "5"
        )

        verifyCalculation(

            "Calculate 17 mod 5",

            "modulo",

            "17",

            "5"
        )
    }

    // ========================================
    // TC09: AMBIGUOUS PERCENT OPERATOR
    // ========================================

    @Test
    fun ambiguousPercent_asksForClarification() {

        val result = match("10 % 3")

        assertTrue(

            result is IntentRoutingResult.Clarification
        )

        val clarification =
            result as IntentRoutingResult.Clarification

        assertTrue(

            clarification.question.contains("modulo")
        )

        assertTrue(

            clarification.question.contains("percent")
        )
    }

    // ========================================
    // TC10: DIVISION BY ZERO
    // ========================================

    @Test
    fun divisionByZero_isRejected() {

        val result = match("Calculate 100 / 0")

        assertTrue(

            result is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC11: MODULO BY ZERO
    // ========================================

    @Test
    fun moduloByZero_isRejected() {

        val result = match(

            "Calculate 100 modulo 0"
        )

        assertTrue(

            result is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC12: EXCESSIVE NUMBER SIZE
    // ========================================

    @Test
    fun oversizedNumbers_areRejected() {

        val oversized =
            "9".repeat(129)

        val result = match(

            "Calculate $oversized + 1"
        )

        assertTrue(

            result is IntentRoutingResult.Invalid
        )

        val excessivePrecision =
            "9".repeat(35)

        assertTrue(

            match(
                "Calculate $excessivePrecision + 1"
            ) is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC13: NEGATED COMMANDS
    // ========================================

    @Test
    fun negatedRequests_doNotGenerateProposals() {

        val prompts = listOf(

            "Don't check my battery",

            "Do not calculate 125 × 8",

            "Never check the current time"
        )

        prompts.forEach { prompt ->

            assertNull(match(prompt))
        }
    }

    // ========================================
    // TC14: EDUCATIONAL COMMANDS
    // ========================================

    @Test
    fun educationalRequests_areNotMatched() {

        val prompts = listOf(

            "Explain how to check battery",

            "How do I calculate 125 × 8?",

            "Calculate 125 × 8 in Kotlin",

            "Show me how to retrieve the time"
        )

        prompts.forEach { prompt ->

            assertNull(match(prompt))
        }
    }

    // ========================================
    // TC15: QUOTED COMMANDS
    // ========================================

    @Test
    fun quotedRequests_areNotMatched() {

        assertNull(
            match("\"Check my battery\"")
        )

        assertNull(
            match("`Calculate 125 × 8`")
        )
    }

    // ========================================
    // TC16: MULTIPLE ACTIONS
    // ========================================

    @Test
    fun multipleActions_areNotPartiallyMatched() {

        val prompts = listOf(

            "Check my battery and open YouTube",

            "Calculate 125 × 8 then set a timer",

            "Check battery; show current time"
        )

        prompts.forEach { prompt ->

            assertNull(match(prompt))
        }
    }

    // ========================================
    // TC17: UNSUPPORTED INPUT
    // ========================================

    @Test
    fun unsupportedCommands_returnNoMatch() {

        val prompts = listOf(

            "Hello",

            "Explain Kotlin coroutines",

            "Open YouTube",

            "Set an alarm for 7 AM",

            "What time is it in London?",

            "Check my laptop battery",

            "Calculate 2 + 3 * 4"
        )

        prompts.forEach { prompt ->

            assertNull(match(prompt))
        }
    }

    // ========================================
    // TC18: MISSING REGISTERED TOOL
    // ========================================

    @Test
    fun missingTool_isRejected() {

        val emptyRegistry =
            AgentToolRegistry()

        val customMatcher =
            ReadOnlyCommandMatcher(emptyRegistry)

        val result = match(

            "Check my battery",

            customMatcher
        )

        assertTrue(

            result is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC19: REGISTRY VALIDATION FAILURE
    // ========================================

    @Test
    fun incompatibleToolSchema_isRejected() {

        val incompatibleDefinition =
            calculatorDefinition.copy(

                parameters = emptyList()
            )

        val customRegistry =
            AgentToolRegistry(

                tools = listOf(

                    FakeTool(incompatibleDefinition)
                )
            )

        val customMatcher =
            ReadOnlyCommandMatcher(customRegistry)

        val result = match(

            "Calculate 125 × 8",

            customMatcher
        )

        assertTrue(

            result is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC20: INCORRECT TOOL RISK
    // ========================================

    @Test
    fun nonReadOnlyTool_isRejected() {

        val unsafeDefinition =
            batteryDefinition.copy(

                risk = AgentToolRisk.DEVICE_STATE_CHANGE,

                requiresConfirmation = true
            )

        val customRegistry =
            AgentToolRegistry(

                tools = listOf(

                    FakeTool(unsafeDefinition)
                )
            )

        val customMatcher =
            ReadOnlyCommandMatcher(customRegistry)

        val result = match(

            "Check my battery",

            customMatcher
        )

        assertTrue(

            result is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC21: CONFIRMATION METADATA
    // ========================================

    @Test
    fun confirmationRequiredTool_isNotMatchedAsReadOnly() {

        val confirmationDefinition =
            batteryDefinition.copy(

                requiresConfirmation = true
            )

        val customRegistry =
            AgentToolRegistry(

                tools = listOf(

                    FakeTool(confirmationDefinition)
                )
            )

        val customMatcher =
            ReadOnlyCommandMatcher(customRegistry)

        val result = match(

            "Check my battery",

            customMatcher
        )

        assertTrue(

            result is IntentRoutingResult.Invalid
        )
    }
}
