
package com.droidmind.assistant.agent.router

import com.droidmind.assistant.agent.model.AgentToolCall

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import org.junit.Assert.*
import org.junit.Test

class IntentRoutingResultTest {

    // ========================================
    // TC01: OFFLINE TOOL PROPOSAL
    // ========================================

    @Test
    fun offlineRoute_preservesToolCall() {

        val call = AgentToolCall(

            toolName = "set_timer",

            arguments = buildJsonObject {

                put("duration_seconds", 600)
            }
        )

        val result =
            IntentRoutingResult.Offline(call)

        assertSame(call, result.call)

        assertEquals(

            "set_timer",

            result.call.toolName
        )

        assertEquals(

            JsonPrimitive(600),

            result.call.arguments["duration_seconds"]
        )
    }

    // ========================================
    // TC02: INVALID OFFLINE TOOL NAME
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun offlineRoute_rejectsBlankToolName() {

        IntentRoutingResult.Offline(

            call = AgentToolCall(
                toolName = " "
            )
        )
    }

    // ========================================
    // TC03: AGENT ROUTE
    // ========================================

    @Test
    fun agentRoute_preservesOriginalPrompt() {

        val prompt =
            "Open YouTube and set a timer for 10 minutes."

        val result =
            IntentRoutingResult.Agent(prompt)

        assertEquals(
            prompt,
            result.prompt
        )
    }

    // ========================================
    // TC04: CHAT ROUTE
    // ========================================

    @Test
    fun chatRoute_preservesOriginalPrompt() {

        val prompt =
            "How do I set an alarm in Kotlin?"

        val result =
            IntentRoutingResult.Chat(prompt)

        assertEquals(
            prompt,
            result.prompt
        )
    }

    // ========================================
    // TC05: CLARIFICATION
    // ========================================

    @Test
    fun clarificationRoute_preservesQuestion() {

        val question =
            "What time should I set the alarm for?"

        val result =
            IntentRoutingResult.Clarification(question)

        assertEquals(
            question,
            result.question
        )
    }

    // ========================================
    // TC06: INVALID INPUT
    // ========================================

    @Test
    fun invalidRoute_preservesErrorMessage() {

        val message =
            "Prompt cannot be blank."

        val result =
            IntentRoutingResult.Invalid(message)

        assertEquals(
            message,
            result.message
        )
    }

    // ========================================
    // TC07: BLANK AGENT PROMPT
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun agentRoute_rejectsBlankPrompt() {

        IntentRoutingResult.Agent(
            prompt = "   "
        )
    }

    // ========================================
    // TC08: BLANK CHAT PROMPT
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun chatRoute_rejectsBlankPrompt() {

        IntentRoutingResult.Chat(
            prompt = ""
        )
    }

    // ========================================
    // TC09: BLANK CLARIFICATION
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun clarificationRoute_rejectsBlankQuestion() {

        IntentRoutingResult.Clarification(
            question = " "
        )
    }

    // ========================================
    // TC10: BLANK ERROR MESSAGE
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun invalidRoute_rejectsBlankMessage() {

        IntentRoutingResult.Invalid(
            message = ""
        )
    }
}
