package com.droidmind.assistant.core.processing

import com.droidmind.assistant.agent.router.IntentRoutingResult

/** This policy controls ordinary assistant requests, not independently approved cloud features. */
enum class AssistantProcessingMode { AUTO, LOCAL_COMMANDS_ONLY }
enum class AssistantConnectivity { AVAILABLE, UNAVAILABLE, UNKNOWN }

object AssistantProcessingPolicy {
    fun modeFromStored(value: String?): AssistantProcessingMode =
        AssistantProcessingMode.entries.firstOrNull { it.name == value } ?: AssistantProcessingMode.AUTO

    fun requiresCloud(route: IntentRoutingResult): Boolean =
        route is IntentRoutingResult.Chat || route is IntentRoutingResult.Agent

    fun blockedReason(route: IntentRoutingResult, mode: AssistantProcessingMode,
                      connectivity: AssistantConnectivity): String? {
        if (!requiresCloud(route)) return null
        return when {
            mode == AssistantProcessingMode.LOCAL_COMMANDS_ONLY ->
                "This request needs Gemini. Local commands only is enabled. Choose Auto in Settings to use cloud AI. No action was started."
            connectivity == AssistantConnectivity.UNAVAILABLE ->
                "This request needs an internet connection. Try a supported local command or reconnect and send it again. No action was started."
            else -> null
        }
    }
}
