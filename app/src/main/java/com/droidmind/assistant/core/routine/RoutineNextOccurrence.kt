package com.droidmind.assistant.core.routine

import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

/** Uses the same local-day, enable-time and durable claim rules as RoutinePolicy. */
object RoutineNextOccurrence {
    fun find(spec: RoutineSpec, now: ZonedDateTime, enabled: Boolean,
             enabledAt: Long, lastClaimedDay: Long): Instant? {
        if (!enabled) return null
        val today = now.toLocalDate()
        // A clock change can put the stored high-water mark ahead of today's date.
        if (lastClaimedDay >= LocalDate.MAX.toEpochDay()) return null
        val first = maxOf(today, Instant.ofEpochMilli(enabledAt).atZone(now.zone).toLocalDate(),
            if (lastClaimedDay < today.toEpochDay()) today else LocalDate.ofEpochDay(lastClaimedDay + 1))
        for (offset in 0L..7L) {
            val day = first.plusDays(offset)
            val scheduled = day.atTime(spec.hour, spec.minute).atZone(now.zone)
            if (scheduled.toLocalDate() != day) continue
            val eligibility = RoutinePolicy.eligibility(spec,
                if (scheduled.isBefore(now)) now else scheduled,
                true, enabledAt, lastClaimedDay)
            if (eligibility == RoutineEligibility.DUE) return scheduled.toInstant()
        }
        return null
    }
}
