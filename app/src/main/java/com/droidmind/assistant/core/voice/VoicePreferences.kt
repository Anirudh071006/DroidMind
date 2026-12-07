package com.droidmind.assistant.core.voice

/** Requested languages; actual availability depends on installed Android services. */
enum class VoiceLanguage(val tag: String, val label: String) {
    ENGLISH_INDIA("en-IN", "English (India)"),
    ENGLISH_US("en-US", "English (US)"),
    HINDI("hi-IN", "Hindi"),
    PUNJABI("pa-IN", "Punjabi"),
    MARATHI("mr-IN", "Marathi"),
    TAMIL("ta-IN", "Tamil")
}

data class VoicePreferences(
    val inputLanguage: VoiceLanguage = VoiceLanguage.ENGLISH_INDIA,
    val outputLanguage: VoiceLanguage = VoiceLanguage.ENGLISH_INDIA,
    val recognitionMode: RecognitionMode = RecognitionMode.SYSTEM_DEFAULT,
    val speechRate: Float = 1f,
    val pitch: Float = 1f
) {
    init {
        require(speechRate.isFinite() && speechRate in 0.5f..2f)
        require(pitch.isFinite() && pitch in 0.5f..2f)
    }
    fun recognitionOptions() = VoiceOptions(languageTag = inputLanguage.tag, recognitionMode = recognitionMode)
    fun playbackOptions() = VoiceOptions(languageTag = outputLanguage.tag, speechRate = speechRate, pitch = pitch)

    companion object {
        /** Unknown or malformed stored values fail closed, especially recognition mode. */
        fun fromStored(input: String?, output: String?, mode: String?, rate: Float?, pitch: Float?): VoicePreferences {
            fun language(tag: String?): VoiceLanguage = if (tag == null) VoiceLanguage.ENGLISH_INDIA
                else requireNotNull(VoiceLanguage.entries.firstOrNull { it.tag == tag }) { "Unknown voice language" }
            val recognition = if (mode == null) RecognitionMode.SYSTEM_DEFAULT else RecognitionMode.valueOf(mode)
            return VoicePreferences(language(input), language(output), recognition, rate ?: 1f, pitch ?: 1f)
        }
    }
}
