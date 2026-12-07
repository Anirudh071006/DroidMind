
package com.droidmind.assistant.agent.tools.utility

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.validation.AgentArgumentValidator

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import java.time.Clock
import java.time.DateTimeException
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

import javax.inject.Inject

class DateTimeTool internal constructor(

    private val clock: Clock,

    private val zoneProvider: () -> ZoneId

) : AgentTool {

    // ========================================
    // HILT CONSTRUCTOR
    // ========================================

    @Inject
    constructor() : this(

        Clock.systemUTC(),

        { ZoneId.systemDefault() }
    )

    private val validator = AgentArgumentValidator()

    // ========================================
    // TOOL DEFINITION
    // ========================================

    override val definition = AgentToolDefinition(

        name = "get_date_time",

        description =
            "Retrieves the current device date, local time, " +
                    "day of the week, timezone and UTC offset.",

        parameters = emptyList(),

        risk = AgentToolRisk.READ_ONLY,

        requiresConfirmation = false
    )

    // ========================================
    // EXECUTE DATE AND TIME TOOL
    // ========================================

    override suspend fun execute(
        call: AgentToolCall
    ): AgentToolResult {

        // Validate incoming request

        val validation =
            validator.validate(definition, call)

        if (!validation.isValid) {

            return AgentToolResult(

                callId = call.id,

                toolName = call.toolName,

                status = AgentToolStatus.BLOCKED,

                message =
                    validation.errors.joinToString("; ")
            )
        }

        return try {

            // Retrieve a single consistent instant

            val instant = clock.instant()
                .truncatedTo(ChronoUnit.SECONDS)

            // Retrieve current device timezone

            val zoneId = zoneProvider()

            // Convert UTC instant into local date and time

            val now = instant.atZone(zoneId)

            // =================================
            // EXTRACT DATE INFORMATION
            // =================================

            val date =
                now.toLocalDate().toString()

            val dayOfWeek =
                now.dayOfWeek.getDisplayName(
                    TextStyle.FULL,
                    Locale.ENGLISH
                )

            // =================================
            // EXTRACT TIME INFORMATION
            // =================================

            val time24Hour =
                now.format(TIME_24_HOUR_FORMATTER)

            val time12Hour =
                now.format(TIME_12_HOUR_FORMATTER)

            // =================================
            // TIMEZONE INFORMATION
            // =================================

            val utcOffset = now.offset.id

            val offsetDisplay =
                if (utcOffset == "Z") {

                    "UTC+00:00"

                } else {

                    "UTC$utcOffset"
                }

            val formattedDate =
                now.format(DATE_FORMATTER)

            val isDaylightSaving =
                zoneId.rules.isDaylightSavings(
                    instant
                )

            // =================================
            // STRUCTURED TOOL RESULT
            // =================================

            AgentToolResult(

                callId = call.id,

                toolName = definition.name,

                status = AgentToolStatus.COMPLETED,

                message =
                    "Today is $formattedDate. " +
                            "The current local time is " +
                            "$time12Hour (${zoneId.id}, " +
                            "$offsetDisplay).",

                data = buildJsonObject {

                    put("date", date)

                    put("day_of_week", dayOfWeek)

                    put("time_24_hour", time24Hour)

                    put("time_12_hour", time12Hour)

                    put("timezone", zoneId.id)

                    put("utc_offset", utcOffset)

                    put(
                        "utc_offset_seconds",
                        now.offset.totalSeconds
                    )

                    put(
                        "is_daylight_saving",
                        isDaylightSaving
                    )

                    put(
                        "iso_datetime",
                        now.format(
                            DateTimeFormatter
                                .ISO_OFFSET_DATE_TIME
                        )
                    )

                    put(
                        "utc_datetime",
                        instant.toString()
                    )

                    put(
                        "epoch_millis",
                        instant.toEpochMilli()
                    )
                }
            )

        } catch (e: DateTimeException) {

            AgentToolResult(

                callId = call.id,

                toolName = definition.name,

                status = AgentToolStatus.FAILED,

                message =
                    "Unable to retrieve device date " +
                            "and time information."
            )
        }
    }

    // ========================================
    // DATE AND TIME FORMATTERS
    // ========================================

    private companion object {

        val TIME_24_HOUR_FORMATTER =
            DateTimeFormatter.ofPattern(
                "HH:mm:ss",
                Locale.ENGLISH
            )

        val TIME_12_HOUR_FORMATTER =
            DateTimeFormatter.ofPattern(
                "hh:mm:ss a",
                Locale.ENGLISH
            )

        val DATE_FORMATTER =
            DateTimeFormatter.ofPattern(
                "EEEE, d MMMM uuuu",
                Locale.ENGLISH
            )
    }
}
