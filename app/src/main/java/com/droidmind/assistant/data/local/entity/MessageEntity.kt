
package com.droidmind.assistant.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// ============================================
// MESSAGE DATABASE ENTITY
// ============================================

@Entity(

    tableName = "messages",

    foreignKeys = [

        ForeignKey(

            entity = ConversationEntity::class,

            parentColumns = ["id"],

            childColumns = ["conversationId"],

            onDelete = ForeignKey.CASCADE
        )
    ],

    indices = [

        Index(
            value = [
                "conversationId",
                "position"
            ],

            unique = true
        )
    ]
)

data class MessageEntity(

    @PrimaryKey
    val id: String,

    val conversationId: String,

    val content: String,

    val role: String,

    val timestamp: Long,

    val position: Long
)
