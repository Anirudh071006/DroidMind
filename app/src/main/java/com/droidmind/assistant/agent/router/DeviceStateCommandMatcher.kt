
package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import javax.inject.Inject

/**
 * Recognizes supported alarm and timer commands locally.
 *
 * This component only creates validated proposals.
 * It never executes or authorizes device-state changes.
 */
class DeviceStateCommandMatcher @Inject constructor(

    private val registry: AgentToolRegistry

) {

    // ========================================
    // MAIN COMMAND MATCHING
    // ========================================

    fun match(
        input: NormalizedIntentInput
    ): IntentRoutingResult? {

        val signals =
            IntentCommandPatterns.inspect(input)

        if (!signals.allowsSingleCommandMatching) {
            return null
        }

        val text = input.matchingText

        matchAlarm(text)?.let {
            return it
        }

        return matchTimer(text)
    }

    // ========================================
    // ALARM COMMAND MATCHING
    // ========================================

    private fun matchAlarm(
        text: String
    ): IntentRoutingResult? {

        // Alarm command without a specified time.

        if (MISSING_ALARM_TIME.matches(text)) {

            return clarification(
                "What time should I set the alarm for?"
            )
        }

        val match =
            ALARM_COMMAND_PATTERN.matchEntire(text)
                ?: return null

        val requestedTime =
            match.groupValues[1].trim()

        // ====================================
        // 12-HOUR FORMAT
        // Examples: 7 AM, 7:30 PM, 12 a.m.
        // ====================================

        val twelveHourMatch =
            TWELVE_HOUR_PATTERN.matchEntire(
                requestedTime
            )

        if (twelveHourMatch != null) {

            val hour =
                twelveHourMatch.groupValues[1]
                    .toInt()

            val minute =
                twelveHourMatch.groupValues[2]
                    .ifEmpty { "0" }
                    .toInt()

            val meridiem =
                twelveHourMatch.groupValues[3]

            if (
                hour !in 1..12 ||
                minute !in 0..59
            ) {

                return invalid(
                    "Please provide a valid 12-hour alarm time."
                )
            }

            // Convert AM/PM time into 24-hour format.

            val hour24 =

                (hour % 12) +
                    if (meridiem == "p") 12 else 0

            return createAlarmProposal(

                hour = hour24,

                minute = minute
            )
        }

        // ====================================
        // EXPLICIT 24-HOUR FORMAT
        // Examples: 06:45, 19:30, 00:00
        // ====================================

        val twentyFourHourMatch =
            TWENTY_FOUR_HOUR_PATTERN.matchEntire(
                requestedTime
            )

        if (twentyFourHourMatch != null) {

            val hour =
                twentyFourHourMatch.groupValues[1]
                    .toInt()

            val minute =
                twentyFourHourMatch.groupValues[2]
                    .toInt()

            if (
                hour !in 0..23 ||
                minute !in 0..59
            ) {

                return invalid(
                    "Please provide a valid 24-hour alarm time."
                )
            }

            return createAlarmProposal(

                hour = hour,

                minute = minute
            )
        }

        // ====================================
        // AMBIGUOUS OR INCOMPLETE TIME
        // Examples: 7, 7:30, 12
        // ====================================

        val ambiguousMatch =
            AMBIGUOUS_TIME_PATTERN.matchEntire(
                requestedTime
            )

        if (ambiguousMatch != null) {

            val hour =
                ambiguousMatch.groupValues[1]
                    .toInt()

            val minute =
                ambiguousMatch.groupValues[2]
                    .ifEmpty { "0" }
                    .toInt()

            if (
                hour !in 0..23 ||
                minute !in 0..59
            ) {

                return invalid(
                    "Please provide a valid alarm time."
                )
            }

            return if (hour in 1..12) {

                clarification(
                    "Do you mean $requestedTime AM " +
                        "or $requestedTime PM?"
                )

            } else {

                clarification(
                    "Please specify the time in HH:mm format."
                )
            }
        }

        // Unsupported formats, dates, repeating alarms
        // and labels must not be silently discarded.
        // Leave them for the future hybrid router.

        return null
    }

    // ========================================
    // CREATE ALARM PROPOSAL
    // ========================================

    private fun createAlarmProposal(

        hour: Int,

        minute: Int

    ): IntentRoutingResult {

        if (
            hour !in 0..23 ||
            minute !in 0..59
        ) {

            return invalid(
                "Invalid alarm time."
            )
        }

        val arguments = buildJsonObject {

            put("hour", hour)

            put("minute", minute)
        }

        return createProposal(

            toolName = "set_alarm",

            arguments = arguments
        )
    }

    // ========================================
    // TIMER COMMAND MATCHING
    // ========================================

    private fun matchTimer(
        text: String
    ): IntentRoutingResult? {

        // Timer command without a duration.

        if (MISSING_TIMER_DURATION.matches(text)) {

            return clarification(
                "How long should I set the timer for?"
            )
        }

        val match =
            TIMER_COMMAND_PATTERN.matchEntire(text)
                ?: return null

        val durationText =
            match.groupValues[1].trim()

        // A numeric duration without a unit is ambiguous.

        if (NUMBER_ONLY_PATTERN.matches(durationText)) {

            if (durationText.startsWith("-")) {

                return invalid(
                    "Timer duration must be positive."
                )
            }

            return clarification(
                "Do you mean $durationText seconds, " +
                    "minutes or hours?"
            )
        }

        // Require the complete duration to match.
        // This prevents silently ignoring extra text.

        if (
            !COMPLETE_DURATION_PATTERN.matches(
                durationText
            )
        ) {

            return null
        }

        var totalSeconds = 0L

        var previousUnitIndex = -1

        val parts =
            DURATION_PART_PATTERN.findAll(
                durationText
            )

        for (part in parts) {

            val amount =
                part.groupValues[1].toLong()

            val unit =
                part.groupValues[2]

            if (amount < 0L) {

                return invalid(
                    "Timer duration cannot contain negative values."
                )
            }

            // Enforce hours -> minutes -> seconds.
            // Duplicate units are rejected.

            val unitIndex = when (unit.first()) {

                'h' -> 0

                'm' -> 1

                's' -> 2

                else -> return null
            }

            if (unitIndex <= previousUnitIndex) {

                return invalid(
                    "Specify hours, minutes and seconds " +
                        "in order without repeating units."
                )
            }

            previousUnitIndex = unitIndex

            val multiplier = when (unitIndex) {

                0 -> 3600L

                1 -> 60L

                else -> 1L
            }

            totalSeconds += amount * multiplier

            if (totalSeconds > MAX_TIMER_SECONDS) {

                return invalid(
                    "Timer duration cannot exceed 24 hours."
                )
            }
        }

        if (totalSeconds < MIN_TIMER_SECONDS) {

            return invalid(
                "Timer duration must be at least one second."
            )
        }

        val arguments = buildJsonObject {

            put(
                "duration_seconds",
                totalSeconds.toInt()
            )
        }

        return createProposal(

            toolName = "set_timer",

            arguments = arguments
        )
    }

    // ========================================
    // VALIDATE AND CREATE TOOL PROPOSAL
    // ========================================

    private fun createProposal(

        toolName: String,

        arguments: JsonObject

    ): IntentRoutingResult {

        val definition =
            registry.getDefinition(toolName)

                ?: return invalid(
                    "The requested tool is unavailable."
                )

        // Only device-state actions with mandatory
        // confirmation are permitted in this matcher.

        if (
            definition.risk !=
                AgentToolRisk.DEVICE_STATE_CHANGE ||
            !definition.requiresConfirmation
        ) {

            return invalid(
                "The requested tool has incompatible safety metadata."
            )
        }

        val call = AgentToolCall(

            toolName = toolName,

            arguments = arguments
        )

        val validation =
            registry.validateCall(call)

        if (!validation.isValid) {

            return invalid(
                "Unable to prepare a valid tool request."
            )
        }

        // Proposal only.
        // The tool is not executed here.

        return IntentRoutingResult.Offline(call)
    }

    // ========================================
    // RESULT HELPERS
    // ========================================

    private fun invalid(
        message: String
    ): IntentRoutingResult.Invalid {

        return IntentRoutingResult.Invalid(
            message = message
        )
    }

    private fun clarification(
        question: String
    ): IntentRoutingResult.Clarification {

        return IntentRoutingResult.Clarification(
            question = question
        )
    }

    // ========================================
    // PATTERNS AND LIMITS
    // ========================================

    private companion object {

        const val MIN_TIMER_SECONDS = 1L

        const val MAX_TIMER_SECONDS = 86_400L

        // ------------------------------------
        // ALARM COMMAND PATTERNS
        // ------------------------------------

        const val ALARM_PREFIX =
            "(?:set|create) (?:an? |the )?alarm"

        val MISSING_ALARM_TIME = Regex(

            "$ALARM_PREFIX" +
                "(?: for me| for| at)?"
        )

        val ALARM_COMMAND_PATTERN = Regex(

            "$ALARM_PREFIX (?:for|at) (.+)"
        )

        val TWELVE_HOUR_PATTERN = Regex(

            "([0-9]{1,2})" +

                "(?::([0-9]{2}))?" +

                "\\s*([ap])\\.?m\\.?"
        )

        val TWENTY_FOUR_HOUR_PATTERN = Regex(

            "([0-9]{2}):([0-9]{2})"
        )

        val AMBIGUOUS_TIME_PATTERN = Regex(

            "([0-9]{1,2})" +

                "(?::([0-9]{2}))?"
        )

        // ------------------------------------
        // TIMER COMMAND PATTERNS
        // ------------------------------------

        const val TIMER_PREFIX =
            "(?:set|start|create) (?:an? |the )?timer"

        val MISSING_TIMER_DURATION = Regex(

            "$TIMER_PREFIX" +
                "(?: for me| for)?"
        )

        val TIMER_COMMAND_PATTERN = Regex(

            "$TIMER_PREFIX for (.+)"
        )

        val NUMBER_ONLY_PATTERN = Regex(

            "-?[0-9]{1,9}"
        )

        // Numeric values are bounded before conversion.
        // Supported units include full words and aliases.

        const val DURATION_PART =

            "(-?[0-9]{1,9})\\s*" +

                "(hours?|hrs?|h|" +

                "minutes?|mins?|m|" +

                "seconds?|secs?|s)"

        val DURATION_PART_PATTERN = Regex(

            DURATION_PART
        )

        // Accept up to three duration components.
        // Example: 1 hour 30 minutes and 15 seconds.

        val COMPLETE_DURATION_PATTERN = Regex(

            "$DURATION_PART" +

                "(?: (?:and )?$DURATION_PART){0,2}"
        )
    }
}
