package com.droidmind.assistant.data.local.voice

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.droidmind.assistant.core.voice.VoicePreferences
import kotlinx.coroutines.flow.first

// A single application-scoped delegate for a dedicated preference file.
private val Context.droidMindVoiceStore by preferencesDataStore(name = "droidmind_voice_preferences")

class VoicePreferencesRepository(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.droidMindVoiceStore)

    suspend fun load(): VoicePreferences {
        val values = store.data.first()
        return VoicePreferences.fromStored(values[INPUT], values[OUTPUT], values[MODE], values[RATE], values[PITCH])
    }

    suspend fun save(preferences: VoicePreferences) {
        store.edit { values ->
            values[INPUT] = preferences.inputLanguage.tag
            values[OUTPUT] = preferences.outputLanguage.tag
            values[MODE] = preferences.recognitionMode.name
            values[RATE] = preferences.speechRate
            values[PITCH] = preferences.pitch
        }
    }

    private companion object {
        val INPUT = stringPreferencesKey("input_language")
        val OUTPUT = stringPreferencesKey("output_language")
        val MODE = stringPreferencesKey("recognition_mode")
        val RATE = floatPreferencesKey("speech_rate")
        val PITCH = floatPreferencesKey("pitch")
    }
}
