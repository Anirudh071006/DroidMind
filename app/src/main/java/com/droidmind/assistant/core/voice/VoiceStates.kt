package com.droidmind.assistant.core.voice

sealed interface SpeechInputState {
    data object Idle : SpeechInputState
    data class Listening(val partial: String = "", val rms: Float = -2f) : SpeechInputState
    data class Processing(val partial: String = "") : SpeechInputState
    data class Result(val transcript: String) : SpeechInputState
    data class Error(val message: String) : SpeechInputState
    data object Closed : SpeechInputState
}

sealed interface SpeechOutputState {
    data object Idle : SpeechOutputState
    data object Initializing : SpeechOutputState
    data object Ready : SpeechOutputState
    data object Speaking : SpeechOutputState
    data class Error(val message: String) : SpeechOutputState
    data object Closed : SpeechOutputState
}
