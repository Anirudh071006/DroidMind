package com.droidmind.assistant.core.notification

/** Metadata only. Never pass notification extras, text, or remote input here. */
object NotificationCapturePolicy {
    const val MAX_ROWS = 500
    const val RETENTION_MS = 7L * 24 * 60 * 60 * 1000
    val supportedApps: Map<String, String> = linkedMapOf(
        "com.google.android.gm" to "Gmail",
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "org.telegram.messenger" to "Telegram",
        "com.google.android.calendar" to "Google Calendar"
    )

    fun selectedPackages(requested: Set<String>): Set<String> =
        requested.intersect(supportedApps.keys)

    fun canCapture(enabled: Boolean, granted: Boolean, selected: Set<String>,
                   packageName: String, sameProfile: Boolean, ongoing: Boolean,
                   summary: Boolean, secret: Boolean): Boolean =
        enabled && granted && sameProfile && !ongoing && !summary && !secret &&
            packageName in supportedApps && packageName in selected

    fun category(raw: String?): String = when (raw) {
        "msg", "email", "event", "reminder", "social", "call", "alarm" -> raw
        else -> "other"
    }

    fun validTimestamp(postedAt: Long, now: Long): Boolean =
        postedAt > 0 && postedAt >= now - RETENTION_MS && postedAt <= now
}
