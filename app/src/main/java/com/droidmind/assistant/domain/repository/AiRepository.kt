
package com.droidmind.assistant.domain.repository

import com.droidmind.assistant.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow

interface AiRepository {

    // Existing single-response API
    suspend fun generateResponse(
        prompt: String
    ): String

    // Streaming API with conversation context
    fun streamResponse(
        prompt: String,
        history: List<ChatMessage> = emptyList()
    ): Flow<String>
}
