package com.droidmind.assistant.presentation.assistant.voice

internal object VoiceInteractionPolicy {
    const val MAX_DRAFT_LENGTH = 16_000
    const val MAX_PLAYBACK_LENGTH = 3_000

    // Keep an existing draft intact. Never silently truncate dictated words.
    fun appendTranscript(draft: String, transcript: String): String? {
        val spoken = transcript.trim()
        if (spoken.isBlank()) return null
        val separator = if (draft.isEmpty() || draft.last().isWhitespace()) "" else " "
        if (draft.length.toLong() + separator.length + spoken.length > MAX_DRAFT_LENGTH) return null
        return draft + separator + spoken
    }

    fun playbackText(text: String): String? = text.trim().takeIf {
        it.isNotBlank() && it.length <= MAX_PLAYBACK_LENGTH
    }

    fun canInteract(foreground: Boolean, busy: Boolean, overlayOpen: Boolean): Boolean =
        foreground && !busy && !overlayOpen
}
