
package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import com.google.firebase.ai.type.FunctionCallPart

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.JsonPrimitive

import java.io.IOException

import org.junit.Assert.*
import org.junit.Test

class GeminiAgentSessionTest {

    // ========================================
    // FAKE TOOL
    // ========================================

    private class FakeBatteryTool : AgentTool {

        override val definition =
            AgentToolDefinition(

                name = "get_battery_status",

                description =
                    "Retrieves current battery information.",

                parameters = emptyList(),

                risk = AgentToolRisk.READ_ONLY,

                requiresConfirmation = false
            )

        override suspend fun execute(

            call: AgentToolCall

        ): AgentToolResult {

            error(
                "Agent sessions must never execute tools."
            )
        }
    }

    private val registry = AgentToolRegistry(

        tools = listOf(
            FakeBatteryTool()
        )
    )

    private val parser =
        GeminiFunctionCallParser(registry)

    private var requestCount = 0

    // ========================================
    // FAKE TRANSPORT
    // ========================================

    private fun createSession(

        response: suspend () -> GeminiAgentTurn

    ): GeminiAgentSession {

        return GeminiAgentSession(

            parser = parser,

            sendMessage = {

                requestCount++

                response()
            }
        )
    }

    private fun batteryTurn(): GeminiAgentTurn {

        return GeminiAgentTurn(

            functionCalls = listOf(

                FunctionCallPart(

                    name = "get_battery_status",

                    args = emptyMap()
                )
            )
        )
    }

    private fun failure(

        response: AgentAiResponse

    ): AgentAiResponse.Failure {

        assertTrue(
            response is AgentAiResponse.Failure
        )

        return response as AgentAiResponse.Failure
    }

    // ========================================
    // TC01: NORMAL TEXT RESPONSE
    // ========================================

    @Test
    fun normalText_isReturnedCorrectly() =
        runBlocking {

            val session = createSession {

                GeminiAgentTurn(

                    text = "Kotlin supports coroutines."
                )
            }

            val result =
                session.sendPrompt("Explain Kotlin")

            assertTrue(

                result is AgentAiResponse.Text
            )

            assertEquals(

                "Kotlin supports coroutines.",

                (result as AgentAiResponse.Text)
                    .content
            )

            assertEquals(1, requestCount)
        }

    // ========================================
    // TC02: VALID FUNCTION CALL
    // ========================================

    @Test
    fun validFunctionCall_becomesToolProposal() =
        runBlocking {

            val session = createSession {

                batteryTurn()
            }

            val result = session.sendPrompt(
                "Check my battery"
            )

            assertTrue(

                result is AgentAiResponse.ToolCalls
            )

            val batch =
                result as AgentAiResponse.ToolCalls

            assertEquals(
                1,
                batch.totalCalls
            )

            assertEquals(

                "get_battery_status",

                batch.acceptedCalls.single().toolName
            )

            assertTrue(batch.hasAcceptedCalls)

            assertFalse(batch.hasRejectedCalls)
        }

    // ========================================
    // TC03: MIXED ACCEPTED AND REJECTED CALLS
    // ========================================

    @Test
    fun mixedFunctionCalls_preserveRejections() =
        runBlocking {

            val session = createSession {

                GeminiAgentTurn(

                    text = "Checking your request.",

                    functionCalls = listOf(

                        FunctionCallPart(

                            name = "get_battery_status",

                            args = emptyMap()
                        ),

                        FunctionCallPart(

                            name = "unknown_tool",

                            args = mapOf(

                                "force" to
                                    JsonPrimitive(true)
                            )
                        )
                    )
                )
            }

            val result = session.sendPrompt(
                "Check my device"
            )

            assertTrue(
                result is AgentAiResponse.ToolCalls
            )

            val batch =
                result as AgentAiResponse.ToolCalls

            assertEquals(2, batch.totalCalls)

            assertEquals(
                1,
                batch.acceptedCalls.size
            )

            assertEquals(

                "unknown_tool",

                batch.rejectedProposals.single()
                    .toolName
            )

            assertEquals(

                "Checking your request.",

                batch.intermediateText
            )
        }

    // ========================================
    // TC04: INVALID PROMPT
    // ========================================

    @Test
    fun invalidPrompt_doesNotMakeNetworkRequest() =
        runBlocking {

            val session = createSession {

                error("Transport must not be called.")
            }

            listOf(
                "   ",
                "A".repeat(16001)
            ).forEach { prompt ->

                val result =
                    failure(session.sendPrompt(prompt))

                assertEquals(

                    AgentAiFailureReason.INVALID_REQUEST,

                    result.reason
                )
            }

            assertEquals(0, requestCount)
        }

    // ========================================
    // TC05: EMPTY RESPONSE
    // ========================================

    @Test
    fun emptyResponse_returnsStructuredFailure() =
        runBlocking {

            val session = createSession {

                GeminiAgentTurn()
            }

            val result = failure(

                session.sendPrompt("Hello")
            )

            assertEquals(

                AgentAiFailureReason.EMPTY_RESPONSE,

                result.reason
            )

            assertTrue(result.retryable)
        }

    // ========================================
    // TC06: INCOMPLETE RESPONSE
    // ========================================

