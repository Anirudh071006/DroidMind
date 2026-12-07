package com.droidmind.assistant.core.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.MainThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One foreground, user-initiated recognition session. Owner must cancel on pause and close on disposal. */
class AndroidSpeechToText(context: Context) : AutoCloseable {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val mutableState = MutableStateFlow<SpeechInputState>(SpeechInputState.Idle)
    val state = mutableState.asStateFlow()
    private var recognizer: SpeechRecognizer? = null
    private var generation = 0L
    private var closed = false
    private var timeout: Runnable? = null

    private fun main() = check(Looper.myLooper() == Looper.getMainLooper()) { "Use speech engines on the main thread." }

    @MainThread
    fun isAvailable(mode: RecognitionMode = RecognitionMode.SYSTEM_DEFAULT): Boolean {
        main()
        if (closed) return false
        return try {
            when (mode) {
                RecognitionMode.SYSTEM_DEFAULT -> SpeechRecognizer.isRecognitionAvailable(app)
                RecognitionMode.ON_DEVICE_ONLY -> Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(app)
            }
        } catch (_: Exception) { false }
    }

    @MainThread
    fun start(options: VoiceOptions = VoiceOptions()): Boolean {
        main()
        if (closed || recognizer != null) return false
        if (!MicrophonePermission.isGranted(app)) return reject("Microphone permission is required.")
        if (!isAvailable(options.recognitionMode)) return reject(
            if (options.recognitionMode == RecognitionMode.ON_DEVICE_ONLY) "On-device speech recognition is unavailable." else "No speech recognition service is available."
        )
        val id = ++generation
        return try {
            val service = if (Build.VERSION.SDK_INT >= 31 && options.recognitionMode == RecognitionMode.ON_DEVICE_ONLY) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(app)
            } else {
                SpeechRecognizer.createSpeechRecognizer(app)
            }
            recognizer = service
            service.setRecognitionListener(listener(id))
            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, options.languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                if (options.recognitionMode == RecognitionMode.ON_DEVICE_ONLY) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            mutableState.value = SpeechInputState.Listening()
            armTimeout(id, 30_000L)
            service.startListening(request)
            true
        } catch (_: Exception) {
            finish(SpeechInputState.Error("Unable to start speech recognition."), true)
            false
        }
    }

    @MainThread
    fun stopListening() {
        main()
        val service = recognizer ?: return
        val listening = mutableState.value as? SpeechInputState.Listening ?: return
        mutableState.value = SpeechInputState.Processing(listening.partial)
        armTimeout(generation, 10_000L)
        try { service.stopListening() } catch (_: Exception) {
            finish(SpeechInputState.Error("Unable to finish speech recognition."), true)
        }
    }

    @MainThread
    fun cancel() {
        main()
        if (!closed) finish(SpeechInputState.Idle, true)
    }

    @MainThread
    override fun close() {
        main()
        if (closed) return
        closed = true
        finish(SpeechInputState.Closed, true)
    }

    private fun reject(message: String): Boolean {
        mutableState.value = SpeechInputState.Error(message)
        return false
    }

    private fun armTimeout(id: Long, delay: Long) {
        timeout?.let(handler::removeCallbacks)
        timeout = Runnable {
            if (active(id)) finish(SpeechInputState.Error("Speech recognition timed out."), true)
        }.also { handler.postDelayed(it, delay) }
    }

    private fun active(id: Long) = !closed && id == generation && recognizer != null

    private fun finish(result: SpeechInputState, cancel: Boolean) {
        ++generation // Ignore callbacks from released recognizers.
        timeout?.let(handler::removeCallbacks)
        timeout = null
        val service = recognizer
        recognizer = null
        if (cancel) runCatching { service?.cancel() }
        runCatching { service?.destroy() }
        mutableState.value = result
    }

    private fun candidate(bundle: Bundle?): String? = VoiceInputPolicy.transcript(
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
    )

    private fun listener(id: Long) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
        override fun onRmsChanged(rmsdB: Float) {
            if (!active(id)) return
            val current = mutableState.value as? SpeechInputState.Listening ?: return
            mutableState.value = current.copy(rms = VoiceInputPolicy.level(rmsdB))
        }
        override fun onPartialResults(partialResults: Bundle?) {
            if (!active(id)) return
            val current = mutableState.value as? SpeechInputState.Listening ?: return
            candidate(partialResults)?.let { mutableState.value = current.copy(partial = it) }
        }
        override fun onEndOfSpeech() {
            if (!active(id)) return
            val current = mutableState.value as? SpeechInputState.Listening ?: return
            mutableState.value = SpeechInputState.Processing(current.partial)
            armTimeout(id, 10_000L)
        }
        override fun onResults(results: Bundle?) {
            if (!active(id)) return
            val text = candidate(results)
            finish(if (text == null) SpeechInputState.Error("No speech was recognized.") else SpeechInputState.Result(text), false)
        }
        override fun onError(error: Int) {
            if (!active(id)) return
            val message = when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No clear speech was recognized."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition network error."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognition service is busy. Try again."
                SpeechRecognizer.ERROR_AUDIO -> "Microphone audio is unavailable."
                else -> "Speech recognition could not complete."
            }
            finish(SpeechInputState.Error(message), false)
        }
    }
}
