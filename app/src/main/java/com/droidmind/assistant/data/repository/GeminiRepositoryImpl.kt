
package com.droidmind.assistant.data.repository

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content

import com.droidmind.assistant.core.common.AiConfig
import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.MessageRole
import com.droidmind.assistant.domain.repository.AiRepository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiRepositoryImpl @Inject constructor() : AiRepository {

    companion object {

        // Maximum number of previous messages
        // 10 completed user-assistant exchanges
        private const val MAX_HISTORY_MESSAGES = 20
    }

    // ============================================
    // INITIALIZE GEMINI MODEL
    // ============================================

    private val model by lazy {

        Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).generativeModel(

            modelName = AiConfig.MODEL_NAME,

            systemInstruction = content {
                text(AiConfig.SYSTEM_PROMPT)
            }
        )
    }

    // ============================================
    // EXISTING SINGLE RESPONSE API
    // ============================================

    override suspend fun generateResponse(
        prompt: String
    ): String {

        val cleanPrompt = prompt.trim()

        require(cleanPrompt.isNotBlank()) {
            "Prompt cannot be empty."
        }

        val response = model.generateContent(
            cleanPrompt
        )

        return response.text
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException(
                "The AI model did not return a text response."
            )
    }

    // ============================================
    // STREAMING RESPONSE API
    // ============================================

    override fun streamResponse(

        prompt: String,

        history: List<ChatMessage>

    ): Flow<String> = flow {

        val cleanPrompt = prompt.trim()

        require(cleanPrompt.isNotBlank()) {
            "Prompt cannot be empty."
        }

        // Prepare completed conversation turns
        val completedHistory =
            prepareConversationHistory(history)

        // Convert domain messages into Firebase content
        val firebaseHistory = completedHistory.map { message ->

            content(

                role = when (message.role) {

                    MessageRole.USER -> "user"

                    MessageRole.ASSISTANT -> "model"
                }

            ) {

                text(message.content)
            }
        }

        // Create a fresh chat from the supplied history
        val chat = model.startChat(
            history = firebaseHistory
        )

        var receivedText = false

        // Collect incoming Gemini response chunks
        chat.sendMessageStream(cleanPrompt)
            .collect { response ->

                val chunk = response.text

                if (!chunk.isNullOrEmpty()) {

                    if (chunk.isNotBlank()) {
                        receivedText = true
                    }

                    // Emit the exact chunk without trimming
                    emit(chunk)
                }
            }

        // Reject an empty model response
        if (!receivedText) {

            throw IllegalStateException(
                "The AI model did not return a text response."
            )
        }
    }

    // ============================================
    // PREPARE CONVERSATION HISTORY
    // ============================================

    private fun prepareConversationHistory(

        history: List<ChatMessage>

    ): List<ChatMessage> {

        val completedMessages =
            mutableListOf<ChatMessage>()

        var pendingUserMessage: ChatMessage? = null

        for (message in history) {

            if (message.content.isBlank()) {
                continue
            }

            when (message.role) {

                MessageRole.USER -> {

                    pendingUserMessage = message
                }

                MessageRole.ASSISTANT -> {

                    val userMessage =
                        pendingUserMessage ?: continue

                    completedMessages.add(userMessage)

                    completedMessages.add(message)

                    pendingUserMessage = null
                }
            }
        }

        // Keep only the most recent completed turns
        return completedMessages.takeLast(
            MAX_HISTORY_MESSAGES
        )
    }
}
