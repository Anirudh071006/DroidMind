
package com.droidmind.assistant.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

import java.util.UUID

// ============================================
// CONVERSATION DATABASE ENTITY
// ============================================

@Entity(
    tableName = "conversations",

    indices = [
        Index(value = ["updatedAt"])
    ]
)

data class ConversationEntity(

    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),

    val title: String = "New conversation",

    val createdAt: Long = System.currentTimeMillis(),

    val updatedAt: Long = createdAt
)
