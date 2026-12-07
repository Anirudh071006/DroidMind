
package com.droidmind.assistant.agent.tools.utility

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

import org.junit.Assert.*
import org.junit.Test

class DateTimeToolTest {

    // ========================================
    // HELPER: CREATE DETERMINISTIC TOOL
    // ========================================

    private fun createTool(

        instant: String,

        timezone: String

    ): DateTimeTool {

        return DateTimeTool(

            clock = Clock.fixed(
                Instant.parse(instant),
                ZoneOffset.UTC
            ),

            zoneProvider = {
                ZoneId.of(timezone)
            }
        )
    }

    private fun validCall(): AgentToolCall {

        return AgentToolCall(
            toolName = "get_date_time"
        )
    }

    private fun value(

        result: AgentToolResult,

        key: String

    ): String? {

        return result.data[key]
            ?.jsonPrimitive
            ?.content
    }

    // ========================================
    // TC01: TOOL DEFINITION
    // ========================================

    @Test
    fun toolDefinition_isCorrect() {

        val tool = DateTimeTool()

        assertEquals(
            "get_date_time",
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
    // TC02: INDIA TIMEZONE AND DATE ROLLOVER
    // ========================================

    @Test
    fun indiaTimezone_returnsCorrectLocalDateAndTime() =
        runBlocking {

            val tool = createTool(

                instant =
                    "2026-12-05T20:00:00Z",

                timezone =
                    "Asia/Kolkata"
            )

            val call = validCall()

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.COMPLETED,
                result.status
            )

            assertEquals(
                call.id,
                result.callId
            )

            assertEquals(
                "2026-12-06",
                value(result, "date")
            )

            assertEquals(
                "Sunday",
                value(result, "day_of_week")
            )

            assertEquals(
                "01:30:00",
                value(result, "time_24_hour")
            )

            assertEquals(
                "01:30:00 AM",
                value(result, "time_12_hour")
            )

            assertEquals(
                "+05:30",
                value(result, "utc_offset")
            )

            assertEquals(
                "19800",
                value(result, "utc_offset_seconds")
            )

            assertEquals(
                "2026-12-06T01:30:00+05:30",
                value(result, "iso_datetime")
            )
        }

    // ========================================
    // TC03: UTC TIMEZONE
    // ========================================

    @Test
    fun utcTimezone_returnsCorrectOffset() =
        runBlocking {

            val tool = createTool(

                instant =
                    "2026-12-06T12:00:00Z",

                timezone =
                    "UTC"
            )

            val result =
                tool.execute(validCall())

            assertEquals(
                AgentToolStatus.COMPLETED,
                result.status
            )

            assertEquals(
                "12:00:00 PM",
                value(result, "time_12_hour")
            )

            assertEquals(
                "UTC",
                value(result, "timezone")
            )

            assertEquals(
                "Z",
                value(result, "utc_offset")
            )

            assertEquals(
                "0",
                value(result, "utc_offset_seconds")
            )
        }

    // ========================================
    // TC04: DAYLIGHT SAVING TIME
    // ========================================

    @Test
    fun newYorkTimezone_handlesDaylightSaving() =
        runBlocking {

            val summerTool = createTool(

                instant =
                    "2026-07-01T12:00:00Z",

                timezone =
                    "America/New_York"
            )

            val winterTool = createTool(

                instant =
                    "2026-12-01T12:00:00Z",

                timezone =
                    "America/New_York"
            )

            val summerResult =
                summerTool.execute(validCall())

            val winterResult =
                winterTool.execute(validCall())

            assertEquals(
                AgentToolStatus.COMPLETED,
                summerResult.status
            )

            assertEquals(
                AgentToolStatus.COMPLETED,
                winterResult.status
            )

            assertEquals(
                "-04:00",
                value(summerResult, "utc_offset")
            )

            assertEquals(
                "-05:00",
                value(winterResult, "utc_offset")
            )

            assertEquals(
                "true",
                value(
                    summerResult,
                    "is_daylight_saving"
                )
            )

            assertEquals(
                "false",
                value(
                    winterResult,
                    "is_daylight_saving"
                )
            )
        }

    // ========================================
    // TC05: INVALID TOOL NAME
    // ========================================

    @Test
    fun incorrectToolName_isBlocked() =
        runBlocking {

            val tool = DateTimeTool()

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
    // TC06: UNEXPECTED ARGUMENTS
    // ========================================

    @Test
    fun unexpectedArguments_areBlocked() =
        runBlocking {

            val tool = DateTimeTool()

            val call = AgentToolCall(

                toolName = "get_date_time",

                arguments = buildJsonObject {

                    put("force", true)
                }
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )
        }

    // ========================================
    // TC07: REAL SYSTEM CLOCK
    // ========================================

    @Test
    fun defaultClock_returnsCurrentSystemTime() =
        runBlocking {

            val tool = DateTimeTool()

            val before = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS)

            val result =
                tool.execute(validCall())

            val after = Instant.now()

            assertEquals(
                AgentToolStatus.COMPLETED,
                result.status
            )

            val returnedInstant = Instant.parse(

                requireNotNull(
                    value(result, "utc_datetime")
                )
            )

            assertFalse(
                returnedInstant.isBefore(before)
            )

            assertFalse(
                returnedInstant.isAfter(after)
            )

            assertEquals(
                ZoneId.systemDefault().id,
                value(result, "timezone")
            )
        }
}