    @Test
    fun incompleteResponse_doesNotExposeToolCalls() =
        runBlocking {

            val session = createSession {

                batteryTurn().copy(

                    isComplete = false
                )
            }

            val result = failure(

                session.sendPrompt("Check battery")
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                result.reason
            )
        }

    // ========================================
    // TC07: EXCESSIVE FUNCTION CALLS
    // ========================================

    @Test
    fun excessiveToolCalls_areRejected() =
        runBlocking {

            val session = createSession {

                GeminiAgentTurn(

                    functionCalls = List(9) {

                        FunctionCallPart(

                            name = "get_battery_status",

                            args = emptyMap()
                        )
                    }
                )
            }

            val result = failure(

                session.sendPrompt("Check battery")
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                result.reason
            )
        }

    // ========================================
    // TC08: FINISHED SESSION REUSE
    // ========================================

    @Test
    fun finishedSession_rejectsSecondPrompt() =
        runBlocking {

            val session = createSession {

                GeminiAgentTurn(
                    text = "Hello."
                )
            }

            session.sendPrompt("Hello")

            val result = failure(

                session.sendPrompt("Another prompt")
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                result.reason
            )

            assertEquals(1, requestCount)
        }

    // ========================================
    // TC09: PENDING BATCH PROTECTION
    // ========================================

    @Test
    fun pendingBatch_rejectsAnotherInitialPrompt() =
        runBlocking {

            val session = createSession {

                batteryTurn()
            }

            session.sendPrompt("Check battery")

            val result = failure(

                session.sendPrompt("Hello")
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                result.reason
            )

            assertEquals(1, requestCount)
        }

    // ========================================
    // TC10: INVALID RESULT SUBMISSION
    // ========================================

    @Test
    fun invalidResultSubmission_isRejected() =
        runBlocking {

            val session = createSession {

                batteryTurn()
            }

            val batch = session.sendPrompt(

                "Check battery"

            ) as AgentAiResponse.ToolCalls

            val wrongBatch = failure(

                session.submitToolResults(

                    batchId = "wrong-batch",

                    results = emptyList()
                )
            )

            val missingResult = failure(

                session.submitToolResults(

                    batchId = batch.batchId,

                    results = emptyList()
                )
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                wrongBatch.reason
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                missingResult.reason
            )

            assertEquals(1, requestCount)
        }

    // ========================================
    // TC11: RESULT TRANSPORT DEFERRED
    // ========================================


// ========================================
// TC11: FUNCTION RESULT CONTINUATION
// ========================================

    @Test
    fun matchingResults_continueSameSession() =
        runBlocking {

            val session = createSession {

                if (requestCount == 1) {

                    batteryTurn()

                } else {

                    GeminiAgentTurn(
                        text = "Your battery is at 75%."
                    )
                }
            }

            val batch = session.sendPrompt(
                "Check battery"
            ) as AgentAiResponse.ToolCalls

            val call =
                batch.acceptedCalls.single()

            val toolResult = AgentToolResult(

                callId = call.id,

                toolName = call.toolName,

                status = AgentToolStatus.COMPLETED,

                message = "Battery level is 75%."
            )

            val response = session.submitToolResults(

                batchId = batch.batchId,

                results = listOf(toolResult)
            )

            assertTrue(
                response is AgentAiResponse.Text
            )

            assertEquals(

                "Your battery is at 75%.",

                (response as AgentAiResponse.Text)
                    .content
            )

            assertEquals(2, requestCount)
        }

    // ========================================
    // TC12: AUTHENTICATION FAILURE
    // ========================================

    @Test
    fun appCheckFailure_isClassifiedCorrectly() =
        runBlocking {

            val session = createSession {

                throw IllegalStateException(

                    "API code: 403. App attestation failed."
                )
            }

            val result = failure(

                session.sendPrompt("Hello")
            )

            assertEquals(

                AgentAiFailureReason.AUTHENTICATION,

                result.reason
            )

            assertFalse(result.retryable)
        }

    // ========================================
    // TC13: RATE LIMIT FAILURE
    // ========================================

    @Test
    fun quotaFailure_isClassifiedCorrectly() =
        runBlocking {

            val session = createSession {

                throw IllegalStateException(

                    "API code: 429. RESOURCE_EXHAUSTED"
                )
            }

            val result = failure(

                session.sendPrompt("Hello")
            )

            assertEquals(

                AgentAiFailureReason.RATE_LIMITED,

                result.reason
            )

            assertTrue(result.retryable)
        }

    // ========================================
    // TC14: NETWORK FAILURE
    // ========================================

    @Test
    fun networkFailure_isClassifiedCorrectly() =
        runBlocking {

            val session = createSession {

                throw IOException(
                    "Connection unavailable."
                )
            }

            val result = failure(

                session.sendPrompt("Hello")
            )

            assertEquals(

                AgentAiFailureReason.NETWORK,

                result.reason
            )

            assertTrue(result.retryable)
        }

    // ========================================
    // TC15: COROUTINE CANCELLATION
    // ========================================

    @Test
    fun cancellation_isPropagated() =
        runBlocking {

            val session = createSession {

                throw CancellationException(
                    "User cancelled request."
                )
            }

            try {

                session.sendPrompt("Hello")

                fail(
                    "CancellationException was expected."
                )

            } catch (e: CancellationException) {

                assertEquals(

                    "User cancelled request.",

                    e.message
                )
            }
        }
}
