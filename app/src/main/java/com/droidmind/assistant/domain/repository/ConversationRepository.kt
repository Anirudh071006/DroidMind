
package com.droidmind.assistant.domain.repository

import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.Conversation

import kotlinx.coroutines.flow.Flow

interface ConversationRepository {

    // Create conversation with its first user message
    suspend fun createConversation(
        firstMessage: ChatMessage
    ): Conversation

    // Observe conversation history
    fun observeConversations():
            Flow<List<Conversation>>

    // Retrieve a specific conversation
    suspend fun getConversation(
        conversationId: String
    ): Conversation?

    // Search titles and message content
    fun searchConversations(
        query: String
    ): Flow<List<Conversation>>

    // Observe messages in a conversation
    fun observeMessages(
        conversationId: String
    ): Flow<List<ChatMessage>>

    // Retrieve messages for AI context
    suspend fun getMessages(
        conversationId: String
    ): List<ChatMessage>

    // Save a message
    suspend fun appendMessage(
        conversationId: String,
        message: ChatMessage
    )

    // Replace the latest completed AI response
    suspend fun replaceLastResponse(
        conversationId: String,
        expectedMessageId: String,
        replacement: ChatMessage
    )

    // Rename conversation
    suspend fun renameConversation(
        conversationId: String,
        title: String
    ): Boolean

    // Delete conversation
    suspend fun deleteConversation(
        conversationId: String
    ): Boolean

    // Delete all conversation history
    suspend fun deleteAllConversations(): Int

    // Observe total conversation count
    fun observeConversationCount(): Flow<Int>
}
