package com.droidmind.assistant.presentation.routine

import android.app.TimePickerDialog
import java.time.LocalTime
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.droidmind.assistant.core.routine.RoutineKind
import com.droidmind.assistant.core.routine.RoutinePolicy
import com.droidmind.assistant.core.routine.RoutineSpec
import com.droidmind.assistant.data.local.routine.RoutineEntity

@Composable
internal fun RoutineEditorDialog(initial: RoutineEntity?, onDismiss: () -> Unit, onSave: (RoutineSpec) -> Unit) {
    val context = LocalContext.current
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var kind by remember(initial) { mutableStateOf(initial?.kind?.let { runCatching { RoutineKind.valueOf(it) }.getOrNull() } ?: RoutineKind.REMINDER) }
    val defaultTime = remember(initial) { LocalTime.now().plusMinutes(5) }
    var hour by remember(initial) { mutableIntStateOf(initial?.hour ?: defaultTime.hour) }
    var minute by remember(initial) { mutableIntStateOf(initial?.minute ?: defaultTime.minute) }
    var mask by remember(initial) { mutableIntStateOf(initial?.daysMask ?: RoutinePolicy.DAILY) }
    var picker by remember { mutableStateOf(false) }
    val spec = RoutineUiPolicy.toSpec(title, kind, hour, minute, mask)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Create routine" else "Edit routine") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { if (it.length <= 80 && it.none { ch -> ch.isISOControl() }) title = it },
                    label = { Text("Routine name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Action", style = MaterialTheme.typography.labelLarge)
                Column(Modifier.selectableGroup()) {
                    RoutineKind.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected = kind == option, role = Role.RadioButton, onClick = { kind = option }),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = kind == option, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(RoutineUiPolicy.kindLabel(option.name), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Text(if (kind == RoutineKind.REMINDER) "Posts a local reminder." else "Records battery percentage in history.", style = MaterialTheme.typography.bodySmall)
                Text("Time", style = MaterialTheme.typography.labelLarge)
                FilledTonalButton(onClick = { picker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(RoutineUiPolicy.timeLabel(hour, minute), style = MaterialTheme.typography.titleLarge)
                }
                Text("Repeat", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mask == RoutinePolicy.DAILY, onClick = { mask = RoutinePolicy.DAILY }, label = { Text("Daily") })
                    FilterChip(selected = mask == RoutinePolicy.WEEKDAYS, onClick = { mask = RoutinePolicy.WEEKDAYS }, label = { Text("Weekdays") })
                }
                RoutineUiPolicy.days.indices.chunked(3).forEach { indices ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        indices.forEach { day ->
                            FilterChip(selected = mask and (1 shl day) != 0, onClick = { mask = RoutineUiPolicy.toggleDay(mask, day) }, label = { Text(RoutineUiPolicy.days[day]) })
                        }
                    }
                }
                if (mask == 0) Text("Select at least one day.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Text("Enable before the scheduled time. Past occurrences are not replayed. Android may delay delivery.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(enabled = spec != null && !picker, onClick = { spec?.let(onSave) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
    if (picker) DisposableEffect(context) {
        val dialog = TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, false)
        dialog.setOnDismissListener { picker = false }
        dialog.show()
        onDispose { dialog.setOnDismissListener(null); dialog.dismiss() }
    }
}
