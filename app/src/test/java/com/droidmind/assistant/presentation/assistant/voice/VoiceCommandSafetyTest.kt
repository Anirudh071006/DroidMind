package com.droidmind.assistant.presentation.assistant.voice

import org.junit.Assert.*
import org.junit.Test

class VoiceCommandSafetyTest {
    @Test fun negationIsNotRemovedFromTranscript() {
        assertEquals("Don't open YouTube", VoiceInteractionPolicy.appendTranscript("", "Don't open YouTube"))
    }
    @Test fun existingContextIsNotReplaced() {
        assertEquals("Explain in Kotlin how to set an alarm", VoiceInteractionPolicy.appendTranscript("Explain in Kotlin", "how to set an alarm"))
    }
    @Test fun multilingualTextIsNotTranslatedOrRewritten() {
        listOf("अलार्म मत लगाओ", "ਯੂਟਿਊਬ ਨਾ ਖੋਲ੍ਹੋ", "अलार्म लावू नको", "அலாரம் அமைக்க வேண்டாம்").forEach {
            assertEquals(it, VoiceInteractionPolicy.appendTranscript("", it))
        }
    }
    @Test fun activeOverlayBlocksVoiceInteraction() {
        assertFalse(VoiceInteractionPolicy.canInteract(true, false, true))
        assertFalse(VoiceInteractionPolicy.canInteract(false, false, false))
        assertFalse(VoiceInteractionPolicy.canInteract(true, true, false))
    }
}
