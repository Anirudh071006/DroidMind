package com.droidmind.assistant.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.agent.model.AgentToolStatus
import com.droidmind.assistant.agent.orchestrator.*
import com.droidmind.assistant.agent.planner.AgentPlanningResult
import com.droidmind.assistant.di.AgentExecutionEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentExecutionIntegrationTest {
    private lateinit var entryPoint: AgentExecutionEntryPoint
    @Before fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        entryPoint = EntryPointAccessors.fromApplication(context, AgentExecutionEntryPoint::class.java)
    }

    @Test fun orchestrator_isSingleton() {
        assertTrue(entryPoint.orchestrator() is DefaultAgentOrchestrator)
        assertSame(entryPoint.orchestrator(), entryPoint.orchestrator())
    }

    @Test fun actualCalculator_executesLocally() = runBlocking {
        val result = entryPoint.orchestrator().start("Calculate 125 multiplied by 8")
        assertTrue(result is AgentRunResult.Finished)
        val done = result as AgentRunResult.Finished
        assertEquals(AgentRunStatus.COMPLETED, done.status)
        val tool = done.results.single()
        assertEquals(AgentToolStatus.COMPLETED, tool.status)
        assertEquals("calculate", tool.toolName)
        assertEquals(0, tool.data.getValue("result").toString().trim('"').toBigDecimal().compareTo("1000".toBigDecimal()))
    }

    @Test fun realAppProposal_canBeDeclinedWithoutLaunching() = runBlocking {
        val orchestrator = entryPoint.orchestrator()
        val result = orchestrator.start("Open YouTube")
        assertTrue(result is AgentRunResult.AwaitingConfirmation)
        val pending = result as AgentRunResult.AwaitingConfirmation
        assertEquals("open_app", pending.approval.toolName)
        val done = orchestrator.respond(pending, pending.approval.id, false)
        assertTrue(done is AgentRunResult.Finished)
        assertEquals(AgentRunStatus.CANCELLED, (done as AgentRunResult.Finished).status)
        assertEquals(AgentToolStatus.CANCELLED, done.results.single().status)
        assertTrue(orchestrator.respond(pending, pending.approval.id, true) is AgentRunResult.Ignored)
    }

    @Test fun normalChatAndMissingAlarmTime_remainRouted() = runBlocking {
        val orchestrator = entryPoint.orchestrator()
        val chat = orchestrator.start("Explain Kotlin") as AgentRunResult.Routed
        assertTrue(chat.result is AgentPlanningResult.Chat)
        val clarification = orchestrator.start("Set an alarm") as AgentRunResult.Routed
        assertTrue(clarification.result is AgentPlanningResult.Clarification)
    }
}
