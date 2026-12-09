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
import androidx.compose.ui.window.DialogProperties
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
        modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 440.dp).fillMaxWidth(),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = { if (!state.busy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text("Voice settings", style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceSettingsGroup("Speech input") {
                    LanguagePicker("Input language", draft.inputLanguage, !state.busy) { draft = draft.copy(inputLanguage = it) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("On-device only", style = MaterialTheme.typography.titleSmall)
                            Text("No fallback to system recognition.", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = draft.recognitionMode == RecognitionMode.ON_DEVICE_ONLY,
                            enabled = !state.busy,
                            onCheckedChange = { draft = draft.copy(recognitionMode = if (it) RecognitionMode.ON_DEVICE_ONLY else RecognitionMode.SYSTEM_DEFAULT) })
                    }
                    if (Build.VERSION.SDK_INT < 31 && draft.recognitionMode == RecognitionMode.ON_DEVICE_ONLY) {
                        Text("Strict on-device recognition is unavailable on this device. Change this setting to use voice input.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                VoiceSettingsGroup("Speech output") {
                    LanguagePicker("Read-aloud language", draft.outputLanguage, !state.busy) { draft = draft.copy(outputLanguage = it) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Speech speed", style = MaterialTheme.typography.titleSmall)
                        Text(String.format(Locale.ROOT, "%.2fx", draft.speechRate), style = MaterialTheme.typography.labelLarge)
                    }
                    Slider(value = draft.speechRate, onValueChange = { draft = draft.copy(speechRate = it) }, valueRange = 0.5f..2f, steps = 5, enabled = !state.busy)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Voice pitch", style = MaterialTheme.typography.titleSmall)
                        Text(String.format(Locale.ROOT, "%.2fx", draft.pitch), style = MaterialTheme.typography.labelLarge)
                    }
                    Slider(value = draft.pitch, onValueChange = { draft = draft.copy(pitch = it) }, valueRange = 0.5f..2f, steps = 5, enabled = !state.busy)
                }
                VoiceSettingsGroup("Privacy & availability") {
                    Text("System recognition and read aloud may use online services. Language availability depends on installed speech services. These preferences do not translate responses, change app language or approve commands.", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(enabled = !state.busy, onClick = { draft = VoicePreferences() }) { Text("Reset to defaults") }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = !state.busy, onClick = onRetry) { Text("Retry loading") }
                }
                if (state.saved && !changed) Text("Preferences saved.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button(enabled = changed && !state.busy, onClick = { onSave(draft) }) { Text("Save") } },
        dismissButton = { TextButton(enabled = !state.busy, onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun LanguagePicker(
    label: String,
    language: VoiceLanguage,
    enabled: Boolean,
    onSelected: (VoiceLanguage) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) { if (!enabled) expanded = false }
    Box(Modifier.fillMaxWidth()) {
        TextButton(
            enabled = enabled,
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f))
                Text(language.label, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f))
            }
            Text("›", style = MaterialTheme.typography.titleLarge)
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            VoiceLanguage.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = { expanded = false; onSelected(option) }
                )
            }
        }
    }
}

@Composable
private fun VoiceSettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
        }
    }
}
