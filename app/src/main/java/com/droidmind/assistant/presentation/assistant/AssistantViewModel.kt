package com.droidmind.assistant.presentation.assistant

import android.util.Log
import com.droidmind.assistant.agent.orchestrator.AgentApprovalPreview
import com.droidmind.assistant.agent.orchestrator.AgentOrchestrator
import com.droidmind.assistant.agent.orchestrator.AgentRunResult
import com.droidmind.assistant.agent.planner.AgentPlanningResult
import com.droidmind.assistant.agent.router.IntentRouter
import com.droidmind.assistant.agent.router.IntentRoutingResult
import com.droidmind.assistant.core.processing.AssistantProcessingPreferences
import com.droidmind.assistant.core.processing.AssistantProcessingPolicy
import com.droidmind.assistant.presentation.assistant.agent.AgentChatPolicy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.MessageRole
import com.droidmind.assistant.domain.repository.AiRepository
import com.droidmind.assistant.domain.repository.ConversationRepository

import dagger.hilt.android.lifecycle.HiltViewModel

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

import javax.inject.Inject

// ============================================
// ASSISTANT UI STATE
// ============================================

data class AssistantUiState(
    val conversationId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val isStopped: Boolean = false,
    val canRetry: Boolean = false,
    val conversationSwitchError: String? = null,
    val isAgentRequest: Boolean = false,
    val agentApproval: AgentApprovalPreview? = null,
    val agentPreviousOutcomes: String = ""
) {

    val isBusy: Boolean
        get() = isLoading || isSaving || isGenerating
}

// ============================================
// GENERATION REQUEST
// ============================================

private data class GenerationRequest(
    val conversationId: String,
    val prompt: String,
    val history: List<ChatMessage>,
    val replaceMessageId: String? = null
)

// ============================================
// ASSISTANT VIEWMODEL
// ============================================

