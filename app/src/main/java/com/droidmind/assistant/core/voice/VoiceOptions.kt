package com.droidmind.assistant.core.voice

import java.util.Locale

/** System recognition may send audio to its service. Strict mode never falls back to it. */
enum class RecognitionMode { SYSTEM_DEFAULT, ON_DEVICE_ONLY }

data class VoiceOptions(
    val languageTag: String = "en-IN",
    val recognitionMode: RecognitionMode = RecognitionMode.SYSTEM_DEFAULT,
    val speechRate: Float = 1f,
    val pitch: Float = 1f
) {
    init {
        require(Regex("[A-Za-z]{2,3}(?:-[A-Za-z0-9]{2,8})*").matches(languageTag))
        require(Locale.forLanguageTag(languageTag).language.isNotBlank())
        require(speechRate.isFinite() && speechRate in 0.5f..2f)
        require(pitch.isFinite() && pitch in 0.5f..2f)
    }
    val locale: Locale get() = Locale.forLanguageTag(languageTag)
}

internal object VoiceInputPolicy {
    const val MAX_TRANSCRIPT_LENGTH = 16_000
    const val MAX_SPEECH_LENGTH = 3_000

    fun transcript(candidates: List<String>): String? = candidates
        .asSequence().map { it.trim() }
        .firstOrNull { it.isNotBlank() && it.length <= MAX_TRANSCRIPT_LENGTH }

    fun spokenText(text: String, engineLimit: Int): String? {
        val trimmed = text.trim()
        return trimmed.takeIf { it.isNotBlank() && it.length <= minOf(MAX_SPEECH_LENGTH, engineLimit) }
    }

    fun level(rms: Float): Float = if (rms.isFinite()) rms.coerceIn(-2f, 12f) else -2f
}
