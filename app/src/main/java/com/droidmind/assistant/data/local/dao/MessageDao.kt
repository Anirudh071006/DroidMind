package com.droidmind.assistant.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

import com.droidmind.assistant.data.local.entity.MessageEntity

import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    // ========================================
    // INSERT SINGLE MESSAGE
    // ========================================

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMessage(
        message: MessageEntity
    )

    // ========================================
    // INSERT MULTIPLE MESSAGES
    // ========================================

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMessages(
        messages: List<MessageEntity>
    )

    // ========================================
    // OBSERVE CONVERSATION MESSAGES
    // ========================================

    @Query(
        """
        SELECT * FROM messages
        WHERE conversationId = :conversationId
        ORDER BY position ASC
        """
    )
    fun observeMessages(
        conversationId: String
    ): Flow<List<MessageEntity>>

    // ========================================
    // GET MESSAGES ONCE
    // ========================================

    @Query(
        """
        SELECT * FROM messages
        WHERE conversationId = :conversationId
        ORDER BY position ASC
        """
    )
    suspend fun getMessages(
        conversationId: String
    ): List<MessageEntity>

    // ========================================
    // GET SINGLE MESSAGE
    // ========================================

    @Query(
        """
        SELECT * FROM messages
        WHERE conversationId = :conversationId
        AND id = :messageId
        LIMIT 1
        """
    )
    suspend fun getMessageById(
        conversationId: String,
        messageId: String
    ): MessageEntity?

    // ========================================
    // GET LAST MESSAGE
    // ========================================

    @Query(
        """
        SELECT * FROM messages
        WHERE conversationId = :conversationId
        ORDER BY position DESC
        LIMIT 1
        """
    )
    suspend fun getLastMessage(
        conversationId: String
    ): MessageEntity?

    // ========================================
    // GET NEXT MESSAGE POSITION
    // ========================================

    @Query(
        """
        SELECT COALESCE(MAX(position), -1) + 1
        FROM messages
        WHERE conversationId = :conversationId
        """
    )
    suspend fun getNextPosition(
        conversationId: String
    ): Long

    // ========================================
    // UPDATE MESSAGE CONTENT
    // ========================================

    @Query(
        """
        UPDATE messages
        SET content = :content
        WHERE conversationId = :conversationId
        AND id = :messageId
        """
    )
    suspend fun updateMessageContent(
        conversationId: String,
        messageId: String,
        content: String
    ): Int

    // ========================================
    // DELETE SINGLE MESSAGE
    // ========================================

    @Query(
        """
        DELETE FROM messages
        WHERE conversationId = :conversationId
        AND id = :messageId
        """
    )
    suspend fun deleteMessage(
        conversationId: String,
        messageId: String
    ): Int

    // ========================================
    // CLEAR CONVERSATION MESSAGES
    // ========================================

    @Query(
        """
        DELETE FROM messages
        WHERE conversationId = :conversationId
        """
    )
    suspend fun deleteMessages(
        conversationId: String
    ): Int

    // ========================================
    // COUNT CONVERSATION MESSAGES
    // ========================================

    @Query(
        """
        SELECT COUNT(*) FROM messages
        WHERE conversationId = :conversationId
        """
    )
    fun observeMessageCount(
        conversationId: String
    ): Flow<Int>
}
