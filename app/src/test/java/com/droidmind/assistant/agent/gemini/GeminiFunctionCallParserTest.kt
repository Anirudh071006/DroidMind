
package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import com.google.firebase.ai.type.FunctionCallPart

import kotlinx.serialization.json.*

import org.junit.Assert.*
import org.junit.Test

class GeminiFunctionCallParserTest {

    // ========================================
    // TEST DOUBLE
    // ========================================

    private class FakeTool(

        override val definition: AgentToolDefinition

    ) : AgentTool {

        override suspend fun execute(
            call: AgentToolCall
        ): AgentToolResult {

            error(
                "Function call parsing must never execute tools."
            )
        }
    }

    // ========================================
    // SAMPLE TOOL DEFINITIONS
    // ========================================

    private val alarmDefinition =
        AgentToolDefinition(

            name = "set_alarm",

            description = "Requests an alarm.",

            parameters = listOf(

                AgentToolParameter(
                    name = "hour",
                    description = "Alarm hour",
                    type = AgentParameterType.INTEGER
                ),

                AgentToolParameter(
                    name = "minute",
                    description = "Alarm minute",
                    type = AgentParameterType.INTEGER
                ),

                AgentToolParameter(
                    name = "label",
                    description = "Optional label",
                    type = AgentParameterType.STRING,
                    required = false
                )
            ),

            risk = AgentToolRisk.DEVICE_STATE_CHANGE,

            requiresConfirmation = true
        )

    private val timerDefinition =
        AgentToolDefinition(

            name = "set_timer",

            description = "Requests a timer.",

            parameters = listOf(

                AgentToolParameter(
                    name = "duration_seconds",
                    description = "Timer duration",
                    type = AgentParameterType.INTEGER
                )
            ),

            risk = AgentToolRisk.DEVICE_STATE_CHANGE,

            requiresConfirmation = true
        )

    private val batteryDefinition =
        AgentToolDefinition(

            name = "get_battery_status",

            description = "Retrieves battery information.",

            parameters = emptyList(),

            risk = AgentToolRisk.READ_ONLY,

            requiresConfirmation = false
        )

    private val calculatorDefinition =
        AgentToolDefinition(

            name = "calculate",

            description = "Performs a calculation.",

            parameters = listOf(

                AgentToolParameter(
                    name = "operation",
                    description = "Mathematical operation",
                    type = AgentParameterType.STRING
                ),

                AgentToolParameter(
                    name = "left",
                    description = "First number",
                    type = AgentParameterType.NUMBER
                ),

                AgentToolParameter(
                    name = "right",
                    description = "Second number",
                    type = AgentParameterType.NUMBER
                )
            ),

            risk = AgentToolRisk.READ_ONLY,

            requiresConfirmation = false
        )

    // ========================================
    // TEST REGISTRY
    // ========================================

    private val registry = AgentToolRegistry(

        tools = listOf(

            FakeTool(alarmDefinition),

            FakeTool(timerDefinition),

            FakeTool(batteryDefinition),

            FakeTool(calculatorDefinition)
        )
    )

    private val parser =
        GeminiFunctionCallParser(registry)

    // ========================================
    // HELPER FUNCTIONS
    // ========================================

    private fun timerCall(
        value: JsonElement
    ): FunctionCallPart {

        return FunctionCallPart(

            name = "set_timer",

            args = mapOf(
                "duration_seconds" to value
            )
        )
    }

    private fun accepted(
        result: GeminiFunctionParseResult
    ): GeminiFunctionParseResult.Accepted {

        assertTrue(
            result is GeminiFunctionParseResult.Accepted
        )

        return result as
            GeminiFunctionParseResult.Accepted
    }

    private fun rejected(
        result: GeminiFunctionParseResult
    ): GeminiFunctionParseResult.Rejected {

        assertTrue(
            result is GeminiFunctionParseResult.Rejected
        )

        val rejection =
            result as GeminiFunctionParseResult.Rejected

        assertTrue(
            rejection.errors.isNotEmpty()
        )

        return rejection
    }

    // ========================================
    // TC01: VALID ALARM FUNCTION CALL
    // ========================================

    @Test
    fun validAlarmCall_isParsedCorrectly() {

        val source = FunctionCallPart(

            name = "set_alarm",

            args = mapOf(

                "hour" to JsonPrimitive(7),

                "minute" to JsonPrimitive(30),

                "label" to JsonPrimitive("Study")
            ),

            id = "gemini-call-001"
        )

        val result =
            accepted(parser.parse(source))

        assertEquals(
            "set_alarm",
            result.call.toolName
        )

        assertEquals(
            7,
            result.call.arguments
                .getValue("hour").jsonPrimitive.int
        )

        assertEquals(
            30,
            result.call.arguments
                .getValue("minute").jsonPrimitive.int
        )

        assertEquals(
            "Study",
            result.call.arguments
                .getValue("label").jsonPrimitive.content
        )

        assertSame(source, result.source)

        assertEquals(
            "gemini-call-001",
            result.source.id
        )

        assertTrue(
            result.call.id.isNotBlank()
        )
    }

    // ========================================
    // TC02: PARAMETERLESS FUNCTION
    // ========================================

    @Test
    fun parameterlessFunction_isAccepted() {

        val source = FunctionCallPart(

            name = "get_battery_status",

            args = emptyMap()
        )

        val result =
            accepted(parser.parse(source))

        assertTrue(
            result.call.arguments.isEmpty()
        )
    }

    // ========================================
    // TC03: UNKNOWN TOOL
    // ========================================

