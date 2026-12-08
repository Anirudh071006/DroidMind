package com.droidmind.assistant.core.notification

import com.droidmind.assistant.core.notification.NotificationIntelligence as I
import com.droidmind.assistant.core.notification.NotificationChatQuery as Q
import org.junit.Test
import org.junit.Assert.*
import java.time.ZoneId

class NotificationDashboardQueryTest {
    private val gmail = "com.google.android.gm"
    private val whatsapp = "com.whatsapp"
    private fun stats(prompt: String) = Q.parse(prompt) as Q.Request.Stats
    @Test fun summaryDefaultsToToday() { assertEquals(I.Period.TODAY, stats("Summarize my notifications").period) }
    @Test fun countAndPolitePrefix() { assertTrue(stats("Could you please count my notifications today?").countOnly) }
    @Test fun last24Hours() { assertEquals(I.Period.LAST_24_HOURS, stats("How many notifications in the last 24 hours?").period) }
    @Test fun rollingWeek() { assertEquals(I.Period.LAST_7_DAYS, stats("Summarize notification activity this week").period) }
    @Test fun appCount() {
        val query = stats("Show my Gmail notification count")
        assertEquals(gmail, query.filter.packageName); assertTrue(query.countOnly)
    }
    @Test fun appBreakdown() { assertEquals(whatsapp, stats("Show notifications from WhatsApp last 7 days").filter.packageName) }
    @Test fun priorityFilter() { assertEquals(I.Priority.REVIEW_FIRST, stats("Show notifications to review first").filter.priority) }
    @Test fun unsupportedRequestsNeverReadRecords() {
        listOf("Did I receive any placement-related notifications?", "Show notifications from Instagram",
            "Show my Gmail notification count and open YouTube", "What important notifications did I miss today?",
            "Summarize my notifications yesterday").forEach { assertEquals(Q.Request.Unsupported, Q.parse(it)) }
    }
    @Test fun ordinaryAndNegatedRequestsStayOutsideQuery() {
        listOf("Hello", "Open YouTube", "Explain notification listeners", "How do I show notifications in Kotlin?",
            "Show notifications in Kotlin", "Don't show my notifications", "\"Show my notifications\"").forEach { assertNull(Q.parse(it)) }
    }
    @Test fun invalidControlOrOversizedInput() { assertNull(Q.parse("Show my notifications\u0000")); assertNull(Q.parse("a".repeat(16001))) }
    @Test fun filterIntersection() {
        val f = NotificationDashboardFilter(gmail, "event", I.Priority.REVIEW_FIRST)
        assertTrue(f.matches(I.Event(gmail, 1, "event")))
        assertFalse(f.matches(I.Event(gmail, 1, "email")))
        assertFalse(f.matches(I.Event(whatsapp, 1, "event")))
        assertFalse(NotificationDashboardFilter(gmail, "event", I.Priority.NORMAL).matches(I.Event(gmail, 1, "event")))
    }
    @Test fun unknownCategoryUsesSanitizedOther() { assertTrue(NotificationDashboardFilter(category="other").matches(I.Event(gmail,1,"unknown"))) }
    @Test fun allFilterIsUnfiltered() { assertTrue(NotificationDashboardFilter().isUnfiltered); assertFalse(NotificationDashboardFilter(category="msg").isUnfiltered) }
    @Test fun unknownAppAndCategoryRejected() {
        assertTrue(runCatching { NotificationDashboardFilter(packageName="arbitrary") }.isFailure)
        assertTrue(runCatching { NotificationDashboardFilter(category="raw text") }.isFailure)
    }
    @Test fun emptyResultExplicitAndBounded() {
        val r=stats("Show my Gmail notification count")
        val summary=I.summarize(emptyList(),setOf(gmail),r.period,1_800_000_000_000L,ZoneId.of("UTC"))
        val text=Q.format(r,summary)
        assertTrue(text.contains("Stored notification events: 0")); assertTrue(text.contains("500 events"))
        assertTrue(text.contains("No message content"))
    }
}
