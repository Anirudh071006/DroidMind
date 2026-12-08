package com.droidmind.assistant.presentation.notification

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.droidmind.assistant.core.notification.NotificationCloudSummary
import com.droidmind.assistant.core.notification.NotificationDashboardFilter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droidmind.assistant.core.notification.NotificationIntelligence as Intelligence
import com.droidmind.assistant.data.local.notification.NotificationCaptureRepository
import com.droidmind.assistant.di.NotificationSummaryEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect

/** No automatic cloud calls. Results stay in this composition, never in chat history or Room. */
@Composable
internal fun NotificationSummarySection(repository: NotificationCaptureRepository) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var period by remember { mutableStateOf(Intelligence.Period.TODAY) }
    val captureState by repository.state.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(NotificationDashboardFilter()) }
    var snapshot by remember { mutableStateOf<NotificationCaptureRepository.SummarySnapshot?>(null) }
    var reviewed by remember { mutableStateOf<NotificationCaptureRepository.SummarySnapshot?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf(false) }
    var revision by remember { mutableLongStateOf(0L) }
    fun reset() {
        revision++
        job?.cancel(); job = null; busy = false
        snapshot = null; reviewed = null; result = null; error = null
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) reset()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); reset() }
    }
    LaunchedEffect(snapshot?.generation) {
        val token = snapshot?.generation ?: return@LaunchedEffect
        while (true) {
            if (!repository.canUseSummary(token)) {
                reset(); error = "Notification access or consent changed. Refresh again."
                break
            }
            delay(500)
        }
    }
    Text("Notification insights", style = MaterialTheme.typography.titleLarge)
    Text("Refresh for a new snapshot.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    NotificationExpandableGroup("Activity filters", "${period.label} · ${if (filter.isUnfiltered) "All selected apps" else "Filters active"}", initiallyExpanded = true) {
        Intelligence.Period.entries.forEach { option ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = period == option, enabled = !busy, onClick = { reset(); period = option })
                Text(option.label, style = MaterialTheme.typography.bodyMedium)
            }
        }
        NotificationDashboardFilters(selected = captureState.selected, filter = filter, enabled = !busy,
            onChange = { reset(); filter = it })
    }
    Button(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
        reset(); busy = true; val token = revision; val requested = period; val requestedFilter = filter
        job = scope.launch {
            try {
                val next = repository.summarySnapshot(requested, requestedFilter)
                if (revision == token) {
                    snapshot = next
                    if (next == null) error = "Summary unavailable. Check capture consent and Android access."
                }
            } finally { if (revision == token) busy = false }
        }
    }) { Text("Refresh local summary") }
    snapshot?.let { captured ->
        val summary = captured.summary
        NotificationDashboardCards(summary)
        if (filter.isUnfiltered) {
            NotificationSettingsGroup("Gemini summary", "One-time consent required") {
                Text("Only aggregate category and priority counts are sent; app names, timestamps and messages stay local.", style = MaterialTheme.typography.bodySmall)
                FilledTonalButton(modifier = Modifier.fillMaxWidth(), enabled = !busy && summary.total > 0, onClick = { reviewed = captured }) {
                    Text("Review data for Gemini")
                }
            }
        } else Text("Filtered insights stay local. Reset filters to review an aggregate Gemini summary.")
    }
    if (busy) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        TextButton(onClick = { reset() }) { Text("Cancel") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    result?.let { text ->
        NotificationSettingsGroup("AI summary", "May be inaccurate") { Text(text, style = MaterialTheme.typography.bodyMedium) }
    }
    reviewed?.let { approvedSnapshot ->
        AlertDialog(onDismissRequest = { reviewed = null },
            title = { Text("Share aggregate counts with Gemini?") },
            text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text("This is a one-time network request. The provider may process the data remotely. No messages, app names, IDs or individual times are included.")
                Spacer(Modifier.height(8.dp))
                Text(approvedSnapshot.summary.cloudPayload())
            } },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                // Consume approval immediately and bind it to the reviewed immutable snapshot.
                if (reviewed !== approvedSnapshot || busy) return@TextButton
                reviewed = null; result = null; error = null; busy = true
                val token = ++revision
                job = scope.launch {
                    try {
                        if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
                            !repository.canUseSummary(approvedSnapshot.generation)) {
                            if (revision == token) error = "Consent changed. Refresh and review again."
                            return@launch
                        }
                        val ai = EntryPointAccessors.fromApplication(context,
                            NotificationSummaryEntryPoint::class.java).aiRepository()
                        val text = StringBuilder()
                        withTimeout(60_000L) {
                            ai.streamResponse(prompt = NotificationCloudSummary.prompt(approvedSnapshot.summary),
                                history = emptyList()).collect { chunk ->
                                check(text.length + chunk.length <= 4000) { "Summary exceeds display limit" }
                                text.append(chunk)
                            }
                        }
                        if (revision == token && repository.canUseSummary(approvedSnapshot.generation)) {
                            result = text.toString().trim().takeIf { it.isNotBlank() }
                            if (result == null) error = "Gemini returned no summary. Local insights remain available."
                        }
                    } catch (_: TimeoutCancellationException) {
                        if (revision == token) error = "Gemini timed out. Local insights remain available."
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        if (revision == token) error = "Gemini summary unavailable. Local insights remain available."
                    } finally { if (revision == token) busy = false }
                }
            }) { Text("Send once") } },
            dismissButton = { TextButton(onClick = { reviewed = null }) { Text("Cancel") } })
    }
}
