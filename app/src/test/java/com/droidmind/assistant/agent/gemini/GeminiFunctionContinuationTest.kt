
package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import java.io.IOException

import org.junit.Assert.*
import org.junit.Test

class GeminiFunctionContinuationTest {

    // ========================================
    // FAKE BATTERY TOOL
    // ========================================

    private class FakeBatteryTool : AgentTool {

        override val definition = AgentToolDefinition(

            name = "get_battery_status",

            description = "Retrieves battery information.",

            parameters = emptyList(),

            risk = AgentToolRisk.READ_ONLY,

            requiresConfirmation = false
        )

        override suspend fun execute(
            call: AgentToolCall
        ): AgentToolResult {

            error(
                "Result mapping and sessions must never execute tools."
            )
        }
    }

    private val registry = AgentToolRegistry(
        tools = listOf(FakeBatteryTool())
    )

    private val parser =
        GeminiFunctionCallParser(registry)

    private val mapper =
        GeminiFunctionResultMapper()

    // ========================================
    // HELPER FUNCTIONS
    // ========================================

    private fun sourceCall(

        id: String? = "provider-001",

        name: String = "get_battery_status"

    ): FunctionCallPart {

        return FunctionCallPart(

            name = name,

            args = emptyMap(),

            id = id
        )
    }

    private fun createBatch(
        sources: List<FunctionCallPart>
    ): AgentAiResponse.ToolCalls {

        val proposals =
            parser.parseAll(sources).map { parsed ->

                when (parsed) {

                    is GeminiFunctionParseResult.Accepted -> {

                        AgentAiToolProposal.Accepted(
                            call = parsed.call
                        )
                    }

                    is GeminiFunctionParseResult.Rejected -> {

                        AgentAiToolProposal.Rejected(

                            toolName = parsed.source.name,

                            errors = parsed.errors
                        )
                    }
                }
            }

        return AgentAiResponse.ToolCalls(
            proposals = proposals
        )
    }

    private fun resultFor(

        proposal: AgentAiToolProposal,

        status: AgentToolStatus =
            AgentToolStatus.COMPLETED

    ): AgentToolResult {

        return AgentToolResult(

            callId = proposal.id,

            toolName = proposal.toolName,

            status = status,

            message = "Simulated ${status.name} result.",

            data = buildJsonObject {

                if (status == AgentToolStatus.COMPLETED) {

                    put("battery_percentage", 75)
                }
            }
        )
    }

