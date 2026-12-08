package com.droidmind.assistant.core.notification

import org.junit.Assert.*
import org.junit.Test

class NotificationCapturePolicyTest {
    private val p = NotificationCapturePolicy
    private val gmail = "com.google.android.gm"
    private fun can(enabled: Boolean = true, granted: Boolean = true,
        selected: Set<String> = setOf(gmail), app: String = gmail,
        same: Boolean = true, ongoing: Boolean = false, summary: Boolean = false,
        secret: Boolean = false) = p.canCapture(enabled, granted, selected, app, same, ongoing, summary, secret)

    @Test fun selectedAppAllowed() = assertTrue(can())
    @Test fun defaultOff() = assertFalse(can(enabled = false))
    @Test fun osAccessRequired() = assertFalse(can(granted = false))
    @Test fun noSelectionRejected() = assertFalse(can(selected = emptySet()))
    @Test fun otherAppRejected() = assertFalse(can(app = "com.whatsapp"))
    @Test fun unknownAppRejectedEvenIfSelected() = assertFalse(can(app = "unknown", selected = setOf("unknown")))
    @Test fun otherProfileRejected() = assertFalse(can(same = false))
    @Test fun ongoingRejected() = assertFalse(can(ongoing = true))
    @Test fun groupSummaryRejected() = assertFalse(can(summary = true))
    @Test fun secretRejected() = assertFalse(can(secret = true))
    @Test fun selectionSanitized() = assertEquals(setOf(gmail), p.selectedPackages(setOf(gmail, "unknown")))
    @Test fun categorySanitized() {
        assertEquals("email", p.category("email")); assertEquals("other", p.category("custom private value")); assertEquals("other", p.category(null))
    }
    @Test fun timestampBoundaries() {
        val now = 1_800_000_000_000L
        assertTrue(p.validTimestamp(now, now)); assertTrue(p.validTimestamp(now-p.RETENTION_MS, now))
        assertFalse(p.validTimestamp(now-p.RETENTION_MS-1, now)); assertFalse(p.validTimestamp(now+1, now))
    }
}
