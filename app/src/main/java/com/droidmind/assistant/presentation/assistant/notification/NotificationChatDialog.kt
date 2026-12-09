package com.droidmind.assistant.presentation.assistant.notification

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droidmind.assistant.core.notification.NotificationAccess
import com.droidmind.assistant.core.notification.NotificationChatQuery as Query
import com.droidmind.assistant.data.local.notification.NotificationCaptureRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** No chat persistence, no model call, no tool registration. Only explicit user-submitted local queries. */
@Composable
internal fun NotificationChatDialog(request: Query.Request, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val repository = remember(context) { NotificationCaptureRepository.get(context) }
    val state by repository.state.collectAsStateWithLifecycle()
    var answer by remember(request) { mutableStateOf<String?>(null) }
    var generation by remember(request) { mutableStateOf<Long?>(null) }
    var busy by remember(request) { mutableStateOf(true) }
    LaunchedEffect(request, repository) {
        try {
            when (request) {
                Query.Request.Unsupported -> answer = Query.help
                is Query.Request.Stats -> {
                    repository.refresh()
                    val snapshot = repository.summarySnapshot(request.period, request.filter)
                    if (snapshot == null || !repository.canUseSummary(snapshot.generation)) {
                        answer = "Local insights unavailable. Enable notification capture and select the requested app in Notification intelligence."
                    } else {
                        generation = snapshot.generation
                        answer = Query.format(request, snapshot.summary)
                    }
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { answer = "Local notification insights are unavailable." }
        finally { busy = false }
    }
    // Fail closed on observed consent changes; periodically re-check OS access while visible.
    LaunchedEffect(generation, state.generation, state.enabled, state.granted, state.error) {
        val token = generation ?: return@LaunchedEffect
        while (true) {
            if (!repository.canUseSummary(token)) {
                answer = "Notification access or consent changed. Submit a new query after reviewing settings."
                generation = null
                break
            }
            delay(500)
        }
    }
    val token = generation
    val visibleAnswer = if (token != null && (state.generation != token || !state.enabled || !state.granted ||
                state.error || !NotificationAccess.granted(context))) "Notification access or consent changed." else answer
    AlertDialog(onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Notification insights", style = MaterialTheme.typography.titleLarge) },
        containerColor = MaterialTheme.colorScheme.surface,
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Reading metadata…", style = MaterialTheme.typography.bodySmall) }
            else Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Text(visibleAnswer ?: "No local answer available.", Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
            }
            Text("Not saved in chat history or sent to Gemini.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}