@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val aiRepository: AiRepository,
    private val conversationRepository: ConversationRepository,
    private val intentRouter: IntentRouter,
    private val agentOrchestrator: AgentOrchestrator,
    private val processingPreferences: AssistantProcessingPreferences
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(AssistantUiState())

    val uiState = _uiState.asStateFlow()

    private var generationJob: Job? = null

    private var requestId = 0L

    private var pendingRequest: GenerationRequest? = null

    private var pendingResponse: ChatMessage? = null

    private var restoreFailed = false

    // All callbacks and state transitions are main-thread confined.
    private var assistantForeground = false
    private var activeAgentRequest: GenerationRequest? = null
    private var pendingAgentApproval: AgentRunResult.AwaitingConfirmation? = null

    // ========================================
    // RESTORE CHAT ON APPLICATION START
    // ========================================

    init {
        restoreLatestConversation()
    }

    private fun restoreLatestConversation() {

        restoreFailed = false

        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                canRetry = false
            )
        }

        viewModelScope.launch {

            try {

                val latestConversation =
                    conversationRepository
                        .observeConversations()
                        .first()
                        .firstOrNull()

                if (latestConversation == null) {

                    _uiState.update {
                        it.copy(isLoading = false)
                    }

                    return@launch
                }

                val savedMessages =
                    conversationRepository.getMessages(
                        latestConversation.id
                    )

                val lastMessage =
                    savedMessages.lastOrNull()

                // Recover an unanswered user prompt
                // after unexpected process termination

                val hasUnansweredMessage =
                    lastMessage?.role == MessageRole.USER

                val canReplay = hasUnansweredMessage &&
                    lastMessage != null && AgentChatPolicy.canReplayChat(intentRouter, lastMessage.content)

                pendingRequest =
                    if (canReplay && lastMessage != null) {

                        GenerationRequest(
                            conversationId =
                                latestConversation.id,

                            prompt = lastMessage.content,

                            history = savedMessages.dropLast(1)
                        )

                    } else {
                        null
                    }

                pendingResponse = null

                _uiState.update {
                    it.copy(
                        conversationId = latestConversation.id,
                        messages = savedMessages,
                        isLoading = false,
                        errorMessage = if (hasUnansweredMessage) {
                            AgentChatPolicy.interruptedMessage(canReplay)
                        } else {
                            null
                        },
                        canRetry = canReplay
                    )
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                restoreFailed = true

                logFailure("Restore", e)

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage =
                            "Unable to load saved conversations.",
                        canRetry = true
                    )
                }
            }
        }
    }

    // ========================================
    // UPDATE INPUT
    // ========================================

    fun updateInput(text: String) {

        if (
            _uiState.value.isLoading ||
            _uiState.value.isSaving
        ) {
            return
        }

        _uiState.update {
            it.copy(inputText = text)
        }
    }

    fun selectSuggestion(suggestion: String) {
        updateInput(suggestion)
    }

    // ========================================
    // SEND AND SAVE USER MESSAGE
    // ========================================

    fun sendMessage() {

        val currentState = _uiState.value

        val prompt = currentState.inputText.trim()

        if (prompt.isBlank() || currentState.isBusy) {
            return
        }

        val userMessage = ChatMessage(
            content = prompt,
            role = MessageRole.USER
        )

        val history = currentState.messages.toList()

        restoreFailed = false

        _uiState.update {
            it.copy(
                isSaving = true,
                errorMessage = null,
                isStopped = false,
                canRetry = false
            )
        }

        viewModelScope.launch {

            val conversationId = try {

                val existingId =
                    currentState.conversationId

                if (existingId == null) {

                    // First message creates a new conversation

                    conversationRepository
                        .createConversation(userMessage)
                        .id

                } else {

                    // Append to the existing conversation

                    conversationRepository.appendMessage(
                        conversationId = existingId,
                        message = userMessage
                    )

                    existingId
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                logFailure("Save user message", e)

                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage =
                            "Unable to save your message. " +
                                    "Your draft is still available. " +
                                    "Press Send to try again.",
                        canRetry = false
                    )
                }

                return@launch
            }

            // Show the user message after database commit

            _uiState.update {
                it.copy(
                    conversationId = conversationId,
                    messages = history + userMessage,
                    inputText = "",
                    streamingText = ""
                )
            }

            startGeneration(
                GenerationRequest(
                    conversationId = conversationId,
                    prompt = prompt,
                    history = history
                ),
                allowAgent = true
            )
        }
    }

    // ========================================
    // STREAM GEMINI RESPONSE
    // ========================================

    private fun startGeneration(
        request: GenerationRequest,
        allowAgent: Boolean = false
    ) {
        // Decide before either cloud entry point. Local routes never need connectivity.
        val route = try {
            intentRouter.route(request.prompt)
        } catch (error: Exception) {
            logFailure("Intent routing", error)
            _uiState.update { it.copy(isSaving = false, isGenerating = false,
                canRetry = false, errorMessage = "Unable to classify the request safely. Please send it again.") }
            return
        }
        val blocked = AssistantProcessingPolicy.blockedReason(
            route, processingPreferences.mode(), processingPreferences.connectivity()
        )
        if (blocked != null) {
            pendingRequest = request
            pendingResponse = null
            if (allowAgent && request.replaceMessageId == null) {
                // Preserve a non-executable local outcome and exclude it from future cloud history.
                val response = ChatMessage(content = AgentChatPolicy.mark(blocked), role = MessageRole.ASSISTANT)
                pendingResponse = response
                _uiState.update { it.copy(isSaving = true, isGenerating = false, canRetry = false) }
                viewModelScope.launch { saveCompletedResponse(request, response) }
            } else {
                _uiState.update { it.copy(isSaving = false, isGenerating = false,
                    canRetry = route is IntentRoutingResult.Chat, errorMessage = blocked) }
            }
            return
        }
        // Retry/regenerate must NEVER enter the action-capable path.
        if (route !is IntentRoutingResult.Chat) {
            if (allowAgent && request.replaceMessageId == null) {
                startAgentGeneration(request)
            } else {
                _uiState.update { it.copy(isSaving = false, isGenerating = false,
                    canRetry = false, errorMessage = AgentChatPolicy.interruptedMessage(false)) }
            }
            return
        }
        pendingRequest = request
        pendingResponse = null

        val currentRequestId = ++requestId

        _uiState.update {
            it.copy(
                isSaving = false,
                isGenerating = true,
                streamingText = "",
                errorMessage = null,
                isStopped = false,
                canRetry = false
            )
        }

        generationJob = viewModelScope.launch {

            val responseBuilder = StringBuilder()

            val response = try {

                withTimeout(120_000L) {

                    aiRepository.streamResponse(
                        prompt = request.prompt,
                        history = AgentChatPolicy.cloudHistory(request.history)
                    ).collect { chunk ->

                        if (currentRequestId == requestId) {

                            responseBuilder.append(chunk)

                            _uiState.update {
                                it.copy(
                                    streamingText =
                                        responseBuilder.toString()
                                )
                            }
                        }
                    }
                }

                if (currentRequestId != requestId) {
                    return@launch
                }

                val completeText =
                    responseBuilder.toString()

                check(completeText.isNotBlank()) {
                    "Empty AI response"
                }

                ChatMessage(
                    content = completeText,
                    role = MessageRole.ASSISTANT
                )

            } catch (e: TimeoutCancellationException) {

                showGenerationError(
                    currentRequestId,
                    "The AI request timed out. Please retry."
                )

                return@launch

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                logFailure("Streaming", e)

                showGenerationError(
                    currentRequestId,
                    "Gemini could not complete this response. Check your internet connection " +
                            "or try again later. Supported local commands remain available."
                )

                return@launch
            }

            if (currentRequestId != requestId) {
                return@launch
            }

            // Keep completed response available
            // in case its database write fails

            pendingResponse = response

            saveCompletedResponse(
                request = request,
                response = response
            )
        }
    }

    // ========================================
    // UNIFIED AGENT EXECUTION (fresh sends only)
    // ========================================

    fun setAssistantForeground(visible: Boolean) {
        assistantForeground = visible
        if (!visible) stopAgentRun()
    }

    private fun startAgentGeneration(request: GenerationRequest) {
        pendingRequest = request
        pendingResponse = null
        activeAgentRequest = request
        pendingAgentApproval = null
        val token = ++requestId
        _uiState.update { it.copy(isSaving = false, isGenerating = true,
            streamingText = "", errorMessage = null, isStopped = false, canRetry = false,
            isAgentRequest = true, agentApproval = null, agentPreviousOutcomes = "") }
        if (!assistantForeground) {
            stopAgentRun()
            return
        }
        launchAgent(token, request) {
            agentOrchestrator.start(request.prompt, AgentChatPolicy.cloudHistory(request.history))
        }
    }

    fun respondToAgentApproval(id: String, approved: Boolean) {
        val pending = pendingAgentApproval ?: return
        val request = activeAgentRequest ?: return
        if (!assistantForeground || pending.approval.id != id ||
            _uiState.value.agentApproval?.id != id) return
        // Consume the UI capability before launching. The orchestrator also enforces one-time use.
        pendingAgentApproval = null
        _uiState.update { it.copy(agentApproval = null) }
        val token = ++requestId
        launchAgent(token, request) { agentOrchestrator.respond(pending, id, approved) }
    }

    private fun launchAgent(token: Long, request: GenerationRequest,
                            operation: suspend () -> AgentRunResult) {
        generationJob = viewModelScope.launch {
            val result = try {
                withTimeout(120_000L) { operation() }
            } catch (e: TimeoutCancellationException) {
                if (token == requestId) finishAgent(request,
                    AgentChatPolicy.interruptionWithOutcomes(_uiState.value.agentPreviousOutcomes))
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logFailure("Agent request", e)
                if (token == requestId) finishAgent(request,
                    AgentChatPolicy.interruptionWithOutcomes(_uiState.value.agentPreviousOutcomes))
                return@launch
            }
            if (token != requestId || activeAgentRequest !== request) return@launch
            when (result) {
                is AgentRunResult.AwaitingConfirmation -> {
                    pendingAgentApproval = result
                    _uiState.update { it.copy(agentApproval = result.approval,
                        agentPreviousOutcomes = AgentChatPolicy.formatResults(result.previousResults)) }
                    if (!assistantForeground) stopAgentRun()
                }
                else -> finishAgent(request, AgentChatPolicy.describe(result,
                    _uiState.value.agentPreviousOutcomes))
            }
        }
    }

    private suspend fun finishAgent(request: GenerationRequest, text: String) {
        activeAgentRequest = null
        pendingAgentApproval = null
        val response = ChatMessage(content = AgentChatPolicy.mark(text), role = MessageRole.ASSISTANT)
        pendingResponse = response
        // Keep the busy flag set until saveCompletedResponse switches to database saving.
        _uiState.update { it.copy(isAgentRequest = false, agentApproval = null,
            agentPreviousOutcomes = "") }
        saveCompletedResponse(request, response)
    }

    private fun stopAgentRun() {
        val request = activeAgentRequest ?: return
        val wasAwaiting = pendingAgentApproval != null
        val outcomes = _uiState.value.agentPreviousOutcomes
        val text = if (wasAwaiting) {
            listOf("Approval discarded. No further action was executed.", outcomes)
                .filter { it.isNotBlank() }.joinToString("\n\n")
        } else AgentChatPolicy.interruptionWithOutcomes(outcomes)
        ++requestId
        pendingAgentApproval = null
        activeAgentRequest = null
        generationJob?.cancel()
        generationJob = null
        // Persist cancellation as an outcome. Never automatically retry a native action.
        val response = ChatMessage(content = AgentChatPolicy.mark(text), role = MessageRole.ASSISTANT)
        pendingResponse = response
        _uiState.update { it.copy(isAgentRequest = false, agentApproval = null,
            agentPreviousOutcomes = "", isGenerating = false, isSaving = true,
            streamingText = response.content, canRetry = false) }
        viewModelScope.launch { saveCompletedResponse(request, response) }
    }

    // ========================================
    // SAVE COMPLETED AI RESPONSE
    // ========================================

    private suspend fun saveCompletedResponse(
        request: GenerationRequest,
        response: ChatMessage
    ) {

        _uiState.update {
            it.copy(
                isGenerating = false,
                isSaving = true,
                streamingText = response.content,
                errorMessage = null,
                canRetry = false
            )
        }

        try {

            val replacementId = request.replaceMessageId

            if (replacementId == null) {

                conversationRepository.appendMessage(
                    conversationId = request.conversationId,
                    message = response
                )

            } else {

                // Check whether a previous save attempt
                // has already committed the replacement

                val latestSavedMessage =
                    conversationRepository
                        .getMessages(request.conversationId)
                        .lastOrNull()

                if (latestSavedMessage != response) {

                    conversationRepository.replaceLastResponse(
                        conversationId = request.conversationId,
                        expectedMessageId = replacementId,
                        replacement = response
                    )
                }
            }

            // Update visible messages only after
            // successful database persistence

            _uiState.update { state ->

                val updatedMessages =
                    if (replacementId == null) {

                        state.messages + response

                    } else {

                        state.messages.map { message ->

                            if (message.id == replacementId) {
                                response
                            } else {
                                message
                            }
                        }
                    }

                state.copy(
                    messages = updatedMessages,
                    isSaving = false,
                    isGenerating = false,
                    streamingText = "",
                    errorMessage = null,
                    isStopped = false,
                    canRetry = false
                )
            }

            pendingRequest = null
            pendingResponse = null

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            logFailure("Save assistant response", e)

            _uiState.update {
                it.copy(
                    isSaving = false,
                    isGenerating = false,
                    streamingText = "",
                    errorMessage =
                        "The response was generated but could " +
                                "not be saved. Retry to save it.",
                    canRetry = true
                )
            }
        }
    }

    // ========================================
    // GENERATION ERROR
    // ========================================

    private fun showGenerationError(
        failedRequestId: Long,
        message: String
    ) {

        if (failedRequestId != requestId) {
            return
        }

        _uiState.update {
            it.copy(
                isGenerating = false,
                isSaving = false,
                streamingText = "",
                errorMessage = message,
                isStopped = false,
                canRetry = true
            )
        }
    }

    // ========================================
    // STOP GENERATION
    // ========================================

    fun stopGeneration() {
        if (activeAgentRequest != null) {
            stopAgentRun()
            return
        }

        val state = _uiState.value

        // Do not cancel an active database write

        if (!state.isGenerating || state.isSaving) {
            return
        }

        requestId++

        generationJob?.cancel()
        generationJob = null

        pendingResponse = null

        _uiState.update {
            it.copy(
                isGenerating = false,
                streamingText = "",
                errorMessage = null,
                isStopped = true,
                canRetry = true
            )
        }
    }

    // ========================================
    // RETRY REQUEST OR DATABASE SAVE
    // ========================================

    fun retryLastMessage() {

        val state = _uiState.value

        if (state.isBusy || !state.canRetry) {
            return
        }

        // Retry initial database restoration

        if (restoreFailed) {

            restoreLatestConversation()

            return
        }

        val request = pendingRequest ?: return

        val completedResponse = pendingResponse

        if (completedResponse != null) {

            // Retry persistence only.
            // No additional Gemini API request.

            _uiState.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null,
                    canRetry = false
                )
            }

            viewModelScope.launch {

                saveCompletedResponse(
                    request = request,
                    response = completedResponse
                )
            }

        } else {

            // Retry AI generation with original history

            startGeneration(request)
        }
    }

    // ========================================
    // REGENERATE LATEST RESPONSE
    // ========================================

    fun regenerateLastResponse() {

        val state = _uiState.value

        if (
            state.isBusy ||
            state.errorMessage != null ||
            state.isStopped ||
            state.messages.size < 2
        ) {
            return
        }

        val conversationId =
            state.conversationId ?: return

        val messages = state.messages

        val lastAssistantMessage = messages.last()

        val lastUserMessage =
            messages[messages.lastIndex - 1]

        if (
            lastAssistantMessage.role != MessageRole.ASSISTANT ||
            lastUserMessage.role != MessageRole.USER
        ) {
            return
        }

        if (AgentChatPolicy.isAgentOutcome(lastAssistantMessage.content) ||
            !AgentChatPolicy.canReplayChat(intentRouter, lastUserMessage.content)) return

        // Retain the previous saved answer until
        // its replacement is successfully saved

        startGeneration(
            GenerationRequest(
                conversationId = conversationId,

                prompt = lastUserMessage.content,

                history = messages.dropLast(2),

                replaceMessageId = lastAssistantMessage.id
            )
        )
    }

    // ========================================
    // START NEW CONVERSATION
    // ========================================



