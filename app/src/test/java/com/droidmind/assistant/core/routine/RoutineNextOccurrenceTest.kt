package com.droidmind.assistant.core.routine

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class RoutineNextOccurrenceTest {
    private val now = ZonedDateTime.parse("2026-12-08T15:19:00+05:30[Asia/Kolkata]")
    private val spec = RoutineSpec("Study reminder", RoutineKind.REMINDER, 15, 20, RoutinePolicy.DAILY)
    private fun next(time: ZonedDateTime = now, s: RoutineSpec = spec, enabled: Boolean = true,
                     enabledAt: Long = now.toInstant().toEpochMilli(), last: Long = Long.MIN_VALUE) =
        RoutineNextOccurrence.find(s, time, enabled, enabledAt, last)
    @Test fun upcomingMinute() { assertEquals(now.plusMinutes(1).toInstant(), next()) }
    @Test fun dueWithinGrace() { assertEquals(now.plusMinutes(1).toInstant(), next(now.plusMinutes(4))) }
    @Test fun disabled() { assertNull(next(enabled = false)) }
    @Test fun afterClaim() { assertEquals(now.plusDays(1).plusMinutes(1).toInstant(), next(last = now.toLocalDate().toEpochDay())) }
    @Test fun lateEnable() { assertEquals(now.plusDays(1).plusMinutes(1).toInstant(), next(now.plusMinutes(3), enabledAt = now.plusMinutes(2).toInstant().toEpochMilli())) }
    @Test fun expired() { assertEquals(now.plusDays(1).plusMinutes(1).toInstant(), next(now.plusHours(3))) }
    @Test fun selectedWeekday() { assertEquals(now.plusDays(6).plusMinutes(1).toInstant(), next(s = spec.copy(daysMask=1))) }
    @Test fun batteryUsesSamePolicy() { assertEquals(now.plusMinutes(1).toInstant(), next(s = spec.copy(kind=RoutineKind.BATTERY_CHECK))) }
    @Test fun backwardsDate() { assertEquals(now.plusDays(3).plusMinutes(1).toInstant(), next(last = now.toLocalDate().toEpochDay()+2)) }
}
