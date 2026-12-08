package com.droidmind.assistant.presentation.routine

import android.Manifest
import android.app.NotificationManager
import android.app.AlarmManager
import android.net.Uri
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droidmind.assistant.core.routine.RoutineKind
import com.droidmind.assistant.core.routine.RoutinePolicy
import com.droidmind.assistant.data.local.routine.RoutineEntity
import com.droidmind.assistant.data.local.routine.RoutineRepository
import com.droidmind.assistant.data.local.routine.RoutineRunEntity
import com.droidmind.assistant.service.routine.RoutineActions
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Uses existing repository and its durable claims; no automatic enable on permission grant. */
@Composable
fun RoutineDashboardScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repository = remember(context.applicationContext) { RoutineRepository.get(context.applicationContext) }
    val routines by repository.routines.collectAsStateWithLifecycle(initialValue = emptyList())
    val history by repository.history.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var diagnostic by remember { mutableStateOf<String?>(null) }
    var historyPage by rememberSaveable { mutableStateOf(false) }
    var schedulerExpanded by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<RoutineEntity?>(null) }
    var delete by remember { mutableStateOf<RoutineEntity?>(null) }
    var clear by remember { mutableStateOf(false) }
    val manager = remember(context) { context.getSystemService(NotificationManager::class.java) }
    fun notificationsAvailable(): Boolean =
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                manager?.areNotificationsEnabled() == true &&
                manager?.getNotificationChannel(RoutineActions.CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    var canNotify by remember { mutableStateOf(notificationsAvailable()) }
    fun exactAvailable(): Boolean = Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    var canExact by remember { mutableStateOf(exactAvailable()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = notificationsAvailable()
    }
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canNotify = notificationsAvailable()
                canExact = exactAvailable()
                scope.launch {
                    try { repository.refreshWakeups() }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "Could not refresh routine triggers." }
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(repository) {
        try { repository.reconcile() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "Could not reconcile schedules. Tap Refresh scheduler." }
        finally { busy = false }
    }
    fun change(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        diagnostic = null
        scope.launch {
            try { work() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Could not finish the update. Check the current state and refresh the scheduler before trying again." }
            finally { busy = false }
        }
    }
    val titles = remember(routines) { routines.associate { it.id to it.title } }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        // Scrollable clearance, not a reserved strip outside the screen.
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Routines", modifier = Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                FilledIconButton(
                    onClick = { selected = null; editing = true },
                    enabled = !busy && routines.size < RoutinePolicy.MAX_ROUTINES,
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Create routine" }
                ) { RoutineGlyph(RoutineGlyphType.ADD) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoutineMetric("Total routines", routines.size.toString(), Modifier.weight(1f))
                RoutineMetric("Active", routines.count { it.enabled }.toString(), Modifier.weight(1f))
            }
        }
        item {
            RoutinePanel {
                Surface(
                    onClick = { schedulerExpanded = !schedulerExpanded },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Scheduler", style = MaterialTheme.typography.titleMedium)
                            Text(
                                when {
                                    !canNotify -> "Reminder notifications unavailable"
                                    !canExact -> "Inexact scheduling"
                                    else -> "Precise scheduling available"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!canNotify) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(Modifier.size(48.dp).semantics { contentDescription = if (schedulerExpanded) "Collapse scheduler" else "Expand scheduler" }, contentAlignment = Alignment.Center) {
                            RoutineGlyph(if (schedulerExpanded) RoutineGlyphType.UP else RoutineGlyphType.DOWN)
                        }
                    }
                }
                if (schedulerExpanded) {
                    Text("Reminders use alarms. Battery checks use background work. A 15-minute recovery sweep is enabled. Android may delay execution.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { change { repository.reconcile(); canNotify = notificationsAvailable(); canExact = exactAvailable() } }, enabled = !busy) { Text("Refresh scheduler") }
                    Text(if (canExact) "Precise reminder scheduling available (delivery can still be delayed)."
                    else "Exact alarm access unavailable; reminders use inexact scheduling.",
                        style = MaterialTheme.typography.bodySmall)
                    if (Build.VERSION.SDK_INT >= 31 && !canExact) {
                        OutlinedButton(enabled = !busy, onClick = {
                            try { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:${context.packageName}"))) }
                            catch (_: Exception) { error = "Open Android Settings > Special app access > Alarms & reminders." }
                        }) { Text("Allow precise reminders") }
                    }
                    Text("Enable before the scheduled time. Battery checks appear in history only.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = {
                        change {
                            val result = RoutineActions(context.applicationContext).testReminder()
                            diagnostic = result.detail
                            canNotify = notificationsAvailable()
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Send test notification") }
                    OutlinedButton(onClick = {
                        change {
                            diagnostic = repository.runDue()
                            historyPage = true
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Check due routines now") }
                    diagnostic?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (!canNotify) {
                        Text("Reminder notifications are unavailable. Battery checks still work.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            OutlinedButton(enabled = !busy, onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
                        }
                        OutlinedButton(enabled = !busy, onClick = {
                            try { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                            catch (_: Exception) { error = "Open Android Settings > Apps > DroidMind > Notifications." }
                        }) { Text("Notification settings") }
                    }
                }
            }
        }
        if (busy) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        error?.let { message -> item { Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) } }
        item {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(4.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RoutineTab("My routines", !historyPage, { historyPage = false }, Modifier.weight(1f))
                    RoutineTab("History", historyPage, { historyPage = true }, Modifier.weight(1f))
                }
            }
        }
        if (!historyPage) {
            if (routines.isEmpty() && !busy) item {
                RoutinePanel {
                    Text("No routines yet", style = MaterialTheme.typography.titleMedium)
                    Text("Create a reminder or battery check, then enable it.", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { selected = null; editing = true }) { Text("Create routine") }
                }
            }
            items(routines, key = { it.id }) { row ->
                RoutinePanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(RoutineUiPolicy.kindLabel(row.kind), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = row.enabled, enabled = !busy, modifier = Modifier.semantics { contentDescription = "Enable ${row.title}" }, onCheckedChange = { enable ->
                            if (enable && row.kind == RoutineKind.REMINDER.name && !notificationsAvailable()) {
                                canNotify = false
                                error = "Allow reminder notifications first, then enable this routine manually."
                            } else change { check(repository.setEnabled(row.id, enable)) }
                        })
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(RoutineUiPolicy.timeLabel(row.hour, row.minute), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium)
                            Text(RoutineUiPolicy.dayLabel(row.daysMask), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { selected = row; editing = true }, enabled = !busy,
                            modifier = Modifier.semantics { contentDescription = "Edit ${row.title}" }) {
                            RoutineGlyph(RoutineGlyphType.EDIT)
                        }
                        var menuExpanded by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menuExpanded = true }, enabled = !busy,
                                modifier = Modifier.semantics { contentDescription = "More options for ${row.title}" }) {
                                RoutineGlyph(RoutineGlyphType.MORE)
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, enabled = !busy,
                                    onClick = { menuExpanded = false; delete = row })
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${history.size} retained executions", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { clear = true }, enabled = !busy && history.isNotEmpty()) { Text("Clear history") }
                }
            }
            if (history.isEmpty()) item { RoutinePanel { Text("No execution history", style = MaterialTheme.typography.titleSmall); Text("Enabled schedules appear here after they run.", style = MaterialTheme.typography.bodySmall) } }
            items(history, key = { "${it.routineId}:${it.localDay}" }) { run ->
                RoutineHistoryCard(run, titles[run.routineId] ?: "Routine")
            }
            item { Text("History keeps up to 200 records for 30 days. Clearing it does not reset execution claims.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    if (editing) RoutineEditorDialog(initial = selected, onDismiss = { editing = false }, onSave = { spec ->
        val id = selected?.id
        editing = false
        change { if (id == null) { repository.create(spec) } else { check(repository.edit(id, spec)) } }
    })
    delete?.let { row ->
        AlertDialog(onDismissRequest = { delete = null }, title = { Text("Delete routine?") },
            text = { Text("Delete '${row.title}', its schedule and associated execution history? Already submitted notifications are not withdrawn.") },
            confirmButton = { TextButton(onClick = { delete = null; change { repository.delete(row.id) } }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Cancel") } })
    }
    if (clear) AlertDialog(onDismissRequest = { clear = false }, title = { Text("Clear execution history?") },
        text = { Text("This deletes local execution logs, not your routines. Already claimed occurrences will not run again.") },
        confirmButton = { TextButton(onClick = { clear = false; change { repository.clearHistory() } }) { Text("Clear", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { clear = false }) { Text("Cancel") } })
}

@Composable
internal fun RoutinePanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun RoutineMetric(label: String, value: String, modifier: Modifier = Modifier) {
    RoutinePanel(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RoutineHistoryCard(run: RoutineRunEntity, title: String) {
    val time = remember(run.startedAt) { DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.getDefault())
        .format(Instant.ofEpochMilli(run.startedAt).atZone(ZoneId.systemDefault())) }
    RoutinePanel {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(RoutineUiPolicy.statusLabel(run.status), style = MaterialTheme.typography.labelLarge,
            color = if (run.status in listOf("FAILED", "BLOCKED", "INTERRUPTED")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        Text(run.detail, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun RoutineTab(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private enum class RoutineGlyphType { ADD, EDIT, MORE, UP, DOWN }

@Composable
private fun RoutineGlyph(type: RoutineGlyphType) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(22.dp)) {
        fun point(x: Float, y: Float) = Offset(size.width * x, size.height * y)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, point(x1, y1), point(x2, y2), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        }
        when (type) {
            RoutineGlyphType.ADD -> {
                line(.5f, .18f, .5f, .82f)
                line(.18f, .5f, .82f, .5f)
            }
            RoutineGlyphType.EDIT -> {
                line(.18f, .66f, .68f, .16f)
                line(.68f, .16f, .84f, .32f)
                line(.84f, .32f, .34f, .82f)
                line(.34f, .82f, .13f, .87f)
                line(.13f, .87f, .18f, .66f)
                line(.59f, .25f, .75f, .41f)
            }
            RoutineGlyphType.MORE -> {
                for (y in listOf(.24f, .5f, .76f)) drawCircle(color, radius = 1.65.dp.toPx(), center = point(.5f, y))
            }
            RoutineGlyphType.UP -> { line(.23f, .62f, .5f, .35f); line(.5f, .35f, .77f, .62f) }
            RoutineGlyphType.DOWN -> { line(.23f, .38f, .5f, .65f); line(.5f, .65f, .77f, .38f) }
        }
    }
}
