package com.droidmind.assistant.domain.model

import java.util.UUID

enum class MessageRole {
    USER,
    ASSISTANT
}

data class ChatMessage(

    val id: String = UUID.randomUUID().toString(),

    val content: String,

    val role: MessageRole,

    val timestamp: Long = System.currentTimeMillis()
)