    private fun batteryTurn(
        id: String? = "provider-001"
    ): GeminiAgentTurn {

        return GeminiAgentTurn(

            functionCalls = listOf(
                sourceCall(id = id)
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
    // TC01: PRESERVE ALL EXECUTION STATUSES
    // ========================================

    @Test
    fun payload_preservesAllExecutionStatuses() {

        val batch = createBatch(
            listOf(sourceCall())
        )

        val proposal =
            batch.proposals.single()

        AgentToolStatus.entries.forEach { status ->

            val result =
                resultFor(proposal, status)

            val payload =
                mapper.toPayload(result)

            assertEquals(

                status.name,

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
    }

    // ========================================
    // TC02: PROVIDER ID AND ORIGINAL ORDER
    // ========================================

    @Test
    fun reversedResults_preserveProviderCallOrder() {

        val sources = listOf(

            sourceCall(id = "provider-first"),

            sourceCall(id = "provider-second")
        )

        val batch = createBatch(sources)

        val firstResult = resultFor(
            batch.proposals[0]
        )

        val secondResult = resultFor(

            batch.proposals[1],

            AgentToolStatus.FAILED
        )

        // Deliberately provide results in reverse order.

        val responses = mapper.toFunctionResponses(

            batch = batch,

            sourceCalls = sources,

            results = listOf(
                secondResult,
                firstResult
            )
        )

        assertEquals(2, responses.size)

        assertEquals(
            "provider-first",
            responses[0].id
        )

        assertEquals(
            "provider-second",
            responses[1].id
        )

        assertEquals(

            "COMPLETED",

            responses[0].response["status"]
                ?.jsonPrimitive
                ?.content
        )

        assertEquals(

            "FAILED",

            responses[1].response["status"]
                ?.jsonPrimitive
                ?.content
        )
    }

    // ========================================
    // TC03: NULL PROVIDER ID
    // ========================================

    @Test
    fun missingProviderId_isNotReplacedByLocalId() {

        val sources = listOf(
            sourceCall(id = null)
        )

        val batch = createBatch(sources)

        val response = mapper.toFunctionResponses(

            batch = batch,

            sourceCalls = sources,

            results = listOf(
                resultFor(batch.proposals.single())
            )

        ).single()

        assertNull(response.id)

        assertEquals(

            "get_battery_status",

            response.name
        )
    }

    // ========================================
    // TC04: MIXED VALID AND REJECTED PROPOSALS
    // ========================================

    @Test
    fun rejectedProposal_returnsBlockedResponse() {

        val sources = listOf(

            sourceCall(id = "valid-001"),

            sourceCall(

                id = "invalid-002",

                name = "unknown_tool"
            )
        )

        val batch = createBatch(sources)

        val results = listOf(

            resultFor(batch.proposals[0]),

            resultFor(

                batch.proposals[1],

                AgentToolStatus.BLOCKED
            )
        )

        val responses = mapper.toFunctionResponses(

            batch = batch,

            sourceCalls = sources,

            results = results
        )

        assertEquals(2, responses.size)

        assertEquals(

            "unknown_tool",

            responses[1].name
        )

        assertEquals(

            "invalid-002",

            responses[1].id
        )

        assertEquals(

            "BLOCKED",

            responses[1].response["status"]
                ?.jsonPrimitive
                ?.content
        )
    }

    // ========================================
    // TC05: INCOMPLETE RESULT BATCH
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun missingResult_isRejectedByMapper() {

        val sources = listOf(
            sourceCall()
        )

        val batch = createBatch(sources)

        mapper.toFunctionResponses(

            batch = batch,

            sourceCalls = sources,

            results = emptyList()
        )
    }

    // ========================================
    // TC06: MISMATCHED ORIGINAL FUNCTION
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun mismatchedSourceName_isRejected() {

        val sources = listOf(
            sourceCall()
        )

        val batch = createBatch(sources)

        mapper.toFunctionResponses(

            batch = batch,

            sourceCalls = listOf(

                sourceCall(
                    name = "different_tool"
                )
            ),

            results = listOf(
                resultFor(batch.proposals.single())
            )
        )
    }

    // ========================================
    // TC07: DUPLICATE PROVIDER IDS
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun duplicateProviderIds_areRejectedByMapper() {

        val sources = listOf(

            sourceCall(id = "duplicate"),

            sourceCall(id = "duplicate")
        )

        val batch = createBatch(sources)

        mapper.toFunctionResponses(

            batch = batch,

            sourceCalls = sources,

            results = batch.proposals.map {
                resultFor(it)
            }
        )
    }

    // ========================================
    // TC08: MULTI-ROUND FUNCTION CALLING
    // ========================================

    @Test
    fun multipleRounds_preserveContextAndRejectReplay() =
        runBlocking {

            val sentMessages =
                mutableListOf<Content>()

            val session = GeminiAgentSession(

                parser = parser,

                sendMessage = { message ->

                    sentMessages.add(message)

                    when (sentMessages.size) {

                        1 -> batteryTurn("first-id")

                        2 -> batteryTurn("second-id")

                        else -> GeminiAgentTurn(
                            text = "Battery check completed."
                        )
                    }
                }
            )

            // Round 1

            val firstBatch = session.sendPrompt(
                "Check my battery"
            ) as AgentAiResponse.ToolCalls

            val firstResults = listOf(

                resultFor(
                    firstBatch.proposals.single()
                )
            )

            // Round 2

            val secondBatch =
                session.submitToolResults(

                    batchId = firstBatch.batchId,

                    results = firstResults

                ) as AgentAiResponse.ToolCalls

            assertNotEquals(

                firstBatch.batchId,

                secondBatch.batchId
            )

            // Verify actual continuation message.

            val firstResponse =
                sentMessages[1].parts.single()
                    as FunctionResponsePart

            assertEquals(
                "first-id",
                firstResponse.id
            )

            assertEquals(
                "user",
                sentMessages[1].role
            )

            // Replay of first batch must fail.

            val replay = failure(

                session.submitToolResults(

                    batchId = firstBatch.batchId,

                    results = firstResults
                )
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                replay.reason
            )

            assertEquals(2, sentMessages.size)

            // Submit second batch.

            val finalResponse =
                session.submitToolResults(

                    batchId = secondBatch.batchId,

                    results = listOf(

                        resultFor(
                            secondBatch.proposals.single()
                        )
                    )
                )

            assertTrue(
                finalResponse is AgentAiResponse.Text
            )

            assertEquals(

                "Battery check completed.",

                (finalResponse as AgentAiResponse.Text)
                    .content
            )

            val secondResponse =
                sentMessages[2].parts.single()
                    as FunctionResponsePart

            assertEquals(
                "second-id",
                secondResponse.id
            )

            assertEquals(3, sentMessages.size)
        }

    // ========================================
    // TC09: INVALID BATCH CAN BE CORRECTED
    // ========================================

    @Test
    fun invalidSubmission_doesNotConsumeValidBatch() =
        runBlocking {

            var requests = 0

            val session = GeminiAgentSession(

                parser = parser,

                sendMessage = {

                    requests++

                    if (requests == 1) {

                        batteryTurn()

                    } else {

                        GeminiAgentTurn(
                            text = "Done."
                        )
                    }
                }
            )

            val batch = session.sendPrompt(
                "Check battery"
            ) as AgentAiResponse.ToolCalls

            val invalid = failure(

                session.submitToolResults(

                    batchId = batch.batchId,

                    results = emptyList()
                )
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                invalid.reason
            )

            assertEquals(1, requests)

            val valid = session.submitToolResults(

                batchId = batch.batchId,

                results = listOf(

                    resultFor(
                        batch.proposals.single()
                    )
                )
            )

            assertTrue(
                valid is AgentAiResponse.Text
            )

            assertEquals(2, requests)
        }

    // ========================================
    // TC10: MAXIMUM ROUND PROTECTION
    // ========================================

    @Test
    fun repeatedFunctionCalls_stopAtMaximumRounds() =
        runBlocking {

            var requests = 0

            val session = GeminiAgentSession(

                parser = parser,

                sendMessage = {

                    requests++

                    batteryTurn(
                        id = "provider-$requests"
                    )
                }
            )

            var response: AgentAiResponse =
                session.sendPrompt("Check battery")

            repeat(4) {

                assertTrue(
                    response is AgentAiResponse.ToolCalls
                )

                val batch =
                    response as AgentAiResponse.ToolCalls

                response = session.submitToolResults(

                    batchId = batch.batchId,

                    results = listOf(

                        resultFor(
                            batch.proposals.single()
                        )
                    )
                )
            }

            val result = failure(response)

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                result.reason
            )

            // One initial request + four continuation requests.

            assertEquals(5, requests)
        }

    // ========================================
    // TC11: CONTINUATION NETWORK FAILURE
    // ========================================

    @Test
    fun failedContinuation_cannotReplayConsumedBatch() =
        runBlocking {

            var requests = 0

            val session = GeminiAgentSession(

                parser = parser,

                sendMessage = {

                    requests++

                    if (requests == 1) {

                        batteryTurn()

                    } else {

                        throw IOException(
                            "Connection lost."
                        )
                    }
                }
            )

            val batch = session.sendPrompt(
                "Check battery"
            ) as AgentAiResponse.ToolCalls

            val results = listOf(

                resultFor(
                    batch.proposals.single()
                )
            )

            val networkFailure = failure(

                session.submitToolResults(

                    batchId = batch.batchId,

                    results = results
                )
            )

            assertEquals(

                AgentAiFailureReason.NETWORK,

                networkFailure.reason
            )

            assertFalse(networkFailure.retryable)

            val replay = failure(

                session.submitToolResults(

                    batchId = batch.batchId,

                    results = results
                )
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                replay.reason
            )

            assertEquals(2, requests)
        }

    // ========================================
    // TC12: CONTINUATION CANCELLATION
    // ========================================

    @Test
    fun cancelledContinuation_consumesBatchAndPropagatesCancellation() =
        runBlocking {

            var requests = 0

            val session = GeminiAgentSession(

                parser = parser,

                sendMessage = {

                    requests++

                    if (requests == 1) {

                        batteryTurn()

                    } else {

                        throw CancellationException(
                            "User cancelled continuation."
                        )
                    }
                }
            )

            val batch = session.sendPrompt(
                "Check battery"
            ) as AgentAiResponse.ToolCalls

            val results = listOf(

                resultFor(
                    batch.proposals.single()
                )
            )

            try {

                session.submitToolResults(

                    batchId = batch.batchId,

                    results = results
                )

                fail(
                    "CancellationException expected."
                )

            } catch (e: CancellationException) {

                assertEquals(

                    "User cancelled continuation.",

                    e.message
                )
            }

            val replay = failure(

                session.submitToolResults(

                    batchId = batch.batchId,

                    results = results
                )
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                replay.reason
            )

            assertEquals(2, requests)
        }

    // ========================================
    // TC13: DUPLICATE IDS BLOCKED BEFORE EXECUTION
    // ========================================

    @Test
    fun duplicateProviderIds_doNotExposeProposals() =
        runBlocking {

            val session = GeminiAgentSession(

                parser = parser,

                sendMessage = {

                    GeminiAgentTurn(

                        functionCalls = listOf(

                            sourceCall(id = "same-id"),

                            sourceCall(id = "same-id")
                        )
                    )
                }
            )

            val result = failure(

                session.sendPrompt("Check battery")
            )

            assertEquals(

                AgentAiFailureReason.PROTOCOL_ERROR,

                result.reason
            )
        }
}
