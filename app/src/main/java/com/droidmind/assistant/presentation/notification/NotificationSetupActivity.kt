package com.droidmind.assistant.presentation.notification

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.droidmind.assistant.core.notification.NotificationCapturePolicy as Policy
import com.droidmind.assistant.data.local.notification.NotificationCaptureRepository
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

/** Explicit user-facing setup, never launched from the listener. */
class NotificationSetupActivity : ComponentActivity() {
    private val repository by lazy { NotificationCaptureRepository.get(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    NotificationSetup(repository, onBack = { finish() }, onSettings = {
                        try {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            true
                        } catch (_: RuntimeException) { false }
                    })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { repository.refresh() }
    }
}

@Composable
private fun NotificationSetup(repository: NotificationCaptureRepository,
                              onBack: () -> Unit, onSettings: () -> Boolean) {
    val state by repository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    LaunchedEffect(state.generation, state.ready, state.selected) {
        if (state.ready) selected = state.selected
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("Back to Assistant") }
        Text("Notification Intelligence", style = MaterialTheme.typography.headlineSmall)
        Text("Local metadata setup", style = MaterialTheme.typography.titleMedium)
        Text("Android notification access is broad. DroidMind stores only app name, category, timestamp and a hashed event ID for apps you select. It does not read message text or import old notifications. Optional Gemini summaries share only reviewed aggregate counts after explicit approval.")
        Text(if (Build.VERSION.SDK_INT < 27) "This setup requires Android 8.1 or later."
             else if (state.granted) "Android access: granted" else "Android access: not granted")
        OutlinedButton(enabled = !busy && Build.VERSION.SDK_INT >= 27, onClick = {
            if (!onSettings()) message = "Notification access settings could not be opened."
        }) { Text("Open Android notification access") }
        Text("Choose applications", style = MaterialTheme.typography.titleMedium)
        Policy.supportedApps.forEach { (packageName, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = packageName in selected, enabled = state.ready && !busy,
                    onCheckedChange = { checked ->
                        selected = if (checked) selected + packageName else selected - packageName
                    })
                Text(label)
            }
        }
        Text("Capture: ${if (state.enabled) "enabled" else "off"}. Changes apply when you save. Changing selected apps or disabling capture deletes existing metadata.")
        Button(enabled = state.ready && state.granted && selected.isNotEmpty() && !busy,
            onClick = {
                val requested = selected.toSet()
                busy = true
                scope.launch {
                    try {
                        message = if (repository.configure(true, requested)) "Capture enabled for selected apps."
                        else "Capture was not enabled. Check Android access and storage."
                    } finally { busy = false }
                }
            }) { Text("Enable / save selected apps") }
        OutlinedButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    message = if (repository.configure(false, selected)) "Capture disabled and history cleared."
                    else "Could not save changes. Revoke Android access to stop capture."
                } finally { busy = false }
            }
        }) { Text("Disable capture and clear history") }
        HorizontalDivider()
        Text("Stored events: ${state.count}", style = MaterialTheme.typography.titleMedium)
        Text("Up to 500 events; older than 7 days removed when capture writes or setup refreshes. Notification updates can count as separate events.")
        if (state.ready && state.enabled && state.granted && !state.error && !busy) {
            key(state.generation) { NotificationSummarySection(repository) }
        }
        HorizontalDivider()
        state.recent.forEach { row ->
            Text("${Policy.supportedApps[row.packageName] ?: "Selected app"} · ${row.category} · ${DateFormat.getDateTimeInstance().format(Date(row.postedAt))}")
        }
        OutlinedButton(enabled = !busy, onClick = { confirmClear = true }) { Text("Clear stored metadata") }
        if (state.error) Text("Storage unavailable. Capture paused; revoke Android access if you cannot disable it here.", color = MaterialTheme.colorScheme.error)
        message?.let { Text(it) }
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
        title = { Text("Clear history?") },
        text = { Text("All stored notification metadata will be deleted. If capture is enabled, new events may still be collected.") },
        confirmButton = { TextButton(onClick = {
            confirmClear = false; busy = true
            scope.launch { try {
                message = if (repository.clear()) "History cleared." else "Unable to clear history."
            } finally { busy = false } }
        }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } })
}
