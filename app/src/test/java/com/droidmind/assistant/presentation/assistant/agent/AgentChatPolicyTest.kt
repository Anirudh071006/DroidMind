package com.droidmind.assistant.presentation.assistant.agent

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.orchestrator.AgentRunResult
import com.droidmind.assistant.agent.planner.AgentPlanningResult
import com.droidmind.assistant.agent.router.IntentRouter
import com.droidmind.assistant.agent.router.IntentRoutingResult
import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.MessageRole
import org.junit.Assert.*
import org.junit.Test

class AgentChatPolicyTest {
    private fun user(text: String) = ChatMessage(content = text, role = MessageRole.USER)
    private fun assistant(text: String) = ChatMessage(content = text, role = MessageRole.ASSISTANT)
    private fun router(result: IntentRoutingResult) = object : IntentRouter {
        override fun route(prompt: String) = result
    }

    @Test fun outcomeMarkerIsRecognized() {
        assertTrue(AgentChatPolicy.isAgentOutcome(AgentChatPolicy.mark("Completed")))
        assertFalse(AgentChatPolicy.isAgentOutcome("Completed"))
    }
    @Test fun onlyChatCanReplay() {
        assertTrue(AgentChatPolicy.canReplayChat(router(IntentRoutingResult.Chat("Hello")), "Hello"))
        listOf(IntentRoutingResult.Agent("Open apps"),
            IntentRoutingResult.Offline(AgentToolCall(toolName = "open_app")),
            IntentRoutingResult.Clarification("Which app?"),
            IntentRoutingResult.Invalid("Invalid")).forEach {
            assertFalse(AgentChatPolicy.canReplayChat(router(it), "Open YouTube"))
        }
    }
    @Test fun routerFailureDoesNotAllowReplay() {
        val bad = object : IntentRouter {
            override fun route(prompt: String): IntentRoutingResult = error("failure")
        }
        assertFalse(AgentChatPolicy.canReplayChat(bad, "Hello"))
    }
    @Test fun historyExcludesNativeOutcomeAndItsPrompt() {
        val a = user("Hello"); val b = assistant("Hi")
        val c = user("Check my battery"); val d = assistant(AgentChatPolicy.mark("88%"))
        val e = user("Explain Kotlin"); val f = assistant("Kotlin is a language")
        assertEquals(listOf(a,b,e,f), AgentChatPolicy.cloudHistory(listOf(a,b,c,d,e,f)))
    }
    @Test fun historySkipsInterruptedAndUnpairedMessages() {
        val a = user("Open YouTube"); val b = user("Hello"); val c = assistant("Hi")
        assertEquals(listOf(b,c), AgentChatPolicy.cloudHistory(listOf(assistant("orphan"),a,b,c,user("pending"))))
    }
    @Test fun emptyHistoryStaysEmpty() { assertTrue(AgentChatPolicy.cloudHistory(emptyList()).isEmpty()) }
    @Test fun clarificationRequestsCompleteCommand() {
        val result = AgentRunResult.Routed(AgentPlanningResult.Clarification("What time?"))
        val text = AgentChatPolicy.describe(result)
        assertTrue(text.contains("What time?")); assertTrue(text.contains("complete command"))
    }
    @Test fun interruptedActionWarnsWithoutRetry() {
        assertTrue(AgentChatPolicy.interruptedMessage(false).contains("Check your device"))
        assertTrue(AgentChatPolicy.interruptedMessage(true).contains("You can retry"))
        assertTrue(AgentChatPolicy.interruptionWithOutcomes("known result").contains("known result"))
    }
    @Test fun cloudTextDoesNotImplyToolExecution() {
        val result = AgentRunResult.Routed(AgentPlanningResult.Reply("Done"))
        assertTrue(AgentChatPolicy.describe(result).contains("no native tool execution recorded"))
    }
    @Test fun ignoredApprovalPreservesKnownOutcomes() {
        val text = AgentChatPolicy.describe(AgentRunResult.Ignored("Expired"), "Earlier result")
        assertTrue(text.contains("Expired")); assertTrue(text.contains("Earlier result"))
    }
}
