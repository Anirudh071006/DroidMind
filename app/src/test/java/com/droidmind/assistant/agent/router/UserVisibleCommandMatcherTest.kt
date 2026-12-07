
package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import kotlinx.serialization.json.JsonPrimitive

import org.junit.Assert.*
import org.junit.Test

class UserVisibleCommandMatcherTest {

    private val normalizer =
        IntentInputNormalizer()

    // ========================================
    // FAKE TOOL
    // ========================================

    private class FakeTool(

        override val definition: AgentToolDefinition

    ) : AgentTool {

        override suspend fun execute(
            call: AgentToolCall
        ): AgentToolResult {

            error(
                "Command matching must never execute tools."
            )
        }
    }

    // ========================================
    // TEST TOOL DEFINITIONS
    // ========================================

    private fun createDefinition(

        name: String,

        parameter: String

    ): AgentToolDefinition {

        return AgentToolDefinition(

            name = name,

            description = "Test definition for $name.",

            parameters = listOf(

                AgentToolParameter(

                    name = parameter,

                    description = "Required tool argument.",

                    type = AgentParameterType.STRING
                )
            ),

            risk = AgentToolRisk.USER_VISIBLE_ACTION,

            requiresConfirmation = true
        )
    }

    private val appDefinition =
        createDefinition(
            "open_app",
            "app_name"
        )

    private val settingsDefinition =
        createDefinition(
            "open_settings",
            "screen"
        )

    private val searchDefinition =
        createDefinition(
            "search_web",
            "query"
        )

    private val registry = AgentToolRegistry(

        tools = listOf(

            FakeTool(appDefinition),

            FakeTool(settingsDefinition),

            FakeTool(searchDefinition)
        )
    )

    private val matcher =
        UserVisibleCommandMatcher(registry)

    // ========================================
    // HELPERS
    // ========================================

    private fun match(

        prompt: String,

        commandMatcher: UserVisibleCommandMatcher =
            matcher

    ): IntentRoutingResult? {

        val input =
            normalizer.normalize(prompt)

                ?: throw AssertionError(
                    "Expected valid normalized input."
                )

        return commandMatcher.match(input)
    }

    private fun verifyProposal(

        prompt: String,

        toolName: String,

        parameterName: String,

        expectedValue: String

    ) {

        val result = match(prompt)

        assertTrue(

            "Expected offline route for: $prompt",

            result is IntentRoutingResult.Offline
        )

        val call =
            (result as IntentRoutingResult.Offline).call

        assertEquals(
            toolName,
            call.toolName
        )

        assertEquals(
            1,
            call.arguments.size
        )

        assertEquals(

            JsonPrimitive(expectedValue),

            call.arguments[parameterName]
        )

        assertTrue(
            registry.validateCall(call).isValid
        )

        val definition =
            registry.getDefinition(call.toolName)!!

        assertEquals(

            AgentToolRisk.USER_VISIBLE_ACTION,

            definition.risk
        )

        assertTrue(
            definition.requiresConfirmation
        )
    }

    // ========================================
    // TC01: ALL SUPPORTED APPLICATIONS
    // ========================================

    @Test
    fun supportedApps_generateCorrectProposals() {

        val applications = listOf(

            "YouTube",
            "WhatsApp",
            "WhatsApp Business",
            "Instagram",
            "Chrome",
            "Gmail",
            "Google Maps",
            "Spotify",
            "Telegram"
        )

        applications.forEach { app ->

            verifyProposal(

                prompt = "Open $app",

                toolName = "open_app",

                parameterName = "app_name",

                expectedValue = app
            )
        }
    }

    // ========================================
    // TC02: APPLICATION ALIASES
    // ========================================

    @Test
    fun appAliases_areMappedCorrectly() {

        verifyProposal(

            "Open Google Chrome",

            "open_app",

            "app_name",

            "Chrome"
        )

        verifyProposal(

            "Launch Maps",

            "open_app",

            "app_name",

            "Google Maps"
        )
    }

