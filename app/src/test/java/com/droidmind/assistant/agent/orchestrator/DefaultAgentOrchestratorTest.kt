package com.droidmind.assistant.agent.orchestrator

import com.droidmind.assistant.agent.executor.*
import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.planner.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry
import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.repository.AgentAiSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class DefaultAgentOrchestratorTest {
    private class FakeTool(override val definition: AgentToolDefinition) : AgentTool {
        var executions = 0
        var outcome = if (definition.risk == AgentToolRisk.READ_ONLY) AgentToolStatus.COMPLETED else AgentToolStatus.HANDED_OFF
        var wrongId = false
        var throwError = false
        var cancel = false
        override suspend fun execute(call: AgentToolCall): AgentToolResult {
            executions++
            if (cancel) throw CancellationException("cancelled")
            if (throwError) error("SDK error that must not be exposed")
            return AgentToolResult(
                callId = if (wrongId) "wrong" else call.id,
                toolName = call.toolName, status = outcome, message = "Fake outcome"
            )
        }
    }
    private class FakePermission(var allowed: Boolean = true) : AgentPermissionChecker {
        override fun hasAlarmPermission() = allowed
    }
    private class FakeSession(var response: AgentAiResponse = AgentAiResponse.Text("Done")) : AgentAiSession {
        var submissions = 0
        var submittedBatch: String? = null
        var submittedResults: List<AgentToolResult> = emptyList()
        val queue = ArrayDeque<AgentAiResponse>()
        override suspend fun sendPrompt(prompt: String): AgentAiResponse = error("Already planned")
        override suspend fun submitToolResults(batchId: String, results: List<AgentToolResult>): AgentAiResponse {
            submissions++
            submittedBatch = batchId
            submittedResults = results.toList()
            return if (queue.isEmpty()) response else queue.removeFirst()
        }
    }
    private class FakePlanner(var result: AgentPlanningResult) : AgentTaskPlanner {
        override suspend fun plan(prompt: String, history: List<ChatMessage>) = result
    }

    private val battery = FakeTool(AgentToolDefinition(name = "get_battery_status", description = "Battery",
        risk = AgentToolRisk.READ_ONLY, requiresConfirmation = false))
    private val app = FakeTool(AgentToolDefinition(name = "open_app", description = "Open app",
        parameters = listOf(AgentToolParameter("app_name", "Name", AgentParameterType.STRING)),
        risk = AgentToolRisk.USER_VISIBLE_ACTION, requiresConfirmation = true))
    private val timer = FakeTool(AgentToolDefinition(name = "set_timer", description = "Timer",
        parameters = listOf(AgentToolParameter("duration_seconds", "Seconds", AgentParameterType.INTEGER)),
        risk = AgentToolRisk.DEVICE_STATE_CHANGE, requiresConfirmation = true))
    private val registry = AgentToolRegistry(listOf(battery, app, timer))
    private val permissions = FakePermission()
    private val executor = AgentToolExecutor(registry, AgentExecutionGuard(registry, permissions), Dispatchers.Unconfined)
    private val planner = FakePlanner(AgentPlanningResult.Chat("Hello"))
    private val orchestrator = DefaultAgentOrchestrator(planner, registry, executor)
    private val session = FakeSession()
    private fun batteryCall() = AgentToolCall(toolName = "get_battery_status")
    private fun appCall() = AgentToolCall(toolName = "open_app", arguments = buildJsonObject { put("app_name", "YouTube") })
    private fun timerCall(seconds: Int = 600) = AgentToolCall(toolName = "set_timer", arguments = buildJsonObject { put("duration_seconds", seconds) })
    private fun batch(vararg calls: AgentToolCall) = AgentAiResponse.ToolCalls(proposals = calls.map { AgentAiToolProposal.Accepted(it) })
    private fun step(call: AgentToolCall): PlannedAgentStep {
        val definition = registry.getDefinition(call.toolName)!!
        return PlannedAgentStep(call, definition.risk, definition.requiresConfirmation)
    }
    private fun offline(call: AgentToolCall) {
        planner.result = AgentPlanningResult.Ready(AgentExecutionPlan("Test command", AgentPlanSource.Offline, listOf(step(call))))
    }
    private fun cloud(vararg calls: AgentToolCall): AgentAiResponse.ToolCalls {
        val batch = batch(*calls)
        planner.result = AgentPlanningResult.Ready(AgentExecutionPlan("Test command", AgentPlanSource.Gemini(session, batch), calls.map(::step)))
        return batch
    }
    private fun pending(result: AgentRunResult): AgentRunResult.AwaitingConfirmation {
        assertTrue("Expected approval", result is AgentRunResult.AwaitingConfirmation)
        return result as AgentRunResult.AwaitingConfirmation
    }
    private fun finished(result: AgentRunResult): AgentRunResult.Finished {
        assertTrue("Expected terminal result", result is AgentRunResult.Finished)
        return result as AgentRunResult.Finished
    }
    private suspend fun approve(pending: AgentRunResult.AwaitingConfirmation) =
        orchestrator.respond(pending, pending.approval.id, true)

    @Test fun chatAndClarification_areForwarded() = runBlocking {
        val chat = AgentPlanningResult.Chat("Hello")
        planner.result = chat
        assertEquals(AgentRunResult.Routed(chat), orchestrator.start("Hello"))
        val clarify = AgentPlanningResult.Clarification("What time?")
        planner.result = clarify
        assertEquals(AgentRunResult.Routed(clarify), orchestrator.start("Set alarm"))
        assertEquals(0, app.executions + battery.executions + timer.executions)
    }

    @Test fun offlineReadOnly_executesWithoutApproval() = runBlocking {
        offline(batteryCall())
        val done = finished(orchestrator.start("Check battery"))
        assertEquals(AgentRunStatus.COMPLETED, done.status)
        assertEquals(1, battery.executions)
        assertEquals(0, session.submissions)
    }

    @Test fun visibleAction_waitsForExactApproval() = runBlocking {
        offline(appCall())
        val p = pending(orchestrator.start("Open YouTube"))
        assertEquals(0, app.executions)
        assertEquals("open_app", p.approval.toolName)
        assertEquals(JsonPrimitive("YouTube"), p.approval.arguments["app_name"])
        assertFalse(p.approval.sharesResultWithGemini)
        val done = finished(approve(p))
        assertEquals(AgentRunStatus.HANDED_OFF, done.status)
        assertEquals(1, app.executions)
    }

    @Test fun denial_neverExecutesTool() = runBlocking {
        offline(timerCall())
        val p = pending(orchestrator.start("Set timer"))
        val done = finished(orchestrator.respond(p, p.approval.id, false))
        assertEquals(AgentRunStatus.CANCELLED, done.status)
        assertEquals(AgentToolStatus.CANCELLED, done.results.single().status)
        assertEquals(0, timer.executions)
        assertTrue(approve(p) is AgentRunResult.Ignored)
    }

    @Test fun wrongApprovalId_doesNotConsumeCorrectApproval() = runBlocking {
        offline(appCall())
        val p = pending(orchestrator.start("Open YouTube"))
        assertTrue(orchestrator.respond(p, "wrong", true) is AgentRunResult.Ignored)
        assertEquals(0, app.executions)
        assertEquals(AgentRunStatus.HANDED_OFF, finished(approve(p)).status)
    }

    @Test fun concurrentApproval_executesAtMostOnce() = runBlocking {
        offline(appCall())
        val p = pending(orchestrator.start("Open YouTube"))
        val a = async(Dispatchers.Default) { approve(p) }
        val b = async(Dispatchers.Default) { approve(p) }
        val results = listOf(a.await(), b.await())
        assertEquals(1, results.count { it is AgentRunResult.Ignored })
        assertEquals(1, app.executions)
    }

    @Test fun expiredApproval_neverExecutes() = runBlocking {
        offline(appCall())
        val p = pending(orchestrator.start("Open YouTube"))
        val expired = AgentRunResult.AwaitingConfirmation(p.approval, p.previousResults, p.cursor, p.owner,
            System.nanoTime() - 301_000_000_000L)
        assertEquals(AgentRunStatus.CANCELLED, finished(approve(expired)).status)
        assertEquals(0, app.executions)
    }

    @Test fun permissionMissing_blocksBeforeApproval() = runBlocking {
        permissions.allowed = false
        offline(timerCall())
        assertEquals(AgentRunStatus.BLOCKED, finished(orchestrator.start("Set timer")).status)
        assertEquals(0, timer.executions)
    }

    @Test fun permissionRevokedAfterApprovalPreview_isRechecked() = runBlocking {
        offline(timerCall())
        val p = pending(orchestrator.start("Set timer"))
        permissions.allowed = false
        assertEquals(AgentRunStatus.BLOCKED, finished(approve(p)).status)
        assertEquals(0, timer.executions)
    }

    @Test fun invalidLaterStep_blocksWholeBatchBeforeAnyAction() = runBlocking {
        cloud(appCall(), timerCall(86401))
        val done = finished(orchestrator.start("Run tools"))
        assertEquals(AgentRunStatus.BLOCKED, done.status)
        assertEquals(0, app.executions + timer.executions)
        assertEquals(0, session.submissions)
    }

    @Test fun cloudBatch_requiresSeparateApprovalsAndPreservesCorrelation() = runBlocking {
        val first = appCall()
        val second = timerCall()
        val batch = cloud(first, second)
        val p1 = pending(orchestrator.start("Run tools"))
        assertTrue(p1.approval.sharesResultWithGemini)
        val p2 = pending(approve(p1))
        assertEquals(1, app.executions)
        assertEquals(0, timer.executions)
        assertEquals(0, session.submissions)
        assertNotEquals(p1.approval.id, p2.approval.id)
        assertTrue(approve(p1) is AgentRunResult.Ignored)
        val done = finished(approve(p2))
        assertEquals(AgentRunStatus.HANDED_OFF, done.status)
        assertEquals(1, timer.executions)
        assertEquals(1, session.submissions)
        assertEquals(batch.batchId, session.submittedBatch)
        assertEquals(listOf(first.id, second.id), session.submittedResults.map { it.callId })
        assertEquals("Done", done.aiReply)
    }

    @Test fun cloudReadOnly_requiresConsentForSharing() = runBlocking {
        cloud(batteryCall())
        val p = pending(orchestrator.start("Read battery via AI"))
        assertTrue(p.approval.sharesResultWithGemini)
        assertEquals(0, battery.executions)
        assertEquals(AgentRunStatus.COMPLETED, finished(approve(p)).status)
        assertEquals(1, session.submissions)
    }

    @Test fun declineAfterHandoff_reportsPartialAndDoesNotSubmit() = runBlocking {
        cloud(appCall(), timerCall())
        val p2 = pending(approve(pending(orchestrator.start("Run tools"))))
        val done = finished(orchestrator.respond(p2, p2.approval.id, false))
        assertEquals(AgentRunStatus.PARTIAL, done.status)
        assertEquals(listOf(AgentToolStatus.HANDED_OFF, AgentToolStatus.CANCELLED), done.results.map { it.status })
        assertEquals(0, timer.executions)
        assertEquals(0, session.submissions)
    }

    @Test fun failedStep_stopsRemainingBatch() = runBlocking {
        app.outcome = AgentToolStatus.FAILED
        cloud(appCall(), timerCall())
        val done = finished(approve(pending(orchestrator.start("Run tools"))))
        assertEquals(AgentRunStatus.FAILED, done.status)
        assertEquals(listOf(AgentToolStatus.FAILED, AgentToolStatus.BLOCKED), done.results.map { it.status })
        assertEquals(0, timer.executions)
        assertEquals(0, session.submissions)
    }

    @Test fun mismatchedToolResult_isRejected() = runBlocking {
        battery.wrongId = true
        offline(batteryCall())
        val done = finished(orchestrator.start("Check battery"))
        assertEquals(AgentRunStatus.FAILED, done.status)
        assertNotEquals("wrong", done.results.single().callId)
    }

    @Test fun toolException_isSanitized() = runBlocking {
        battery.throwError = true
        offline(batteryCall())
        val done = finished(orchestrator.start("Check battery"))
        assertEquals(AgentRunStatus.FAILED, done.status)
        assertFalse(done.results.single().message.contains("SDK error"))
    }

    @Test fun continuationGetsNewApprovalAndKeepsResults() = runBlocking {
        cloud(batteryCall())
        session.response = AgentAiResponse.Text("Final")
        session.queue.add(batch(timerCall()))
        val p2 = pending(approve(pending(orchestrator.start("Run tools"))))
        assertEquals(2, p2.approval.round)
        assertEquals(1, p2.previousResults.size)
        assertEquals(0, timer.executions)
        val done = finished(approve(p2))
        assertEquals(2, done.results.size)
        assertEquals(2, session.submissions)
        assertEquals("Final", done.aiReply)
    }

    @Test fun repeatedCallIdInContinuation_isBlocked() = runBlocking {
        val call = batteryCall()
        cloud(call)
        session.response = batch(call)
        val done = finished(approve(pending(orchestrator.start("Run tools"))))
        assertEquals(AgentRunStatus.PARTIAL, done.status)
        assertEquals(1, battery.executions)
        assertEquals(1, session.submissions)
    }

    @Test fun invalidContinuationBatch_isBlocked() = runBlocking {
        cloud(batteryCall())
        session.response = AgentAiResponse.ToolCalls(proposals = listOf(
            AgentAiToolProposal.Accepted(appCall()),
            AgentAiToolProposal.Rejected(toolName = "unknown_tool", errors = listOf("Unknown"))
        ))
        val done = finished(approve(pending(orchestrator.start("Run tools"))))
        assertEquals(AgentRunStatus.PARTIAL, done.status)
        assertEquals(0, app.executions)
    }

    @Test fun continuationFailure_doesNotReplayCompletedActions() = runBlocking {
        cloud(appCall())
        session.response = AgentAiResponse.Failure(AgentAiFailureReason.NETWORK, "Network", true)
        val done = finished(approve(pending(orchestrator.start("Run tools"))))
        assertEquals(AgentRunStatus.PARTIAL, done.status)
        assertEquals(1, app.executions)
        assertEquals(1, session.submissions)
    }

    @Test fun fifthBatch_isNotExecuted() = runBlocking {
        cloud(batteryCall())
        repeat(4) { session.queue.add(batch(batteryCall())) }
        var result = orchestrator.start("Run tools")
        repeat(4) { result = approve(pending(result)) }
        assertEquals(AgentRunStatus.PARTIAL, finished(result).status)
        assertEquals(4, battery.executions)
        assertEquals(4, session.submissions)
    }

    @Test fun cancellationIsPropagatedAndApprovalCannotReplay() = runBlocking {
        offline(appCall())
        app.cancel = true
        val p = pending(orchestrator.start("Open YouTube"))
        try {
            approve(p)
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            assertTrue(approve(p) is AgentRunResult.Ignored)
        }
    }

    @Test fun rawExecutor_blocksUnapprovedAction() = runBlocking {
        val result = executor.execute(step(appCall()), approved = false)
        assertEquals(AgentToolStatus.BLOCKED, result.status)
        assertEquals(0, app.executions)
    }

    @Test fun unknownToolRiskPolicy_isFailClosed() = runBlocking {
        val unknown = FakeTool(AgentToolDefinition(name = "unknown_tool", description = "Unknown",
            risk = AgentToolRisk.READ_ONLY, requiresConfirmation = false))
        val r = AgentToolRegistry(listOf(unknown))
        val ex = AgentToolExecutor(r, AgentExecutionGuard(r, permissions), Dispatchers.Unconfined)
        val call = AgentToolCall(toolName = "unknown_tool")
        val step = PlannedAgentStep(call, AgentToolRisk.READ_ONLY, false)
        val result = ex.execute(step, approved = false)
        assertEquals(AgentToolStatus.BLOCKED, result.status)
        assertEquals(0, unknown.executions)
    }
}
