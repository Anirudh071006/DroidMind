package com.droidmind.assistant.presentation.notification

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import com.droidmind.assistant.ui.theme.DroidMindNeutralPalette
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
            val dark = if (intent.hasExtra(DroidMindNeutralPalette.EXTRA_DARK_THEME))
                intent.getBooleanExtra(DroidMindNeutralPalette.EXTRA_DARK_THEME, false) else isSystemInDarkTheme()
            val palette = DroidMindNeutralPalette.scheme(dark)
            SideEffect {
                window.statusBarColor = palette.background.toArgb()
                window.navigationBarColor = palette.background.toArgb()
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = palette) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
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
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("Back") }
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("Notifications", style = MaterialTheme.typography.titleLarge)
                    Text("Intelligence & privacy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("LOCAL ACTIVITY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(state.count.toString(), style = MaterialTheme.typography.displaySmall)
                Text("Stored events", style = MaterialTheme.typography.titleSmall)
                Text(if (state.ready && state.enabled && state.granted && !state.error) "Capture enabled" else "Capture inactive", style = MaterialTheme.typography.bodySmall)
            }
        }
        NotificationSettingsGroup("Access & privacy", "Android access is separate from capture consent") {
        Text("Android notification access is broad. DroidMind stores only app name, category, timestamp and a hashed event ID for selected apps. Message text and old notifications are not collected. Optional Gemini summaries share reviewed aggregate counts only after approval.", style = MaterialTheme.typography.bodySmall)
        Text(if (Build.VERSION.SDK_INT < 27) "This setup requires Android 8.1 or later."
             else if (state.granted) "Android access: granted" else "Android access: not granted")
        OutlinedButton(enabled = !busy && Build.VERSION.SDK_INT >= 27, onClick = {
            if (!onSettings()) message = "Notification access settings could not be opened."
        }) { Text("Open Android notification access") }
        }
        NotificationSettingsGroup("Included apps", "Choose which applications may contribute metadata") {
        Policy.supportedApps.forEach { (packageName, label) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = packageName in selected, enabled = state.ready && !busy,
                    onCheckedChange = { checked ->
                        selected = if (checked) selected + packageName else selected - packageName
                    })
                Text(label, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text("Capture: ${if (state.enabled) "enabled" else "off"}. Changes apply when you save. Changing selected apps or disabling capture deletes existing metadata.")
        Button(modifier = Modifier.fillMaxWidth(), enabled = state.ready && state.granted && selected.isNotEmpty() && !busy,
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
        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    message = if (repository.configure(false, selected)) "Capture disabled and history cleared."
                    else "Could not save changes. Revoke Android access to stop capture."
                } finally { busy = false }
            }
        }) { Text("Disable capture and clear history") }
        }
        NotificationSettingsGroup("Local storage", "Retention & deletion") {
        Text("Up to 500 events; older than 7 days removed when capture writes or setup refreshes. Notification updates can count as separate events.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { confirmClear = true }) { Text("Clear stored metadata") }
        }
        if (state.ready && state.enabled && state.granted && !state.error && !busy) {
            key(state.generation) { NotificationSummarySection(repository) }
        }
        NotificationSettingsGroup("Recent activity", "Metadata only") {
            if (state.recent.isEmpty()) Text("No stored events.", style = MaterialTheme.typography.bodyMedium)
            state.recent.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(Policy.supportedApps[row.packageName] ?: "Selected app", style = MaterialTheme.typography.titleSmall)
                Text("${row.category} · ${DateFormat.getDateTimeInstance().format(Date(row.postedAt))}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (state.error) Text("Storage unavailable. Capture paused; revoke Android access if you cannot disable it here.", color = MaterialTheme.colorScheme.error)
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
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

@Composable
internal fun NotificationSettingsGroup(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth(), colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
