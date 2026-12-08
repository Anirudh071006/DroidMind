package com.droidmind.assistant.core.notification

/** Local-only filters; never serialize these to a model prompt. */
data class NotificationDashboardFilter(
    val packageName: String? = null,
    val category: String? = null,
    val priority: NotificationIntelligence.Priority? = null
) {
    init {
        require(packageName == null || packageName in NotificationCapturePolicy.supportedApps)
        require(category == null || category in categories)
    }
    val isUnfiltered: Boolean get() = packageName == null && category == null && priority == null

    fun matches(event: NotificationIntelligence.Event): Boolean =
        (packageName == null || packageName == event.packageName) &&
            (category == null || category == NotificationCapturePolicy.category(event.category)) &&
            (priority == null || priority == NotificationIntelligence.priority(event.category))

    companion object {
        val categories = listOf("msg", "email", "event", "reminder", "social", "call", "alarm", "other")
    }
}
