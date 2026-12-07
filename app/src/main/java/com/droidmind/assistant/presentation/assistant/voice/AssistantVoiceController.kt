package com.droidmind.assistant.presentation.assistant.voice

import android.content.Context
import androidx.annotation.MainThread
import com.droidmind.assistant.core.voice.AndroidSpeechToText
import com.droidmind.assistant.core.voice.AndroidTextToSpeech
import com.droidmind.assistant.core.voice.SpeechInputState
import com.droidmind.assistant.core.voice.SpeechOutputState
import com.droidmind.assistant.core.voice.VoicePreferences
import com.droidmind.assistant.data.local.voice.VoicePreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Screen-scoped, main-thread owner of the two voice engines. No auto-send or auto-approval. */
internal class AssistantVoiceController(context: Context) : AutoCloseable {
    private val recognition = AndroidSpeechToText(context)
    private val playback = AndroidTextToSpeech(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repository = VoicePreferencesRepository(context)
    private val mutablePreferences = MutableStateFlow(VoiceSettingsState())
    val preferences = mutablePreferences.asStateFlow()
    val input = recognition.state
    val output = playback.state
    private val mutableNotice = MutableStateFlow<String?>(null)
    val notice = mutableNotice.asStateFlow()
    private var enabled = false
    private var closed = false
    private var pendingSpeech: String? = null

    init {
        reloadPreferences()
        scope.launch {
            output.collect { state ->
                // Ignore an emission that has already been superseded.
                if (state != output.value) return@collect
                when (state) {
                    SpeechOutputState.Ready -> {
                        val text = pendingSpeech
                        pendingSpeech = null
                        if (enabled && !closed && text != null && !isInputActive()) {
                            preferences.value.value?.let { playback.speak(text, it.playbackOptions()) }
                        }
                    }
                    is SpeechOutputState.Error -> pendingSpeech = null
                    else -> Unit
                }
            }
        }
    }

    @MainThread
    fun reloadPreferences() {
        if (closed || mutablePreferences.value.busy) return
        cancelAll()
        mutablePreferences.value = VoiceSettingsState(busy = true)
        scope.launch {
            try {
                mutablePreferences.value = VoiceSettingsState(value = repository.load())
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                mutablePreferences.value = VoiceSettingsState(error = "Unable to load voice preferences. Retry or explicitly save new settings.")
            }
        }
    }

    @MainThread
    fun savePreferences(value: VoicePreferences) {
        if (closed || mutablePreferences.value.busy) return
        cancelAll()
        val previous = mutablePreferences.value.value
        mutablePreferences.value = VoiceSettingsState(value = previous, busy = true)
        scope.launch {
            try {
                repository.save(value)
                mutablePreferences.value = VoiceSettingsState(value = value, saved = true)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                // A write failure is not permission to fall back to system recognition.
                mutablePreferences.value = VoiceSettingsState(error = "Unable to save voice preferences. Retry loading or save again.")
            }
        }
    }

    @MainThread
    fun setEnabled(value: Boolean) {
        if (closed || enabled == value) return
        enabled = value
        if (!value) cancelAll()
    }

    private fun isInputActive(): Boolean = when (input.value) {
        is SpeechInputState.Listening, is SpeechInputState.Processing, is SpeechInputState.Result -> true
        else -> false
    }

    @MainThread
    fun startListening() {
        if (closed || !enabled || isInputActive()) return
        stopPlayback()
        mutableNotice.value = null
        val settings = preferences.value
        if (!settings.busy) settings.value?.let { recognition.start(it.recognitionOptions()) }
    }

    @MainThread
    fun finishListening() {
        if (!closed && enabled) recognition.stopListening()
    }

    @MainThread
    fun discardTranscript() {
        if (closed) return
        recognition.cancel()
        mutableNotice.value = null
    }

    /** Only a finalized transcript may enter the draft, and only after a UI click. */
    @MainThread
    fun acceptTranscript(draft: String, expectedTranscript: String): String? {
        if (closed || !enabled) return null
        val result = input.value as? SpeechInputState.Result ?: return null
        if (result.transcript != expectedTranscript) return null
        val merged = VoiceInteractionPolicy.appendTranscript(draft, result.transcript)
        if (merged == null) {
            mutableNotice.value = "The transcript is empty or would exceed the message limit. Shorten your draft or discard the transcript."
            return null
        }
        recognition.cancel()
        mutableNotice.value = null
        return merged
    }

    @MainThread
    fun readAloud(text: String) {
        if (closed || !enabled || isInputActive()) return
        mutableNotice.value = null
        val settings = preferences.value
        if (settings.busy) return
        val options = settings.value?.playbackOptions() ?: return
        val content = VoiceInteractionPolicy.playbackText(text)
        if (content == null) {
            mutableNotice.value = "Read aloud supports non-empty responses up to 3,000 characters."
            return
        }
        pendingSpeech = null
        when (output.value) {
            SpeechOutputState.Ready, SpeechOutputState.Speaking -> playback.speak(content, options)
            SpeechOutputState.Initializing -> pendingSpeech = content
            SpeechOutputState.Idle, is SpeechOutputState.Error -> {
                // Error can mean playback failed on an already initialized engine.
                // stop() restores Ready in that case, otherwise initialize() can retry.
                playback.stop()
                if (output.value == SpeechOutputState.Ready) playback.speak(content, options)
                else {
                    pendingSpeech = content
                    playback.initialize()
                }
            }
            SpeechOutputState.Closed -> Unit
        }
    }

    @MainThread
    fun stopPlayback() {
        if (closed) return
        pendingSpeech = null
        playback.stop()
    }

    @MainThread
    fun permissionResult(granted: Boolean) {
        if (!closed) mutableNotice.value = if (granted) {
            "Microphone access granted. Tap the microphone again to start."
        } else {
            "Microphone access denied. You can grant it in Android app settings or keep typing."
        }
    }

    @MainThread
    fun cancelAll() {
        if (closed) return
        recognition.cancel()
        stopPlayback()
        mutableNotice.value = null
    }

    @MainThread
    override fun close() {
        if (closed) return
        cancelAll()
        enabled = false
        closed = true
        scope.cancel()
        recognition.close()
        playback.close()
    }
}

internal data class VoiceSettingsState(
    val value: VoicePreferences? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false
)
