
package com.droidmind.assistant.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.droidmind.assistant.domain.model.Conversation
import com.droidmind.assistant.domain.repository.ConversationRepository

import dagger.hilt.android.lifecycle.HiltViewModel

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

import javax.inject.Inject

// ============================================
// CONVERSATION HISTORY UI STATE
// ============================================

data class ConversationHistoryUiState(

    val conversations: List<Conversation> = emptyList(),

    val isLoading: Boolean = true,

    val errorMessage: String? = null

) {

    val isEmpty: Boolean
        get() =
            !isLoading &&
                    errorMessage == null &&
                    conversations.isEmpty()
}

// ============================================
// CONVERSATION HISTORY VIEWMODEL
// ============================================

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ConversationHistoryViewModel @Inject constructor(

    private val conversationRepository: ConversationRepository

) : ViewModel() {

    // ========================================
    // SEARCH QUERY STATE
    // ========================================

    private val _searchQuery =
        MutableStateFlow("")

    val searchQuery =
        _searchQuery.asStateFlow()

    // ========================================
    // RETRY TRIGGER
    // ========================================

    private val retryTrigger =
        MutableStateFlow(0L)

    // ========================================
    // REACTIVE CONVERSATION HISTORY
    // ========================================

    val uiState = combine(

        searchQuery,

        retryTrigger

    ) { query, _ ->

        query.trim()

    }.flatMapLatest { query ->

        flow {

            // Display loading state

            emit(
                ConversationHistoryUiState(
                    isLoading = true
                )
            )

            // Debounce search requests

            if (query.isNotBlank()) {

                delay(250L)
            }

            // Select the appropriate repository flow

            val conversationsFlow =
                if (query.isBlank()) {

                    conversationRepository
                        .observeConversations()

                } else {

                    conversationRepository
                        .searchConversations(query)
                }

            // Observe live database updates

            emitAll(

                conversationsFlow.map { conversations ->

                    ConversationHistoryUiState(

                        conversations = conversations,

                        isLoading = false,

                        errorMessage = null
                    )
                }
            )

        }.catch {

            emit(
                ConversationHistoryUiState(

                    isLoading = false,

                    errorMessage =
                        "Unable to load conversations. Please try again."
                )
            )
        }

    }.stateIn(

        scope = viewModelScope,

        started = SharingStarted.WhileSubscribed(
            stopTimeoutMillis = 5_000L
        ),

        initialValue = ConversationHistoryUiState()
    )

    // ========================================
    // TOTAL SAVED CONVERSATIONS
    // ========================================

    val conversationCount =
        conversationRepository
            .observeConversationCount()
            .map<Int, Int?> { count -> count }
            .catch { emit(null) }
            .stateIn(

                scope = viewModelScope,

                started = SharingStarted.WhileSubscribed(
                    stopTimeoutMillis = 5_000L
                ),

                initialValue = null
            )

    // ========================================
    // UPDATE SEARCH QUERY
    // ========================================

    fun updateSearchQuery(query: String) {

        _searchQuery.value = query
    }

    // ========================================
    // CLEAR SEARCH
    // ========================================

    fun clearSearch() {

        _searchQuery.value = ""
    }

    // ========================================
    // RETRY DATABASE OBSERVATION
    // ========================================

    fun retryLoading() {

        retryTrigger.update {
            it + 1L
        }
    }
}
