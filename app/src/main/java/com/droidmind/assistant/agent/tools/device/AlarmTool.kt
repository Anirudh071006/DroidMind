
package com.droidmind.assistant.agent.tools.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.validation.AgentArgumentValidator

import dagger.hilt.android.qualifiers.ApplicationContext

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.put

import java.util.Calendar
import java.util.Locale

import javax.inject.Inject

// ============================================
// INTERNAL ALARM REQUEST MODEL
// ============================================

internal data class AlarmRequest(

    val hour: Int,

    val minute: Int,

    val label: String?,

    val repeatDays: List<Int>
)

// ============================================
// ANDROID ALARM TOOL
// ============================================

class AlarmTool internal constructor(

    private val launchAlarm: suspend (AlarmRequest) -> Boolean

) : AgentTool {

    // ========================================
    // HILT CONSTRUCTOR
    // ========================================

    @Inject
    constructor(
        @ApplicationContext context: Context
    ) : this(

        launchAlarm = { request ->

            withContext(Dispatchers.Main) {

                try {

                    val intent = Intent(
                        AlarmClock.ACTION_SET_ALARM
                    ).apply {

                        putExtra(
                            AlarmClock.EXTRA_HOUR,
                            request.hour
                        )

                        putExtra(
                            AlarmClock.EXTRA_MINUTES,
                            request.minute
                        )

                        // Do not request bypassing Clock UI

                        putExtra(
                            AlarmClock.EXTRA_SKIP_UI,
                            false
                        )

                        // Optional alarm label

                        request.label?.let { label ->

                            putExtra(
                                AlarmClock.EXTRA_MESSAGE,
                                label
                            )
                        }

                        // Optional repeating weekdays

                        if (request.repeatDays.isNotEmpty()) {

                            putIntegerArrayListExtra(
                                AlarmClock.EXTRA_DAYS,
                                ArrayList(request.repeatDays)
                            )
                        }

                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK
                        )
                    }

                    context.startActivity(intent)

                    true

                } catch (e: ActivityNotFoundException) {

                    false
                }
            }
        }
    )

    private val validator = AgentArgumentValidator()

    // ========================================
    // TOOL DEFINITION
    // ========================================

    override val definition = AgentToolDefinition(

        name = "set_alarm",

        description =
            "Requests Android Clock to create or enable " +
                    "an alarm at a specified local time. " +
                    "Supports optional label and repeating weekdays. " +
                    "A one-time alarm uses the next applicable " +
                    "occurrence of the requested time. " +
                    "Specific calendar dates are not supported. " +
                    "Requires user confirmation.",

        parameters = listOf(

            AgentToolParameter(

                name = "hour",

                description =
                    "Alarm hour in 24-hour format, from 0 to 23.",

                type = AgentParameterType.INTEGER
            ),

            AgentToolParameter(

                name = "minute",

                description =
                    "Alarm minute, from 0 to 59.",

                type = AgentParameterType.INTEGER
            ),

            AgentToolParameter(

                name = "label",

                description =
                    "Optional alarm label, maximum 100 characters.",

                type = AgentParameterType.STRING,

                required = false
            ),

            AgentToolParameter(

                name = "repeat_days",

                description =
                    "Optional comma-separated weekday names: " +
                            "monday,tuesday,wednesday,thursday," +
                            "friday,saturday,sunday. " +
                            "Omit for a one-time alarm.",

                type = AgentParameterType.STRING,

                required = false
            )
        ),

        risk = AgentToolRisk.DEVICE_STATE_CHANGE,

        requiresConfirmation = true
    )

    // ========================================
    // EXECUTE ALARM TOOL
    // ========================================

    override suspend fun execute(
        call: AgentToolCall
    ): AgentToolResult {

        // Validate request schema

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

        // Retrieve validated numeric arguments

        val hour =
            call.arguments.getValue("hour")
                .jsonPrimitive.int

        val minute =
            call.arguments.getValue("minute")
                .jsonPrimitive.int

        // ====================================
        // VALIDATE TIME RANGE
        // ====================================

        if (hour !in 0..23) {

            return failure(

                call = call,

                message =
                    "Alarm hour must be between 0 and 23.",

                status = AgentToolStatus.BLOCKED
            )
        }

        if (minute !in 0..59) {

            return failure(

                call = call,

                message =
                    "Alarm minute must be between 0 and 59.",

                status = AgentToolStatus.BLOCKED
            )
        }

        // ====================================
        // VALIDATE OPTIONAL LABEL
        // ====================================

        val rawLabel =
            call.arguments["label"]
                ?.jsonPrimitive
                ?.content

        if (
            rawLabel != null &&
            rawLabel.length > 100
        ) {

            return failure(

                call = call,

                message =
                    "Alarm label cannot exceed 100 characters.",

                status = AgentToolStatus.BLOCKED
            )
        }

        val label = rawLabel
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        // ====================================
        // VALIDATE REPEATING WEEKDAYS
        // ====================================

        val rawRepeatDays =
            call.arguments["repeat_days"]
                ?.jsonPrimitive
                ?.content

        val repeatDayNames =
            parseRepeatDays(rawRepeatDays)

                ?: return failure(

                    call = call,

                    message =
                        "Invalid repeating weekdays. " +
                                "Use unique comma-separated weekday names.",

                    status = AgentToolStatus.BLOCKED
                )

        val calendarDays = repeatDayNames.map { day ->

            WEEKDAY_MAP.getValue(day)
        }

        // ====================================
        // PREPARE ALARM REQUEST
        // ====================================

        val request = AlarmRequest(

            hour = hour,

            minute = minute,

            label = label,

            repeatDays = calendarDays
        )

        // ====================================
        // REQUEST ANDROID CLOCK
        // ====================================

        return try {

            val launched = launchAlarm(request)

            if (!launched) {

                return failure(

                    call = call,

                    message =
                        "No compatible alarm application is available."
                )
            }

            val formattedTime = String.format(

                Locale.ROOT,

                "%02d:%02d",

                hour,

                minute
            )

            val repeatDescription =
                if (repeatDayNames.isEmpty()) {

                    "One-time alarm."

                } else {

                    "Repeating on " +
                            repeatDayNames.joinToString(", ") +
                            "."
                }

            val labelDescription =
                if (label != null) {

                    " Label: $label."

                } else {

                    ""
                }

            // =================================
            // STRUCTURED RESPONSE
            // =================================

            AgentToolResult(

                callId = call.id,

                toolName = definition.name,

                status = AgentToolStatus.HANDED_OFF,

                message =
                    "Requested an alarm for $formattedTime. " +
                            repeatDescription +
                            labelDescription +
                            " Check your Clock app to verify the alarm.",

                data = buildJsonObject {

                    put("hour", hour)

                    put("minute", minute)

                    put("formatted_time", formattedTime)

                    label?.let {
                        put("label", it)
                    }

                    put(

                        "repeat_days",

                        JsonArray(
                            repeatDayNames.map {
                                JsonPrimitive(it)
                            }
                        )
                    )

                    put(
                        "is_repeating",
                        repeatDayNames.isNotEmpty()
                    )

                    put("skip_ui", false)

                    put("launch_requested", true)

                    put("alarm_creation_verified", false)
                }
            )

        } catch (e: SecurityException) {

            failure(

                call = call,

                message =
                    "Android denied the alarm creation request.",

                status = AgentToolStatus.BLOCKED
            )
        }
    }

    // ========================================
    // PARSE REPEATING WEEKDAYS
    // ========================================

    private fun parseRepeatDays(
        raw: String?
    ): List<String>? {

        // Missing repeat_days means one-time alarm

        if (raw == null) {
            return emptyList()
        }

        if (
            raw.isBlank() ||
            raw.length > 100
        ) {
            return null
        }

        val days = raw.split(",").map { day ->

            day.trim().lowercase(Locale.ROOT)
        }

        if (days.size !in 1..7) {
            return null
        }

        // Reject invalid weekday names

        if (days.any { it !in WEEKDAY_MAP }) {
            return null
        }

        // Reject duplicate weekdays

        if (days.distinct().size != days.size) {
            return null
        }

        // Return days in consistent Monday-Sunday order

        return WEEKDAY_MAP.keys.filter { day ->

            day in days
        }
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

    // ========================================
    // TRUSTED WEEKDAY MAPPING
    // ========================================

    private companion object {

        val WEEKDAY_MAP = linkedMapOf(

            "monday" to Calendar.MONDAY,

            "tuesday" to Calendar.TUESDAY,

            "wednesday" to Calendar.WEDNESDAY,

            "thursday" to Calendar.THURSDAY,

            "friday" to Calendar.FRIDAY,

            "saturday" to Calendar.SATURDAY,

            "sunday" to Calendar.SUNDAY
        )
    }
}
