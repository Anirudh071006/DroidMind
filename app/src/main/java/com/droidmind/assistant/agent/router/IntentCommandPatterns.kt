
package com.droidmind.assistant.agent.router

/**
 * Signals used by the future hybrid intent router.
 *
 * These are conservative heuristics, not proof
 * of user authorization or semantic intent.
 */
data class IntentCommandSignals(

    val hasNegation: Boolean,

    val isEducationalOrHypothetical: Boolean,

    val hasQuotedContent: Boolean,

    val hasMultipleActions: Boolean,

    val looksLikeActionRequest: Boolean

) {

    /**
     * Whether the input is suitable for attempting
     * a deterministic single-command match.
     *
     * The actual router must still perform a full
     * pattern match and validate all arguments.
     */
    val allowsSingleCommandMatching: Boolean
        get() = looksLikeActionRequest &&
                !hasNegation &&
                !isEducationalOrHypothetical &&
                !hasQuotedContent &&
                !hasMultipleActions
}

/**
 * Reusable local command-recognition patterns.
 *
 * Does not execute tools or make network requests.
 */
object IntentCommandPatterns {

    // ========================================
    // NEGATION DETECTION
    // ========================================

    private val NEGATION_PATTERN = Regex(

        "\\b(?:" +
                "not|never|no|" +
                "don't|dont|" +
                "cannot|can't|cant|" +
                "won't|wont|" +
                "shouldn't|shouldnt|" +
                "mustn't|mustnt|" +
                "wouldn't|wouldnt" +
                ")\\b"
    )

    // ========================================
    // EDUCATIONAL / HYPOTHETICAL REQUESTS
    // ========================================

    private val EDUCATIONAL_PREFIX_PATTERN = Regex(

        "^(?:" +

                "explain\\b|" +

                "describe\\b|" +

                "define\\b|" +

                "teach\\b|" +

                "discuss\\b|" +

                "show me how\\b|" +

                "tell me how\\b|" +

                "how\\b|" +

                "what does\\b|" +

                "what happens\\b|" +

                "why\\b|" +

                "suppose\\b|" +

                "imagine\\b|" +

                "if\\b" +

                ")"
    )

    private val PROGRAMMING_CONTEXT_PATTERN = Regex(

        "\\b(?:" +

                "in kotlin|" +

                "in java|" +

                "in python|" +

                "in android studio|" +

                "programmatically|" +

                "source code|" +

                "sample code|" +

                "code example|" +

                "write (?:a )?(?:program|function|code)" +

                ")\\b"
    )

    // ========================================
    // QUOTED CONTENT DETECTION
    // ========================================

    // Detect quotation marks without treating
    // contractions such as "don't" as quotes.

    private val QUOTED_CONTENT_PATTERN = Regex(

        "[\"`\u201C\u201D\u2018]" +

                "|(?:^|\\s)'"
    )

    // ========================================
    // MULTIPLE ACTION DETECTION
    // ========================================

    private val ACTION_VERBS =

        "open|launch|start|set|create|" +

                "check|calculate|search|" +

                "show|tell|find|enable|disable|" +

                "turn|close|stop|send|call"

    private val MULTIPLE_ACTION_PATTERN = Regex(

        "(?:\\b(?:and\\s+(?:then\\s+)?|then\\s+|" +

                "also\\s+)|[,&]\\s*)" +

                "(?:" + ACTION_VERBS + ")\\b"
    )

    // ========================================
    // DIRECT COMMAND DETECTION
    // ========================================

    private val ACTION_PREFIX_PATTERN = Regex(

        "^(?:" + ACTION_VERBS + ")\\b"
    )

    // Device-related questions which can be
    // processed by local read-only tools.

    private val DEVICE_QUESTION_PATTERN = Regex(

        "^(?:" +

                "what(?:'s| is)\\s+" +

                "(?:(?:my|the)\\s+)?" +

                "(?:current\\s+)?" +

                "(?:battery|time|date|day)\\b|" +

                "what time\\b|" +

                "what day\\b|" +

                "how much battery\\b|" +

                "how much charge\\b" +

                ")"
    )

    private val MATH_EXPRESSION_PATTERN = Regex(

        "^[+-]?\\d+(?:\\.\\d+)?" +

                "\\s*[+\\-*/×÷%]\\s*" +

                "[+-]?\\d+(?:\\.\\d+)?$"
    )

    // ========================================
    // INSPECT NORMALIZED INPUT
    // ========================================

    fun inspect(
        input: NormalizedIntentInput
    ): IntentCommandSignals {

        val text = input.matchingText

        // Identify supported device-style questions
        // before generic "how" question detection.

        val isDeviceQuestion =
            DEVICE_QUESTION_PATTERN.containsMatchIn(text)

        val educationalOrHypothetical =

            (
                    !isDeviceQuestion &&
                            EDUCATIONAL_PREFIX_PATTERN
                                .containsMatchIn(text)
                    ) ||

                    PROGRAMMING_CONTEXT_PATTERN
                        .containsMatchIn(text)

        val multipleActions =

            MULTIPLE_ACTION_PATTERN
                .containsMatchIn(text) ||

                    input.commandText.contains(';') ||

                    input.commandText.contains('\n') ||

                    input.commandText.contains('\r')

        val looksLikeAction =

            ACTION_PREFIX_PATTERN
                .containsMatchIn(text) ||

                    isDeviceQuestion ||

                    MATH_EXPRESSION_PATTERN.matches(text)

        return IntentCommandSignals(

            hasNegation =

                NEGATION_PATTERN
                    .containsMatchIn(text),

            isEducationalOrHypothetical =

                educationalOrHypothetical,

            hasQuotedContent =

                QUOTED_CONTENT_PATTERN
                    .containsMatchIn(input.commandText),

            hasMultipleActions =

                multipleActions,

            looksLikeActionRequest =

                looksLikeAction
        )
    }
}
