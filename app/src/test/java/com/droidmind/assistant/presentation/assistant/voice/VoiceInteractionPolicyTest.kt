package com.droidmind.assistant.presentation.assistant.voice

import org.junit.Assert.*
import org.junit.Test

class VoiceInteractionPolicyTest {
    @Test fun emptyDraftReceivesTranscript() {
        assertEquals("Check my battery", VoiceInteractionPolicy.appendTranscript("", " Check my battery "))
    }
    @Test fun draftIsPreserved() {
        assertEquals("Existing draft Open YouTube", VoiceInteractionPolicy.appendTranscript("Existing draft", "Open YouTube"))
    }
    @Test fun existingSeparatorIsPreserved() {
        assertEquals("Existing\nNext line", VoiceInteractionPolicy.appendTranscript("Existing\n", "Next line"))
    }
    @Test fun blankTranscriptRejected() {
        assertNull(VoiceInteractionPolicy.appendTranscript("draft", " \n "))
    }
    @Test fun draftLimitInclusive() {
        assertEquals(16000, VoiceInteractionPolicy.appendTranscript("a".repeat(15998), "b")?.length)
    }
    @Test fun draftOverflowRejectedWithoutTruncation() {
        assertNull(VoiceInteractionPolicy.appendTranscript("a".repeat(15999), "b"))
    }
    @Test fun playbackKeepsContent() {
        assertEquals("Result: 1000", VoiceInteractionPolicy.playbackText(" Result: 1000 "))
    }
    @Test fun playbackLimits() {
        assertNotNull(VoiceInteractionPolicy.playbackText("a".repeat(3000)))
        assertNull(VoiceInteractionPolicy.playbackText("a".repeat(3001)))
        assertNull(VoiceInteractionPolicy.playbackText("  "))
    }
    @Test fun onlyForegroundIdleUncoveredScreenAllowsVoice() {
        for (foreground in listOf(false, true)) {
            for (busy in listOf(false, true)) {
                for (overlay in listOf(false, true)) {
                    assertEquals(foreground && !busy && !overlay,
                        VoiceInteractionPolicy.canInteract(foreground, busy, overlay))
                }
            }
        }
    }
    @Test fun multilingualTranscriptPreserved() {
        assertEquals("बैटरी चेक करो", VoiceInteractionPolicy.appendTranscript("", "बैटरी चेक करो"))
    }
}
