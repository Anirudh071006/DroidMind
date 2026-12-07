package com.droidmind.assistant.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.router.HybridIntentRouter
import com.droidmind.assistant.agent.router.IntentRoutingResult
import com.droidmind.assistant.di.IntentRouterEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntentRouterIntegrationTest {
    private lateinit var entryPoint: IntentRouterEntryPoint

    @Before fun setup() {
        val context = InstrumentationRegistry.getInstrumentation()
            .targetContext.applicationContext
        entryPoint = EntryPointAccessors.fromApplication(context, IntentRouterEntryPoint::class.java)
    }

    @Test fun injectedRouter_isSingleton() {
        val first = entryPoint.intentRouter()
        assertTrue(first is HybridIntentRouter)
        assertSame(first, entryPoint.intentRouter())
    }

    @Test fun allEightCommands_validateAgainstRealRegistry() {
        val router = entryPoint.intentRouter()
        val registry = entryPoint.agentToolRegistry()
        assertEquals(8, registry.toolCount)
        val commands = mapOf(
            "Check my battery" to "get_battery_status",
            "What time is it?" to "get_date_time",
            "Calculate 125 multiplied by 8" to "calculate",
            "Open YouTube" to "open_app",
            "Open Wi-Fi settings" to "open_settings",
            "Search Google for Kotlin Flow" to "search_web",
            "Set an alarm for 7:30 PM" to "set_alarm",
            "Set a timer for 10 minutes" to "set_timer"
        )
        commands.forEach { (prompt, name) ->
            val result = router.route(prompt)
            assertTrue("Expected Offline for $prompt", result is IntentRoutingResult.Offline)
            val call = (result as IntentRoutingResult.Offline).call
            assertEquals(name, call.toolName)
            assertTrue(registry.validateCall(call).isValid)
            val definition = requireNotNull(registry.getDefinition(name))
            assertEquals(definition.risk != AgentToolRisk.READ_ONLY, definition.requiresConfirmation)
        }
    }

    @Test fun injectedRouter_handlesFallbacksAndClarification() {
        val router = entryPoint.intentRouter()
        assertTrue(router.route("Explain Kotlin") is IntentRoutingResult.Chat)
        assertTrue(router.route("Do not open YouTube") is IntentRoutingResult.Chat)
        assertTrue(router.route("Open YouTube and set a timer") is IntentRoutingResult.Agent)
        assertTrue(router.route("Set an alarm") is IntentRoutingResult.Clarification)
        assertTrue(router.route("Set a timer for 25 hours") is IntentRoutingResult.Invalid)
        val alarm = router.route("Set an alarm for 7:30 PM") as IntentRoutingResult.Offline
        assertEquals(JsonPrimitive(19), alarm.call.arguments["hour"])
        assertEquals(JsonPrimitive(30), alarm.call.arguments["minute"])
    }
}
