package com.droidmind.assistant.core.notification

import java.time.Instant
import java.time.ZoneId

/** Estimates from sanitized Android categories, not message meaning or urgency. */
object NotificationIntelligence {
    enum class Period(val label: String) {
        TODAY("Today"), LAST_24_HOURS("Last 24 hours"), LAST_7_DAYS("Last 7 days");
        fun cutoff(now: Long, zone: ZoneId): Long = when (this) {
            TODAY -> Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                .atStartOfDay(zone).toInstant().toEpochMilli()
            LAST_24_HOURS -> now - 24L * 60 * 60 * 1000
            LAST_7_DAYS -> now - NotificationCapturePolicy.RETENTION_MS
        }
    }
    enum class Priority(val label: String) {
        REVIEW_FIRST("Review first"), NORMAL("Normal"), LOW("Low / other")
    }
    data class Event(val packageName: String, val postedAt: Long, val category: String)
    data class Summary internal constructor(
        val period: Period, val total: Int,
        val byApp: Map<String, Int>, val byCategory: Map<String, Int>,
        val byPriority: Map<Priority, Int>
    ) {
        fun localText(): String = if (total == 0) "No stored events in this period."
        else "$total stored events. ${byPriority.getValue(Priority.REVIEW_FIRST)} categorized for review first, " +
            "${byPriority.getValue(Priority.NORMAL)} normal, ${byPriority.getValue(Priority.LOW)} low or other. " +
            "Priority is a category-based estimate, not a measure of actual urgency."

        /** Deliberately excludes app identities, timestamps, IDs and notification content. */
        fun cloudPayload(): String = buildString {
            appendLine("Period: ${period.label}")
            appendLine("Total stored events: $total")
            Priority.entries.forEach { appendLine("${it.label}: ${byPriority.getValue(it)}") }
            // Fixed vocabulary only. Unknown raw categories cannot become model input.
            CATEGORIES.forEach { appendLine("$it: ${byCategory[it] ?: 0}") }
        }.trimEnd()
    }
    private val CATEGORIES = listOf("msg", "email", "event", "reminder", "social", "call", "alarm", "other")
    fun priority(category: String): Priority = when (NotificationCapturePolicy.category(category)) {
        "call", "alarm", "event", "reminder" -> Priority.REVIEW_FIRST
        "msg", "email" -> Priority.NORMAL
        else -> Priority.LOW
    }
    fun summarize(events: List<Event>, selected: Set<String>, period: Period,
                  now: Long, zone: ZoneId): Summary {
        val allowed = NotificationCapturePolicy.selectedPackages(selected)
        val cutoff = period.cutoff(now, zone)
        val valid = events.asSequence().filter {
            it.packageName in allowed && NotificationCapturePolicy.validTimestamp(it.postedAt, now) &&
                it.postedAt >= cutoff
        }.sortedByDescending { it.postedAt }.take(NotificationCapturePolicy.MAX_ROWS).toList()
        val apps = valid.groupingBy { NotificationCapturePolicy.supportedApps.getValue(it.packageName) }
            .eachCount().toSortedMap()
        val categories = valid.groupingBy { NotificationCapturePolicy.category(it.category) }.eachCount()
        val priorities = valid.groupingBy { priority(it.category) }.eachCount()
        return Summary(period, valid.size, apps.toMap(), categories.toSortedMap(),
            Priority.entries.associateWith { priorities[it] ?: 0 })
    }
}
