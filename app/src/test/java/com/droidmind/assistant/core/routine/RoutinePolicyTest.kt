package com.droidmind.assistant.core.routine

import java.time.ZonedDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class RoutinePolicyTest {
    private val spec = RoutineSpec("Study", RoutineKind.REMINDER, 18, 0, RoutinePolicy.DAILY)
    private val base = ZonedDateTime.parse("2026-12-08T18:00:00+05:30[Asia/Kolkata]")
    private fun due(time: ZonedDateTime = base, s: RoutineSpec = spec, enabled: Boolean = true,
                    enabledAt: Long = 0L, last: Long = Long.MIN_VALUE) = RoutinePolicy.due(s, time, enabled, enabledAt, last)
    @Test fun exactTime() { assertTrue(due()) }
    @Test fun beforeTime() { assertFalse(due(base.minusMinutes(1))) }
    @Test fun graceBoundary() { assertTrue(due(base.plusMinutes(120))); assertFalse(due(base.plusMinutes(121))) }
    @Test fun disabled() { assertFalse(due(enabled = false)) }
    @Test fun noBackfillAfterEnable() { assertFalse(due(base.plusMinutes(5), enabledAt = base.plusSeconds(1).toInstant().toEpochMilli())) }
    @Test fun duplicateDay() { assertFalse(due(last = base.toLocalDate().toEpochDay())) }
    @Test fun backwardDate() { assertFalse(due(last = base.toLocalDate().toEpochDay()+1)) }
    @Test fun nextDay() { assertTrue(due(base.plusDays(1), last = base.toLocalDate().toEpochDay())) }
    @Test fun weekdays() { assertTrue(due(s = spec.copy(daysMask = RoutinePolicy.WEEKDAYS))); assertFalse(due(base.plusDays(4), s = spec.copy(daysMask = RoutinePolicy.WEEKDAYS))) }
    @Test fun noMidnightCatchup() { assertFalse(due(base.plusHours(6).plusMinutes(1), s = spec.copy(hour = 23, minute = 59))) }
    @Test fun dstGap() { val now = ZonedDateTime.of(2026,3,8,3,30,0,0,ZoneId.of("America/New_York")); assertTrue(due(now, s = spec.copy(hour=2,minute=30))) }
    @Test fun eligibilityExplainsSkippedOccurrences() {
        fun reason(time: ZonedDateTime = base, s: RoutineSpec = spec, enabled: Boolean = true,
                   enabledAt: Long = 0L, last: Long = Long.MIN_VALUE) =
            RoutinePolicy.eligibility(s, time, enabled, enabledAt, last)
        assertEquals(RoutineEligibility.DUE, reason())
        assertEquals(RoutineEligibility.DISABLED, reason(enabled = false))
        assertEquals(RoutineEligibility.FUTURE, reason(base.minusMinutes(1)))
        assertEquals(RoutineEligibility.EXPIRED, reason(base.plusMinutes(121)))
        assertEquals(RoutineEligibility.DAY_NOT_SELECTED, reason(s = spec.copy(daysMask = 1)))
        assertEquals(RoutineEligibility.ENABLED_TOO_LATE, reason(base.plusMinutes(1), enabledAt = base.plusSeconds(1).toInstant().toEpochMilli()))
        assertEquals(RoutineEligibility.ALREADY_CLAIMED, reason(last = base.toLocalDate().toEpochDay()))
    }
    @Test fun validation() {
        listOf({ spec.copy(title=" ") }, { spec.copy(hour=24) }, { spec.copy(minute=60) }, { spec.copy(daysMask=0) }, { spec.copy(title="a\nb") }).forEach {
            try { it(); fail("Expected validation failure") } catch (_: IllegalArgumentException) { }
        }
    }
}
