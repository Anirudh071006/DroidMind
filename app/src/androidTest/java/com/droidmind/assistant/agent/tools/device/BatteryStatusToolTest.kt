
package com.droidmind.assistant.agent.tools.device

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BatteryStatusToolTest {

    private val context =
        InstrumentationRegistry
            .getInstrumentation()
            .targetContext

    private val tool =
        BatteryStatusTool(context)

    // ========================================
    // TC01: VERIFY TOOL DEFINITION
    // ========================================

    @Test
    fun toolDefinition_isCorrect() {

        assertEquals(
            "get_battery_status",
            tool.definition.name
        )

        assertEquals(
            AgentToolRisk.READ_ONLY,
            tool.definition.risk
        )

        assertFalse(
            tool.definition.requiresConfirmation
        )

        assertTrue(
            tool.definition.parameters.isEmpty()
        )
    }

    // ========================================
    // TC02: RETRIEVE REAL BATTERY STATUS
    // ========================================

    @Test
    fun validRequest_returnsBatteryInformation() =
        runBlocking {

            val call = AgentToolCall(
                toolName = "get_battery_status"
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.COMPLETED,
                result.status
            )

            assertEquals(
                call.id,
                result.callId
            )

            val percentage =
                result.data["battery_percentage"]
                    ?.jsonPrimitive
                    ?.intOrNull

            assertNotNull(percentage)

            assertTrue(
                percentage != null &&
                        percentage in 0..100
            )

            assertTrue(
                result.data.containsKey(
                    "charging_status"
                )
            )

            assertTrue(
                result.data.containsKey(
                    "power_source"
                )
            )
        }

    // ========================================
    // TC03: REJECT INCORRECT TOOL NAME
    // ========================================

    @Test
    fun incorrectToolName_isBlocked() =
        runBlocking {

            val call = AgentToolCall(
                toolName = "unknown_tool"
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertFalse(result.isSuccessful)
        }

    // ========================================
    // TC04: REJECT UNKNOWN ARGUMENTS
    // ========================================

    @Test
    fun unexpectedArguments_areBlocked() =
        runBlocking {

            val call = AgentToolCall(

                toolName = "get_battery_status",

                arguments = JsonObject(
                    mapOf(
                        "force" to JsonPrimitive(true)
                    )
                )
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertFalse(result.isSuccessful)
        }
}