// ============================================
// OPEN SAVED CONVERSATION
// ============================================

    fun openConversation(conversationId: String) {

        val currentState = _uiState.value

        // Prevent switching during active operations

        if (currentState.isBusy) {
            return
        }

        // Avoid reloading the currently active chat

        if (currentState.conversationId == conversationId) {
            return
        }

        _uiState.update {
            it.copy(
                isLoading = true,
                conversationSwitchError = null
            )
        }

        viewModelScope.launch {

            try {

                val conversation =
                    conversationRepository.getConversation(
                        conversationId
                    )

                checkNotNull(conversation) {
                    "Conversation does not exist."
                }

                val savedMessages =
                    conversationRepository.getMessages(
                        conversationId
                    )

                val lastMessage =
                    savedMessages.lastOrNull()

                val hasUnansweredMessage =
                    lastMessage?.role == MessageRole.USER

                val canReplay = hasUnansweredMessage &&
                    lastMessage != null && AgentChatPolicy.canReplayChat(intentRouter, lastMessage.content)

                // Invalidate previous generation requests

                requestId++

                generationJob?.cancel()
                generationJob = null

                pendingResponse = null

                restoreFailed = false

                // Restore retry functionality for
                // previously unanswered prompts

                pendingRequest =
                    if (canReplay && lastMessage != null) {

                        GenerationRequest(

                            conversationId = conversationId,

                            prompt = lastMessage.content,

                            history = savedMessages.dropLast(1)
                        )

                    } else {

                        null
                    }

                // Replace active UI session only
                // after successful database loading

                _uiState.value = AssistantUiState(

                    conversationId = conversationId,

                    messages = savedMessages,

                    isLoading = false,

                    errorMessage =
                        if (hasUnansweredMessage) {

                            AgentChatPolicy.interruptedMessage(canReplay)

                        } else {

                            null
                        },

                    canRetry = canReplay
                )

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                logFailure("Open conversation", e)

                // Keep previous conversation intact

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        conversationSwitchError =
                            "Unable to open the saved conversation. " +
                                    "Please try again."
                    )
                }
            }
        }
    }