    @Test
    fun unknownFunction_isRejected() {

        val source = FunctionCallPart(

            name = "unknown_tool",

            args = emptyMap()
        )

        val result =
            rejected(parser.parse(source))

        assertSame(source, result.source)
    }

    // ========================================
    // TC04: MISSING REQUIRED ARGUMENT
    // ========================================

    @Test
    fun missingArgument_isRejected() {

        val source = FunctionCallPart(

            name = "set_alarm",

            args = mapOf(
                "hour" to JsonPrimitive(7)
            )
        )

        val result =
            rejected(parser.parse(source))

        assertTrue(
            result.errors.any {
                it.contains("minute")
            }
        )
    }

    // ========================================
    // TC05: UNKNOWN ARGUMENT
    // ========================================

    @Test
    fun unexpectedArgument_isRejected() {

        val source = FunctionCallPart(

            name = "set_timer",

            args = mapOf(

                "duration_seconds" to JsonPrimitive(600),

                "force" to JsonPrimitive(true)
            )
        )

        val result =
            rejected(parser.parse(source))

        assertTrue(
            result.errors.any {
                it.contains("force")
            }
        )
    }

    // ========================================
    // TC06: NUMERIC STRING
    // ========================================

    @Test
    fun quotedInteger_isNotSilentlyConverted() {

        rejected(

            parser.parse(
                timerCall(JsonPrimitive("600"))
            )
        )
    }

    // ========================================
    // TC07: WHOLE DECIMAL AND EXPONENT
    // ========================================

    @Test
    fun exactWholeNumbers_areNormalized() {

        val representations = listOf(

            "600",

            "600.0",

            "600.000",

            "6e2",

            "6E+2"
        )

        representations.forEach { raw ->

            val source = timerCall(
                Json.parseToJsonElement(raw)
            )

            val result =
                accepted(parser.parse(source))

            assertEquals(

                JsonPrimitive(600),

                result.call.arguments["duration_seconds"]
            )
        }
    }

    // ========================================
    // TC08: FRACTIONAL INTEGER
    // ========================================

    @Test
    fun fractionalNumber_isRejected() {

        listOf(
            "600.5",
            "0.001",
            "1e-1"
        ).forEach { raw ->

            rejected(

                parser.parse(

                    timerCall(
                        Json.parseToJsonElement(raw)
                    )
                )
            )
        }
    }

    // ========================================
    // TC09: INTEGER OVERFLOW
    // ========================================

    @Test
    fun integerOverflow_isRejected() {

        val invalidNumbers = listOf(

            "2147483648",

            "-2147483649",

            "1e1000000"
        )

        invalidNumbers.forEach { raw ->

            rejected(

                parser.parse(

                    timerCall(
                        Json.parseToJsonElement(raw)
                    )
                )
            )
        }
    }

    // ========================================
    // TC10: INVALID JSON TYPES
    // ========================================

    @Test
    fun invalidJsonTypes_areRejected() {

        val invalidValues = listOf(

            JsonNull,

            JsonPrimitive(true),

            JsonArray(
                listOf(JsonPrimitive(600))
            ),

            buildJsonObject {
                put("value", 600)
            }
        )

        invalidValues.forEach { value ->

            rejected(
                parser.parse(timerCall(value))
            )
        }
    }

    // ========================================
    // TC11: PRESERVE DECIMAL NUMBERS
    // ========================================

    @Test
    fun calculatorNumbers_arePreserved() {

        val decimal =
            Json.parseToJsonElement("0.25")

        val source = FunctionCallPart(

            name = "calculate",

            args = mapOf(

                "operation" to JsonPrimitive("multiply"),

                "left" to decimal,

                "right" to JsonPrimitive(100)
            )
        )

        val result =
            accepted(parser.parse(source))

        assertEquals(

            decimal,

            result.call.arguments["left"]
        )

        assertEquals(

            JsonPrimitive(100),

            result.call.arguments["right"]
        )
    }

    // ========================================
    // TC12: MULTIPLE FUNCTION CALLS
    // ========================================

    @Test
    fun multipleCalls_preserveOrderAndRejections() {

        val first = timerCall(
            JsonPrimitive(600)
        )

        val second = FunctionCallPart(

            name = "unknown_tool",

            args = emptyMap()
        )

        val third = timerCall(
            JsonPrimitive(1200)
        )

        val results = parser.parseAll(

            listOf(first, second, third)
        )

        assertEquals(
            3,
            results.size
        )

        val firstResult =
            accepted(results[0])

        val secondResult =
            rejected(results[1])

        val thirdResult =
            accepted(results[2])

        assertSame(first, firstResult.source)

        assertSame(second, secondResult.source)

        assertSame(third, thirdResult.source)

        assertNotEquals(

            firstResult.call.id,

            thirdResult.call.id
        )
    }

    // ========================================
    // TC13: BUSINESS VALIDATION DEFERRED
    // ========================================

    @Test
    fun schemaValidation_doesNotExecuteOrAuthorize() {

        // Integer type is valid, but hour 99 is
        // rejected later by the actual AlarmTool.

        val source = FunctionCallPart(

            name = "set_alarm",

            args = mapOf(

                "hour" to JsonPrimitive(99),

                "minute" to JsonPrimitive(30)
            )
        )

        val result =
            accepted(parser.parse(source))

        assertEquals(

            JsonPrimitive(99),

            result.call.arguments["hour"]
        )
    }

    // ========================================
    // TC14: EMPTY FUNCTION CALL LIST
    // ========================================

    @Test
    fun emptyFunctionCalls_returnEmptyResults() {

        assertTrue(

            parser.parseAll(
                emptyList()
            ).isEmpty()
        )
    }
}
