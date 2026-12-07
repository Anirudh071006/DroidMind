package com.droidmind.assistant.voice

import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.core.voice.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VoiceEngineSmokeTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test fun microphonePermissionDeclared() {
        val context = instrumentation.targetContext
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue(info.requestedPermissions.orEmpty().contains(MicrophonePermission.NAME))
    }

    @Test fun inputLifecycleWithoutRecording() {
        instrumentation.runOnMainSync {
            val input = AndroidSpeechToText(instrumentation.targetContext)
            try {
                assertEquals(SpeechInputState.Idle, input.state.value)
                input.cancel()
                assertEquals(SpeechInputState.Idle, input.state.value)
            } finally { input.close() }
            input.close()
            assertEquals(SpeechInputState.Closed, input.state.value)
            assertFalse(input.start())
        }
    }

    @Test fun outputLifecycleWithoutPlayback() {
        instrumentation.runOnMainSync {
            val output = AndroidTextToSpeech(instrumentation.targetContext)
            try {
                assertEquals(SpeechOutputState.Idle, output.state.value)
                assertFalse(output.speak("Hello"))
                output.stop()
            } finally { output.close() }
            output.close()
            assertEquals(SpeechOutputState.Closed, output.state.value)
            assertFalse(output.speak("Hello"))
        }
    }
}
