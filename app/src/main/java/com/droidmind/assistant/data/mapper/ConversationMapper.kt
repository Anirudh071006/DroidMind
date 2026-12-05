
package com.droidmind.assistant.data.mapper

import com.droidmind.assistant.data.local.entity.ConversationEntity
import com.droidmind.assistant.data.local.entity.MessageEntity

import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.Conversation
import com.droidmind.assistant.domain.model.MessageRole

// ============================================
// CONVERSATION ENTITY TO DOMAIN
// ============================================

fun ConversationEntity.toDomain(): Conversation {

    return Conversation(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

// ============================================
// CONVERSATION DOMAIN TO ENTITY
// ============================================

fun Conversation.toEntity(): ConversationEntity {

    return ConversationEntity(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

// ============================================
// MESSAGE ENTITY TO DOMAIN
// ============================================

fun MessageEntity.toDomain(): ChatMessage {

    return ChatMessage(
        id = id,
        content = content,
        role = MessageRole.valueOf(role),
        timestamp = timestamp
    )
}

// ============================================
// MESSAGE DOMAIN TO ENTITY
// ============================================

fun ChatMessage.toEntity(
    conversationId: String,
    position: Long
): MessageEntity {

    return MessageEntity(
        id = id,
        conversationId = conversationId,
        content = content,
        role = role.name,
        timestamp = timestamp,
        position = position
    )
}
