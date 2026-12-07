package com.droidmind.assistant.voice

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.core.voice.*
import com.droidmind.assistant.data.local.voice.VoicePreferencesRepository
import com.droidmind.assistant.agent.router.IntentRoutingResult
import com.droidmind.assistant.di.IntentRouterEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class VoicePreferencesIntegrationTest {
    @Test fun preferencesSurviveStoreRecreation() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "voice-test-${UUID.randomUUID()}.preferences_pb")
        val expected = VoicePreferences(VoiceLanguage.HINDI, VoiceLanguage.TAMIL, RecognitionMode.ON_DEVICE_ONLY, 1.5f, .75f)
        suspend fun withStore(block: suspend (VoicePreferencesRepository) -> Unit) {
            val job = SupervisorJob()
            val scope = CoroutineScope(Dispatchers.IO + job)
            try {
                val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
                withTimeout(10_000) { block(VoicePreferencesRepository(store)) }
            } finally { job.cancelAndJoin() }
        }
        try {
            withStore { repository ->
                assertEquals(VoicePreferences(), repository.load())
                repository.save(expected)
                assertEquals(expected, repository.load())
            }
            withStore { repository -> assertEquals(expected, repository.load()) }
        } finally { file.delete() }
        Unit
    }

    @Test fun reviewedCommandTextUsesExistingConfirmationMetadata() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val entry = EntryPointAccessors.fromApplication(context, IntentRouterEntryPoint::class.java)
        val router = entry.intentRouter()
        val registry = entry.agentToolRegistry()
        val prompts = listOf("Open YouTube", "Set an alarm for 7 AM", "Set a timer for 10 minutes")
        prompts.forEach { prompt ->
            val result = router.route(prompt) as IntentRoutingResult.Offline
            assertTrue(registry.validateCall(result.call).isValid)
            assertTrue(requireNotNull(registry.getDefinition(result.call.toolName)).requiresConfirmation)
        }
        assertTrue(router.route("Don't open YouTube") is IntentRoutingResult.Chat)
        assertTrue(router.route("Set an alarm") is IntentRoutingResult.Clarification)
    }
}