// ============================================
// DISMISS CONVERSATION SWITCH ERROR
// ============================================

    fun dismissConversationSwitchError() {

        _uiState.update {
            it.copy(
                conversationSwitchError = null
            )
        }
    }

// ============================================
// RENAME CONVERSATION
// ============================================

    fun renameConversation(
        conversationId: String,
        title: String
    ) {

        val cleanTitle = title.trim()

        if (
            cleanTitle.isBlank() ||
            cleanTitle.length > 100
        ) {
            return
        }

        performHistoryAction(
            operation = "Rename conversation"
        ) {

            val renamed =
                conversationRepository.renameConversation(
                    conversationId = conversationId,
                    title = cleanTitle
                )

            check(renamed) {
                "Conversation could not be renamed."
            }
        }
    }

// ============================================
// DELETE SINGLE CONVERSATION
// ============================================

    fun deleteConversation(conversationId: String) {

        val isActiveConversation =
            _uiState.value.conversationId == conversationId

        performHistoryAction(
            operation = "Delete conversation",
            resetChatOnSuccess = isActiveConversation
        ) {

            val deleted =
                conversationRepository.deleteConversation(
                    conversationId
                )

            check(deleted) {
                "Conversation could not be deleted."
            }
        }
    }

// ============================================
// CLEAR ALL CONVERSATIONS
// ============================================

    fun clearConversationHistory() {

        performHistoryAction(
            operation = "Clear conversation history",
            resetChatOnSuccess = true
        ) {

            conversationRepository.deleteAllConversations()
        }
    }

