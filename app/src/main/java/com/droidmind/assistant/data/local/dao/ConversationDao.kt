
package com.droidmind.assistant.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

import com.droidmind.assistant.data.local.entity.ConversationEntity

import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {

    // ========================================
    // CREATE CONVERSATION
    // ========================================

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertConversation(
        conversation: ConversationEntity
    )

    // ========================================
    // OBSERVE ALL CONVERSATIONS
    // ========================================

    @Query(
        """
        SELECT * FROM conversations
        ORDER BY updatedAt DESC, createdAt DESC, id ASC
        """
    )
    fun observeAllConversations():
            Flow<List<ConversationEntity>>

    // ========================================
    // GET CONVERSATION BY ID
    // ========================================

    @Query(
        """
        SELECT * FROM conversations
        WHERE id = :conversationId
        LIMIT 1
        """
    )
    suspend fun getConversationById(
        conversationId: String
    ): ConversationEntity?

    // ========================================
    // OBSERVE SINGLE CONVERSATION
    // ========================================

    @Query(
        """
        SELECT * FROM conversations
        WHERE id = :conversationId
        LIMIT 1
        """
    )
    fun observeConversation(
        conversationId: String
    ): Flow<ConversationEntity?>

    // ========================================
    // SEARCH CONVERSATIONS
    // ========================================

    @Query(
        """
        SELECT * FROM conversations
        WHERE INSTR(LOWER(title), LOWER(:query)) > 0
        OR EXISTS (
            SELECT 1 FROM messages
            WHERE messages.conversationId =
                conversations.id
            AND INSTR(
                LOWER(messages.content),
                LOWER(:query)
            ) > 0
        )
        ORDER BY updatedAt DESC, createdAt DESC, id ASC
        """
    )
    fun searchConversations(
        query: String
    ): Flow<List<ConversationEntity>>

    // ========================================
    // RENAME CONVERSATION
    // ========================================

    @Query(
        """
        UPDATE conversations
        SET title = :title,
            updatedAt = :updatedAt
        WHERE id = :conversationId
        """
    )
    suspend fun renameConversation(
        conversationId: String,
        title: String,
        updatedAt: Long
    ): Int

    // ========================================
    // UPDATE LAST ACTIVITY
    // ========================================

    @Query(
        """
        UPDATE conversations
        SET updatedAt = :updatedAt
        WHERE id = :conversationId
        """
    )
    suspend fun updateConversationTimestamp(
        conversationId: String,
        updatedAt: Long
    ): Int

    // ========================================
    // DELETE CONVERSATION
    // ========================================

    @Query(
        """
        DELETE FROM conversations
        WHERE id = :conversationId
        """
    )
    suspend fun deleteConversation(
        conversationId: String
    ): Int

    // ========================================
    // DELETE ALL CONVERSATIONS
    // ========================================

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations(): Int

    // ========================================
    // COUNT CONVERSATIONS
    // ========================================

    @Query("SELECT COUNT(*) FROM conversations")
    fun observeConversationCount(): Flow<Int>
}
