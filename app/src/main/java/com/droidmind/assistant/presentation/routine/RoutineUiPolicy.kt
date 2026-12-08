package com.droidmind.assistant.presentation.routine

import com.droidmind.assistant.core.routine.RoutineKind
import com.droidmind.assistant.core.routine.RoutinePolicy
import com.droidmind.assistant.core.routine.RoutineSpec
import java.util.Locale

internal object RoutineUiPolicy {
    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun toSpec(title: String, kind: RoutineKind, hour: Int, minute: Int, daysMask: Int): RoutineSpec? =
        try { RoutineSpec(title.trim(), kind, hour, minute, daysMask) }
        catch (_: IllegalArgumentException) { null }

    fun toggleDay(mask: Int, day: Int): Int {
        require(mask in 0..RoutinePolicy.DAILY && day in days.indices)
        return mask xor (1 shl day)
    }

    fun dayLabel(mask: Int): String = when (mask) {
        RoutinePolicy.DAILY -> "Every day"
        RoutinePolicy.WEEKDAYS -> "Weekdays"
        96 -> "Weekends"
        else -> days.filterIndexed { index, _ -> mask and (1 shl index) != 0 }
            .joinToString(", ").ifEmpty { "No days selected" }
    }

    fun timeLabel(hour: Int, minute: Int): String {
        require(hour in 0..23 && minute in 0..59)
        val displayHour = (hour % 12).let { if (it == 0) 12 else it }
        return String.format(Locale.ROOT, "%02d:%02d %s", displayHour, minute, if (hour < 12) "AM" else "PM")
    }
    fun kindLabel(kind: String): String = when (kind) {
        RoutineKind.REMINDER.name -> "Reminder"
        RoutineKind.BATTERY_CHECK.name -> "Battery check"
        else -> "Unsupported routine"
    }
    fun statusLabel(status: String): String = when (status) {
        "STARTED" -> "In progress"
        "COMPLETED" -> "Completed"
        "HANDED_OFF" -> "Submitted to Android"
        "BLOCKED" -> "Blocked"
        "FAILED" -> "Failed"
        "INTERRUPTED" -> "Interrupted"
        else -> "Unknown status"
    }
}
