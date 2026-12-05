
package com.droidmind.assistant.data.repository

import android.content.Context

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry

import com.droidmind.assistant.data.local.database.DroidMindDatabase
import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.MessageRole

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList

@RunWith(AndroidJUnit4::class)
class ConversationRepositoryTest {

    private lateinit var database: DroidMindDatabase

    private lateinit var repository: ConversationRepositoryImpl

    // ========================================
    // SETUP TEMPORARY DATABASE
    // ========================================

    @Before
    fun setup() {

        val context: Context =
            InstrumentationRegistry
                .getInstrumentation()
                .targetContext

        database = Room.inMemoryDatabaseBuilder(
            context,
            DroidMindDatabase::class.java
        ).build()

        repository = ConversationRepositoryImpl(
            database = database,
            conversationDao = database.conversationDao(),
            messageDao = database.messageDao()
        )
    }

    // ========================================
    // CLOSE DATABASE AFTER EACH TEST
    // ========================================

    @After
    fun tearDown() {

        database.close()
    }

    // ========================================
    // HELPER FUNCTIONS
    // ========================================

    private fun userMessage(
        content: String
    ): ChatMessage {

        return ChatMessage(
            content = content,
            role = MessageRole.USER
        )
    }

    private fun assistantMessage(
        content: String
    ): ChatMessage {

        return ChatMessage(
            content = content,
            role = MessageRole.ASSISTANT
        )
    }

    // ========================================
    // TC01: CONVERSATION CREATION
    // ========================================

    @Test
    fun createConversation_savesFirstMessage() = runBlocking {

        val prompt = userMessage(
            "Explain Kotlin coroutines"
        )

        val conversation =
            repository.createConversation(prompt)

        val savedConversation =
            repository.getConversation(conversation.id)

        val messages =
            repository.getMessages(conversation.id)

        assertNotNull(savedConversation)

        assertEquals(
            "Explain Kotlin coroutines",
            savedConversation?.title
        )

        assertEquals(1, messages.size)

        assertEquals(prompt, messages.first())

        assertEquals(
            1,
            repository.observeConversationCount().first()
        )
    }

    // ========================================
    // TC02: MESSAGE ORDERING
    // ========================================

    @Test
    fun appendMessages_preservesCorrectOrder() = runBlocking {

        val firstPrompt =
            userMessage("What is Kotlin?")

        val conversation =
            repository.createConversation(firstPrompt)

        val firstResponse =
            assistantMessage("Kotlin is a programming language.")

        val secondPrompt =
            userMessage("Explain coroutines.")

        val secondResponse =
            assistantMessage("Coroutines simplify asynchronous tasks.")

        repository.appendMessage(
            conversation.id,
            firstResponse
        )

        repository.appendMessage(
            conversation.id,
            secondPrompt
        )

        repository.appendMessage(
            conversation.id,
            secondResponse
        )

        val messages =
            repository.getMessages(conversation.id)

        assertEquals(
            listOf(
                firstPrompt,
                firstResponse,
                secondPrompt,
                secondResponse
            ),
            messages
        )

        val entities =
            database.messageDao()
                .getMessages(conversation.id)

        assertEquals(
            listOf(0L, 1L, 2L, 3L),
            entities.map { it.position }
        )
    }

    // ========================================
    // TC03: DUPLICATE MESSAGE PREVENTION
    // ========================================

    @Test
    fun appendSameMessage_doesNotCreateDuplicate() = runBlocking {

        val conversation =
            repository.createConversation(
                userMessage("What is MVVM?")
            )

        val response =
            assistantMessage("Model View ViewModel")

        repository.appendMessage(
            conversation.id,
            response
        )

        repository.appendMessage(
            conversation.id,
            response
        )

        val messages =
            repository.getMessages(conversation.id)

        assertEquals(2, messages.size)

        assertEquals(
            1,
            messages.count {
                it.id == response.id
            }
        )
    }

    // ========================================
    // TC04: CONVERSATION SEARCH
    // ========================================