// ============================================
// SAFE HISTORY OPERATIONS
// ============================================

    private fun performHistoryAction(
        operation: String,
        resetChatOnSuccess: Boolean = false,
        action: suspend () -> Unit
    ) {

        if (_uiState.value.isBusy) {
            return
        }

        // Lock other operations during database writes

        _uiState.update {
            it.copy(
                isSaving = true,
                conversationSwitchError = null
            )
        }

        viewModelScope.launch {

            try {

                action()

                if (resetChatOnSuccess) {

                    // Invalidate old generation requests

                    requestId++

                    generationJob?.cancel()
                    generationJob = null

                    pendingRequest = null
                    pendingResponse = null

                    restoreFailed = false

                    // Return to the Assistant welcome screen

                    _uiState.value = AssistantUiState(
                        isLoading = false
                    )

                } else {

                    // Preserve the existing active chat

                    _uiState.update {
                        it.copy(isSaving = false)
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                logFailure(operation, e)

                _uiState.update {
                    it.copy(
                        isSaving = false,
                        conversationSwitchError =
                            "$operation failed. Please try again."
                    )
                }
            }
        }
    }

    fun startNewConversation() {

        val state = _uiState.value

        if (state.isLoading || state.isSaving || state.isAgentRequest) {
            return
        }

        requestId++

        generationJob?.cancel()
        generationJob = null

        pendingRequest = null
        pendingResponse = null
        restoreFailed = false

        // Reset only the active UI session.
        // Previously saved database chats remain intact.

        _uiState.value = AssistantUiState(
            isLoading = false
        )
    }

    // ========================================
    // SAFE ERROR LOGGING
    // ========================================

    private fun logFailure(
        operation: String,
        exception: Exception
    ) {

        Log.w(
            "DroidMindAI",
            "$operation failed: ${exception.javaClass.simpleName}"
        )
    }
}
