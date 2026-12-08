package com.droidmind.assistant.core.processing

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.router.IntentRoutingResult
import org.junit.Assert.*
import org.junit.Test

class AssistantProcessingPolicyTest {
    private val auto = AssistantProcessingMode.AUTO
    private val local = AssistantProcessingMode.LOCAL_COMMANDS_ONLY
    private val offline = AssistantConnectivity.UNAVAILABLE
    private val online = AssistantConnectivity.AVAILABLE
    private val chat = IntentRoutingResult.Chat("Hello")
    private val agent = IntentRoutingResult.Agent("Open apps")
    private val tool = IntentRoutingResult.Offline(AgentToolCall(toolName = "get_battery_status"))
    @Test fun missingModeDefaultsToAuto() { assertEquals(auto, AssistantProcessingPolicy.modeFromStored(null)) }
    @Test fun savedModeRestores() { assertEquals(local, AssistantProcessingPolicy.modeFromStored(local.name)) }
    @Test fun unknownModeDefaultsToAuto() { assertEquals(auto, AssistantProcessingPolicy.modeFromStored("unknown")) }
    @Test fun autoAllowsOnlineChat() { assertNull(AssistantProcessingPolicy.blockedReason(chat, auto, online)) }
    @Test fun autoAllowsOnlineAgentPlanning() { assertNull(AssistantProcessingPolicy.blockedReason(agent, auto, online)) }
    @Test fun autoBlocksOfflineChat() { assertNotNull(AssistantProcessingPolicy.blockedReason(chat, auto, offline)) }
    @Test fun autoBlocksOfflineAgentPlanning() { assertNotNull(AssistantProcessingPolicy.blockedReason(agent, auto, offline)) }
    @Test fun localBlocksOnlineChat() { assertNotNull(AssistantProcessingPolicy.blockedReason(chat, local, online)) }
    @Test fun localBlocksOnlineAgentPlanning() { assertNotNull(AssistantProcessingPolicy.blockedReason(agent, local, online)) }
    @Test fun localToolsAlwaysAllowed() {
        AssistantProcessingMode.entries.forEach { mode -> AssistantConnectivity.entries.forEach { network ->
            assertNull(AssistantProcessingPolicy.blockedReason(tool, mode, network))
        } }
    }
    @Test fun clarificationAndInvalidStayLocal() {
        listOf(IntentRoutingResult.Clarification("Which app?"), IntentRoutingResult.Invalid("Invalid")).forEach {
            assertNull(AssistantProcessingPolicy.blockedReason(it, local, offline))
        }
    }
    @Test fun unknownConnectivityDoesNotOverrideLocalMode() {
        assertNotNull(AssistantProcessingPolicy.blockedReason(chat, local, AssistantConnectivity.UNKNOWN))
        assertNull(AssistantProcessingPolicy.blockedReason(chat, auto, AssistantConnectivity.UNKNOWN))
    }
}
