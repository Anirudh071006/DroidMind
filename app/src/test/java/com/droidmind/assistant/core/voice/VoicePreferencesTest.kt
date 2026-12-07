package com.droidmind.assistant.core.voice

import org.junit.Assert.*
import org.junit.Test

class VoicePreferencesTest {
    @Test fun defaultsMatchPreviousVoiceEngine() {
        assertEquals(VoiceOptions(), VoicePreferences().recognitionOptions())
        assertEquals(VoiceOptions(), VoicePreferences().playbackOptions())
    }
    @Test fun allLanguageTagsAreUniqueAndValid() {
        assertEquals(6, VoiceLanguage.entries.map { it.tag }.toSet().size)
        VoiceLanguage.entries.forEach { assertTrue(VoiceOptions(languageTag = it.tag).locale.language.isNotBlank()) }
    }
    @Test fun independentInputOutputLanguages() {
        val p = VoicePreferences(inputLanguage = VoiceLanguage.HINDI, outputLanguage = VoiceLanguage.ENGLISH_US)
        assertEquals("hi-IN", p.recognitionOptions().languageTag)
        assertEquals("en-US", p.playbackOptions().languageTag)
    }
    @Test fun strictModePreserved() {
        val p = VoicePreferences.fromStored("hi-IN", "ta-IN", "ON_DEVICE_ONLY", 1.25f, .75f)
        assertEquals(RecognitionMode.ON_DEVICE_ONLY, p.recognitionOptions().recognitionMode)
        assertEquals("ta-IN", p.playbackOptions().languageTag)
        assertEquals(1.25f, p.playbackOptions().speechRate, 0f)
        assertEquals(.75f, p.playbackOptions().pitch, 0f)
    }
    @Test fun missingStoredValuesUseDefaults() {
        assertEquals(VoicePreferences(), VoicePreferences.fromStored(null, null, null, null, null))
    }
    @Test(expected = IllegalArgumentException::class) fun unknownModeFailsClosed() {
        VoicePreferences.fromStored(null, null, "UNKNOWN", null, null)
    }
    @Test(expected = IllegalArgumentException::class) fun unknownLanguageRejected() {
        VoicePreferences.fromStored("xx-XX", null, null, null, null)
    }
    @Test(expected = IllegalArgumentException::class) fun nonFiniteSpeedRejected() { VoicePreferences(speechRate = Float.NaN) }
    @Test(expected = IllegalArgumentException::class) fun outOfRangePitchRejected() { VoicePreferences(pitch = 2.1f) }
    @Test fun speedAndPitchBoundariesAccepted() {
        val p = VoicePreferences(speechRate = .5f, pitch = 2f)
        assertEquals(.5f, p.playbackOptions().speechRate, 0f)
        assertEquals(2f, p.playbackOptions().pitch, 0f)
    }
}
