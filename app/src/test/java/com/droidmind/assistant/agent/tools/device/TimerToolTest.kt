
package com.droidmind.assistant.agent.tools.device

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import org.junit.Assert.*
import org.junit.Test

class TimerToolTest {

    // ========================================
    // FAKE TIMER LAUNCHER
    // ========================================

    private val launchedRequests =
        mutableListOf<TimerRequest>()

    private val tool = TimerTool(

        launchTimer = { request ->

            launchedRequests.add(request)

            true
        }
    )

    // ========================================
    // HELPER FUNCTION
    // ========================================

    private fun createCall(

        durationSeconds: Int = 600,

        label: String? = null

    ): AgentToolCall {

        return AgentToolCall(

            toolName = "set_timer",

            arguments = buildJsonObject {

                put(
                    "duration_seconds",
                    durationSeconds
                )

                label?.let {

                    put("label", it)
                }
            }
        )
    }

    // ========================================
    // TC01: TOOL DEFINITION
    // ========================================

    @Test
    fun toolDefinition_isCorrect() {

        assertEquals(
            "set_timer",
            tool.definition.name
        )

        assertEquals(
            AgentToolRisk.DEVICE_STATE_CHANGE,
            tool.definition.risk
        )

        assertTrue(
            tool.definition.requiresConfirmation
        )

        assertEquals(
            2,
            tool.definition.parameters.size
        )
    }

    // ========================================
    // TC02: VALID TIMER REQUEST
    // ========================================

    @Test
    fun validTimer_returnsHandedOffResult() =
        runBlocking {

            val call = createCall(600)

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(
                call.id,
                result.callId
            )

            assertEquals(
                600,
                launchedRequests.single()
                    .durationSeconds
            )

            assertEquals(
                "00:10:00",
                result.data["formatted_duration"]
                    ?.jsonPrimitive
                    ?.content
            )

            assertEquals(
                "false",
                result.data["timer_start_verified"]
                    ?.jsonPrimitive
                    ?.content
            )

            assertEquals(
                "false",
                result.data["skip_ui"]
                    ?.jsonPrimitive
                    ?.content
            )
        }

    // ========================================
    // TC03: MINIMUM AND MAXIMUM DURATION
    // ========================================

    @Test
    fun durationBoundaries_areAccepted() =
        runBlocking {

            listOf(1, 86_400).forEach { duration ->

                val result = tool.execute(
                    createCall(duration)
                )

                assertEquals(
                    AgentToolStatus.HANDED_OFF,
                    result.status
                )
            }

            assertEquals(
                listOf(1, 86_400),
                launchedRequests.map {
                    it.durationSeconds
                }
            )
        }

    // ========================================
    // TC04: ZERO AND NEGATIVE DURATION
    // ========================================

    @Test
    fun zeroAndNegativeDuration_areBlocked() =
        runBlocking {

            listOf(0, -1, -600).forEach { duration ->

                val result = tool.execute(
                    createCall(duration)
                )

                assertEquals(
                    AgentToolStatus.BLOCKED,
                    result.status
                )
            }

            assertTrue(
                launchedRequests.isEmpty()
            )
        }

    // ========================================
    // TC05: EXCESSIVE DURATION
    // ========================================

    @Test
    fun excessiveDuration_isBlocked() =
        runBlocking {

            val result = tool.execute(
                createCall(86_401)
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedRequests.isEmpty()
            )
        }

    // ========================================
    // TC06: TIMER LABEL NORMALIZATION
    // ========================================

    @Test
    fun timerLabel_isTrimmedAndPreserved() =
        runBlocking {

            val result = tool.execute(

                createCall(
                    durationSeconds = 1500,
                    label = "  Study session  "
                )
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(
                "Study session",
                launchedRequests.single().label
            )
        }

    // ========================================
    // TC07: OVERSIZED LABEL
    // ========================================

    @Test
    fun oversizedLabel_isBlocked() =
        runBlocking {

            val result = tool.execute(

                createCall(
                    label = "A".repeat(101)
                )
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedRequests.isEmpty()
            )
        }

    // ========================================
    // TC08: DURATION FORMATTING
    // ========================================

    @Test
    fun mixedDuration_isFormattedCorrectly() =
        runBlocking {

            // 1 hour, 30 minutes and 15 seconds

            val result = tool.execute(
                createCall(5415)
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(
                "01:30:15",
                result.data["formatted_duration"]
                    ?.jsonPrimitive
                    ?.content
            )

            assertEquals(
                "1 hour 30 minutes 15 seconds",
                result.data["readable_duration"]
                    ?.jsonPrimitive
                    ?.content
            )
        }

    // ========================================
    // TC09: INVALID ARGUMENT SCHEMA
    // ========================================

    @Test
    fun invalidArgumentSchema_isBlocked() =
        runBlocking {

            val calls = listOf(

                // Missing duration

                AgentToolCall(
                    toolName = "set_timer"
                ),

                // String instead of integer

                AgentToolCall(

                    toolName = "set_timer",

                    arguments = buildJsonObject {

                        put(
                            "duration_seconds",
                            "600"
                        )
                    }
                ),

                // Decimal duration

                AgentToolCall(

                    toolName = "set_timer",

                    arguments = buildJsonObject {

                        put(
                            "duration_seconds",
                            10.5
                        )
                    }
                ),

                // Unauthorized skip_ui argument

                AgentToolCall(

                    toolName = "set_timer",

                    arguments = buildJsonObject {

                        put(
                            "duration_seconds",
                            600
                        )

                        put("skip_ui", true)
                    }
                )
            )

            calls.forEach { call ->

                val result = tool.execute(call)

                assertEquals(
                    AgentToolStatus.BLOCKED,
                    result.status
                )
            }

            assertTrue(
                launchedRequests.isEmpty()
            )
        }

    // ========================================
    // TC10: CLOCK APPLICATION UNAVAILABLE
    // ========================================

    @Test
    fun unavailableTimerApp_returnsFailure() =
        runBlocking {

            val unavailableTool = TimerTool(

                launchTimer = {
                    false
                }
            )

            val result = unavailableTool.execute(
                createCall()
            )

            assertEquals(
                AgentToolStatus.FAILED,
                result.status
            )

            assertFalse(
                result.isSuccessful
            )
        }

    // ========================================
    // TC11: SECURITY EXCEPTION
    // ========================================

    @Test
    fun deniedTimerRequest_returnsBlockedResult() =
        runBlocking {

            val restrictedTool = TimerTool(

                launchTimer = {

                    throw SecurityException(
                        "Timer request denied"
                    )
                }
            )

            val result = restrictedTool.execute(
                createCall()
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertFalse(
                result.isSuccessful
            )
        }

    // ========================================
    // TC12: BLANK OPTIONAL LABEL
    // ========================================

    @Test
    fun blankLabel_isTreatedAsAbsent() =
        runBlocking {

            val result = tool.execute(

                createCall(
                    label = "   "
                )
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertNull(
                launchedRequests.single().label
            )

            assertFalse(
                result.data.containsKey("label")
            )
        }
}
