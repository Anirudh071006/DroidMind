package com.droidmind.assistant.core.notification

/** Explicit per-request approval is enforced by the UI. This policy builds only fixed-vocabulary aggregates. */
object NotificationCloudSummary {
    fun prompt(summary: NotificationIntelligence.Summary): String =
        "Summarize these aggregate notification event counts in at most 100 words. " +
            "Do not infer message content, people, deadlines, actual urgency, or missed events. " +
            "State that categories are heuristic, events may include updates, and the history is bounded. " +
            "No tools or actions. Use only the following counts:\n" + summary.cloudPayload()
}
