
package com.droidmind.assistant.agent.router

import org.junit.Assert.*
import org.junit.Test

class IntentInputNormalizerTest {

    private val normalizer =
        IntentInputNormalizer()

    // ========================================
    // HELPER FUNCTIONS
    // ========================================

    private fun normalize(
        prompt: String
    ): NormalizedIntentInput {

        return normalizer.normalize(prompt)

            ?: throw AssertionError(
                "Expected valid normalized input."
            )
    }

    private fun inspect(
        prompt: String
    ): IntentCommandSignals {

        return IntentCommandPatterns.inspect(

            normalize(prompt)
        )
    }

    // ========================================
    // TC01: CASE NORMALIZATION
    // ========================================

    @Test
    fun uppercaseInput_isNormalized() {

        val result =
            normalize("OPEN YOUTUBE")

        assertEquals(

            "open youtube",

            result.matchingText
        )
    }

    // ========================================
    // TC02: WHITESPACE NORMALIZATION
    // ========================================

    @Test
    fun extraWhitespace_isNormalized() {

        val result =
            normalize("   Open    YouTube   ")

        assertEquals(

            "open youtube",

            result.matchingText
        )
    }

    // ========================================
    // TC03: TRAILING PUNCTUATION
    // ========================================

    @Test
    fun trailingPunctuation_isRemovedForMatching() {

        listOf(

            "Open YouTube!",

            "Open YouTube!!!",

            "Open YouTube?",

            "Open YouTube."

        ).forEach { prompt ->

            assertEquals(

                "open youtube",

                normalize(prompt).matchingText
            )
        }
    }

    // ========================================
    // TC04: POLITE COMMAND PREFIXES
    // ========================================

    @Test
    fun politePrefixes_areRemoved() {

        val prompts = listOf(

            "Please open YouTube",

            "Kindly open YouTube",

            "Can you open YouTube?",

            "Could you open YouTube?",

            "Would you open YouTube?",

            "Will you open YouTube?",

            "Could you please open YouTube?"
        )

        prompts.forEach { prompt ->

            assertEquals(

                "open youtube",

                normalize(prompt).matchingText
            )
        }
    }

    // ========================================
    // TC05: ORIGINAL INPUT PRESERVATION
    // ========================================

    @Test
    fun originalInput_isPreservedExactly() {

        val original =
            "   Please Open YouTube!!!   "

        val result =
            normalize(original)

        assertEquals(

            original,

            result.original
        )
    }

    // ========================================
    // TC06: CASE-SENSITIVE PAYLOAD
    // ========================================

    @Test
    fun commandText_preservesPayloadCase() {

        val result = normalize(

            "Please search Google for Kotlin Flow?"
        )

        assertEquals(

            "search Google for Kotlin Flow?",

            result.commandText
        )

        assertEquals(

            "search google for kotlin flow",

            result.matchingText
        )
    }

    // ========================================
    // TC07: DECIMAL VALUES
    // ========================================

    @Test
    fun decimalNumbers_arePreserved() {

        val result = normalize(

            "Calculate 12.5 multiplied by 2.4"
        )

        assertEquals(

            "calculate 12.5 multiplied by 2.4",

            result.matchingText
        )
    }

    // ========================================
    // TC08: INVALID INPUT
    // ========================================

    @Test
    fun invalidInputs_areRejected() {

        val invalidInputs = listOf(

            "",

            "   ",

            "\n\t",

            "!!!",

            "A".repeat(16001),

            "Open\u0000YouTube"
        )

        invalidInputs.forEach { prompt ->

            assertNull(
                normalizer.normalize(prompt)
            )
        }
    }

    // ========================================
    // TC09: NEGATED COMMANDS
    // ========================================

