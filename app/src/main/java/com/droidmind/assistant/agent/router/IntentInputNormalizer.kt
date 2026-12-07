
package com.droidmind.assistant.agent.router

import java.util.Locale
import javax.inject.Inject

/**
 * Contains separate representations of user input.
 *
 * original: Exact user input.
 * commandText: Case-preserving command without leading
 * polite prefixes.
 * matchingText: Normalized text for pattern matching only.
 */
data class NormalizedIntentInput(

    val original: String,

    val commandText: String,

    val matchingText: String

)

/**
 * Prepares user input for deterministic intent recognition.
 *
 * Does not classify, authorize or execute Android actions.
 */
class IntentInputNormalizer @Inject constructor() {

    // ========================================
    // NORMALIZE USER INPUT
    // ========================================

    fun normalize(
        prompt: String
    ): NormalizedIntentInput? {

        // Reject invalid or excessively large input.

        if (
            prompt.isBlank() ||
            prompt.length > MAX_INPUT_LENGTH
        ) {

            return null
        }

        // Reject unexpected control characters.
        // Ordinary tabs and line breaks are permitted.

        val hasInvalidCharacters = prompt.any { character ->

            Character.isISOControl(character) &&
                    character != '\n' &&
                    character != '\r' &&
                    character != '\t'
        }

        if (hasInvalidCharacters) {

            return null
        }

        // Preserve case and internal whitespace.

        val trimmed = prompt.trim()

        // Remove leading polite expressions.

        val commandText =
            removePolitePrefixes(trimmed)

        // Prepare a separate representation for matching.
        // Never use lowercased text as a search query
        // or as a user-supplied alarm label.

        val matchingText = commandText

            .replace('\u2019', '\'')

            .replace(
                WHITESPACE_PATTERN,
                " "
            )

            .lowercase(Locale.ROOT)

            .replace(
                TRAILING_PUNCTUATION_PATTERN,
                ""
            )

            .trim()

        if (matchingText.isBlank()) {

            return null
        }

        return NormalizedIntentInput(

            original = prompt,

            commandText = commandText,

            matchingText = matchingText
        )
    }

    // ========================================
    // REMOVE POLITE PREFIXES
    // ========================================

    private fun removePolitePrefixes(
        text: String
    ): String {

        var result = text

        // Support combinations such as:
        // "Could you please open YouTube?"

        repeat(MAX_POLITE_PREFIXES) {

            val updated = POLITE_PREFIX_PATTERN

                .replaceFirst(result, "")

                .trimStart()

            if (updated == result) {

                return result
            }

            result = updated
        }

        return result
    }

    // ========================================
    // CONFIGURATION
    // ========================================

    private companion object {

        const val MAX_INPUT_LENGTH = 16_000

        const val MAX_POLITE_PREFIXES = 3

        val WHITESPACE_PATTERN =
            Regex("[\\s\\p{Z}]+")

        val TRAILING_PUNCTUATION_PATTERN =
            Regex("[.!?]+$")

        val POLITE_PREFIX_PATTERN = Regex(

            "^(?:(?:please|kindly)|" +
                    "(?:can|could|would|will)" +
                    "[\\s\\p{Z}]+you)" +
                    "[\\s\\p{Z}]+",

            RegexOption.IGNORE_CASE
        )
    }
}
