package com.droidmind.assistant.presentation.assistant.agent

import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.agent.model.AgentToolStatus
import com.droidmind.assistant.agent.orchestrator.AgentRunResult
import com.droidmind.assistant.agent.orchestrator.AgentRunStatus
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class AgentResponseFormattingTest {
    private fun result(status: AgentToolStatus = AgentToolStatus.COMPLETED) = AgentToolResult(
        callId = "test", toolName = "get_battery_status", status = status,
        message = "Battery is 93%.", data = buildJsonObject { put("battery_percentage", 93) })
    @Test fun hidesRawData() {
        val text = AgentChatPolicy.formatResults(listOf(result()))
        assertEquals("Battery status\nBattery is 93%.", text)
    }
    @Test fun markerRemainsStoredButNotDisplayed() {
        val marked = AgentChatPolicy.mark("Battery status\nBattery is 93%.")
        assertTrue(AgentChatPolicy.isAgentOutcome(marked))
        assertEquals("Battery status\nBattery is 93%.", AgentChatPolicy.displayText(marked))
    }
    @Test fun plainChatRemainsUnchanged() {
        val text = "Example JSON: {\"value\":93}"
        assertEquals(text, AgentChatPolicy.displayText(text))
    }
    @Test fun legacyResponseCleaned() {
        val text = AgentChatPolicy.mark("COMPLETED\n\nAll tool steps completed.\n\nget battery status — COMPLETED\nBattery is 93%.\n{\"battery_percentage\":93}")
        assertEquals("Battery status\nBattery is 93%.", AgentChatPolicy.displayText(text))
    }
    @Test fun successDoesNotExposeTechnicalHeading() {
        val text = AgentChatPolicy.describe(AgentRunResult.Finished(AgentRunStatus.COMPLETED,
            listOf(result()), "All tool steps completed."))
        assertFalse(text.contains("COMPLETED")); assertTrue(text.contains("93%"))
    }
    @Test fun externalHandoffNotClaimedAsSuccess() {
        val text = AgentChatPolicy.describe(AgentRunResult.Finished(AgentRunStatus.HANDED_OFF,
            listOf(result(AgentToolStatus.HANDED_OFF)), "Sent"))
        assertTrue(text.contains("External completion is not verified"))
    }
    @Test fun partialFailurePreservesOutcomes() {
        val text = AgentChatPolicy.describe(AgentRunResult.Finished(AgentRunStatus.PARTIAL,
            listOf(result(),result(AgentToolStatus.FAILED)), "Second step failed."))
        assertTrue(text.contains("Second step failed")); assertTrue(text.contains("Failed")); assertTrue(text.contains("93%"))
    }
    @Test fun markerOnlyDoesNotCrash() { assertEquals("", AgentChatPolicy.displayText(AgentChatPolicy.mark(""))) }
}
