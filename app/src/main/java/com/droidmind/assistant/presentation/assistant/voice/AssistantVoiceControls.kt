package com.droidmind.assistant.presentation.assistant.voice

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.droidmind.assistant.core.voice.MicrophonePermission
import com.droidmind.assistant.core.voice.SpeechInputState
import com.droidmind.assistant.core.voice.SpeechOutputState
import kotlin.math.abs
import kotlin.math.sin

/** Owns permission launcher and transient voice UI while the composer hosts inline actions. */
@Composable
internal fun AssistantVoiceControls(
    controller: AssistantVoiceController,
    input: SpeechInputState,
    output: SpeechOutputState,
    notice: String?,
    enabled: Boolean,
    canInteractNow: () -> Boolean,
    onAcceptTranscript: (String) -> Unit,
    settings: VoiceSettingsState,
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenMemory: () -> Unit,
    composer: @Composable (toolsAction: @Composable () -> Unit, microphoneAction: @Composable () -> Unit) -> Unit
) {
    val context = LocalContext.current
    var requestingPermission by remember { mutableStateOf(false) }
    var toolsExpanded by remember { mutableStateOf(false) }
    var showSpeechDisclosure by remember { mutableStateOf(false) }
    var speechDisclosureAccepted by remember(settings.value?.recognitionMode) { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        requestingPermission = false
        controller.permissionResult(granted)
    }
    val listening = input is SpeechInputState.Listening
    val processing = input is SpeechInputState.Processing
    val reviewing = input is SpeechInputState.Result
    val playing = output == SpeechOutputState.Speaking || output == SpeechOutputState.Initializing
    val active = listening || processing || reviewing || playing
    // Settings navigation is independent of TTS initialization/playback.
    // Do not interrupt a recording or discard an unreviewed transcript silently.
    val toolsEnabled = enabled && !requestingPermission && !listening && !processing && !reviewing
    BackHandler(enabled = toolsExpanded && toolsEnabled) { toolsExpanded = false }
    LaunchedEffect(toolsEnabled) { if (!toolsEnabled) toolsExpanded = false }
    val hasDetails = active || input is SpeechInputState.Error || output is SpeechOutputState.Error ||
            notice != null || settings.busy || settings.error != null

    // The voice panel appears only when there is an interaction or a status to show.
    if (hasDetails) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (active) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(when {
                        listening -> "Listening…"
                        processing -> "Transcribing…"
                        reviewing -> "Review voice input"
                        else -> "Speaking…"
                    }, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    if (listening || processing || reviewing) TextButton(onClick = controller::discardTranscript) { Text("Discard") }
                    if (playing) TextButton(onClick = controller::stopPlayback) { Text("Stop audio") }
                }
                when (input) {
                    is SpeechInputState.Listening -> {
                        VoiceWaveform(input.rms)
                        if (input.partial.isNotBlank()) Text(input.partial, maxLines = 4)
                        Text("Tap mic to finish.", style = MaterialTheme.typography.labelSmall)
                    }
                    is SpeechInputState.Processing -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (input.partial.isNotBlank()) Text(input.partial, maxLines = 4)
                    }
                    is SpeechInputState.Result -> {
                        Text(input.transcript, Modifier.heightIn(max = 128.dp).verticalScroll(rememberScrollState()))
                        Text("Review before sending.", style = MaterialTheme.typography.labelSmall)
                        Button(enabled = enabled, onClick = { if (canInteractNow()) onAcceptTranscript(input.transcript) }) { Text("Use transcript") }
                    }
                    is SpeechInputState.Error -> Text(input.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    else -> Unit
                }
                if (output is SpeechOutputState.Error) Text(output.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (settings.busy) Text("Loading or saving voice preferences…", style = MaterialTheme.typography.labelSmall)
                settings.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    // Keep the idle composer clean. Explain speech processing before microphone use.
    val speechDisclosure = if (settings.value?.recognitionMode ==
        com.droidmind.assistant.core.voice.RecognitionMode.ON_DEVICE_ONLY) {
        "Voice input uses on-device recognition only. Read aloud may use online speech services."
    } else {
        "Android speech services may process audio or text online."
    }
    fun startVoiceInput() {
        if (!canInteractNow() || !enabled || settings.value == null || settings.busy ||
            processing || reviewing || requestingPermission) return
        if (MicrophonePermission.isGranted(context)) controller.startListening()
        else {
            requestingPermission = true
            permissionLauncher.launch(MicrophonePermission.NAME)
        }
    }
    LaunchedEffect(enabled) { if (!enabled) showSpeechDisclosure = false }
    if (showSpeechDisclosure && enabled) {
        AlertDialog(
            onDismissRequest = { showSpeechDisclosure = false },
            title = { Text("Voice input") },
            text = { Text(speechDisclosure) },
            confirmButton = {
                TextButton(onClick = {
                    showSpeechDisclosure = false
                    if (canInteractNow()) {
                        speechDisclosureAccepted = true
                        startVoiceInput()
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showSpeechDisclosure = false }) { Text("Cancel") }
            }
        )
    }
    // Expand inside the existing layout instead of a separate popup window.
    // This avoids popup focus/position problems on some Android devices.
    if (toolsExpanded && toolsEnabled) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 2.dp
        ) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        toolsExpanded = false
                        if (canInteractNow()) onOpenSettings()
                    }
                ) {
                    Text("Voice settings", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("›", style = MaterialTheme.typography.titleMedium)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        toolsExpanded = false
                        if (canInteractNow()) onOpenNotifications()
                    }
                ) {
                    Text("Notification settings", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("›", style = MaterialTheme.typography.titleMedium)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    toolsExpanded = false
                    if (canInteractNow()) onOpenMemory()
                }) {
                    Text("Personal memory", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("›", style = MaterialTheme.typography.titleMedium)
                }
                Text(speechDisclosure, Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    composer(
        {
            IconButton(
                enabled = toolsEnabled,
                onClick = { toolsExpanded = !toolsExpanded },
                modifier = Modifier.size(48.dp).semantics {
                    contentDescription = if (toolsExpanded) "Close assistant tools" else "Assistant tools menu"
                }
            ) {
                val color = LocalContentColor.current
                Canvas(Modifier.size(22.dp)) {
                    val stroke = 1.8.dp.toPx()
                    drawLine(color, Offset(size.width * .2f, size.height * .5f),
                        Offset(size.width * .8f, size.height * .5f), stroke, StrokeCap.Round)
                    if (!toolsExpanded) drawLine(color, Offset(size.width * .5f, size.height * .2f),
                        Offset(size.width * .5f, size.height * .8f), stroke, StrokeCap.Round)
                }
            }
        },
        {
            IconButton(
                enabled = enabled && settings.value != null && !settings.busy && !processing && !reviewing && !requestingPermission,
                onClick = {
                    if (canInteractNow()) {
                        if (listening) controller.finishListening()
                        else if (!speechDisclosureAccepted) {
                            toolsExpanded = false
                            showSpeechDisclosure = true
                        } else startVoiceInput()
                    }
                },
                modifier = Modifier.size(48.dp).semantics {
                    contentDescription = if (listening) "Finish voice recording" else "Start voice input"
                }
            ) { MicrophoneGlyph(listening) }
        }
    )
}

@Composable
private fun MicrophoneGlyph(listening: Boolean) {
    val color = if (listening) MaterialTheme.colorScheme.error else LocalContentColor.current
    Canvas(Modifier.size(21.dp)) {
        val w = size.width
        val h = size.height
        if (listening) {
            drawRect(color, Offset(w * .26f, h * .26f), androidx.compose.ui.geometry.Size(w * .48f, h * .48f))
        } else {
            val stroke = 2.dp.toPx()
            drawLine(color, Offset(w * .5f, h * .18f), Offset(w * .5f, h * .55f), stroke * 3, StrokeCap.Round)
            drawArc(color, 0f, 180f, false, Offset(w * .22f, h * .24f), androidx.compose.ui.geometry.Size(w * .56f, h * .52f), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round))
            drawLine(color, Offset(w * .5f, h * .76f), Offset(w * .5f, h * .9f), stroke, StrokeCap.Round)
        }
    }
}

/** RMS-responsive bars; an amplitude indicator, not a raw audio waveform. */
@Composable
private fun VoiceWaveform(rms: Float) {
    val level = ((rms + 2f) / 14f).coerceIn(0f, 1f)
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(30.dp).semantics { contentDescription = "Microphone audio level" }) {
        val count = 25
        val step = size.width / (count + 1)
        for (i in 0 until count) {
            val profile = .25f + .75f * abs(sin(i * 1.7f))
            val half = size.height * (.05f + .42f * level * profile)
            val x = step * (i + 1)
            drawLine(color, Offset(x, size.height / 2 - half), Offset(x, size.height / 2 + half), 3.dp.toPx(), StrokeCap.Round)
        }
    }
}
