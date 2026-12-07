package com.droidmind.assistant.presentation.assistant.agent

import com.droidmind.assistant.agent.model.AgentToolResult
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

    fun formatResults(results: List<AgentToolResult>): String = results.joinToString("\n\n") { result ->
        buildString {
            append(result.toolName.replace('_', ' '))
            append(" — ")
            append(result.status.name)
            append('\n')
            append(result.message)
            if (result.data.isNotEmpty()) {
                append('\n')
                append(result.data.toString())
            }
        }
    }

    /** Tool outcomes take precedence over model-generated assertions of success. */
    fun describe(result: AgentRunResult, previous: String = ""): String = when (result) {
        is AgentRunResult.Finished -> combine(result.status.name, result.message, formatResults(result.results))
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
