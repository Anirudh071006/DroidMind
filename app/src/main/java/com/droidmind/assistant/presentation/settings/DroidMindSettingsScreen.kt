package com.droidmind.assistant.presentation.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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

/** Presentation only: reuses the existing repositories, dialogs and consent controls. */
@Composable
fun DroidMindSettingsScreen() {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val dark = DroidMindNeutralPalette.isDark(colors)
    val preferences = remember(context) { AssistantProcessingPreferences(context) }
    var mode by remember(preferences) { mutableStateOf(preferences.mode()) }
    val voiceRepository = remember(context) { VoicePreferencesRepository(context) }
    val scope = rememberCoroutineScope()
    var voiceOpen by remember { mutableStateOf(false) }
    var voiceState by remember { mutableStateOf(VoiceSettingsState()) }
    var memoryOpen by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val version = remember(context) {
        @Suppress("DEPRECATION")
        val name = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
        name ?: "Unavailable"
    }

    fun loadVoice() {
        voiceState = VoiceSettingsState(busy = true)
        scope.launch {
            try { voiceState = VoiceSettingsState(value = voiceRepository.load()) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { voiceState = VoiceSettingsState(error = "Unable to load voice preferences.") }
        }
    }

    fun openNotifications() {
        try {
            context.startActivity(Intent(context, NotificationSetupActivity::class.java)
                .putExtra(DroidMindNeutralPalette.EXTRA_DARK_THEME, dark))
        } catch (_: RuntimeException) {
            notice = "Unable to open notification settings."
        }
    }

    fun openAndroidSettings() {
        try {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)))
        } catch (_: RuntimeException) {
            notice = "Unable to open Android app settings."
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold)

            SettingsSection("Intelligence") {
                SettingsRow(SettingsIcons.Processing, "AI processing",
                    value = if (mode == AssistantProcessingMode.AUTO) "Auto" else "Local only",
                    onClick = { dialog = "processing" })
                SettingsRow(SettingsIcons.Voice, "Voice settings", onClick = {
                    voiceOpen = true
                    loadVoice()
                })
                SettingsRow(SettingsIcons.Memory, "Personal memory", onClick = { memoryOpen = true })
            }

            SettingsSection("Preferences") {
                SettingsRow(SettingsIcons.Bell, "Notifications", onClick = ::openNotifications)
                // Read-only: the supplied theme code has no persistent manual theme selector.
                SettingsRow(SettingsIcons.Appearance, "Appearance",
                    value = if (dark) "Dark" else "Light")
            }

            SettingsSection("Privacy") {
                SettingsRow(SettingsIcons.Shield, "Privacy & permissions", onClick = { dialog = "privacy" })
                SettingsRow(SettingsIcons.Phone, "Android app settings", onClick = ::openAndroidSettings)
            }

            SettingsSection("About") {
                SettingsRow(SettingsIcons.Info, "About DroidMind", onClick = { dialog = "about" })
                SettingsRow(SettingsIcons.Version, "App version", value = version)
            }
        }
    }

    when (dialog) {
        "processing" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("AI processing") },
            text = {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AssistantProcessingMode.entries.forEach { option ->
                        val auto = option == AssistantProcessingMode.AUTO
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = mode == option, role = Role.RadioButton,
                                onClick = { preferences.setMode(option); mode = option }
                            ).padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RadioButton(selected = mode == option, onClick = null)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(if (auto) "Auto (recommended)" else "Local commands only",
                                    style = MaterialTheme.typography.titleSmall)
                                Text(if (auto) "Local tools first; Gemini for other requests."
                                else "Do not send ordinary assistant requests to Gemini.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text("Applies to new chat requests and retries. Approved memory and notification cloud summaries, browser handoffs and speech services have separate controls.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } }
        )
        "privacy" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Privacy & permissions") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Native actions retain their existing approval requirements.")
                    Text("Notification capture and memory sharing remain opt-in. Their controls are available in Settings.")
                    Text("System speech services may process audio or text online. Voice settings control recognition preferences.")
                    Text("Manage app permissions in Android settings.", color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } },
            dismissButton = { TextButton(onClick = { dialog = null; openAndroidSettings() }) { Text("App settings") } }
        )
        "about" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("DroidMind") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Version $version", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    Text("Local Android tools + Gemini")
                    Text("Supported local commands work without internet. General AI answers need Gemini. No downloaded language model is required.",
                        style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } }
        )
    }

    notice?.let { message ->
        AlertDialog(onDismissRequest = { notice = null },
            title = { Text("Unable to open settings") }, text = { Text(message) },
            confirmButton = { TextButton(onClick = { notice = null }) { Text("OK") } })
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
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, modifier = Modifier.padding(start = 4.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
            Column(Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, value: String? = null, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(23.dp))
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (value != null) Text(value, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (onClick != null) Icon(SettingsIcons.Chevron, contentDescription = null,
            tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

/** Small theme-tinted outline icons; no material-icons dependency needed. */
private object SettingsIcons {
    private fun create(name: String, drawing: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) { drawing(this) }
        }.build()

    val Processing = create("Processing") {
        moveTo(7f, 7f); lineTo(17f, 7f); lineTo(17f, 17f); lineTo(7f, 17f); close()
        moveTo(10f, 10f); lineTo(14f, 10f); lineTo(14f, 14f); lineTo(10f, 14f); close()
        for (p in listOf(9f, 15f)) {
            moveTo(p, 3f); lineTo(p, 7f); moveTo(p, 17f); lineTo(p, 21f)
            moveTo(3f, p); lineTo(7f, p); moveTo(17f, p); lineTo(21f, p)
        }
    }
    val Voice = create("Voice") {
        moveTo(9f, 5f); curveTo(9f, 1f, 15f, 1f, 15f, 5f); lineTo(15f, 12f)
        curveTo(15f, 16f, 9f, 16f, 9f, 12f); close()
        moveTo(5f, 11f); lineTo(5f, 12f); curveTo(5f, 21f, 19f, 21f, 19f, 12f); lineTo(19f, 11f)
        moveTo(12f, 19f); lineTo(12f, 22f); moveTo(9f, 22f); lineTo(15f, 22f)
    }
    val Memory = create("Memory") {
        moveTo(6f, 3f); lineTo(18f, 3f); curveTo(19f, 3f, 20f, 4f, 20f, 5f)
        lineTo(20f, 21f); lineTo(6f, 21f); curveTo(3f, 21f, 3f, 17f, 6f, 17f)
        lineTo(20f, 17f); moveTo(4f, 19f); lineTo(4f, 5f); curveTo(4f, 4f, 5f, 3f, 6f, 3f)
        moveTo(8f, 7f); lineTo(16f, 7f); moveTo(8f, 11f); lineTo(14f, 11f)
    }
    val Bell = create("Notifications") {
        moveTo(6f, 9f); curveTo(6f, 2f, 18f, 2f, 18f, 9f); lineTo(18f, 13f)
        lineTo(21f, 17f); lineTo(3f, 17f); lineTo(6f, 13f); close()
        moveTo(10f, 20f); curveTo(11f, 22f, 13f, 22f, 14f, 20f)
    }
    val Appearance = create("Appearance") {
        moveTo(12f, 3f); curveTo(7f, 10f, 13f, 18f, 21f, 14f)
        curveTo(19f, 23f, 6f, 24f, 3f, 15f); curveTo(1f, 9f, 5f, 4f, 12f, 3f); close()
    }
    val Shield = create("Privacy") {
        moveTo(12f, 3f); lineTo(21f, 6f); lineTo(21f, 12f)
        curveTo(21f, 17f, 17f, 21f, 12f, 22f); curveTo(7f, 21f, 3f, 17f, 3f, 12f)
        lineTo(3f, 6f); close(); moveTo(8f, 12f); lineTo(11f, 15f); lineTo(16f, 9f)
    }
    val Phone = create("Phone") {
        moveTo(8f, 3f); lineTo(16f, 3f); curveTo(18f, 3f, 19f, 4f, 19f, 6f)
        lineTo(19f, 18f); curveTo(19f, 20f, 18f, 21f, 16f, 21f); lineTo(8f, 21f)
        curveTo(6f, 21f, 5f, 20f, 5f, 18f); lineTo(5f, 6f); curveTo(5f, 4f, 6f, 3f, 8f, 3f); close()
        moveTo(10f, 18f); lineTo(14f, 18f)
    }
    val Info = create("Info") {
        moveTo(12f, 2.5f); curveTo(24.7f, 2.5f, 24.7f, 21.5f, 12f, 21.5f)
        curveTo(-0.7f, 21.5f, -0.7f, 2.5f, 12f, 2.5f); close()
        moveTo(12f, 10f); lineTo(12f, 16f); moveTo(12f, 7f); lineTo(12f, 7.3f)
    }
    val Version = create("Version") {
        moveTo(9f, 4f); lineTo(7f, 20f); moveTo(17f, 4f); lineTo(15f, 20f)
        moveTo(4f, 9f); lineTo(21f, 9f); moveTo(3f, 15f); lineTo(20f, 15f)
    }
    val Chevron = create("Chevron") { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }
}