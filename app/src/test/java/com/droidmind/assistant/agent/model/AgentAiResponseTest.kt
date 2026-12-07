
package com.droidmind.assistant.agent.model

import org.junit.Assert.*
import org.junit.Test

class AgentAiResponseTest {

    // ========================================
    // SAMPLE PROPOSALS
    // ========================================

    private val batteryCall = AgentToolCall(

        toolName = "get_battery_status"
    )

    private val batteryProposal =
        AgentAiToolProposal.Accepted(
            call = batteryCall
        )

    private val rejectedProposal =
        AgentAiToolProposal.Rejected(

            toolName = "unknown_tool",

            errors = listOf("Unsupported tool.")
        )

    private fun createBatch(): AgentAiResponse.ToolCalls {

        return AgentAiResponse.ToolCalls(

            proposals = listOf(

                batteryProposal,

                rejectedProposal
            )
        )
    }

    // ========================================
    // SAMPLE TOOL RESULTS
    // ========================================

    private fun batteryResult(): AgentToolResult {

        return AgentToolResult(

            callId = batteryProposal.id,

            toolName = batteryProposal.toolName,

            status = AgentToolStatus.COMPLETED,

            message = "Battery level is 75%."
        )
    }

    private fun blockedResult(): AgentToolResult {

        return AgentToolResult(

            callId = rejectedProposal.id,

            toolName = rejectedProposal.toolName,

            status = AgentToolStatus.BLOCKED,

            message = "Unsupported tool."
        )
    }

    // ========================================
    // TC01: TEXT RESPONSE
    // ========================================

    @Test
    fun validTextResponse_preservesContent() {

        val response = AgentAiResponse.Text(

            content = "Kotlin is a programming language."
        )

        assertEquals(

            "Kotlin is a programming language.",

            response.content
        )
    }

    // ========================================
    // TC02: BLANK TEXT RESPONSE
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun blankTextResponse_isRejected() {

        AgentAiResponse.Text(
            content = "   "
        )
    }

    // ========================================
    // TC03: PROPOSAL CORRELATION
    // ========================================

    @Test
    fun acceptedProposal_preservesOriginalCall() {

        assertSame(

            batteryCall,

            batteryProposal.call
        )

        assertEquals(

            batteryCall.id,

            batteryProposal.id
        )

        assertEquals(

            batteryCall.toolName,

            batteryProposal.toolName
        )
    }

    // ========================================
    // TC04: MIXED TOOL CALL BATCH
    // ========================================

    @Test
    fun mixedBatch_exposesAcceptedAndRejectedCalls() {

        val response = createBatch()

        assertEquals(
            2,
            response.totalCalls
        )

        assertEquals(

            listOf(batteryCall),

            response.acceptedCalls
        )

        assertEquals(

            listOf(rejectedProposal),

            response.rejectedProposals
        )

        assertTrue(response.hasAcceptedCalls)

        assertTrue(response.hasRejectedCalls)

        assertTrue(response.batchId.isNotBlank())
    }

    // ========================================
    // TC05: EMPTY PROPOSAL BATCH
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun emptyToolCallBatch_isRejected() {

        AgentAiResponse.ToolCalls(

            proposals = emptyList()
        )
    }

    // ========================================
    // TC06: DUPLICATE PROPOSAL IDS
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun duplicateProposalIds_areRejected() {

        AgentAiResponse.ToolCalls(

            proposals = listOf(

                batteryProposal,

                batteryProposal
            )
        )
    }

    // ========================================
    // TC07: REJECTION WITHOUT ERRORS
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun rejectedProposal_requiresErrors() {

        AgentAiToolProposal.Rejected(

            toolName = "unknown_tool",

            errors = emptyList()
        )
    }

    // ========================================
    // TC08: COMPLETE MATCHING RESULTS
    // ========================================

    @Test
    fun completeMatchingResults_areAccepted() {

        val response = createBatch()

        val results = listOf(

            // Results may arrive in a different order.

            blockedResult(),

            batteryResult()
        )

        assertTrue(

            response.hasMatchingResults(results)
        )
    }

    // ========================================
    // TC09: MISSING RESULT
    // ========================================

    @Test
    fun missingToolResult_isRejected() {

        val response = createBatch()

        assertFalse(

            response.hasMatchingResults(

                listOf(batteryResult())
            )
        )
    }

    // ========================================
    // TC10: DUPLICATE RESULT IDS
    // ========================================

    @Test
    fun duplicateToolResults_areRejected() {

        val response = createBatch()

        assertFalse(

            response.hasMatchingResults(

                listOf(

                    batteryResult(),

                    batteryResult()
                )
            )
        )
    }

    // ========================================
    // TC11: INCORRECT CORRELATION ID
    // ========================================

    @Test
    fun mismatchedCallId_isRejected() {

        val response = createBatch()

        val incorrectResult =
            batteryResult().copy(

                callId = "wrong-call-id"
            )

        assertFalse(

            response.hasMatchingResults(

                listOf(

                    incorrectResult,

                    blockedResult()
                )
            )
        )
    }

    // ========================================
    // TC12: INCORRECT TOOL NAME
    // ========================================

    @Test
    fun mismatchedToolName_isRejected() {

        val response = createBatch()

        val incorrectResult =
            batteryResult().copy(

                toolName = "get_date_time"
            )

        assertFalse(

            response.hasMatchingResults(

                listOf(

                    incorrectResult,

                    blockedResult()
                )
            )
        )
    }

    // ========================================
    // TC13: REJECTED PROPOSAL MUST BE BLOCKED
    // ========================================

    @Test
    fun rejectedProposal_cannotBeMarkedCompleted() {

        val response = createBatch()

        val incorrectResult =
            blockedResult().copy(

                status = AgentToolStatus.COMPLETED
            )

        assertFalse(

            response.hasMatchingResults(

                listOf(

                    batteryResult(),

                    incorrectResult
                )
            )
        )
    }

    // ========================================
    // TC14: FAILURE RESPONSE
    // ========================================

    @Test
    fun failureResponse_preservesErrorMetadata() {

        val response = AgentAiResponse.Failure(

            reason =
                AgentAiFailureReason.RATE_LIMITED,

            message =
                "AI usage limit reached.",

            retryable = true
        )

        assertEquals(

            AgentAiFailureReason.RATE_LIMITED,

            response.reason
        )

        assertEquals(

            "AI usage limit reached.",

            response.message
        )

        assertTrue(response.retryable)
    }

    // ========================================
    // TC15: BLANK FAILURE MESSAGE
    // ========================================

    @Test(expected = IllegalArgumentException::class)
    fun blankFailureMessage_isRejected() {

        AgentAiResponse.Failure(

            reason = AgentAiFailureReason.UNKNOWN,

            message = ""
        )
    }
}
