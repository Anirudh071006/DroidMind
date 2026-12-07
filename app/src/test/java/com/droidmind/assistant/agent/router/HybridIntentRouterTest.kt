package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class HybridIntentRouterTest {
    private class FakeTool(override val definition: AgentToolDefinition) : AgentTool {
        override suspend fun execute(call: AgentToolCall): AgentToolResult =
            error("Routing must never execute tools.")
    }

    private fun param(name: String, type: AgentParameterType = AgentParameterType.STRING) =
        AgentToolParameter(name = name, description = "Test $name", type = type)

    private fun tool(name: String, risk: AgentToolRisk, vararg parameters: AgentToolParameter) =
        FakeTool(AgentToolDefinition(
            name = name,
            description = "Test definition for $name",
            parameters = parameters.toList(),
            risk = risk,
            requiresConfirmation = risk != AgentToolRisk.READ_ONLY
        ))

    private val registry = AgentToolRegistry(tools = listOf(
        tool("get_battery_status", AgentToolRisk.READ_ONLY),
        tool("get_date_time", AgentToolRisk.READ_ONLY),
        tool("calculate", AgentToolRisk.READ_ONLY,
            param("operation"), param("left", AgentParameterType.NUMBER),
            param("right", AgentParameterType.NUMBER)),
        tool("open_app", AgentToolRisk.USER_VISIBLE_ACTION, param("app_name")),
        tool("open_settings", AgentToolRisk.USER_VISIBLE_ACTION, param("screen")),
        tool("search_web", AgentToolRisk.USER_VISIBLE_ACTION, param("query")),
        tool("set_alarm", AgentToolRisk.DEVICE_STATE_CHANGE,
            param("hour", AgentParameterType.INTEGER), param("minute", AgentParameterType.INTEGER)),
        tool("set_timer", AgentToolRisk.DEVICE_STATE_CHANGE,
            param("duration_seconds", AgentParameterType.INTEGER))
    ))

    private fun router(registry: AgentToolRegistry = this.registry): IntentRouter =
        HybridIntentRouter(
            IntentInputNormalizer(), ReadOnlyCommandMatcher(registry),
            UserVisibleCommandMatcher(registry), DeviceStateCommandMatcher(registry)
        )

    private val router = router()

    private fun offline(prompt: String, expectedTool: String): AgentToolCall {
        val result = router.route(prompt)
        assertTrue("Expected Offline for $prompt, got $result", result is IntentRoutingResult.Offline)
        val call = (result as IntentRoutingResult.Offline).call
        assertEquals(expectedTool, call.toolName)
        assertTrue(registry.validateCall(call).isValid)
        return call
    }

    @Test fun allEightTools_routeLocally() {
        mapOf(
            "Check my battery" to "get_battery_status",
            "What time is it?" to "get_date_time",
            "Calculate 125 multiplied by 8" to "calculate",
            "Open YouTube" to "open_app",
            "Open Wi-Fi settings" to "open_settings",
            "Search Google for Kotlin Flow" to "search_web",
            "Set an alarm for 7:30 PM" to "set_alarm",
            "Set a timer for 1 hour 30 minutes" to "set_timer"
        ).forEach { (prompt, tool) -> offline(prompt, tool) }
    }

    @Test fun normalizedCommand_preservesCorrectArguments() {
        val call = offline("  Could you please OPEN YOUTUBE!!!  ", "open_app")
        assertEquals(JsonPrimitive("YouTube"), call.arguments["app_name"])
    }

    @Test fun normalConversation_routesToChat() {
        listOf("Hello", "What is Kotlin?", "Tell me a joke", "Show me Kotlin examples")
            .forEach { assertEquals(IntentRoutingResult.Chat(it), router.route(it)) }
    }

    @Test fun negatedCommands_doNotEnterAgentRoute() {
        listOf("Don't open YouTube", "Never set a timer", "Do not check my battery")
            .forEach { assertEquals(IntentRoutingResult.Chat(it), router.route(it)) }
    }

    @Test fun educationalAndHypotheticalCommands_routeToChat() {
        listOf("How do I open YouTube in Kotlin?", "Explain how to set an alarm", "Suppose I open Instagram")
            .forEach { assertEquals(IntentRoutingResult.Chat(it), router.route(it)) }
    }

    @Test fun quotedCommands_routeToChat() {
        val prompt = "\"Open YouTube\""
        assertEquals(IntentRoutingResult.Chat(prompt), router.route(prompt))
    }

    @Test fun compoundActions_areNotPartiallyMatched() {
        listOf("Open YouTube and set a timer for 10 minutes", "Check my battery then open settings",
            "Open YouTube; open Instagram", "Open YouTube and Instagram")
            .forEach { assertEquals(IntentRoutingResult.Agent(it), router.route(it)) }
    }

    @Test fun unsupportedLocalAction_routesToAgent() {
        listOf("Set an alarm for tomorrow at 7 AM", "Set a timer for ten minutes", "Open an unknown application")
            .forEach { assertEquals(IntentRoutingResult.Agent(it), router.route(it)) }
    }

    @Test fun missingArguments_requestClarification() {
        listOf("Set an alarm", "Set a timer", "Open an app", "Search Google for")
            .forEach { assertTrue("Expected clarification for $it", router.route(it) is IntentRoutingResult.Clarification) }
    }

    @Test fun ambiguousArguments_requestClarification() {
        listOf("Set an alarm for 7", "Set a timer for 10", "10 % 3")
            .forEach { assertTrue(router.route(it) is IntentRoutingResult.Clarification) }
    }

    @Test fun invalidInputs_andInvalidArguments_doNotFallBack() {
        listOf("", "  ", "A".repeat(16001), "Calculate 10 / 0", "Set a timer for 25 hours", "Set an alarm for 25:00")
            .forEach { assertTrue("Expected Invalid for $it", router.route(it) is IntentRoutingResult.Invalid) }
    }

    @Test fun originalCloudPrompt_isPreserved() {
        val chat = "  Explain Kotlin coroutines.  "
        val agent = "  Please open YouTube and set a timer.  "
        assertEquals(IntentRoutingResult.Chat(chat), router.route(chat))
        assertEquals(IntentRoutingResult.Agent(agent), router.route(agent))
    }

    @Test fun remoteInformationQuestions_areNotLocalDeviceQueries() {
        listOf("What time is it in London?", "What is the current date in Tokyo?", "What is Kotlin?")
            .forEach { assertEquals(IntentRoutingResult.Chat(it), router.route(it)) }
    }

    @Test fun unavailableTool_doesNotFallBackToGemini() {
        assertTrue(router(AgentToolRegistry()).route("Check my battery") is IntentRoutingResult.Invalid)
    }
}
