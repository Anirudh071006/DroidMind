package com.droidmind.assistant.agent.router

import javax.inject.Inject
import javax.inject.Singleton

/** Routes requests locally. Never executes tools or calls an AI service. */
@Singleton
class HybridIntentRouter @Inject constructor(
    private val normalizer: IntentInputNormalizer,
    private val readOnlyMatcher: ReadOnlyCommandMatcher,
    private val userVisibleMatcher: UserVisibleCommandMatcher,
    private val deviceStateMatcher: DeviceStateCommandMatcher
) : IntentRouter {

    override fun route(prompt: String): IntentRoutingResult {
        val input = normalizer.normalize(prompt)
            ?: return IntentRoutingResult.Invalid(
                "Enter a valid request of up to 16000 characters."
            )

        if (MultilingualOfflineCommands.isNegatedAction(prompt)) {
            return IntentRoutingResult.Chat(input.original)
        }

        // Translate only complete, explicitly recognized aliases. Reuse existing
        // matchers and validation, never send rewritten prompts to Gemini.
        MultilingualOfflineCommands.canonical(prompt)?.let { canonical ->
            val localInput = normalizer.normalize(canonical)
                ?: return IntentRoutingResult.Invalid("Invalid local command.")
            return readOnlyMatcher.match(localInput)
                ?: userVisibleMatcher.match(localInput)
                ?: deviceStateMatcher.match(localInput)
                ?: IntentRoutingResult.Clarification(
                    "This command could not be validated locally. Please enter the full command in English."
                )
        }

        val signals = IntentCommandPatterns.inspect(input)

        // Do not forward these contexts to the tool-enabled model.
        // These are conservative heuristics, not an authorization policy.
        if (signals.hasNegation ||
            signals.isEducationalOrHypothetical ||
            signals.hasQuotedContent
        ) {
            return IntentRoutingResult.Chat(input.original)
        }

        // Never match only the first part of a compound request.
        if (!signals.hasMultipleActions) {
            readOnlyMatcher.match(input)?.let { return it }
            userVisibleMatcher.match(input)?.let { return it }
            deviceStateMatcher.match(input)?.let { return it }
        }

        // Narrow fallback: action-like prompts related to available tools.
        // Keep informational questions (e.g. time in another city) in Chat.
        val actionFallback = ACTION_FALLBACK.containsMatchIn(input.matchingText)
        val compoundFallback = signals.hasMultipleActions &&
            signals.looksLikeActionRequest &&
            COMPOUND_ACTION.containsMatchIn(input.matchingText)

        return if (actionFallback || compoundFallback) {
            IntentRoutingResult.Agent(input.original)
        } else {
            IntentRoutingResult.Chat(input.original)
        }
    }

    private companion object {
        val ACTION_FALLBACK = Regex(
            "^(?:" +
                "(?:open|launch)\\b|" +
                "(?:set|create|start)\\s+(?:(?:an?|the|my)\\s+)?(?:alarm|timer)\\b|" +
                "(?:check|show|tell me)\\s+(?:(?:my|the|current|phone's)\\s+)*(?:battery|time|date|day)\\b|" +
                "(?:start|show)\\s+.*\\b(?:settings|youtube|whatsapp|instagram|chrome|gmail|maps|spotify|telegram)\\b|" +
                "calculate\\b|" +
                "search\\s+(?:google|the web|web)\\b|" +
                "(?:enable|disable|turn)\\s+.*\\b(?:wi-fi|wifi|bluetooth|location|gps|battery saver)\\b" +
            ")"
        )

        val COMPOUND_ACTION = Regex(
            "(?:\\b(?:and\\s+(?:then\\s+)?|then\\s+|also\\s+)|[;,&]\\s*)" +
                "(?:open|launch|set|start|create|check|calculate|search)\\b"
        )
    }
}
