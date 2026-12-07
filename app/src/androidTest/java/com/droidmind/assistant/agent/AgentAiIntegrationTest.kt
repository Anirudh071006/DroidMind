
package com.droidmind.assistant.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry

import com.droidmind.assistant.agent.gemini.GeminiFunctionParseResult

import com.droidmind.assistant.agent.model.AgentAiFailureReason
import com.droidmind.assistant.agent.model.AgentAiResponse
import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.agent.model.AgentToolStatus

import com.droidmind.assistant.data.repository.GeminiAgentRepositoryImpl
import com.droidmind.assistant.data.repository.GeminiRepositoryImpl

import com.droidmind.assistant.di.AgentAiEntryPoint

import com.google.firebase.ai.type.FunctionCallPart

import dagger.hilt.android.EntryPointAccessors

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentAiIntegrationTest {

    private lateinit var entryPoint: AgentAiEntryPoint

    // ========================================
    // RETRIEVE REAL HILT DEPENDENCIES
    // ========================================

    @Before
    fun setup() {

        val context =
            InstrumentationRegistry
                .getInstrumentation()
                .targetContext
                .applicationContext

        entryPoint = EntryPointAccessors.fromApplication(

            context,

            AgentAiEntryPoint::class.java
        )
    }

    // ========================================
    // TC01: AGENT REPOSITORY BINDING
    // ========================================

    @Test
    fun agentRepository_hasCorrectImplementation() {

        val repository =
            entryPoint.agentAiRepository()

        assertTrue(

            repository is GeminiAgentRepositoryImpl
        )
    }

    // ========================================
    // TC02: SINGLETON REPOSITORY
    // ========================================

    @Test
    fun agentRepository_isSingleton() {

        val first =
            entryPoint.agentAiRepository()

        val second =
            entryPoint.agentAiRepository()

        assertSame(
            first,
            second
        )
    }

    // ========================================
    // TC03: INTERFACE AND IMPLEMENTATION
    // ========================================

    @Test
    fun interfaceAndImplementation_shareSameInstance() {

        val repository =
            entryPoint.agentAiRepository()

        val implementation =
            entryPoint.geminiAgentRepository()

        assertSame(

            repository,

            implementation
        )
    }

    // ========================================
    // TC04: INDEPENDENT AGENT SESSIONS
    // ========================================

    @Test
    fun createSession_returnsIndependentInstances() {

        val repository =
            entryPoint.agentAiRepository()

        val firstSession =
            repository.createSession()

        val secondSession =
            repository.createSession()

        assertNotNull(firstSession)

        assertNotNull(secondSession)

        assertNotSame(

            firstSession,

            secondSession
        )
    }

    // ========================================
    // TC05: EXISTING CHATBOT REPOSITORY
    // ========================================

    @Test
    fun existingChatbotRepository_remainsAvailable() {

        val chatbotRepository =
            entryPoint.aiRepository()

        val agentRepository =
            entryPoint.agentAiRepository()

        assertTrue(

            chatbotRepository is GeminiRepositoryImpl
        )

        assertNotSame(

            chatbotRepository,

            agentRepository
        )
    }

    // ========================================
    // TC06: ALL EIGHT TOOL DECLARATIONS
    // ========================================

    @Test
    fun injectedMapper_mapsAllRegisteredTools() {

        val registry =
            entryPoint.agentToolRegistry()

        val mapper =
            entryPoint.geminiFunctionMapper()

        assertEquals(
            8,
            registry.toolCount
        )

        val declarations =
            mapper.toFunctionDeclarations(registry)

        assertEquals(

            registry.toolCount,

            declarations.size
        )

        assertEquals(

            1,

            mapper.toGeminiTools(registry).size
        )
    }

    // ========================================
    // TC07: INJECTED FUNCTION CALL PARSER
    // ========================================

    @Test
    fun injectedParser_validatesRealToolDefinitions() {

        val parser =
            entryPoint.geminiFunctionCallParser()

        val source = FunctionCallPart(

            name = "set_timer",

            args = mapOf(

                "duration_seconds" to
                        JsonPrimitive(600.0)
            )
        )

        val result =
            parser.parse(source)

        assertTrue(

            result is GeminiFunctionParseResult.Accepted
        )

        val accepted =
            result as GeminiFunctionParseResult.Accepted

        assertEquals(

            "set_timer",

            accepted.call.toolName
        )

        assertEquals(

            JsonPrimitive(600),

            accepted.call.arguments["duration_seconds"]
        )
    }

    // ========================================
    // TC08: INJECTED FUNCTION RESULT MAPPER
    // ========================================

    @Test
    fun injectedResultMapper_preservesToolOutcome() {

        val mapper =
            entryPoint.geminiFunctionResultMapper()

        val result = AgentToolResult(

            callId = "integration-call-001",

            toolName = "set_alarm",

            status = AgentToolStatus.HANDED_OFF,

            message =
                "Alarm request handed to Android."
        )

        val payload =
            mapper.toPayload(result)

        assertEquals(

            "HANDED_OFF",

            payload["status"]
                ?.jsonPrimitive
                ?.content
        )

        assertEquals(

            result.message,

            payload["message"]
                ?.jsonPrimitive
                ?.content
        )

        assertEquals(

            result.data,

            payload["data"]
        )
    }

    // ========================================
    // TC09: INVALID PROMPT PROTECTION
    // ========================================

    @Test
    fun injectedSession_rejectsBlankPrompt() =
        runBlocking {

            val session =
                entryPoint.agentAiRepository()
                    .createSession()

            val response =
                session.sendPrompt("   ")

            assertTrue(

                response is AgentAiResponse.Failure
            )

            val failure =
                response as AgentAiResponse.Failure

            assertEquals(

                AgentAiFailureReason.INVALID_REQUEST,

                failure.reason
            )

            assertFalse(failure.retryable)
        }

    // ========================================
    // TC10: INVALID RESULT SUBMISSION
    // ========================================

    @Test
    fun newSession_rejectsUnexpectedToolResults() =
        runBlocking {

            val session =
                entryPoint.agentAiRepository()
                    .createSession()

            val response =
                session.submitToolResults(

                    batchId = "nonexistent-batch",

                    results = emptyList()
                )

            assertTrue(

                response is AgentAiResponse.Failure
            )

            val failure =
                response as AgentAiResponse.Failure

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                failure.reason
            )

            assertFalse(failure.retryable)
        }
}
