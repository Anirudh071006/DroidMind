
package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import javax.inject.Inject

/**
 * Recognizes supported user-visible commands locally.
 *
 * This matcher never launches applications, opens settings,
 * initiates web requests or authorizes tool execution.
 */
class UserVisibleCommandMatcher @Inject constructor(

    private val registry: AgentToolRegistry

) {

    // ========================================
    // MAIN COMMAND MATCHING
    // ========================================

    fun match(
        input: NormalizedIntentInput
    ): IntentRoutingResult? {

        val signals =
            IntentCommandPatterns.inspect(input)

        // Avoid direct matching for ambiguous,
        // negated, quoted or educational requests.

        if (!signals.allowsSingleCommandMatching) {
            return null
        }

        // Settings must be checked before app launching.

        matchSettings(input.matchingText)?.let {
            return it
        }

        matchApplication(input.matchingText)?.let {
            return it
        }

        return matchWebSearch(input)
    }

    // ========================================
    // APPLICATION LAUNCH COMMANDS
    // ========================================

    private fun matchApplication(
        text: String
    ): IntentRoutingResult? {

        if (MISSING_APP_PATTERN.matches(text)) {

            return IntentRoutingResult.Clarification(

                question =
                    "Which application would you like to open?"
            )
        }

        val match =
            APP_COMMAND_PATTERN.matchEntire(text)
                ?: return null

        val requestedApp =
            match.groupValues[1].trim()

        val supportedApp =
            SUPPORTED_APPS[requestedApp]
                ?: return null

        return createProposal(

            toolName = "open_app",

            parameterName = "app_name",

            parameterValue = supportedApp
        )
    }

    // ========================================
    // ANDROID SETTINGS COMMANDS
    // ========================================

    private fun matchSettings(
        text: String
    ): IntentRoutingResult? {

        val match =
            SETTINGS_COMMAND_PATTERN.matchEntire(text)
                ?: return null

        val requestedScreen =
            match.groupValues[1].trim()

        val supportedScreen =
            SUPPORTED_SETTINGS[requestedScreen]
                ?: return null

        return createProposal(

            toolName = "open_settings",

            parameterName = "screen",

            parameterValue = supportedScreen
        )
    }

    // ========================================
    // WEB SEARCH COMMANDS
    // ========================================

    private fun matchWebSearch(
        input: NormalizedIntentInput
    ): IntentRoutingResult? {

        // Detect search commands without a query.

        if (
            MISSING_SEARCH_QUERY_PATTERN.matches(
                input.matchingText
            )
        ) {

            return IntentRoutingResult.Clarification(

                question =
                    "What would you like me to search for?"
            )
        }

        // Use case-preserving commandText instead
        // of normalized matchingText.
        //
        // Search payload capitalization and punctuation
        // must not be unnecessarily modified.

        val match =
            SEARCH_COMMAND_PATTERN.matchEntire(
                input.commandText
            ) ?: return null

        val query =
            match.groupValues[1].trim()

        if (query.isBlank()) {

            return IntentRoutingResult.Clarification(

                question =
                    "What would you like me to search for?"
            )
        }

        // Match the existing WebSearchTool limit.

        if (query.length > MAX_QUERY_LENGTH) {

            return invalid(
                "Search query cannot exceed 500 characters."
            )
        }

        // Prevent unexpected control characters
        // from being passed to the browser tool.

        if (query.any { Character.isISOControl(it) }) {

            return invalid(
                "Search query contains unsupported characters."
            )
        }

        return createProposal(

            toolName = "search_web",

            parameterName = "query",

            parameterValue = query
        )
    }

    // ========================================
    // VALIDATE AND CREATE TOOL PROPOSAL
    // ========================================

    private fun createProposal(

        toolName: String,

        parameterName: String,

        parameterValue: String

    ): IntentRoutingResult {

        val definition =
            registry.getDefinition(toolName)

                ?: return invalid(
                    "The requested tool is unavailable."
                )

        // This matcher is restricted to user-visible
        // actions that require explicit confirmation.

        if (
            definition.risk !=
                AgentToolRisk.USER_VISIBLE_ACTION ||
            !definition.requiresConfirmation
        ) {

            return invalid(
                "The requested tool has incompatible safety metadata."
            )
        }

        val arguments = buildJsonObject {

            put(
                parameterName,
                parameterValue
            )
        }

        val call = AgentToolCall(

            toolName = toolName,

            arguments = arguments
        )

        val validation =
            registry.validateCall(call)

        if (!validation.isValid) {

            return invalid(
                "Unable to prepare a valid tool request."
            )
        }

        // Return a proposal only.
        // Authorization and execution occur elsewhere.

        return IntentRoutingResult.Offline(call)
    }

    // ========================================
    // INVALID RESULT HELPER
    // ========================================

    private fun invalid(
        message: String
    ): IntentRoutingResult.Invalid {

        return IntentRoutingResult.Invalid(
            message = message
        )
    }

    // ========================================
    // COMMAND PATTERNS AND ALLOWLISTS
    // ========================================

    private companion object {

        const val MAX_QUERY_LENGTH = 500

        // ------------------------------------
        // APP COMMAND PATTERNS
        // ------------------------------------

        val APP_COMMAND_PATTERN = Regex(

            "(?:open|launch|start) " +
                "(?:the )?(.+)"
        )

        val MISSING_APP_PATTERN = Regex(

            "(?:open|launch|start)" +
                "(?: (?:an?|the|my) app)?"
        )

        // ------------------------------------
        // SETTINGS COMMAND PATTERN
        // ------------------------------------

        val SETTINGS_COMMAND_PATTERN = Regex(

            "(?:open|launch|show) " +
                "(?:the )?(.+)"
        )

        // ------------------------------------
        // WEB SEARCH COMMAND PATTERNS
        // ------------------------------------

        val MISSING_SEARCH_QUERY_PATTERN = Regex(

            "search (?:google|the web|web)" +
                "(?: for)?"
        )

        val SEARCH_COMMAND_PATTERN = Regex(

            "search[\\s\\p{Z}]+" +

                "(?:google|the[\\s\\p{Z}]+web|web)" +

                "[\\s\\p{Z}]+for" +

                "[\\s\\p{Z}]+(.+)",

            RegexOption.IGNORE_CASE
        )

        // ------------------------------------
        // SUPPORTED APPLICATIONS
        // ------------------------------------

        val SUPPORTED_APPS = mapOf(

            "youtube" to "YouTube",

            "whatsapp" to "WhatsApp",

            "whatsapp business" to
                "WhatsApp Business",

            "instagram" to "Instagram",

            "chrome" to "Chrome",

            "google chrome" to "Chrome",

            "gmail" to "Gmail",

            "google maps" to "Google Maps",

            "maps" to "Google Maps",

            "spotify" to "Spotify",

            "telegram" to "Telegram",
            "camera" to "Camera",
            "calculator" to "Calculator",
        )

        // ------------------------------------
        // SUPPORTED ANDROID SETTINGS
        // ------------------------------------

        val SUPPORTED_SETTINGS = mapOf(

            "settings" to "general",

            "phone settings" to "general",

            "general settings" to "general",

            "android settings" to "general",

            "wifi settings" to "wifi",

            "wi-fi settings" to "wifi",

            "wi fi settings" to "wifi",

            "bluetooth settings" to "bluetooth",

            "battery settings" to "battery",

            "battery saver settings" to "battery_saver",

            "display settings" to "display",

            "brightness settings" to "brightness",

            "sound settings" to "sound",

            "volume settings" to "volume",

            "location settings" to "location",

            "gps settings" to "gps",

            "storage settings" to "storage",

            "date and time settings" to "date_time",

            "date time settings" to "date_time"
        )
    }
}
