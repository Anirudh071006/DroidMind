
package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.AgentAiResponse
import com.droidmind.assistant.agent.model.AgentToolResult

import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.content

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import javax.inject.Inject

class GeminiFunctionResultMapper @Inject constructor() {

    // ========================================
    // CONVERT DOMAIN RESULT TO JSON
    // ========================================

    fun toPayload(
        result: AgentToolResult
    ): JsonObject {

        return buildJsonObject {

            put("status", result.status.name)

            put("message", result.message)

            put("data", result.data)
        }
    }

    // ========================================
    // CONVERT COMPLETE RESULT BATCH
    // ========================================

    fun toFunctionResponses(
        batch: AgentAiResponse.ToolCalls,
        sourceCalls: List<FunctionCallPart>,
        results: List<AgentToolResult>
    ): List<FunctionResponsePart> {

        // Every proposal must have one matching result.

        require(batch.hasMatchingResults(results)) {
            "Tool results do not match the pending proposals."
        }

        // Original provider calls must be preserved.

        require(sourceCalls.size == batch.proposals.size) {
            "Original function call count does not match."
        }

        // Reject duplicate non-null provider IDs.

        val providerIds =
            sourceCalls.mapNotNull { it.id }

        require(
            providerIds.distinct().size == providerIds.size
        ) {
            "Duplicate provider function call IDs."
        }

        // Local result correlation uses DroidMind call IDs.

        val resultsById =
            results.associateBy { it.callId }

        // Preserve original provider call order.

        return batch.proposals.mapIndexed { index, proposal ->

            val source = sourceCalls[index]

            require(source.name == proposal.toolName) {
                "Original function name does not match."
            }

            val result =
                resultsById.getValue(proposal.id)

            FunctionResponsePart(

                name = source.name,

                response = toPayload(result),

                // Preserve Gemini ID, not local UUID.
                id = source.id
            )
        }
    }

    // ========================================
    // BUILD GEMINI CONTINUATION MESSAGE
    // ========================================

    fun toContent(
        batch: AgentAiResponse.ToolCalls,
        sourceCalls: List<FunctionCallPart>,
        results: List<AgentToolResult>
    ): Content {

        val responses = toFunctionResponses(
            batch = batch,
            sourceCalls = sourceCalls,
            results = results
        )

        return content("user") {

            responses.forEach { response ->

                part(response)
            }
        }
    }
}
