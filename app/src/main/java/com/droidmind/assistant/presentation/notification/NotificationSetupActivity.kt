package com.droidmind.assistant.presentation.notification

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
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
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) {
                NotificationChevron(back = true)
            }
            Text("Notifications", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val captureActive = state.ready && state.enabled && state.granted && !state.error
            val accessStatus = when {
                Build.VERSION.SDK_INT < 27 -> "Unsupported Android version"
                !state.ready -> "Loading access status…"
                state.error -> "Storage unavailable"
                !state.granted -> "Android access not granted"
                captureActive -> "Capture enabled"
                else -> "Capture off"
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NotificationMetric("Stored events", state.count.toString(), Modifier.weight(1f))
                NotificationMetric("Selected apps", state.selected.size.toString(), Modifier.weight(1f))
            }
            if (state.error) Text("Storage unavailable. Capture paused; revoke Android access if you cannot disable it here.", color = MaterialTheme.colorScheme.error)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            NotificationExpandableGroup("Access & privacy", accessStatus, initiallyExpanded = !captureActive) {
                Text("Android access is separate from capture consent.", style = MaterialTheme.typography.bodySmall)
                Text("Android notification access is broad. DroidMind stores only app name, category, timestamp and a hashed event ID for selected apps. Message text and old notifications are not collected. Optional Gemini summaries share reviewed aggregate counts only after approval.", style = MaterialTheme.typography.bodySmall)
                Text(if (Build.VERSION.SDK_INT < 27) "This setup requires Android 8.1 or later."
                else if (state.granted) "Android access: granted" else "Android access: not granted")
                OutlinedButton(enabled = !busy && Build.VERSION.SDK_INT >= 27, onClick = {
                    if (!onSettings()) message = "Notification access settings could not be opened."
                }) { Text("Open Android notification access") }
            }
            NotificationExpandableGroup("Included apps", "${selected.size} selected · ${if (state.enabled) "Capture on" else "Capture off"}", initiallyExpanded = !captureActive) {
                Policy.supportedApps.forEach { (packageName, label) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = packageName in selected, enabled = state.ready && !busy,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + packageName else selected - packageName
                            })
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text("Changing selected apps or disabling capture deletes existing metadata. Changes apply when saved.", style = MaterialTheme.typography.bodySmall)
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
            NotificationExpandableGroup("Local storage", "Retention & deletion") {
                Text("Up to 500 events; older than 7 days removed when capture writes or setup refreshes. Notification updates can count as separate events.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { confirmClear = true }) { Text("Clear stored metadata") }
            }
            NotificationSettingsGroup("Recent activity", "Metadata only") {
                if (state.recent.isEmpty()) Text("No stored events.", style = MaterialTheme.typography.bodyMedium)
                state.recent.forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val app = Policy.supportedApps[row.packageName] ?: "Selected app"
                        Surface(modifier = Modifier.size(38.dp), shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(app.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(app, style = MaterialTheme.typography.titleSmall)
                            Text(row.category, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(DateFormat.getDateTimeInstance().format(Date(row.postedAt)),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (captureActive && !busy) {
                key(state.generation) { NotificationSummarySection(repository) }
            }
            Spacer(Modifier.height(12.dp))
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
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun NotificationMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun NotificationExpandableGroup(
    title: String,
    subtitle: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth()) {
            Surface(onClick = { expanded = !expanded }, color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    NotificationChevron(expanded = expanded)
                }
            }
            if (expanded) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
internal fun NotificationChevron(back: Boolean = false, expanded: Boolean = false) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 1.8.dp.toPx()
        fun line(x: Float, y: Float, ex: Float, ey: Float) = drawLine(color,
            Offset(x * w, y * h), Offset(ex * w, ey * h), strokeWidth = stroke, cap = StrokeCap.Round)
        if (back) {
            line(.72f, .16f, .32f, .50f); line(.32f, .50f, .72f, .84f)
        } else {
            val edge = if (expanded) .65f else .35f
            val center = if (expanded) .35f else .65f
            line(.20f, edge, .50f, center); line(.50f, center, .80f, edge)
        }
    }
}