    // ========================================
    // TC03: POLITE COMMAND VARIATIONS
    // ========================================

    @Test
    fun politeAppCommands_areRecognized() {

        val prompts = listOf(

            "Please open YouTube",

            "Could you please open YouTube?",

            "OPEN YOUTUBE!!!",

            "Launch YouTube",

            "Start the YouTube"
        )

        prompts.forEach { prompt ->

            verifyProposal(

                prompt,

                "open_app",

                "app_name",

                "YouTube"
            )
        }
    }

    // ========================================
    // TC04: SETTINGS ROUTING PRIORITY
    // ========================================

    @Test
    fun settingsCommands_useSettingsTool() {

        verifyProposal(

            "Open Wi-Fi settings",

            "open_settings",

            "screen",

            "wifi"
        )

        verifyProposal(

            "Open settings",

            "open_settings",

            "screen",

            "general"
        )
    }

    // ========================================
    // TC05: SUPPORTED SETTINGS SCREENS
    // ========================================

    @Test
    fun supportedSettings_areMappedCorrectly() {

        val settings = mapOf(

            "phone settings" to "general",

            "wifi settings" to "wifi",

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

            "date and time settings" to "date_time"
        )

        settings.forEach { (command, screen) ->

            verifyProposal(

                "Open $command",

                "open_settings",

                "screen",

                screen
            )
        }
    }

    // ========================================
    // TC06: WEB SEARCH VARIATIONS
    // ========================================

    @Test
    fun webSearchCommands_generateProposals() {

        val prompts = listOf(

            "Search Google for Android tutorials",

            "Search the web for Android tutorials",

            "Search web for Android tutorials"
        )

        prompts.forEach { prompt ->

            verifyProposal(

                prompt,

                "search_web",

                "query",

                "Android tutorials"
            )
        }
    }

    // ========================================
    // TC07: SEARCH QUERY PRESERVATION
    // ========================================

    @Test
    fun searchQuery_preservesCaseAndPunctuation() {

        verifyProposal(

            "Please search Google for Kotlin Flow vs LiveData?",

            "search_web",

            "query",

            "Kotlin Flow vs LiveData?"
        )
    }

    // ========================================
    // TC08: SEARCH COMMAND WHITESPACE
    // ========================================

    @Test
    fun searchQuery_preservesInternalWhitespace() {

        verifyProposal(

            "Search   Google   for   Kotlin  Flow",

            "search_web",

            "query",

            "Kotlin  Flow"
        )
    }

    // ========================================
    // TC09: MISSING SEARCH QUERY
    // ========================================

    @Test
    fun missingSearchQuery_asksForClarification() {

        val prompts = listOf(

            "Search Google",

            "Search Google for",

            "Search the web",

            "Search the web for"
        )

        prompts.forEach { prompt ->

            assertTrue(

                match(prompt) is
                    IntentRoutingResult.Clarification
            )
        }
    }

    // ========================================
    // TC10: SEARCH QUERY LENGTH
    // ========================================

    @Test
    fun oversizedSearchQuery_isRejected() {

        val query =
            "A".repeat(501)

        assertTrue(

            match("Search Google for $query") is
                IntentRoutingResult.Invalid
        )

        val validQuery =
            "A".repeat(500)

        verifyProposal(

            "Search Google for $validQuery",

            "search_web",

            "query",

            validQuery
        )
    }

    // ========================================
    // TC11: SEARCH QUERY CONTROL CHARACTERS
    // ========================================

