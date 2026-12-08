package com.droidmind.assistant.presentation.notification

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.droidmind.assistant.core.notification.NotificationCapturePolicy as Policy
import com.droidmind.assistant.core.notification.NotificationDashboardFilter as Filter
import com.droidmind.assistant.core.notification.NotificationIntelligence as I

@Composable
internal fun NotificationDashboardFilters(selected: Set<String>, filter: Filter, enabled: Boolean,
                                          onChange: (Filter) -> Unit) {
    val apps = listOf(null to "All selected apps") + Policy.supportedApps.filterKeys { it in selected }.toList()
    FilterMenu("App", apps, filter.packageName, enabled) { onChange(filter.copy(packageName = it)) }
    FilterMenu("Category", listOf(null to "All categories") + Filter.categories.map { it to it },
        filter.category, enabled) { onChange(filter.copy(category = it)) }
    FilterMenu("Priority", listOf(null to "All priorities") + I.Priority.entries.map { it to it.label },
        filter.priority, enabled) { onChange(filter.copy(priority = it)) }
    TextButton(enabled = enabled && !filter.isUnfiltered, onClick = { onChange(Filter()) }) { Text("Reset filters") }
}

@Composable
private fun <T> FilterMenu(label: String, choices: List<Pair<T?, String>>, selected: T?, enabled: Boolean,
                           onSelect: (T?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Surface(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(choices.firstOrNull { it.first == selected }?.second ?: "Unavailable", style = MaterialTheme.typography.bodyMedium)
                }
                NotificationChevron(expanded = expanded)
            }
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            choices.forEach { (value, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { expanded = false; onSelect(value) })
            }
        }
    }
}

@Composable
internal fun NotificationDashboardCards(summary: I.Summary) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(summary.period.label, style = MaterialTheme.typography.labelLarge)
            Text(summary.total.toString(), style = MaterialTheme.typography.displaySmall)
            Text("Events in snapshot", style = MaterialTheme.typography.bodyMedium)
            I.Priority.entries.forEach { priority ->
                CountBar(priority.label, summary.byPriority.getValue(priority), summary.total)
            }
            Text("Category-based estimates only; not actual urgency.", style = MaterialTheme.typography.bodySmall)
        }
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("By application", style = MaterialTheme.typography.titleMedium)
            if (summary.byApp.isEmpty()) Text("No events match these filters.")
            summary.byApp.entries.sortedByDescending { it.value }.forEach { (app, count) ->
                CountBar(app, count, summary.total)
            }
        }
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("By category", style = MaterialTheme.typography.titleMedium)
            if (summary.byCategory.isEmpty()) Text("No matching categories.")
            summary.byCategory.entries.sortedByDescending { it.value }.forEach { (category, count) ->
                CountBar(category, count, summary.total)
            }
        }
    }
    NotificationSettingsGroup("Local summary", "No network request") {
        Text(summary.localText(), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CountBar(label: String, count: Int, total: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(count.toString(), style = MaterialTheme.typography.labelLarge)
    }
    LinearProgressIndicator(progress = { if (total == 0) 0f else (count.toFloat() / total).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(6.dp),
        color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
}
