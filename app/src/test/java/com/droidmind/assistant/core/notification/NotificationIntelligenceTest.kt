package com.droidmind.assistant.core.notification

import com.droidmind.assistant.core.notification.NotificationIntelligence as I
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class NotificationIntelligenceTest {
    private val gmail = "com.google.android.gm"
    private val wa = "com.whatsapp"
    private val now = Instant.parse("2026-12-08T06:00:00Z").toEpochMilli()
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun event(category: String = "email", app: String = gmail, time: Long = now) = I.Event(app, time, category)
    private fun summary(vararg events: I.Event, period: I.Period = I.Period.LAST_7_DAYS,
                        selected: Set<String> = setOf(gmail, wa)) = I.summarize(events.toList(), selected, period, now, zone)
    @Test fun reviewFirstCategories() { listOf("call", "alarm", "event", "reminder").forEach { assertEquals(I.Priority.REVIEW_FIRST, I.priority(it)) } }
    @Test fun normalCategories() { listOf("email", "msg").forEach { assertEquals(I.Priority.NORMAL, I.priority(it)) } }
    @Test fun lowAndUnknownCategories() { listOf("social", "other", "unknown").forEach { assertEquals(I.Priority.LOW, I.priority(it)) } }
    @Test fun groupsByApp() { assertEquals(mapOf("Gmail" to 2, "WhatsApp" to 1), summary(event(),event(),event(app=wa)).byApp) }
    @Test fun countsConsistent() { val s = summary(event(),event("call"),event("social")); assertEquals(3,s.total); assertEquals(s.total,s.byPriority.values.sum()); assertEquals(s.total,s.byCategory.values.sum()); assertEquals(s.total,s.byApp.values.sum()) }
    @Test fun excludesUnselectedAndUnsupported() { assertEquals(1,summary(event(),event(app=wa),event(app="unknown"),selected=setOf(gmail,"unknown")).total) }
    @Test fun todayUsesLocalMidnight() { val midnight = Instant.parse("2026-12-07T18:30:00Z").toEpochMilli(); assertEquals(midnight,I.Period.TODAY.cutoff(now,zone)); assertEquals(1,summary(event(time=midnight),event(time=midnight-1),period=I.Period.TODAY).total) }
    @Test fun last24HourBoundary() { val cutoff=now-86400000L; assertEquals(1,summary(event(time=cutoff),event(time=cutoff-1),period=I.Period.LAST_24_HOURS).total) }
    @Test fun retentionAndFutureExcluded() { val cutoff=now-NotificationCapturePolicy.RETENTION_MS; assertEquals(1,summary(event(time=cutoff),event(time=cutoff-1),event(time=now+1)).total) }
    @Test fun maxRowsBounded() { assertEquals(500,I.summarize(List(501){event()},setOf(gmail),I.Period.LAST_7_DAYS,now,zone).total) }
    @Test fun emptySummary() { val s=summary(); assertEquals(0,s.total); assertTrue(s.localText().contains("No stored events")); assertEquals(0,s.byPriority.values.sum()) }
    @Test fun cloudPayloadExcludesAppAndRawCategory() { val s=summary(event("Private message with OTP 123456"),event(app=wa)); val p=NotificationCloudSummary.prompt(s); listOf("Gmail","WhatsApp",gmail,wa,"123456",now.toString()).forEach { assertFalse(p.contains(it)) }; assertTrue(p.contains("Total stored events: 2")); assertTrue(p.contains("other: 1")) }
    @Test fun noInventedContentInstruction() { assertTrue(NotificationCloudSummary.prompt(summary(event())).contains("Do not infer message content")) }
}
