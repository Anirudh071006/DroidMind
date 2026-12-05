
package com.droidmind.assistant.data.repository

import androidx.room.withTransaction

import com.droidmind.assistant.data.local.dao.ConversationDao
import com.droidmind.assistant.data.local.dao.MessageDao
import com.droidmind.assistant.data.local.database.DroidMindDatabase
import com.droidmind.assistant.data.local.entity.ConversationEntity

import com.droidmind.assistant.data.mapper.toDomain
import com.droidmind.assistant.data.mapper.toEntity

import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.Conversation
import com.droidmind.assistant.domain.model.MessageRole
import com.droidmind.assistant.domain.repository.ConversationRepository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConversationRepositoryImpl @Inject constructor(

    private val database: DroidMindDatabase,

    private val conversationDao: ConversationDao,

    private val messageDao: MessageDao

) : ConversationRepository {

    companion object {

        private const val MAX_TITLE_LENGTH = 60

        private const val MAX_RENAME_LENGTH = 100
    }

    // ========================================
    // CREATE CONVERSATION
    // ========================================

    override suspend fun createConversation(
        firstMessage: ChatMessage
    ): Conversation {

        require(firstMessage.role == MessageRole.USER) {
            "A conversation must begin with a user message."
        }

        require(firstMessage.content.isNotBlank()) {
            "Message cannot be empty."
        }

        return database.withTransaction {

            val now = System.currentTimeMillis()

            val conversation = ConversationEntity(
                title = generateTitle(firstMessage.content),
                createdAt = now,
                updatedAt = now
            )

            conversationDao.insertConversation(
                conversation
            )

            messageDao.insertMessage(

                firstMessage.toEntity(
                    conversationId = conversation.id,
                    position = 0L
                )
            )

            conversation.toDomain()
        }
    }

    // ========================================
    // OBSERVE ALL CONVERSATIONS
    // ========================================

    override fun observeConversations():
            Flow<List<Conversation>> {

        return conversationDao
            .observeAllConversations()
            .map { entities ->

                entities.map {
                    it.toDomain()
                }
            }
            .distinctUntilChanged()
    }

    // ========================================
    // GET CONVERSATION
    // ========================================

    override suspend fun getConversation(
        conversationId: String
    ): Conversation? {

        return conversationDao
            .getConversationById(conversationId)
            ?.toDomain()
    }

    // ========================================
    // SEARCH CONVERSATIONS
    // ========================================

    override fun searchConversations(
        query: String
    ): Flow<List<Conversation>> {

        val cleanQuery = query.trim()

        if (cleanQuery.isBlank()) {
            return observeConversations()
        }

        return conversationDao
            .searchConversations(cleanQuery)
            .map { entities ->

                entities.map {
                    it.toDomain()
                }
            }
            .distinctUntilChanged()
    }

    // ========================================
    // OBSERVE MESSAGES
    // ========================================

    override fun observeMessages(
        conversationId: String
    ): Flow<List<ChatMessage>> {

        return messageDao
            .observeMessages(conversationId)
            .map { entities ->

                entities.map {
                    it.toDomain()
                }
            }
            .distinctUntilChanged()
    }

    // ========================================
    // GET MESSAGES ONCE
    // ========================================

    override suspend fun getMessages(
        conversationId: String
    ): List<ChatMessage> {

        return messageDao
            .getMessages(conversationId)
            .map {
                it.toDomain()
            }
    }

    // ========================================
    // APPEND MESSAGE
    // ========================================

    override suspend fun appendMessage(
        conversationId: String,
        message: ChatMessage
    ) {

        require(message.content.isNotBlank()) {
            "Message cannot be empty."
        }

        database.withTransaction {

            val conversation =
                conversationDao.getConversationById(
                    conversationId
                )

            checkNotNull(conversation) {
                "Conversation does not exist."
            }

            // Prevent duplicate insertion of
            // an already persisted message

            val existingMessage =
                messageDao.getMessageById(
                    conversationId = conversationId,
                    messageId = message.id
                )

            if (existingMessage != null) {

                check(existingMessage.toDomain() == message) {
                    "Message ID already exists with different content."
                }

                return@withTransaction
            }

            // Assistant responses must follow
            // a user message

            if (message.role == MessageRole.ASSISTANT) {

                val lastMessage =
                    messageDao.getLastMessage(
                        conversationId
                    )

                check(
                    lastMessage?.role ==
                            MessageRole.USER.name
                ) {
                    "Assistant response requires a user message."
                }
            }

            val nextPosition =
                messageDao.getNextPosition(
                    conversationId
                )

            val entity = message.toEntity(
                conversationId = conversationId,
                position = nextPosition
            )

            messageDao.insertMessage(entity)

            conversationDao.updateConversationTimestamp(
                conversationId = conversationId,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    // ========================================
    // REPLACE LATEST AI RESPONSE
    // ========================================

    override suspend fun replaceLastResponse(
        conversationId: String,
        expectedMessageId: String,
        replacement: ChatMessage
    ) {

        require(
            replacement.role == MessageRole.ASSISTANT
        ) {
            "Replacement must be an assistant response."
        }

        require(replacement.content.isNotBlank()) {
            "Replacement response cannot be empty."
        }

        database.withTransaction {

            val lastMessage =
                messageDao.getLastMessage(
                    conversationId
                )

            checkNotNull(lastMessage) {
                "No response is available to replace."
            }

            check(
                lastMessage.role ==
                        MessageRole.ASSISTANT.name
            ) {
                "The last message is not an assistant response."
            }

            check(lastMessage.id == expectedMessageId) {
                "The conversation has changed."
            }

            // Preserve original message position

            val originalPosition =
                lastMessage.position

            val deletedRows =
                messageDao.deleteMessage(
                    conversationId = conversationId,
                    messageId = lastMessage.id
                )

            check(deletedRows == 1) {
                "Unable to replace the previous response."
            }

            messageDao.insertMessage(

                replacement.toEntity(
                    conversationId = conversationId,
                    position = originalPosition
                )
            )

            conversationDao.updateConversationTimestamp(
                conversationId = conversationId,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    // ========================================
    // RENAME CONVERSATION
    // ========================================

    override suspend fun renameConversation(
        conversationId: String,
        title: String
    ): Boolean {

        val cleanTitle = title.trim()

        require(cleanTitle.isNotBlank()) {
            "Conversation title cannot be empty."
        }

        require(cleanTitle.length <= MAX_RENAME_LENGTH) {
            "Conversation title is too long."
        }

        return conversationDao.renameConversation(
            conversationId = conversationId,
            title = cleanTitle,
            updatedAt = System.currentTimeMillis()
        ) > 0
    }

    // ========================================
    // DELETE CONVERSATION
    // ========================================

    override suspend fun deleteConversation(
        conversationId: String
    ): Boolean {

        return conversationDao.deleteConversation(
            conversationId
        ) > 0
    }

    // ========================================
    // DELETE ALL CONVERSATIONS
    // ========================================

    override suspend fun deleteAllConversations(): Int {

        return conversationDao.deleteAllConversations()
    }

    // ========================================
    // OBSERVE CONVERSATION COUNT
    // ========================================

    override fun observeConversationCount(): Flow<Int> {

        return conversationDao
            .observeConversationCount()
            .distinctUntilChanged()
    }

    // ========================================
    // AUTOMATIC CONVERSATION TITLE
    // ========================================

    private fun generateTitle(
        firstPrompt: String
    ): String {

        val normalized = firstPrompt
            .trim()
            .replace(Regex("\\s+"), " ")

        if (normalized.isBlank()) {
            return "New conversation"
        }

        return if (
            normalized.length <= MAX_TITLE_LENGTH
        ) {

            normalized

        } else {

            normalized
                .take(MAX_TITLE_LENGTH - 1)
                .trimEnd() + "…"
        }
    }
}
