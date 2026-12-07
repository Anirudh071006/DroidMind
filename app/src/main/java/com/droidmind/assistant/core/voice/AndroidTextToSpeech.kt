package com.droidmind.assistant.core.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.annotation.MainThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** Explicit playback only. Owner must stop on pause and close on disposal. */
class AndroidTextToSpeech(context: Context) : AutoCloseable {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val mutableState = MutableStateFlow<SpeechOutputState>(SpeechOutputState.Idle)
    val state = mutableState.asStateFlow()
    private var engine: TextToSpeech? = null
    private var ready = false
    private var closed = false
    private var generation = 0L
    private var activeUtterance: String? = null
    private var timeout: Runnable? = null

    private fun main() = check(Looper.myLooper() == Looper.getMainLooper()) { "Use speech engines on the main thread." }

    @MainThread
    fun initialize() {
        main()
        if (closed || engine != null) return
        val id = ++generation
        mutableState.value = SpeechOutputState.Initializing
        try {
            // Post even if the engine calls back during construction.
            engine = TextToSpeech(app) { status -> handler.post { initialized(id, status) } }
            armTimeout(15_000L) {
                if (!closed && id == generation && !ready) failInitialization("Speech output initialization timed out.")
            }
        } catch (_: Exception) { failInitialization("Unable to initialize speech output.") }
    }

    private fun initialized(id: Long, status: Int) {
        if (closed || id != generation) return
        clearTimeout()
        val service = engine ?: return
        if (status != TextToSpeech.SUCCESS) {
            failInitialization("No working text-to-speech engine is available.")
            return
        }
        try {
            val result = service.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) { handler.post { complete(utteranceId, false) } }
                @Suppress("OVERRIDE_DEPRECATION")
                override fun onError(utteranceId: String?) { handler.post { complete(utteranceId, true) } }
                override fun onError(utteranceId: String?, errorCode: Int) { handler.post { complete(utteranceId, true) } }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { handler.post { complete(utteranceId, false) } }
            })
            if (result != TextToSpeech.SUCCESS) {
                failInitialization("Unable to attach speech output listener.")
                return
            }
            ready = true
            mutableState.value = SpeechOutputState.Ready
        } catch (_: Exception) { failInitialization("Unable to configure speech output.") }
    }

    /** Returns false when not ready or the request is invalid. No speech is queued before initialization. */
    @MainThread
    fun speak(text: String, options: VoiceOptions = VoiceOptions()): Boolean {
        main()
        if (closed || !ready) return false
        val service = engine ?: return false
        if (activeUtterance != null) stop()
        val content = VoiceInputPolicy.spokenText(text, TextToSpeech.getMaxSpeechInputLength())
            ?: return reject("Speech text is empty or too long.")
        return try {
            val language = service.setLanguage(options.locale)
            if (language < TextToSpeech.LANG_AVAILABLE) return reject("Selected speech language is unavailable.")
            if (service.setSpeechRate(options.speechRate) != TextToSpeech.SUCCESS || service.setPitch(options.pitch) != TextToSpeech.SUCCESS) {
                return reject("Speech rate or pitch is unsupported.")
            }
            val id = UUID.randomUUID().toString()
            activeUtterance = id
            mutableState.value = SpeechOutputState.Speaking
            armTimeout(120_000L) {
                if (activeUtterance == id) { stop(); reject("Speech playback timed out.") }
            }
            if (service.speak(content, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
                stop()
                reject("Unable to start speech playback.")
            } else true
        } catch (_: Exception) {
            stop()
            reject("Speech playback failed.")
        }
    }

    private fun complete(id: String?, failed: Boolean) {
        if (closed || id == null || id != activeUtterance) return
        activeUtterance = null
        clearTimeout()
        mutableState.value = if (failed) SpeechOutputState.Error("Speech playback failed.") else SpeechOutputState.Ready
    }

    @MainThread
    fun stop() {
        main()
        if (closed || !ready) return
        activeUtterance = null
        clearTimeout()
        runCatching { engine?.stop() }
        mutableState.value = SpeechOutputState.Ready
    }

    @MainThread
    override fun close() {
        main()
        if (closed) return
        closed = true
        release()
        mutableState.value = SpeechOutputState.Closed
    }

    private fun failInitialization(message: String) {
        release()
        mutableState.value = SpeechOutputState.Error(message)
    }

    private fun release() {
        ++generation
        ready = false
        activeUtterance = null
        clearTimeout()
        val service = engine
        engine = null
        runCatching { service?.stop() }
        runCatching { service?.shutdown() }
    }

    private fun reject(message: String): Boolean {
        mutableState.value = SpeechOutputState.Error(message)
        return false
    }

    private fun clearTimeout() {
        timeout?.let(handler::removeCallbacks)
        timeout = null
    }

    private fun armTimeout(delay: Long, action: () -> Unit) {
        clearTimeout()
        timeout = Runnable { action() }.also { handler.postDelayed(it, delay) }
    }
}