    @Test
    fun negatedCommands_areNotEligible() {

        val prompts = listOf(

            "Don't open YouTube",

            "Don’t open YouTube",

            "Do not open YouTube",

            "Never open YouTube",

            "Please don't set an alarm",

            "Can you not open YouTube?"
        )

        prompts.forEach { prompt ->

            val signals =
                inspect(prompt)

            assertTrue(
                signals.hasNegation
            )

            assertFalse(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC10: EDUCATIONAL REQUESTS
    // ========================================

    @Test
    fun educationalRequests_areNotEligible() {

        val prompts = listOf(

            "How do I set an alarm in Kotlin?",

            "Explain how to open YouTube",

            "Teach me how to set a timer",

            "Show me how to launch an app",

            "Open YouTube programmatically"
        )

        prompts.forEach { prompt ->

            val signals =
                inspect(prompt)

            assertTrue(
                signals.isEducationalOrHypothetical
            )

            assertFalse(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC11: HYPOTHETICAL REQUESTS
    // ========================================

    @Test
    fun hypotheticalRequests_areNotEligible() {

        val prompts = listOf(

            "Suppose I set an alarm",

            "Imagine opening YouTube",

            "What happens if I set a timer?",

            "If I open YouTube"
        )

        prompts.forEach { prompt ->

            val signals =
                inspect(prompt)

            assertTrue(
                signals.isEducationalOrHypothetical
            )

            assertFalse(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC12: QUOTED COMMANDS
    // ========================================

    @Test
    fun quotedCommands_areNotEligible() {

        val prompts = listOf(

            "\"Open YouTube\"",

            "'Set an alarm'",

            "`Open YouTube`",

            "Explain \"open YouTube\"",

            "Set a timer labelled \"Study\""
        )

        prompts.forEach { prompt ->

            val signals =
                inspect(prompt)

            assertTrue(
                signals.hasQuotedContent
            )

            assertFalse(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC13: MULTIPLE ACTIONS
    // ========================================

    @Test
    fun multipleActions_areNotEligible() {

        val prompts = listOf(

            "Open YouTube and set a timer",

            "Check my battery then open settings",

            "Open YouTube; set an alarm",

            "Open YouTube\nSet an alarm",

            "Check battery, open YouTube",

            "Open YouTube and then set a timer"
        )

        prompts.forEach { prompt ->

            val signals =
                inspect(prompt)

            assertTrue(
                signals.hasMultipleActions
            )

            assertFalse(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC14: DIRECT COMMANDS
    // ========================================

    @Test
    fun directCommands_areEligibleForMatching() {

        val prompts = listOf(

            "Open YouTube",

            "Please open Wi-Fi settings",

            "Set an alarm for 7 AM",

            "Set a timer for 10 minutes",

            "Check my battery",

            "Calculate 125 multiplied by 8",

            "Search Google for Kotlin tutorials"
        )

        prompts.forEach { prompt ->

            val signals =
                inspect(prompt)

            assertTrue(
                "Expected action signal for: $prompt",
                signals.looksLikeActionRequest
            )

            assertTrue(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC15: DEVICE QUESTIONS
    // ========================================

    @Test
    fun deviceQuestions_areEligibleForMatching() {

        val prompts = listOf(

            "What is my battery percentage?",

            "What's my battery level?",

            "What is the current time?",

            "What time is it?",

            "What day is it?",

            "How much battery is left?"
        )

        prompts.forEach { prompt ->

            val signals =
                inspect(prompt)

            assertTrue(
                signals.looksLikeActionRequest
            )

            assertFalse(
                signals.isEducationalOrHypothetical
            )

            assertTrue(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC16: SIMPLE MATHEMATICAL EXPRESSIONS
    // ========================================

    @Test
    fun mathExpressions_areEligibleForMatching() {

        val expressions = listOf(

            "125 * 8",

            "125 × 8",

            "10 + 20",

            "12.5 / 2",

            "100 - 25",

            "10 % 3"
        )

        expressions.forEach { expression ->

            val signals =
                inspect(expression)

            assertTrue(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC17: NORMAL CONVERSATION
    // ========================================

    @Test
    fun normalConversation_isNotDirectCommand() {

        val prompts = listOf(

            "Hello",

            "Good morning",

            "What is Kotlin?",

            "Thank you",

            "Explain Kotlin coroutines"
        )

        prompts.forEach { prompt ->

            val signals =
                inspect(prompt)

            assertFalse(
                signals.allowsSingleCommandMatching
            )
        }
    }

    // ========================================
    // TC18: CONTRACTIONS ARE NOT QUOTED CONTENT
    // ========================================

    @Test
    fun contractions_areNotMistakenForQuotes() {

        val signals = inspect(

            "What's my battery percentage?"
        )

        assertFalse(
            signals.hasQuotedContent
        )

        assertTrue(
            signals.allowsSingleCommandMatching
        )
    }
}
