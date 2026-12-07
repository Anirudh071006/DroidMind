
package com.droidmind.assistant.agent.tools.device

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import java.util.Calendar

import org.junit.Assert.*
import org.junit.Test

class AlarmToolTest {

    // ========================================
    // FAKE ALARM LAUNCHER
    // ========================================

    private val launchedRequests =
        mutableListOf<AlarmRequest>()

    private val tool = AlarmTool(

        launchAlarm = { request ->

            launchedRequests.add(request)

            true
        }
    )

    // ========================================
    // HELPER FUNCTION
    // ========================================

    private fun createCall(

        hour: Int = 7,

        minute: Int = 30,

        label: String? = null,

        repeatDays: String? = null

    ): AgentToolCall {

        return AgentToolCall(

            toolName = "set_alarm",

            arguments = buildJsonObject {

                put("hour", hour)

                put("minute", minute)

                label?.let {

                    put("label", it)
                }

                repeatDays?.let {

                    put("repeat_days", it)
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
            "set_alarm",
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
            4,
            tool.definition.parameters.size
        )
    }

    // ========================================
    // TC02: VALID ONE-TIME ALARM
    // ========================================

    @Test
    fun validAlarm_returnsHandedOffResult() =
        runBlocking {

            val call = createCall()

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(
                call.id,
                result.callId
            )

            val request =
                launchedRequests.single()

            assertEquals(7, request.hour)

            assertEquals(30, request.minute)

            assertNull(request.label)

            assertTrue(
                request.repeatDays.isEmpty()
            )

            assertEquals(
                "false",
                result.data["alarm_creation_verified"]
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
    // TC03: VALID TIME BOUNDARIES
    // ========================================

    @Test
    fun midnightAndLateNight_areAccepted() =
        runBlocking {

            val times = listOf(
                0 to 0,
                23 to 59
            )

            times.forEach { (hour, minute) ->

                val result = tool.execute(

                    createCall(
                        hour = hour,
                        minute = minute
                    )
                )

                assertEquals(
                    AgentToolStatus.HANDED_OFF,
                    result.status
                )
            }

            assertEquals(
                2,
                launchedRequests.size
            )
        }

    // ========================================
    // TC04: INVALID HOUR
    // ========================================

    @Test
    fun invalidHour_isBlocked() =
        runBlocking {

            listOf(-1, 24, 99).forEach { hour ->

                val result = tool.execute(
                    createCall(hour = hour)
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
    // TC05: INVALID MINUTE
    // ========================================

    @Test
    fun invalidMinute_isBlocked() =
        runBlocking {

            listOf(-1, 60, 90).forEach { minute ->

                val result = tool.execute(
                    createCall(minute = minute)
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
    // TC06: ALARM LABEL
    // ========================================

    @Test
    fun alarmLabel_isTrimmedAndPreserved() =
        runBlocking {

            val result = tool.execute(

                createCall(
                    label = "  Study Time  "
                )
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(
                "Study Time",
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
    // TC08: VALID REPEATING WEEKDAYS
    // ========================================

    @Test
    fun repeatingWeekdays_mapToCalendarConstants() =
        runBlocking {

            val result = tool.execute(

                createCall(

                    repeatDays =
                        " FRIDAY, Monday, Wednesday "
                )
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(

                listOf(

                    Calendar.MONDAY,

                    Calendar.WEDNESDAY,

                    Calendar.FRIDAY
                ),

                launchedRequests.single().repeatDays
            )

            assertEquals(
                "true",
                result.data["is_repeating"]
                    ?.jsonPrimitive
                    ?.content
            )
        }

    // ========================================
    // TC09: INVALID AND DUPLICATE WEEKDAYS
    // ========================================

    @Test
    fun invalidRepeatDays_areBlocked() =
        runBlocking {

            val invalidDays = listOf(

                "",

                "holiday",

                "monday,monday",

                "monday,",

                "monday,,friday"
            )

            invalidDays.forEach { days ->

                val result = tool.execute(

                    createCall(
                        repeatDays = days
                    )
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
    // TC10: INVALID ARGUMENT SCHEMA
    // ========================================

    @Test
    fun invalidArgumentSchema_isBlocked() =
        runBlocking {

            val calls = listOf(

                // Missing required minute

                AgentToolCall(

                    toolName = "set_alarm",

                    arguments = buildJsonObject {

                        put("hour", 7)
                    }
                ),

                // Incorrect hour type

                AgentToolCall(

                    toolName = "set_alarm",

                    arguments = buildJsonObject {

                        put("hour", "7")

                        put("minute", 30)
                    }
                ),

                // Unauthorized skip_ui argument

                AgentToolCall(

                    toolName = "set_alarm",

                    arguments = buildJsonObject {

                        put("hour", 7)

                        put("minute", 30)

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
    // TC11: CLOCK APPLICATION UNAVAILABLE
    // ========================================

    @Test
    fun unavailableClockApp_returnsFailure() =
        runBlocking {

            val unavailableTool = AlarmTool(

                launchAlarm = {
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

            assertFalse(result.isSuccessful)
        }

    // ========================================
    // TC12: SECURITY EXCEPTION
    // ========================================

    @Test
    fun deniedAlarmRequest_returnsBlockedResult() =
        runBlocking {

            val restrictedTool = AlarmTool(

                launchAlarm = {

                    throw SecurityException(
                        "Alarm request denied"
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

            assertFalse(result.isSuccessful)
        }
}
