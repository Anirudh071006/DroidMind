package com.droidmind.assistant.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.agent.planner.*
import com.droidmind.assistant.di.AgentPlannerEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentPlannerIntegrationTest {
    private lateinit var entryPoint: AgentPlannerEntryPoint

    @Before fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        entryPoint = EntryPointAccessors.fromApplication(context, AgentPlannerEntryPoint::class.java)
    }

    @Test fun planner_isInjectedSingleton() {
        val planner = entryPoint.agentTaskPlanner()
        assertTrue(planner is DefaultAgentTaskPlanner)
        assertSame(planner, entryPoint.agentTaskPlanner())
    }

    @Test fun allEightLocalCommands_createPlansWithoutExecution() = runBlocking {
        val planner = entryPoint.agentTaskPlanner()
        val commands = listOf(
            Triple("Check my battery", "get_battery_status", false),
            Triple("What time is it?", "get_date_time", false),
            Triple("Calculate 125 multiplied by 8", "calculate", false),
            Triple("Open YouTube", "open_app", true),
            Triple("Open Wi-Fi settings", "open_settings", true),
            Triple("Search Google for Kotlin Flow", "search_web", true),
            Triple("Set an alarm for 7:30 PM", "set_alarm", true),
            Triple("Set a timer for 10 minutes", "set_timer", true)
        )
        commands.forEach { (prompt, name, confirm) ->
            val result = planner.plan(prompt)
            assertTrue("Expected Ready for $prompt", result is AgentPlanningResult.Ready)
            val plan = (result as AgentPlanningResult.Ready).plan
            assertSame(AgentPlanSource.Offline, plan.source)
            assertEquals(name, plan.steps.single().call.toolName)
            assertEquals(confirm, plan.requiresConfirmation)
            if (name == "set_timer") assertEquals(JsonPrimitive(600), plan.steps.single().call.arguments["duration_seconds"])
        }
    }

    @Test fun nonActionRequests_doNotCreatePlans() = runBlocking {
        val planner = entryPoint.agentTaskPlanner()
        assertTrue(planner.plan("Explain Kotlin") is AgentPlanningResult.Chat)
        assertTrue(planner.plan("Don't open YouTube") is AgentPlanningResult.Chat)
        assertTrue(planner.plan("Set an alarm") is AgentPlanningResult.Clarification)
        assertTrue(planner.plan("Set a timer for 25 hours") is AgentPlanningResult.Invalid)
    }
}
