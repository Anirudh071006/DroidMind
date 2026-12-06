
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

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.put

import java.util.Locale
import javax.inject.Inject

// ============================================
// INTERNAL TIMER REQUEST MODEL
// ============================================

internal data class TimerRequest(
    val durationSeconds: Int,
    val label: String?
)

// ============================================
// ANDROID TIMER TOOL
// ============================================

class TimerTool internal constructor(

    private val launchTimer: suspend (TimerRequest) -> Boolean

) : AgentTool {

    // ========================================
    // HILT CONSTRUCTOR
    // ========================================

    @Inject
    constructor(
        @ApplicationContext context: Context
    ) : this(

        launchTimer = { request ->

            withContext(Dispatchers.Main) {

                try {

                    val intent = Intent(
                        AlarmClock.ACTION_SET_TIMER
                    ).apply {

                        putExtra(
                            AlarmClock.EXTRA_LENGTH,
                            request.durationSeconds
                        )

                        // Do not request bypassing Clock UI

                        putExtra(
                            AlarmClock.EXTRA_SKIP_UI,
                            false
                        )

                        // Optional timer label

                        request.label?.let { label ->

                            putExtra(
                                AlarmClock.EXTRA_MESSAGE,
                                label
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

        name = "set_timer",

        description =
            "Requests Android Clock to start a countdown timer. " +
                    "Convert hours and minutes into total seconds. " +
                    "Supported duration is 1 to 86400 seconds. " +
                    "Supports an optional timer label. " +
                    "Requires user confirmation.",

        parameters = listOf(

            AgentToolParameter(

                name = "duration_seconds",

                description =
                    "Total timer duration in seconds, " +
                            "from 1 to 86400.",

                type = AgentParameterType.INTEGER
            ),

            AgentToolParameter(

                name = "label",

                description =
                    "Optional timer label, maximum 100 characters.",

                type = AgentParameterType.STRING,

                required = false
            )
        ),

        risk = AgentToolRisk.DEVICE_STATE_CHANGE,

        requiresConfirmation = true
    )

    // ========================================
    // EXECUTE TIMER TOOL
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

        // Retrieve duration

        val durationSeconds =
            call.arguments.getValue("duration_seconds")
                .jsonPrimitive.int

        // ====================================
        // VALIDATE TIMER DURATION
        // ====================================

        if (
            durationSeconds !in
            MIN_DURATION_SECONDS..MAX_DURATION_SECONDS
        ) {

            return failure(

                call = call,

                message =
                    "Timer duration must be between " +
                            "1 second and 24 hours.",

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
                    "Timer label cannot exceed 100 characters.",

                status = AgentToolStatus.BLOCKED
            )
        }

        val label = rawLabel
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        // ====================================
        // PREPARE TIMER REQUEST
        // ====================================

        val request = TimerRequest(

            durationSeconds = durationSeconds,

            label = label
        )

        // ====================================
        // REQUEST ANDROID CLOCK
        // ====================================

        return try {

            val launched = launchTimer(request)

            if (!launched) {

                return failure(

                    call = call,

                    message =
                        "No compatible timer application is available."
                )
            }

            val hours = durationSeconds / 3600

            val minutes =
                (durationSeconds % 3600) / 60

            val seconds =
                durationSeconds % 60

            val formattedDuration = String.format(

                Locale.ROOT,

                "%02d:%02d:%02d",

                hours,

                minutes,

                seconds
            )

            val readableDuration =
                formatReadableDuration(durationSeconds)

            val labelDescription =
                if (label != null) {
                    " Label: $label."
                } else {
                    ""
                }

            // =================================
            // STRUCTURED TOOL RESULT
            // =================================

            AgentToolResult(

                callId = call.id,

                toolName = definition.name,

                status = AgentToolStatus.HANDED_OFF,

                message =
                    "Requested a timer for $readableDuration." +
                            labelDescription +
                            " Check your Clock app to verify the timer.",

                data = buildJsonObject {

                    put(
                        "duration_seconds",
                        durationSeconds
                    )

                    put("hours", hours)

                    put("minutes", minutes)

                    put("seconds", seconds)

                    put(
                        "formatted_duration",
                        formattedDuration
                    )

                    put(
                        "readable_duration",
                        readableDuration
                    )

                    label?.let {
                        put("label", it)
                    }

                    put("skip_ui", false)

                    put("launch_requested", true)

                    put(
                        "timer_start_verified",
                        false
                    )
                }
            )

        } catch (e: SecurityException) {

            failure(

                call = call,

                message =
                    "Android denied the timer request.",

                status = AgentToolStatus.BLOCKED
            )
        }
    }

    // ========================================
    // HUMAN-READABLE DURATION
    // ========================================

    private fun formatReadableDuration(
        durationSeconds: Int
    ): String {

        val hours = durationSeconds / 3600

        val minutes =
            (durationSeconds % 3600) / 60

        val seconds =
            durationSeconds % 60

        val parts = mutableListOf<String>()

        if (hours > 0) {

            parts.add(
                "$hours ${if (hours == 1) "hour" else "hours"}"
            )
        }

        if (minutes > 0) {

            parts.add(
                "$minutes ${if (minutes == 1) "minute" else "minutes"}"
            )
        }

        if (seconds > 0) {

            parts.add(
                "$seconds ${if (seconds == 1) "second" else "seconds"}"
            )
        }

        return parts.joinToString(" ")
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

    private companion object {

        const val MIN_DURATION_SECONDS = 1

        const val MAX_DURATION_SECONDS = 86_400
    }
}
