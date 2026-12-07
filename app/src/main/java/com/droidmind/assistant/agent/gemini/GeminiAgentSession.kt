package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.AgentAiFailureReason
import com.droidmind.assistant.agent.model.AgentAiResponse
import com.droidmind.assistant.agent.model.AgentAiToolProposal
import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.domain.repository.AgentAiSession

import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.content

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

import java.io.IOException
import java.util.Collections
import java.util.Locale

// ============================================
// INTERNAL PROVIDER RESPONSE MODEL
// ============================================

internal data class GeminiAgentTurn(

    val text: String? = null,

    val functionCalls: List<FunctionCallPart> =
        emptyList(),

    val isComplete: Boolean = true
)

// ============================================
// GEMINI AGENT SESSION
// ============================================


internal class GeminiAgentSession(

    private val parser: GeminiFunctionCallParser,

    private val resultMapper: GeminiFunctionResultMapper =
        GeminiFunctionResultMapper(),

    private val sendMessage:
    suspend (Content) -> GeminiAgentTurn

) : AgentAiSession {


    // ========================================
    // SESSION STATE
    // ========================================

    private enum class SessionState {

        NEW,

        AWAITING_TOOL_RESULTS,

        FINISHED
    }

    private data class PendingBatch(

        val response: AgentAiResponse.ToolCalls,

        val sourceCalls: List<FunctionCallPart>
    )

    private val mutex = Mutex()
    private var submittedBatches = 0

    private var state = SessionState.NEW

    private var pendingBatch: PendingBatch? = null

    // ========================================
    // SEND INITIAL USER PROMPT
    // ========================================

    override suspend fun sendPrompt(
        prompt: String
    ): AgentAiResponse = mutex.withLock {

        if (state != SessionState.NEW) {

            return@withLock protocolFailure(
                "This agent session has already been started."
            )
        }

        val cleanPrompt = prompt.trim()

        if (
            cleanPrompt.isBlank() ||
            cleanPrompt.length > MAX_PROMPT_LENGTH
        ) {

            return@withLock AgentAiResponse.Failure(

                reason =
                    AgentAiFailureReason.INVALID_REQUEST,

                message =
                    "Prompt must contain 1 to 16000 characters."
            )
        }

        // Mark session as consumed before network request.
        // Only a successful tool batch changes this state.

        state = SessionState.FINISHED

        requestTurn(

            content("user") {

                text(cleanPrompt)
            }
        )
    }

    // ========================================
    // SUBMIT TOOL RESULTS
    // ========================================


    override suspend fun submitToolResults(

        batchId: String,

        results: List<AgentToolResult>

    ): AgentAiResponse = mutex.withLock {

        // ========================================
        // VERIFY SESSION STATE
        // ========================================

        val pending = pendingBatch

        if (
            state != SessionState.AWAITING_TOOL_RESULTS ||
            pending == null
        ) {

            return@withLock protocolFailure(
                "There is no pending tool call batch."
            )
        }

        // ========================================
        // VERIFY BATCH ID
        // ========================================

        if (batchId != pending.response.batchId) {

            return@withLock protocolFailure(
                "Tool result batch ID does not match."
            )
        }

        // Snapshot the incoming result list.

        val resultSnapshot = results.toList()

        // ========================================
        // VERIFY RESULT CORRELATION
        // ========================================

        if (
            !pending.response.hasMatchingResults(
                resultSnapshot
            )
        ) {

            return@withLock protocolFailure(
                "Tool results do not match the pending proposals."
            )
        }

        // ========================================
        // VERIFY ROUND LIMIT
        // ========================================

        if (submittedBatches >= MAX_TOOL_ROUNDS) {

            return@withLock protocolFailure(
                "Maximum tool calling rounds reached."
            )
        }

        // ========================================
        // BUILD FIREBASE FUNCTION RESPONSE
        // ========================================

        val message = try {

            resultMapper.toContent(

                batch = pending.response,

                sourceCalls = pending.sourceCalls,

                results = resultSnapshot
            )

        } catch (e: IllegalArgumentException) {

            return@withLock protocolFailure(
                "Unable to prepare a valid function response."
            )
        }

        // ========================================
        // CONSUME PENDING BATCH
        // ========================================

        // Consume the batch before sending.
        // This prevents duplicate submission even if
        // the network request fails or is cancelled.

        pendingBatch = null

        state = SessionState.FINISHED

        submittedBatches++

        // ========================================
        // CONTINUE SAME GEMINI CONVERSATION
        // ========================================

        val response = requestTurn(message)

        // Do not automatically retry an entire agent task
        // after tool outcomes have already been submitted.
        // Some native actions may already have happened.

        when (response) {

            is AgentAiResponse.Failure -> {

                response.copy(
                    retryable = false
                )
            }

            else -> response
        }
    }

    // ========================================
    // REQUEST GEMINI RESPONSE
    // ========================================

    private suspend fun requestTurn(
        message: Content
    ): AgentAiResponse {

        return try {

            val turn = withTimeoutOrNull(
                REQUEST_TIMEOUT_MILLIS
            ) {

                sendMessage(message)
            }

            if (turn == null) {

                return AgentAiResponse.Failure(

                    reason =
                        AgentAiFailureReason.SERVICE_UNAVAILABLE,

                    message =
                        "The AI request timed out. " +
                                "Please try again.",

                    retryable = true
                )
            }

            processTurn(turn)

        } catch (e: CancellationException) {

            // Never swallow coroutine cancellation

            throw e

        } catch (e: Exception) {

            classifyFailure(e)
        }
    }

    // ========================================
    // PROCESS GEMINI RESPONSE
    // ========================================

    private fun processTurn(
        turn: GeminiAgentTurn
    ): AgentAiResponse {

        // Never accept proposals from an incomplete turn

        if (!turn.isComplete) {

            return protocolFailure(
                "The AI response did not finish successfully."
            )
        }

        val text = turn.text
            ?.takeIf { it.isNotBlank() }

        // ====================================
        // FUNCTION CALL RESPONSE
        // ====================================

        if (turn.functionCalls.isNotEmpty()) {
            if (submittedBatches >= MAX_TOOL_ROUNDS) {

                return protocolFailure(
                    "Maximum tool calling rounds reached."
                )
            }
            if (
                turn.functionCalls.size >
                MAX_CALLS_PER_TURN
            ) {

                return protocolFailure(
                    "Too many tool calls were proposed."
                )
            }

            val sourceCalls =
                turn.functionCalls.toList()

            val providerIds =
                sourceCalls.mapNotNull { it.id }

            if (
                providerIds.distinct().size !=
                providerIds.size
            ) {

                return protocolFailure(
                    "Duplicate provider function call IDs."
                )
            }

            val parsedCalls =
                parser.parseAll(sourceCalls)

            val proposals = parsedCalls.map { parsed ->

                when (parsed) {

                    is GeminiFunctionParseResult.Accepted -> {

                        AgentAiToolProposal.Accepted(
                            call = parsed.call
                        )
                    }

                    is GeminiFunctionParseResult.Rejected -> {

                        AgentAiToolProposal.Rejected(

                            toolName = parsed.source.name,

                            errors = Collections.unmodifiableList(
                                parsed.errors.toList()
                            )
                        )
                    }
                }
            }

            val response = AgentAiResponse.ToolCalls(

                proposals = Collections.unmodifiableList(
                    proposals.toList()
                ),

                intermediateText = text
            )

            // Preserve original provider calls.
            // They are needed for function response
            // correlation during result submission.

            pendingBatch = PendingBatch(

                response = response,

                sourceCalls = sourceCalls
            )

            state =
                SessionState.AWAITING_TOOL_RESULTS

            return response
        }

        // ====================================
        // NORMAL TEXT RESPONSE
        // ====================================

        if (text != null) {

            return AgentAiResponse.Text(
                content = text
            )
        }

        // ====================================
        // EMPTY RESPONSE
        // ====================================

        return AgentAiResponse.Failure(

            reason =
                AgentAiFailureReason.EMPTY_RESPONSE,

            message =
                "The AI returned no usable response.",

            retryable = true
        )
    }

    // ========================================
    // CLASSIFY PROVIDER FAILURES
    // ========================================

    private fun classifyFailure(
        exception: Exception
    ): AgentAiResponse.Failure {

        // Inspect a bounded cause chain.
        // Never return raw exception messages to the UI.

        val causes = generateSequence(
            exception as Throwable
        ) { cause ->

            cause.cause

        }.take(8).toList()

        val diagnostic = causes.joinToString(" ") {

            it.message.orEmpty()

        }.lowercase(Locale.ROOT)

        return when {

            // Authentication or App Check failure

            causes.any {
                it is InvalidAPIKeyException
            } ||

                    "app attestation failed" in diagnostic ||

                    "permission_denied" in diagnostic ||

                    "unauthenticated" in diagnostic ||

                    AUTH_ERROR_PATTERN.containsMatchIn(
                        diagnostic
                    ) -> {

                AgentAiResponse.Failure(

                    reason =
                        AgentAiFailureReason.AUTHENTICATION,

                    message =
                        "AI authentication failed. " +
                                "Check Firebase App Check configuration."
                )
            }

            // Usage limit exceeded

            causes.any {
                it is QuotaExceededException
            } ||

                    "resource_exhausted" in diagnostic ||

                    RATE_LIMIT_PATTERN.containsMatchIn(
                        diagnostic
                    ) -> {

                AgentAiResponse.Failure(

                    reason =
                        AgentAiFailureReason.RATE_LIMITED,

                    message =
                        "AI usage limit reached. " +
                                "Please try again later.",

                    retryable = true
                )
            }

            // Content blocked by provider

            causes.any {

                it is PromptBlockedException ||
                        it is ContentBlockedException

            } -> {

                AgentAiResponse.Failure(

                    reason =
                        AgentAiFailureReason.INVALID_REQUEST,

                    message =
                        "The AI service could not process this request."
                )
            }

            // Timeout or temporary service failure

            causes.any {
                it is RequestTimeoutException
            } ||

                    SERVICE_ERROR_PATTERN.containsMatchIn(
                        diagnostic
                    ) -> {

                AgentAiResponse.Failure(

                    reason =
                        AgentAiFailureReason.SERVICE_UNAVAILABLE,

                    message =
                        "The AI service is temporarily unavailable.",

                    retryable = true
                )
            }

            // Internet connectivity failure

            causes.any {
                it is IOException
            } -> {

                AgentAiResponse.Failure(

                    reason =
                        AgentAiFailureReason.NETWORK,

                    message =
                        "Unable to connect to the AI service. " +
                                "Check your internet connection.",

                    retryable = true
                )
            }

            // Unclassified failure

            else -> {

                AgentAiResponse.Failure(

                    reason =
                        AgentAiFailureReason.UNKNOWN,

                    message =
                        "Unable to complete the agent request."
                )
            }
        }
    }

    // ========================================
    // PROTOCOL ERROR HELPER
    // ========================================

    private fun protocolFailure(
        message: String
    ): AgentAiResponse.Failure {

        return AgentAiResponse.Failure(

            reason =
                AgentAiFailureReason.PROTOCOL_ERROR,

            message = message,

            retryable = false
        )
    }

    // ========================================
    // CONSTANTS
    // ========================================

    private companion object {

        const val MAX_PROMPT_LENGTH = 16_000

        const val MAX_CALLS_PER_TURN = 8

        const val MAX_TOOL_ROUNDS = 4

        const val REQUEST_TIMEOUT_MILLIS = 90_000L

        val AUTH_ERROR_PATTERN =
            Regex(
                "(?:code|status|http)\\s*[:=]?\\s*(401|403)\\b"
            )

        val RATE_LIMIT_PATTERN =
            Regex(
                "(?:code|status|http)\\s*[:=]?\\s*429\\b"
            )

        val SERVICE_ERROR_PATTERN =
            Regex(
                "(?:code|status|http)\\s*[:=]?\\s*(500|502|503|504)\\b"
            )
    }
}
