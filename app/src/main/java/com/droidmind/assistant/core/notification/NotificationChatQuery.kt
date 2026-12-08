package com.droidmind.assistant.core.notification

import java.util.Locale
import com.droidmind.assistant.core.notification.NotificationIntelligence as I

/** A deliberately narrow grammar. Matched requests stay entirely outside normal chat/history. */
object NotificationChatQuery {
    sealed interface Request {
        data class Stats(val period: I.Period, val filter: NotificationDashboardFilter = NotificationDashboardFilter(),
                         val countOnly: Boolean = false) : Request
        data object Unsupported : Request
    }
    private val apps = mapOf(
        "gmail" to "com.google.android.gm", "whatsapp" to "com.whatsapp",
        "whatsapp business" to "com.whatsapp.w4b", "telegram" to "org.telegram.messenger",
        "google calendar" to "com.google.android.calendar"
    )
    private val spaces = Regex("[\\s\\p{Z}]+")
    private val suffix = Regex(" (today|(?:in the |in |over the )?last 24 hours|(?:in the |in |over the )?last 7 days|this week)$")
    private val appCount = Regex("(?:show(?: me)? (?:my )?|what is my |what's my )(.+) notification count")
    private val appShow = Regex("show(?: me)? (?:my )?notifications from (.+)")
    private val personal = Regex("^(?:summarize|show|list|count|how many|did i receive|what|what did i miss|what is my|what's my)\\b.*\\bnotifications?\\b.*$")
    private val educational = Regex("\\b(?:in kotlin|in java|in android studio|programmatically|source code|code example)\\b")
    private val negative = Regex("\\b(?:not|never|don't|dont|no)\\b")

    fun parse(prompt: String): Request? {
        if (prompt.length > 16000 || prompt.any { Character.isISOControl(it) && it != '\t' }) return null
        var text = prompt.trim().replace('’', '\'').replace(spaces, " ").lowercase(Locale.ROOT)
            .trimEnd('.', '?', '!').trimEnd()
        text = text.removePrefix("please ")
        if (negative.containsMatchIn(text) || educational.containsMatchIn(text)) return null
        if (text.startsWith("can you ")) text = text.removePrefix("can you ").removePrefix("please ")
        if (text.startsWith("could you ")) text = text.removePrefix("could you ").removePrefix("please ")
        var period = I.Period.TODAY
        suffix.find(text)?.let { match ->
            period = when {
                match.value.contains("24 hours") -> I.Period.LAST_24_HOURS
                match.value.contains("7 days") || match.value.contains("this week") -> I.Period.LAST_7_DAYS
                else -> I.Period.TODAY
            }
            text = text.substring(0, match.range.first)
        }
        when (text) {
            "summarize my notifications", "summarize notifications", "summarize notification activity",
            "show my notifications", "show notifications" -> return Request.Stats(period)
            "how many notifications", "how many notifications did i receive", "count my notifications",
            "show my notification count" -> return Request.Stats(period, countOnly = true)
            "show notifications to review first", "show my notifications to review first",
            "show my important notifications", "show important notifications" -> return Request.Stats(period,
                NotificationDashboardFilter(priority = I.Priority.REVIEW_FIRST))
        }
        appCount.matchEntire(text)?.let { m ->
            val app = apps[m.groupValues[1]] ?: return Request.Unsupported
            return Request.Stats(period, NotificationDashboardFilter(packageName = app), countOnly = true)
        }
        appShow.matchEntire(text)?.let { m ->
            val app = apps[m.groupValues[1]] ?: return Request.Unsupported
            return Request.Stats(period, NotificationDashboardFilter(packageName = app))
        }
        // Do not silently drop extra clauses, dates, or content requests.
        return if (personal.matches(text)) Request.Unsupported else null
    }

    const val help = "I can summarize stored notification counts by app, period or category-based priority. " +
        "I cannot read message contents, identify placement updates or infer actual urgency or missed messages. " +
        "Try: Summarize my notifications, Show my Gmail notification count, or How many notifications today?"

    fun format(request: Request.Stats, summary: I.Summary): String = buildString {
        appendLine(summary.period.label)
        request.filter.packageName?.let { appendLine(NotificationCapturePolicy.supportedApps.getValue(it)) }
        request.filter.priority?.let { appendLine("Category estimate: ${it.label}") }
        if (request.countOnly) appendLine("Stored notification events: ${summary.total}")
        else {
            appendLine(summary.localText())
            if (summary.byApp.isNotEmpty()) {
                appendLine(); appendLine("By application:")
                summary.byApp.forEach { (app, count) -> appendLine("$app: $count") }
            }
        }
        appendLine(); append("Selected apps only; up to 500 events over 7 days. Updates may count separately. " +
            "No message content or actual urgency is assessed. 'This week' means the last 7 days.")
    }
}