    @Test
    fun searchQueryWithControlCharacter_isRejected() {

        val result =
            match("Search Google for Kotlin\tFlow")

        assertTrue(

            result is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC12: NEGATED COMMANDS
    // ========================================

    @Test
    fun negatedCommands_doNotGenerateProposals() {

        val prompts = listOf(

            "Don't open YouTube",

            "Never open Bluetooth settings",

            "Do not search Google for Kotlin"
        )

        prompts.forEach { prompt ->

            assertNull(match(prompt))
        }
    }

    // ========================================
    // TC13: EDUCATIONAL AND HYPOTHETICAL
    // ========================================

    @Test
    fun educationalRequests_areNotMatched() {

        val prompts = listOf(

            "How do I open YouTube in Kotlin?",

            "Explain how to open settings",

            "Suppose I open Instagram",

            "Open YouTube programmatically"
        )

        prompts.forEach { prompt ->

            assertNull(match(prompt))
        }
    }

    // ========================================
    // TC14: QUOTED COMMANDS
    // ========================================

    @Test
    fun quotedCommands_areNotMatched() {

        assertNull(
            match("\"Open YouTube\"")
        )

        assertNull(
            match("`Open Bluetooth settings`")
        )
    }

    // ========================================
    // TC15: MULTIPLE ACTIONS
    // ========================================

    @Test
    fun multipleActions_areNotPartiallyMatched() {

        val prompts = listOf(

            "Open YouTube and open Instagram",

            "Open settings then launch Chrome",

            "Search Google for Kotlin; open Gmail",

            "Open YouTube\nOpen settings"
        )

        prompts.forEach { prompt ->

            assertNull(match(prompt))
        }
    }

    // ========================================
    // TC16: UNSUPPORTED OR INCOMPLETE COMMANDS
    // ========================================

    @Test
    fun unsupportedCommands_doNotGenerateProposals() {

        val prompts = listOf(

            "Open an unknown application",

            "Open developer settings",

            "Open YouTube and Instagram",

            "Enable Wi-Fi",

            "Hello",

            "Check my battery"
        )

        prompts.forEach { prompt ->

            assertNull(match(prompt))
        }

        assertTrue(

            match("Open an app") is
                IntentRoutingResult.Clarification
        )
    }

    // ========================================
    // TC17: MISSING TOOL
    // ========================================

    @Test
    fun unavailableTool_returnsInvalidResult() {

        val customMatcher =
            UserVisibleCommandMatcher(
                AgentToolRegistry()
            )

        val result = match(

            "Open YouTube",

            customMatcher
        )

        assertTrue(

            result is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC18: INCORRECT TOOL SCHEMA
    // ========================================

    @Test
    fun incompatibleSchema_isRejected() {

        val definition =
            appDefinition.copy(
                parameters = emptyList()
            )

        val customRegistry = AgentToolRegistry(

            tools = listOf(
                FakeTool(definition)
            )
        )

        val customMatcher =
            UserVisibleCommandMatcher(customRegistry)

        assertTrue(

            match(
                "Open YouTube",
                customMatcher
            ) is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC19: INCORRECT RISK METADATA
    // ========================================

    @Test
    fun incorrectRiskMetadata_isRejected() {

        val definition =
            appDefinition.copy(

                risk = AgentToolRisk.READ_ONLY
            )

        val customRegistry = AgentToolRegistry(

            tools = listOf(
                FakeTool(definition)
            )
        )

        val customMatcher =
            UserVisibleCommandMatcher(customRegistry)

        assertTrue(

            match(
                "Open YouTube",
                customMatcher
            ) is IntentRoutingResult.Invalid
        )
    }

    // ========================================
    // TC20: CONFIRMATION PROTECTION
    // ========================================

    @Test
    fun missingConfirmationRequirement_isRejected() {

        val definition =
            appDefinition.copy(

                requiresConfirmation = false
            )

        val customRegistry = AgentToolRegistry(

            tools = listOf(
                FakeTool(definition)
            )
        )

        val customMatcher =
            UserVisibleCommandMatcher(customRegistry)

        assertTrue(

            match(
                "Open YouTube",
                customMatcher
            ) is IntentRoutingResult.Invalid
        )
    }
}
