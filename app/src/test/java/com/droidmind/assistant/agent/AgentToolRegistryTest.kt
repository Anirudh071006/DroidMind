
package com.droidmind.assistant.agent

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

import org.junit.Assert.*
import org.junit.Test

class AgentToolRegistryTest {

    // Fake tool used only for validation testing

    private class FakeAlarmTool : AgentTool {

        override val definition =
            AgentToolDefinition(

                name = "set_alarm",

                description =
                    "Requests an alarm.",

                parameters = listOf(

                    AgentToolParameter(
                        name = "hour",
                        description = "Alarm hour",
                        type =
                            AgentParameterType.INTEGER
                    ),

                    AgentToolParameter(
                        name = "minute",
                        description = "Alarm minute",
                        type =
                            AgentParameterType.INTEGER
                    ),

                    AgentToolParameter(
                        name = "label",
                        description = "Alarm label",
                        type =
                            AgentParameterType.STRING,
                        required = false
                    )
                ),

                risk =
                    AgentToolRisk.DEVICE_STATE_CHANGE,

                requiresConfirmation = true
            )

        override suspend fun execute(
            call: AgentToolCall
        ): AgentToolResult {

            error(
                "Validation must not execute tools."
            )
        }
    }

    private val registry =
        AgentToolRegistry(
            tools = listOf(FakeAlarmTool())
        )

    // ========================================
    // TC01: REGISTERED TOOL LOOKUP
    // ========================================

    @Test
    fun registeredTool_canBeRetrieved() {

        assertEquals(1, registry.toolCount)

        assertTrue(
            registry.containsTool("set_alarm")
        )

        assertNotNull(
            registry.getTool("set_alarm")
        )

        assertEquals(
            "set_alarm",
            registry.getAllDefinitions().first().name
        )
    }

    // ========================================
    // TC02: VALID ARGUMENTS
    // ========================================

    @Test
    fun validArguments_areAccepted() {

        val call = AgentToolCall(

            toolName = "set_alarm",

            arguments = JsonObject(
                mapOf(
                    "hour" to JsonPrimitive(7),
                    "minute" to JsonPrimitive(30)
                )
            )
        )

        val result = registry.validateCall(call)

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    // ========================================
    // TC03: UNKNOWN TOOL
    // ========================================

    @Test
    fun unknownTool_isRejected() {

        val call = AgentToolCall(
            toolName = "unknown_tool"
        )

        assertFalse(
            registry.validateCall(call).isValid
        )
    }

    // ========================================
    // TC04: MISSING REQUIRED ARGUMENT
    // ========================================

    @Test
    fun missingRequiredArgument_isRejected() {

        val call = AgentToolCall(

            toolName = "set_alarm",

            arguments = JsonObject(
                mapOf(
                    "hour" to JsonPrimitive(7)
                )
            )
        )

        val result = registry.validateCall(call)

        assertFalse(result.isValid)

        assertTrue(
            result.errors.any {
                it.contains("minute")
            }
        )
    }

    // ========================================
    // TC05: WRONG ARGUMENT TYPE
    // ========================================

    @Test
    fun stringInsteadOfInteger_isRejected() {

        val call = AgentToolCall(

            toolName = "set_alarm",

            arguments = JsonObject(
                mapOf(
                    "hour" to JsonPrimitive("7"),
                    "minute" to JsonPrimitive(30)
                )
            )
        )

        assertFalse(
            registry.validateCall(call).isValid
        )
    }

    // ========================================
    // TC06: UNKNOWN ARGUMENT
    // ========================================

    @Test
    fun unknownArgument_isRejected() {

        val call = AgentToolCall(

            toolName = "set_alarm",

            arguments = JsonObject(
                mapOf(
                    "hour" to JsonPrimitive(7),
                    "minute" to JsonPrimitive(30),
                    "force" to JsonPrimitive(true)
                )
            )
        )

        assertFalse(
            registry.validateCall(call).isValid
        )
    }

    // ========================================
    // TC07: NULL ARGUMENT
    // ========================================

    @Test
    fun nullArgument_isRejected() {

        val call = AgentToolCall(

            toolName = "set_alarm",

            arguments = JsonObject(
                mapOf(
                    "hour" to JsonNull,
                    "minute" to JsonPrimitive(30)
                )
            )
        )

        assertFalse(
            registry.validateCall(call).isValid
        )
    }

    // ========================================
    // TC08: DUPLICATE TOOL REGISTRATION
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun duplicateToolRegistration_isRejected() {

        AgentToolRegistry(
            tools = listOf(
                FakeAlarmTool(),
                FakeAlarmTool()
            )
        )
    }

    // ========================================
    // TC09: OPTIONAL ARGUMENT
    // ========================================

    @Test
    fun validOptionalArgument_isAccepted() {

        val call = AgentToolCall(

            toolName = "set_alarm",

            arguments = JsonObject(
                mapOf(
                    "hour" to JsonPrimitive(7),
                    "minute" to JsonPrimitive(30),
                    "label" to JsonPrimitive("Wake up")
                )
            )
        )

        assertTrue(
            registry.validateCall(call).isValid
        )
    }

    // ========================================
    // TC10: DECIMAL INSTEAD OF INTEGER
    // ========================================

    @Test
    fun decimalInsteadOfInteger_isRejected() {

        val call = AgentToolCall(

            toolName = "set_alarm",

            arguments = JsonObject(
                mapOf(
                    "hour" to JsonPrimitive(7.5),
                    "minute" to JsonPrimitive(30)
                )
            )
        )

        assertFalse(
            registry.validateCall(call).isValid
        )
    }
}