    @Test
    fun searchConversations_matchesTitleAndContent() = runBlocking {

        val kotlinConversation =
            repository.createConversation(
                userMessage("Kotlin interview preparation")
            )

        val architectureConversation =
            repository.createConversation(
                userMessage("Android architecture")
            )

        repository.appendMessage(
            architectureConversation.id,
            assistantMessage(
                "Hilt provides dependency injection."
            )
        )

        // Search by conversation title

        val titleResults =
            repository.searchConversations("KOTLIN")
                .first()

        assertEquals(1, titleResults.size)

        assertEquals(
            kotlinConversation.id,
            titleResults.first().id
        )

        // Search by message content

        val contentResults =
            repository.searchConversations("Hilt")
                .first()

        assertEquals(1, contentResults.size)

        assertEquals(
            architectureConversation.id,
            contentResults.first().id
        )

        // Search for unavailable text

        val emptyResults =
            repository.searchConversations("Unavailable123")
                .first()

        assertTrue(emptyResults.isEmpty())
    }

    // ========================================
    // TC05: CONVERSATION RENAMING
    // ========================================

    @Test
    fun renameConversation_updatesSavedTitle() = runBlocking {

        val conversation =
            repository.createConversation(
                userMessage("Explain Android")
            )

        val renamed =
            repository.renameConversation(
                conversationId = conversation.id,
                title = "Android Interview Notes"
            )

        val updatedConversation =
            repository.getConversation(conversation.id)

        assertTrue(renamed)

        assertEquals(
            "Android Interview Notes",
            updatedConversation?.title
        )
    }

    // ========================================
    // TC06: CASCADE DELETION
    // ========================================

    @Test
    fun deleteConversation_removesOnlyAssociatedMessages() = runBlocking {

        val firstConversation =
            repository.createConversation(
                userMessage("Explain Kotlin")
            )

        val secondConversation =
            repository.createConversation(
                userMessage("Explain Java")
            )

        repository.appendMessage(
            firstConversation.id,
            assistantMessage("Kotlin supports coroutines.")
        )

        repository.appendMessage(
            secondConversation.id,
            assistantMessage("Java supports object-oriented programming.")
        )

        val deleted =
            repository.deleteConversation(
                firstConversation.id
            )

        assertTrue(deleted)

        assertNull(
            repository.getConversation(
                firstConversation.id
            )
        )

        assertTrue(
            repository.getMessages(
                firstConversation.id
            ).isEmpty()
        )

        // Other conversation must remain unaffected

        assertNotNull(
            repository.getConversation(
                secondConversation.id
            )
        )

        assertEquals(
            2,
            repository.getMessages(
                secondConversation.id
            ).size
        )
    }

    // ========================================
    // TC07: REGENERATE RESPONSE
    // ========================================

    @Test
    fun replaceLastResponse_preservesMessagePosition() = runBlocking {

        val prompt =
            userMessage("What is Room Database?")

        val conversation =
            repository.createConversation(prompt)

        val oldResponse =
            assistantMessage("Original response")

        repository.appendMessage(
            conversation.id,
            oldResponse
        )

        val replacement =
            assistantMessage("Improved Room Database explanation")

        repository.replaceLastResponse(
            conversationId = conversation.id,
            expectedMessageId = oldResponse.id,
            replacement = replacement
        )

        val messages =
            repository.getMessages(conversation.id)

        assertEquals(2, messages.size)

        assertEquals(prompt, messages[0])

        assertEquals(replacement, messages[1])

        val lastEntity =
            database.messageDao()
                .getLastMessage(conversation.id)

        assertEquals(1L, lastEntity?.position)
    }

    // ========================================
    // TC08: TRANSACTION ROLLBACK
    // ========================================

    @Test
    fun failedReplacement_preservesOriginalResponse() = runBlocking {

        val prompt =
            userMessage("Explain transactions")

        val conversation =
            repository.createConversation(prompt)

        val oldResponse =
            assistantMessage("Original saved answer")

        repository.appendMessage(
            conversation.id,
            oldResponse
        )

        // Deliberately reuse the user's primary key.
        // This should cause a database constraint failure.

        val invalidReplacement = ChatMessage(
            id = prompt.id,
            content = "Invalid replacement",
            role = MessageRole.ASSISTANT
        )

        val result = runCatching {

            repository.replaceLastResponse(
                conversationId = conversation.id,
                expectedMessageId = oldResponse.id,
                replacement = invalidReplacement
            )
        }

        assertFalse(result.isSuccess)

        val messages =
            repository.getMessages(conversation.id)

        // Failed transaction must preserve old data

        assertEquals(
            listOf(prompt, oldResponse),
            messages
        )
    }

