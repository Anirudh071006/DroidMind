package com.droidmind.assistant.agent.planner

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.router.IntentRouter
import com.droidmind.assistant.agent.router.IntentRoutingResult
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry
import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.MessageRole
import com.droidmind.assistant.domain.repository.AgentAiRepository
import com.droidmind.assistant.domain.repository.AgentAiSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class DefaultAgentTaskPlannerTest {
    private class FakeTool(override val definition: AgentToolDefinition) : AgentTool {
        override suspend fun execute(call: AgentToolCall): AgentToolResult =
            error("Planning must never execute tools.")
    }

    private class FakeSession(var response: AgentAiResponse) : AgentAiSession {
        var sentPrompt: String? = null
        var exception: Exception? = null
        override suspend fun sendPrompt(prompt: String): AgentAiResponse {
            check(sentPrompt == null)
            sentPrompt = prompt
            exception?.let { throw it }
            return response
        }
        override suspend fun submitToolResults(batchId: String, results: List<AgentToolResult>): AgentAiResponse =
            error("Planning must never submit tool results.")
    }

    private class FakeRepository(private val session: FakeSession) : AgentAiRepository {
        var sessions = 0
        var receivedHistory: List<ChatMessage>? = null
        override fun createSession(history: List<ChatMessage>): AgentAiSession {
            sessions++
            receivedHistory = history
            return session
        }
    }

    private val batteryDef = AgentToolDefinition(
        name = "get_battery_status", description = "Battery status",
        risk = AgentToolRisk.READ_ONLY, requiresConfirmation = false
    )
    private val appDef = AgentToolDefinition(
        name = "open_app", description = "Open app",
        parameters = listOf(AgentToolParameter("app_name", "App name", AgentParameterType.STRING)),
        risk = AgentToolRisk.USER_VISIBLE_ACTION, requiresConfirmation = true
    )
    private val timerDef = AgentToolDefinition(
        name = "set_timer", description = "Set timer",
        parameters = listOf(AgentToolParameter("duration_seconds", "Seconds", AgentParameterType.INTEGER)),
        risk = AgentToolRisk.DEVICE_STATE_CHANGE, requiresConfirmation = true
    )
    private val registry = AgentToolRegistry(listOf(FakeTool(batteryDef), FakeTool(appDef), FakeTool(timerDef)))
    private val battery = AgentToolCall(toolName = "get_battery_status")
    private val app = AgentToolCall(toolName = "open_app", arguments = buildJsonObject { put("app_name", "YouTube") })
    private val timer = AgentToolCall(toolName = "set_timer", arguments = buildJsonObject { put("duration_seconds", 600) })
    private val prompt = "Open YouTube and set a timer for 10 minutes"
    private val session = FakeSession(AgentAiResponse.Text("Please clarify."))
    private val repository = FakeRepository(session)

    private fun planner(route: IntentRoutingResult, tools: AgentToolRegistry = registry) =
        DefaultAgentTaskPlanner(object : IntentRouter {
            override fun route(prompt: String): IntentRoutingResult = route
        }, tools, repository)

    private fun ready(result: AgentPlanningResult): AgentExecutionPlan {
        assertTrue("Expected ready plan, got $result", result is AgentPlanningResult.Ready)
        return (result as AgentPlanningResult.Ready).plan
    }

    private fun batch(vararg calls: AgentToolCall): AgentAiResponse.ToolCalls =
        AgentAiResponse.ToolCalls(proposals = calls.map { AgentAiToolProposal.Accepted(it) })

    @Test fun offlineReadOnly_doesNotUseGemini() = runBlocking {
        val plan = ready(planner(IntentRoutingResult.Offline(battery)).plan("Check battery"))
        assertEquals(AgentPlanSource.Offline, plan.source)
        assertEquals(battery, plan.steps.single().call)
        assertEquals(AgentToolRisk.READ_ONLY, plan.steps.single().risk)
        assertFalse(plan.requiresConfirmation)
        assertEquals(0, repository.sessions)
    }

    @Test fun offlineVisibleAction_requiresConfirmation() = runBlocking {
        val plan = ready(planner(IntentRoutingResult.Offline(app)).plan("Open YouTube"))
        assertEquals(AgentToolRisk.USER_VISIBLE_ACTION, plan.steps.single().risk)
        assertTrue(plan.requiresConfirmation)
        assertEquals(0, repository.sessions)
    }

    @Test fun offlineDeviceState_requiresConfirmation() = runBlocking {
        val plan = ready(planner(IntentRoutingResult.Offline(timer)).plan("Set timer"))
        assertEquals(AgentToolRisk.DEVICE_STATE_CHANGE, plan.steps.single().risk)
        assertTrue(plan.requiresConfirmation)
        assertEquals(0, repository.sessions)
    }

    @Test fun chat_preservesPromptWithoutCallingAi() = runBlocking {
        val text = "  Explain Kotlin  "
        assertEquals(AgentPlanningResult.Chat(text), planner(IntentRoutingResult.Chat(text)).plan(text))
        assertEquals(0, repository.sessions)
    }

    @Test fun clarification_doesNotCallAi() = runBlocking {
        val question = "What time?"
        assertEquals(AgentPlanningResult.Clarification(question), planner(IntentRoutingResult.Clarification(question)).plan("Set alarm"))
        assertEquals(0, repository.sessions)
    }

    @Test fun invalid_doesNotCallAi() = runBlocking {
        assertEquals(AgentPlanningResult.Invalid("Invalid input"), planner(IntentRoutingResult.Invalid("Invalid input")).plan(""))
        assertEquals(0, repository.sessions)
    }

    @Test fun cloudBatch_preservesOrderSessionAndBatch() = runBlocking {
        val response = batch(app, battery, timer)
        session.response = response
        val plan = ready(planner(IntentRoutingResult.Agent(prompt)).plan(prompt))
        assertEquals(prompt, plan.userPrompt)
        assertEquals(3, plan.totalSteps)
        assertEquals(listOf(app, battery, timer), plan.steps.map { it.call })
        assertEquals(listOf(true, false, true), plan.steps.map { it.requiresConfirmation })
        val source = plan.source as AgentPlanSource.Gemini
        assertSame(session, source.session)
        assertSame(response, source.batch)
        assertTrue(plan.requiresConfirmation)
        assertEquals(1, repository.sessions)
        assertEquals(prompt, session.sentPrompt)
    }

    @Test fun cloudHistory_isForwarded() = runBlocking {
        val history = listOf(
            ChatMessage(id = "u1", content = "Hello", role = MessageRole.USER, timestamp = 1L),
            ChatMessage(id = "a1", content = "Hi", role = MessageRole.ASSISTANT, timestamp = 2L)
        )
        planner(IntentRoutingResult.Agent(prompt)).plan(prompt, history)
        assertEquals(history, repository.receivedHistory)
    }

    @Test fun cloudText_returnsReplyNotAnAction() = runBlocking {
        assertEquals(AgentPlanningResult.Reply("Please clarify."), planner(IntentRoutingResult.Agent(prompt)).plan(prompt))
    }

    @Test fun typedCloudFailure_isPreserved() = runBlocking {
        session.response = AgentAiResponse.Failure(AgentAiFailureReason.RATE_LIMITED, "Rate limited", true)
        assertEquals(AgentPlanningResult.Failure(AgentAiFailureReason.RATE_LIMITED, "Rate limited", true), planner(IntentRoutingResult.Agent(prompt)).plan(prompt))
    }

    @Test fun rejectedBatch_blocksAllCalls() = runBlocking {
        session.response = AgentAiResponse.ToolCalls(proposals = listOf(
            AgentAiToolProposal.Accepted(app),
            AgentAiToolProposal.Rejected(toolName = "unknown_tool", errors = listOf("Unknown tool"))
        ))
        assertTrue(planner(IntentRoutingResult.Agent(prompt)).plan(prompt) is AgentPlanningResult.Blocked)
    }

    @Test fun unknownTool_isBlocked() = runBlocking {
        val unknown = AgentToolCall(toolName = "unknown_tool")
        assertTrue(planner(IntentRoutingResult.Offline(unknown)).plan("Unknown") is AgentPlanningResult.Blocked)
    }

    @Test fun invalidSchema_blocksWholeBatch() = runBlocking {
        session.response = batch(battery, AgentToolCall(toolName = "set_timer"))
        assertTrue(planner(IntentRoutingResult.Agent(prompt)).plan(prompt) is AgentPlanningResult.Blocked)
    }

    @Test fun unsafeMetadata_isBlocked() = runBlocking {
        val unsafe = AgentToolRegistry(listOf(FakeTool(appDef.copy(requiresConfirmation = false))))
        assertTrue(planner(IntentRoutingResult.Offline(app), unsafe).plan("Open YouTube") is AgentPlanningResult.Blocked)
    }

    @Test fun oversizedBatch_isBlocked() = runBlocking {
        session.response = batch(*Array(9) { AgentToolCall(toolName = "get_battery_status") })
        assertTrue(planner(IntentRoutingResult.Agent(prompt)).plan(prompt) is AgentPlanningResult.Blocked)
    }

    @Test fun unexpectedException_isSanitized() = runBlocking {
        session.exception = IllegalStateException("private provider diagnostic")
        val result = planner(IntentRoutingResult.Agent(prompt)).plan(prompt) as AgentPlanningResult.Failure
        assertEquals(AgentAiFailureReason.UNKNOWN, result.reason)
        assertFalse(result.message.contains("private provider diagnostic"))
    }

    @Test fun cancellation_isPropagated() = runBlocking {
        session.exception = CancellationException("cancelled")
        try {
            planner(IntentRoutingResult.Agent(prompt)).plan(prompt)
            fail("Cancellation must propagate")
        } catch (expected: CancellationException) {
            assertEquals("cancelled", expected.message)
        }
    }

    @Test fun plans_haveIndependentIdsAndImmutableStepLists() = runBlocking {
        val planner = planner(IntentRoutingResult.Offline(battery))
        val first = ready(planner.plan("Check battery"))
        val second = ready(planner.plan("Check battery"))
        assertNotEquals(first.id, second.id)
        try {
            (first.steps as MutableList<PlannedAgentStep>).clear()
            fail("Steps must not be mutable")
        } catch (expected: UnsupportedOperationException) {
            assertEquals(1, first.totalSteps)
        }
    }
}
