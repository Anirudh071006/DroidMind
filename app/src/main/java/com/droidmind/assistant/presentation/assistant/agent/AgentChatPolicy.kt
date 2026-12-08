package com.droidmind.assistant.presentation.assistant.agent

import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.agent.model.AgentToolStatus
import com.droidmind.assistant.agent.orchestrator.AgentRunStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import com.droidmind.assistant.agent.orchestrator.AgentRunResult
import com.droidmind.assistant.agent.planner.AgentPlanningResult
import com.droidmind.assistant.agent.router.IntentRouter
import com.droidmind.assistant.agent.router.IntentRoutingResult
import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.MessageRole

/** Persist plain-text outcomes using the existing Room schema. No executable approval is persisted. */
internal object AgentChatPolicy {
    private const val PREFIX = "DroidMind agent outcome\n\n"

    fun mark(text: String): String = PREFIX + text
    fun isAgentOutcome(text: String): Boolean = text.startsWith(PREFIX)

    /** Fail closed: a replay may only reach the non-tool-enabled chatbot. */
    fun canReplayChat(router: IntentRouter, prompt: String): Boolean = try {
        router.route(prompt) is IntentRoutingResult.Chat
    } catch (_: Exception) { false }

    fun interruptedMessage(canReplay: Boolean): String = if (canReplay) {
        "The previous response did not finish. You can retry the request."
    } else {
        "The previous action request did not finish. Its outcome may be uncertain. Check your device. No action will be retried automatically."
    }

    fun interruptionWithOutcomes(known: String): String = combine(
        "Request stopped or failed. An in-flight action may already have been handed off. Check your device before trying again. No automatic retry.", known)

    /** Forward completed regular chat pairs only. Never implicitly upload stored native outcomes. */
    fun cloudHistory(history: List<ChatMessage>): List<ChatMessage> {
        val safe = mutableListOf<ChatMessage>()
        var previousUser: ChatMessage? = null
        for (message in history) {
            when (message.role) {
                MessageRole.USER -> previousUser = message
                MessageRole.ASSISTANT -> {
                    val user = previousUser
                    if (user != null && !isAgentOutcome(message.content)) {
                        safe.add(user)
                        safe.add(message)
                    }
                    previousUser = null
                }
            }
        }
        return safe.toList()
    }

    private val titles = mapOf(
        "get_battery_status" to "Battery status", "get_date_time" to "Current date and time",
        "calculate" to "Calculation", "open_app" to "Open app", "open_settings" to "Settings",
        "set_alarm" to "Alarm", "set_timer" to "Timer", "search_web" to "Web search"
    )

    // Keep the persisted marker for replay/history safety; strip it only at presentation boundaries.
    fun displayText(text: String): String {
        if (!isAgentOutcome(text)) return text
        val body = text.removePrefix(PREFIX)
        // Older versions persisted status headings and JSON objects on separate lines.
        // Only recognize that exact legacy structure. Do not modify ordinary AI messages.
        val lines = body.lines().toMutableList()
        if (lines.firstOrNull() in AgentRunStatus.entries.map { it.name }) {
            lines.removeAt(0)
            if (lines.isNotEmpty() && lines.first().isBlank()) lines.removeAt(0)
        }
        val legacyHeading = Regex("^([a-z][a-z0-9 ]*) — (COMPLETED|HANDED_OFF|FAILED|BLOCKED|CANCELLED)$")
        var legacyResult = false
        val cleaned = lines.mapNotNull { line ->
            val match = legacyHeading.matchEntire(line)
            val key = match?.groupValues?.get(1)?.replace(' ', '_')
            if (key != null && key in titles) {
                legacyResult = true
                val status = AgentToolStatus.valueOf(requireNotNull(match).groupValues[2])
                title(key, status)
            } else if (legacyResult && line.startsWith("{") && line.endsWith("}") &&
                runCatching { Json.parseToJsonElement(line) is JsonObject }.getOrDefault(false)) {
                null
            } else line
        }.toMutableList()
        if (legacyResult && cleaned.firstOrNull() == "All tool steps completed.") cleaned.removeAt(0)
        return cleaned.joinToString("\n").trim()
    }

    private fun title(toolName: String, status: AgentToolStatus): String {
        val label = titles[toolName] ?: "Requested action"
        val suffix = when (status) {
            AgentToolStatus.COMPLETED -> ""
            AgentToolStatus.HANDED_OFF -> " · Sent to Android"
            AgentToolStatus.BLOCKED -> " · Not authorized"
            AgentToolStatus.FAILED -> " · Failed"
            AgentToolStatus.CANCELLED -> " · Cancelled"
        }
        return label + suffix
    }

    fun formatResults(results: List<AgentToolResult>): String = results.joinToString("\n\n") { result ->
        title(result.toolName, result.status) + "\n" + result.message
    }

    /** Tool outcomes take precedence over model-generated assertions of success. */
    fun describe(result: AgentRunResult, previous: String = ""): String = when (result) {
        is AgentRunResult.Finished -> {
            val heading = when (result.status) {
                AgentRunStatus.COMPLETED -> if (result.results.isEmpty()) result.message else ""
                AgentRunStatus.HANDED_OFF -> "Requested action sent to Android. External completion is not verified."
                AgentRunStatus.PARTIAL -> "Some steps could not be completed. " + result.message
                AgentRunStatus.BLOCKED -> "Action blocked. " + result.message
                AgentRunStatus.FAILED -> "Request failed. " + result.message
                AgentRunStatus.CANCELLED -> "Request cancelled. " + result.message
            }
            combine(heading, formatResults(result.results))
        }
        is AgentRunResult.Ignored -> combine(result.message, previous)
        is AgentRunResult.AwaitingConfirmation -> combine("Approval required. No further action authorized.", previous)
        is AgentRunResult.Routed -> combine(when (val route = result.result) {
            is AgentPlanningResult.Chat -> "Request was routed to chat during planning. Please send the question again."
            is AgentPlanningResult.Reply -> "AI reply (no native tool execution recorded):\n" + route.text
            is AgentPlanningResult.Clarification -> route.question + "\n\nPlease send the complete command with this information."
            is AgentPlanningResult.Invalid -> route.message
            is AgentPlanningResult.Blocked -> route.message
            is AgentPlanningResult.Failure -> route.message
            is AgentPlanningResult.Ready -> "Unexpected planning result. No action authorized."
        }, previous)
    }

    private fun combine(vararg values: String): String = values.filter { it.isNotBlank() }.joinToString("\n\n")
}
