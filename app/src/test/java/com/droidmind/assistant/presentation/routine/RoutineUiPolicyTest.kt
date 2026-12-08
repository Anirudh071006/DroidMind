package com.droidmind.assistant.presentation.routine

import com.droidmind.assistant.core.routine.RoutineKind
import com.droidmind.assistant.core.routine.RoutinePolicy
import org.junit.Assert.*
import org.junit.Test

class RoutineUiPolicyTest {
    @Test fun trimsTitle() { assertEquals("Study", RoutineUiPolicy.toSpec(" Study ", RoutineKind.REMINDER, 18, 0, 127)?.title) }
    @Test fun blankTitleRejected() { assertNull(RoutineUiPolicy.toSpec("   ", RoutineKind.REMINDER, 18, 0, 127)) }
    @Test fun longTitleRejected() { assertNull(RoutineUiPolicy.toSpec("x".repeat(81), RoutineKind.REMINDER, 18, 0, 127)) }
    @Test fun controlCharacterRejected() { assertNull(RoutineUiPolicy.toSpec("A\nB", RoutineKind.REMINDER, 18, 0, 127)) }
    @Test fun noDaysRejected() { assertNull(RoutineUiPolicy.toSpec("Study", RoutineKind.REMINDER, 18, 0, 0)) }
    @Test fun badTimeRejected() { assertNull(RoutineUiPolicy.toSpec("Study", RoutineKind.REMINDER, 24, 0, 127)); assertNull(RoutineUiPolicy.toSpec("Study", RoutineKind.REMINDER, 18, 60, 127)) }
    @Test fun dayToggleIsMondayFirst() { assertEquals(1, RoutineUiPolicy.toggleDay(0,0)); assertEquals(64, RoutineUiPolicy.toggleDay(0,6)); assertEquals(0, RoutineUiPolicy.toggleDay(64,6)) }
    @Test fun dayLabels() { assertEquals("Every day", RoutineUiPolicy.dayLabel(RoutinePolicy.DAILY)); assertEquals("Weekdays", RoutineUiPolicy.dayLabel(RoutinePolicy.WEEKDAYS)); assertEquals("Weekends", RoutineUiPolicy.dayLabel(96)); assertEquals("Mon, Sun", RoutineUiPolicy.dayLabel(65)) }
    @Test fun timeFormatting() { assertEquals("07:05 AM", RoutineUiPolicy.timeLabel(7,5)); assertEquals("12:00 AM", RoutineUiPolicy.timeLabel(0,0)); assertEquals("11:59 PM", RoutineUiPolicy.timeLabel(23,59)) }
    @Test fun afternoonAndNoonAreUnambiguous() { assertEquals("02:28 PM", RoutineUiPolicy.timeLabel(14,28)); assertEquals("12:00 PM", RoutineUiPolicy.timeLabel(12,0)) }
    @Test fun tuesdaySelectionIsDistinct() { assertEquals("Tue", RoutineUiPolicy.dayLabel(2)); assertEquals("Mon, Wed, Thu, Fri, Sat, Sun", RoutineUiPolicy.dayLabel(125)) }
    @Test fun handoffIsNotDelivery() { assertEquals("Submitted to Android", RoutineUiPolicy.statusLabel("HANDED_OFF")); assertEquals("Interrupted", RoutineUiPolicy.statusLabel("INTERRUPTED")); assertEquals("Unknown status", RoutineUiPolicy.statusLabel("UNKNOWN")) }
}
