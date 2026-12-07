package com.droidmind.assistant.core.voice

import org.junit.Assert.*
import org.junit.Test

class VoiceInputPolicyTest {
    @Test fun defaultOptions() {
        val options = VoiceOptions()
        assertEquals("en-IN", options.locale.toLanguageTag())
        assertEquals(RecognitionMode.SYSTEM_DEFAULT, options.recognitionMode)
    }
    @Test fun hindiAndStrictMode() {
        val options = VoiceOptions("hi-IN", RecognitionMode.ON_DEVICE_ONLY)
        assertEquals("hi", options.locale.language)
        assertEquals(RecognitionMode.ON_DEVICE_ONLY, options.recognitionMode)
    }
    @Test(expected = IllegalArgumentException::class) fun invalidLanguage() { VoiceOptions(" ") }
    @Test(expected = IllegalArgumentException::class) fun invalidRate() { VoiceOptions(speechRate = Float.NaN) }
    @Test(expected = IllegalArgumentException::class) fun invalidPitch() { VoiceOptions(pitch = 3f) }
    @Test fun transcriptSelectsFirstUsableCandidate() {
        assertEquals("Check my battery", VoiceInputPolicy.transcript(listOf(" ", " Check my battery ", "other")))
        assertNull(VoiceInputPolicy.transcript(emptyList()))
        assertNull(VoiceInputPolicy.transcript(listOf("x".repeat(16001))))
    }
    @Test fun spokenTextEnforcesBothLimits() {
        assertEquals("Hello", VoiceInputPolicy.spokenText(" Hello ", 10))
        assertNull(VoiceInputPolicy.spokenText("Hello", 4))
        assertNull(VoiceInputPolicy.spokenText("x".repeat(3001), 4000))
        assertNull(VoiceInputPolicy.spokenText(" ", 4000))
    }
    @Test fun levelIsFiniteAndBounded() {
        assertEquals(-2f, VoiceInputPolicy.level(Float.NaN), 0f)
        assertEquals(12f, VoiceInputPolicy.level(100f), 0f)
        assertEquals(-2f, VoiceInputPolicy.level(-100f), 0f)
        assertEquals(3f, VoiceInputPolicy.level(3f), 0f)
    }
}
