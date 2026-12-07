package com.droidmind.assistant.presentation.assistant.voice

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.droidmind.assistant.core.voice.RecognitionMode
import com.droidmind.assistant.core.voice.VoiceLanguage
import com.droidmind.assistant.core.voice.VoicePreferences
import java.util.Locale

@Composable
internal fun VoiceSettingsDialog(
    state: VoiceSettingsState,
    onSave: (VoicePreferences) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    // Keep the user's unsaved edits while saving or after a failed write.
    var draft by remember { mutableStateOf(state.value ?: VoicePreferences()) }
    LaunchedEffect(state.value) { state.value?.let { draft = it } }
    val changed = draft != state.value
    AlertDialog(
        onDismissRequest = { if (!state.busy) onDismiss() },
        title = { Text("Voice settings") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LanguagePicker("Input language", draft.inputLanguage, !state.busy) { draft = draft.copy(inputLanguage = it) }
                LanguagePicker("Read-aloud language", draft.outputLanguage, !state.busy) { draft = draft.copy(outputLanguage = it) }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("On-device recognition only")
                        Text("No fallback to system recognition.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = draft.recognitionMode == RecognitionMode.ON_DEVICE_ONLY,
                        enabled = !state.busy,
                        onCheckedChange = { draft = draft.copy(recognitionMode = if (it) RecognitionMode.ON_DEVICE_ONLY else RecognitionMode.SYSTEM_DEFAULT) }
                    )
                }
                if (Build.VERSION.SDK_INT < 31 && draft.recognitionMode == RecognitionMode.ON_DEVICE_ONLY) {
                    Text("This device does not support strict on-device recognition. Voice input will be unavailable until you change this setting.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Text("Speech speed: " + String.format(Locale.ROOT, "%.2fx", draft.speechRate))
                Slider(value = draft.speechRate, onValueChange = { draft = draft.copy(speechRate = it) }, valueRange = 0.5f..2f, steps = 5, enabled = !state.busy)
                Text("Voice pitch: " + String.format(Locale.ROOT, "%.2fx", draft.pitch))
                Slider(value = draft.pitch, onValueChange = { draft = draft.copy(pitch = it) }, valueRange = 0.5f..2f, steps = 5, enabled = !state.busy)
                TextButton(enabled = !state.busy, onClick = { draft = VoicePreferences() }) { Text("Reset draft to defaults") }
                Text("Language support depends on installed speech services. These settings do not change the app language or automatically approve commands. System recognition and read aloud may use the internet.", style = MaterialTheme.typography.bodySmall)
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = !state.busy, onClick = onRetry) { Text("Retry loading") }
                }
                if (state.saved && !changed) Text("Preferences saved.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(enabled = changed && !state.busy, onClick = { onSave(draft) }) { Text("Save") } },
        dismissButton = { TextButton(enabled = !state.busy, onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun LanguagePicker(label: String, language: VoiceLanguage, enabled: Boolean, onSelected: (VoiceLanguage) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(enabled = enabled, onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(language.label) }
            DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
                VoiceLanguage.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) }, onClick = { expanded = false; onSelected(option) })
                }
            }
        }
    }
}