    // ========================================
    // TC09: CLEAR ALL CONVERSATION HISTORY
    // ========================================

    @Test
    fun clearAllHistory_removesConversationsAndMessages() = runBlocking {

        val firstConversation =
            repository.createConversation(
                userMessage("Explain Kotlin")
            )

        val secondConversation =
            repository.createConversation(
                userMessage("Explain Android")
            )

        repository.appendMessage(
            firstConversation.id,
            assistantMessage("Kotlin supports coroutines.")
        )

        repository.appendMessage(
            secondConversation.id,
            assistantMessage("Android is a mobile platform.")
        )

        val deletedCount =
            repository.deleteAllConversations()

        assertEquals(2, deletedCount)

        assertTrue(
            repository.observeConversations()
                .first()
                .isEmpty()
        )

        assertEquals(
            0,
            repository.observeConversationCount().first()
        )

        assertTrue(
            repository.getMessages(
                firstConversation.id
            ).isEmpty()
        )

        assertTrue(
            repository.getMessages(
                secondConversation.id
            ).isEmpty()
        )
    }

    // ========================================
    // TC10: REACTIVE SEARCH UPDATES
    // ========================================

    @Test
    fun searchResults_updateWhenMessageIsInserted() = runBlocking {

        val conversation =
            repository.createConversation(
                userMessage("Android architecture")
            )

        withTimeout(10_000L) {

            val initialResultReceived =
                CompletableDeferred<Unit>()

            val results = async {

                repository
                    .searchConversations("Hilt")
                    .onEach { conversations ->

                        if (conversations.isEmpty()) {
                            initialResultReceived.complete(Unit)
                        }
                    }
                    .take(2)
                    .toList()
            }

            // Wait until the initial search result
            // has been observed.

            initialResultReceived.await()

            repository.appendMessage(
                conversation.id,
                assistantMessage(
                    "Hilt provides dependency injection."
                )
            )

            val emissions = results.await()

            assertTrue(
                emissions[0].isEmpty()
            )

            assertEquals(
                1,
                emissions[1].size
            )

            assertEquals(
                conversation.id,
                emissions[1].first().id
            )
        }
    }

    // ========================================
    // TC11: INVALID TITLE VALIDATION
    // ========================================

    @Test
    fun invalidRename_preservesOriginalTitle() = runBlocking {

        val conversation =
            repository.createConversation(
                userMessage("Original conversation")
            )

        val invalidTitles = listOf(
            "",
            "   ",
            "A".repeat(101)
        )

        invalidTitles.forEach { invalidTitle ->

            val result = runCatching {

                repository.renameConversation(
                    conversationId = conversation.id,
                    title = invalidTitle
                )
            }

            assertTrue(
                result.exceptionOrNull()
                        is IllegalArgumentException
            )
        }

        val savedConversation =
            repository.getConversation(
                conversation.id
            )

        assertEquals(
            conversation.title,
            savedConversation?.title
        )
    }

    // ========================================
    // TC12: STALE RESPONSE PROTECTION
    // ========================================

    @Test
    fun staleResponseReplacement_preservesLatestAnswer() = runBlocking {

        val prompt =
            userMessage("Explain MVVM")

        val conversation =
            repository.createConversation(prompt)

        val originalResponse =
            assistantMessage("Original MVVM explanation")

        repository.appendMessage(
            conversation.id,
            originalResponse
        )

        val updatedResponse =
            assistantMessage("Updated MVVM explanation")

        repository.replaceLastResponse(
            conversationId = conversation.id,
            expectedMessageId = originalResponse.id,
            replacement = updatedResponse
        )

        // Attempt replacement using an outdated ID.

        val staleResult = runCatching {

            repository.replaceLastResponse(
                conversationId = conversation.id,
                expectedMessageId = originalResponse.id,
                replacement = assistantMessage(
                    "Outdated response"
                )
            )
        }

        assertTrue(
            staleResult.exceptionOrNull()
                    is IllegalStateException
        )

        val savedMessages =
            repository.getMessages(
                conversation.id
            )

        assertEquals(
            listOf(prompt, updatedResponse),
            savedMessages
        )
    }

}
