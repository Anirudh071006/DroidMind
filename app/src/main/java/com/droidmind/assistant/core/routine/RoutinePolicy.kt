package com.droidmind.assistant.core.routine

import java.time.ZonedDateTime
import java.time.Duration

enum class RoutineKind { REMINDER, BATTERY_CHECK }
enum class RoutineRunStatus { STARTED, COMPLETED, HANDED_OFF, BLOCKED, FAILED, INTERRUPTED }

data class RoutineSpec(val title: String, val kind: RoutineKind, val hour: Int,
    val minute: Int, val daysMask: Int) {
    init {
        require(title == title.trim() && title.length in 1..80 && title.none { it.isISOControl() })
        require(hour in 0..23 && minute in 0..59)
        require(daysMask in 1..127)
    }
}

enum class RoutineEligibility(val label: String) {
    DUE("Due"), DISABLED("Disabled"), ALREADY_CLAIMED("Already claimed or earlier date"),
    DAY_NOT_SELECTED("Today not selected"), INVALID_LOCAL_DATE("Invalid local schedule date"),
    ENABLED_TOO_LATE("Enabled after scheduled time"), FUTURE("Scheduled time not reached"),
    EXPIRED("Outside two-hour window")
}

object RoutinePolicy {
    const val DAILY = 127
    const val WEEKDAYS = 31 // Monday to Friday; bit 0 = Monday.
    const val MAX_ROUTINES = 50
    const val MAX_HISTORY = 200
    const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000
    const val GRACE_MINUTES = 120L

    /** Same local date only. No replay after backwards clock/date changes. */
    fun due(spec: RoutineSpec, now: ZonedDateTime, enabled: Boolean,
            enabledAt: Long, lastClaimedDay: Long): Boolean {
        return eligibility(spec, now, enabled, enabledAt, lastClaimedDay) == RoutineEligibility.DUE
    }

    fun eligibility(spec: RoutineSpec, now: ZonedDateTime, enabled: Boolean,
                    enabledAt: Long, lastClaimedDay: Long): RoutineEligibility {
        if (!enabled) return RoutineEligibility.DISABLED
        if (now.toLocalDate().toEpochDay() <= lastClaimedDay) return RoutineEligibility.ALREADY_CLAIMED
        if (spec.daysMask and (1 shl (now.dayOfWeek.value - 1)) == 0) return RoutineEligibility.DAY_NOT_SELECTED
        val scheduled = now.toLocalDate().atTime(spec.hour, spec.minute).atZone(now.zone)
        if (scheduled.toLocalDate() != now.toLocalDate()) return RoutineEligibility.INVALID_LOCAL_DATE
        if (scheduled.toInstant().toEpochMilli() < enabledAt) return RoutineEligibility.ENABLED_TOO_LATE
        val elapsed = Duration.between(scheduled.toInstant(), now.toInstant())
        if (elapsed.isNegative) return RoutineEligibility.FUTURE
        if (elapsed > Duration.ofMinutes(GRACE_MINUTES)) return RoutineEligibility.EXPIRED
        return RoutineEligibility.DUE
    }
}
