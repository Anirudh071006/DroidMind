package com.droidmind.assistant.presentation.settings

import android.content.Intent
import android.provider.Settings
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.droidmind.assistant.core.memory.MemoryPolicy
import com.droidmind.assistant.core.processing.AssistantProcessingMode
import com.droidmind.assistant.core.processing.AssistantProcessingPreferences
import com.droidmind.assistant.data.local.voice.VoicePreferencesRepository
import com.droidmind.assistant.presentation.assistant.memory.PersonalMemoryDialog
import com.droidmind.assistant.presentation.assistant.voice.VoiceSettingsDialog
import com.droidmind.assistant.presentation.assistant.voice.VoiceSettingsState
import com.droidmind.assistant.presentation.notification.NotificationSetupActivity
import com.droidmind.assistant.ui.theme.DroidMindNeutralPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Uses existing feature dialogs and preferences; no duplicate voice engines or data stores. */
@Composable
fun DroidMindSettingsScreen() {
    val context = LocalContext.current
    val dark = DroidMindNeutralPalette.isDark(MaterialTheme.colorScheme)
    val preferences = remember(context) { AssistantProcessingPreferences(context) }
    var mode by remember { mutableStateOf(preferences.mode()) }
    val voiceRepository = remember(context) { VoicePreferencesRepository(context) }
    val scope = rememberCoroutineScope()
    var voiceOpen by remember { mutableStateOf(false) }
    var voiceState by remember { mutableStateOf(VoiceSettingsState()) }
    var memoryOpen by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun loadVoice() {
        voiceState = VoiceSettingsState(busy = true)
        scope.launch {
            try { voiceState = VoiceSettingsState(value = voiceRepository.load()) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { voiceState = VoiceSettingsState(error = "Unable to load voice preferences.") }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Text("Customize your assistant", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        SettingsGroup("AI processing", "Choose how new assistant requests are handled.") {
            AssistantProcessingMode.entries.forEach { option ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    RadioButton(selected = mode == option, onClick = {
                        preferences.setMode(option); mode = option
                    })
                    Column(Modifier.weight(1f)) {
                        Text(if (option == AssistantProcessingMode.AUTO) "Auto (recommended)" else "Local commands only",
                            style = MaterialTheme.typography.titleSmall)
                        Text(if (option == AssistantProcessingMode.AUTO) "Local tools first; Gemini for other requests."
                            else "Do not send ordinary assistant requests to Gemini.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text("This setting applies to new chat requests, including retries. Explicitly approved memory and notification cloud summaries, browser handoffs and speech services have separate controls.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingsGroup("Assistant preferences", "Voice, notifications and personal context") {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { voiceOpen = true; loadVoice() }) { Text("Voice settings") }
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                try {
                    context.startActivity(Intent(context, NotificationSetupActivity::class.java)
                        .putExtra(DroidMindNeutralPalette.EXTRA_DARK_THEME, dark))
                } catch (_: RuntimeException) { notice = "Unable to open notification settings." }
            }) { Text("Notification settings") }
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { memoryOpen = true }) { Text("Personal memory") }
        }
        SettingsGroup("Appearance", "Black and warm beige design") {
            Text(if (dark) "Current theme: Black" else "Current theme: Beige", style = MaterialTheme.typography.titleSmall)
            Text("The existing application theme is preserved.", style = MaterialTheme.typography.bodySmall)
        }
        SettingsGroup("Privacy & permissions", "Manage Android permissions directly") {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                try { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null))) }
                catch (_: RuntimeException) { notice = "Unable to open Android app settings." }
            }) { Text("Android app settings") }
            Text("Native actions still require their existing approval. Notification capture and memory sharing remain opt-in.",
                style = MaterialTheme.typography.bodySmall)
        }
        SettingsGroup("About DroidMind", "Local Android tools + Gemini") {
            Text("No downloaded language model is required. Supported local commands work without internet; general AI answers need Gemini.", style = MaterialTheme.typography.bodySmall)
        }
        notice?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(8.dp))
    }
    if (memoryOpen) PersonalMemoryDialog(MemoryPolicy.Request.Manage, onDismiss = { memoryOpen = false })
    if (voiceOpen) VoiceSettingsDialog(state = voiceState, onRetry = { loadVoice() },
        onDismiss = { if (!voiceState.busy) voiceOpen = false }, onSave = { value ->
            voiceState = voiceState.copy(busy = true, error = null, saved = false)
            scope.launch {
                try { voiceRepository.save(value); voiceState = VoiceSettingsState(value = value, saved = true) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { voiceState = voiceState.copy(busy = false, error = "Unable to save voice preferences.") }
            }
        })
}

@Composable
private fun SettingsGroup(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
