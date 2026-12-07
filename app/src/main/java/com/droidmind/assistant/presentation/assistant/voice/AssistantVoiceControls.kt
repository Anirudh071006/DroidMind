package com.droidmind.assistant.presentation.assistant.voice

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    var requestingPermission by remember { mutableStateOf(false) }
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

    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                enabled = enabled && settings.value != null && !settings.busy && !processing && !reviewing && !requestingPermission,
                onClick = {
                    if (canInteractNow()) {
                        if (listening) controller.finishListening()
                        else if (MicrophonePermission.isGranted(context)) controller.startListening()
                        else if (!requestingPermission) {
                            requestingPermission = true
                            permissionLauncher.launch(MicrophonePermission.NAME)
                        }
                    }
                },
                modifier = Modifier.semantics {
                    contentDescription = if (listening) "Finish voice recording" else "Start voice input"
                }
            ) { MicrophoneGlyph(listening) }
            Text(
                text = when {
                    listening -> "Listening..."
                    processing -> "Transcribing..."
                    reviewing -> "Review voice input"
                    else -> "Voice input"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge
            )
            if (!listening && !processing && !reviewing && !playing) {
                TextButton(enabled = enabled && !requestingPermission && !settings.busy, onClick = {
                    if (canInteractNow()) onOpenSettings()
                }) { Text("Voice settings") }
            }
            if (listening || processing || reviewing) {
                TextButton(onClick = controller::discardTranscript) { Text("Discard") }
            }
            if (playing) {
                TextButton(onClick = controller::stopPlayback) { Text("Stop audio") }
            }
        }
        when (input) {
            is SpeechInputState.Listening -> {
                VoiceWaveform(input.rms)
                if (input.partial.isNotBlank()) Text(input.partial, maxLines = 4)
                Text("Tap the microphone again to finish.", style = MaterialTheme.typography.labelSmall)
            }
            is SpeechInputState.Processing -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (input.partial.isNotBlank()) Text(input.partial, maxLines = 4)
            }
            is SpeechInputState.Result -> {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(input.transcript, Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState()))
                        Text("Add to your draft, edit it, then press Send.", style = MaterialTheme.typography.labelSmall)
                        Button(enabled = enabled, onClick = {
                            if (canInteractNow()) onAcceptTranscript(input.transcript)
                        }) { Text("Use transcript") }
                    }
                }
            }
            is SpeechInputState.Error -> Text(input.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            else -> Unit
        }
        if (output is SpeechOutputState.Error) {
            Text(output.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (settings.busy) Text("Loading or saving voice preferences…", style = MaterialTheme.typography.labelSmall)
        settings.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (enabled && input == SpeechInputState.Idle && !playing) {
            Text(
                if (settings.value?.recognitionMode == com.droidmind.assistant.core.voice.RecognitionMode.ON_DEVICE_ONLY)
                    "On-device recognition only. Read aloud may still use an online voice."
                else "System speech services may process audio or text online.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MicrophoneGlyph(listening: Boolean) {
    val color = if (listening) MaterialTheme.colorScheme.error else LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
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
    Canvas(Modifier.fillMaxWidth().height(36.dp).semantics { contentDescription = "Microphone audio level" }) {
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
