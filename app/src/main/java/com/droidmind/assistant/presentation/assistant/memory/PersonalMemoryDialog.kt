package com.droidmind.assistant.presentation.assistant.memory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.droidmind.assistant.core.memory.MemoryPolicy as Policy
import com.droidmind.assistant.data.local.memory.PersonalMemoryRepository
import com.droidmind.assistant.data.local.memory.PersonalMemoryEntity
import com.droidmind.assistant.data.local.memory.asItem
import com.droidmind.assistant.di.MemoryAiEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private data class EditMemory(val id: String?, val label: String, val value: String)
private data class ReviewContext(val items: List<Policy.Item>, val prompt: String)

/** All memory interactions are transient and outside persistent chat and agent tool execution. */
@Composable
internal fun PersonalMemoryDialog(request: Policy.Request, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val repository = remember(context) { PersonalMemoryRepository.get(context) }
    val rows by repository.memories.collectAsStateWithLifecycle(initialValue = emptyList())
    val items = rows.map { it.asItem() }
    val scope = rememberCoroutineScope()
    var editing by remember(request) { mutableStateOf<EditMemory?>(
        (request as? Policy.Request.Save)?.let { EditMemory(null, "Preference", it.value) }) }
    var query by remember(request) { mutableStateOf((request as? Policy.Request.Forget)?.search.orEmpty()) }
    var asking by remember(request) { mutableStateOf(request is Policy.Request.Ask) }
    var question by remember(request) { mutableStateOf((request as? Policy.Request.Ask)?.question.orEmpty()) }
    var selected by remember(request) { mutableStateOf<Set<String>>(emptySet()) }
    var review by remember { mutableStateOf<ReviewContext?>(null) }
    var deleting by remember { mutableStateOf<PersonalMemoryEntity?>(null) }
    var clearConfirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember(request) { mutableStateOf<String?>(
        when (request) {
            is Policy.Request.Forget -> "Review matching records and choose Delete. Nothing has been removed."
            Policy.Request.Help -> "Use Remember that …, Show my memories, Forget …, or Ask with memory: …"
            else -> null
        }) }
    var answer by remember { mutableStateOf<String?>(null) }
    val foreground = { lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }

    fun mutate(action: suspend () -> Unit) {
        if (busy || !foreground()) return
        busy = true; notice = null; answer = null; review = null
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: IllegalArgumentException) { notice = e.message ?: "Invalid memory." }
            catch (_: Exception) { notice = "Local memory operation failed." }
            finally { busy = false }
        }
    }

    fun sendReviewed(snapshot: ReviewContext) {
        if (busy || review !== snapshot || !foreground()) return
        review = null; busy = true; notice = null; answer = null
        scope.launch {
            try {
                if (!repository.stillCurrent(snapshot.items) || !foreground()) {
                    notice = "Saved memory changed. Review again before sharing."
                    return@launch
                }
                val ai = EntryPointAccessors.fromApplication(context, MemoryAiEntryPoint::class.java).aiRepository()
                val result = StringBuilder()
                withTimeout(60_000L) {
                    ai.streamResponse(prompt = snapshot.prompt, history = emptyList()).collect { chunk ->
                        check(result.length + chunk.length <= 6000)
                        result.append(chunk)
                    }
                }
                answer = result.toString().trim().takeIf { it.isNotBlank() }
                if (answer == null) notice = "No answer returned."
            } catch (_: TimeoutCancellationException) { notice = "Gemini timed out." }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = "Gemini response unavailable. Local memory is unaffected." }
            finally { busy = false }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Personal memory", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 510.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Saved on this device. Ordinary chats never receive these records automatically.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                val draft = editing
                val remove = deleting
                val approved = review
                when {
                    draft != null -> {
                        Text(if (draft.id == null) "Review new memory" else "Edit memory", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(draft.label, { editing = draft.copy(label = it.take(Policy.MAX_LABEL)) },
                            label = { Text("Label") }, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(draft.value, { editing = draft.copy(value = it.take(Policy.MAX_VALUE)) },
                            label = { Text("Information to remember") }, minLines = 2, enabled = !busy, modifier = Modifier.fillMaxWidth())
                        Text("Avoid passwords, OTPs, account numbers or other sensitive details.", style = MaterialTheme.typography.bodySmall)
                        Button(enabled = !busy && draft.label.isNotBlank() && draft.value.isNotBlank(), modifier = Modifier.fillMaxWidth(),
                            onClick = { mutate { repository.save(draft.id, draft.label, draft.value); editing = null; query = ""; notice = "Saved locally." } }) { Text("Approve & save") }
                        TextButton(enabled = !busy, onClick = { editing = null }) { Text("Cancel edit") }
                    }
                    remove != null -> {
                        Text("Delete this saved memory?", style = MaterialTheme.typography.titleMedium)
                        Text(remove.label); Text(remove.value)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(enabled = !busy, onClick = { deleting = null }) { Text("Cancel") }
                            Button(enabled = !busy, onClick = { mutate { repository.delete(remove.id); deleting = null; notice = "Memory deleted locally." } }) { Text("Delete") }
                        }
                    }
                    clearConfirm -> {
                        Text("Delete all saved memories? This cannot be undone. Existing chats and already-shared cloud requests are not deleted.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(enabled = !busy, onClick = { clearConfirm = false }) { Text("Cancel") }
                            Button(enabled = !busy, onClick = { mutate { repository.clear(); clearConfirm = false; selected = emptySet(); notice = "All saved memories deleted locally." } }) { Text("Delete all") }
                        }
                    }
                    approved != null -> {
                        Text("Review the exact request", style = MaterialTheme.typography.titleMedium)
                        Text("Sending will share your question and these selected memories with Gemini once. Closing cannot retract data already sent.", style = MaterialTheme.typography.bodySmall)
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Text(approved.prompt, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                        }
                        Button(enabled = !busy, onClick = { sendReviewed(approved) }, modifier = Modifier.fillMaxWidth()) { Text("Send once to Gemini") }
                        TextButton(onClick = { review = null }) { Text("Cancel sharing") }
                    }
                    asking -> {
                        Text("Ask with memory", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(question, { question = it.take(Policy.MAX_QUESTION); selected = emptySet(); answer = null },
                            label = { Text("Your question") }, enabled = !busy, modifier = Modifier.fillMaxWidth(), minLines = 2)
                        Text("Choose up to ${Policy.MAX_CONTEXT} records. Nothing is sent until you approve the preview.", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(enabled = !busy && question.isNotBlank(), modifier = Modifier.fillMaxWidth(),
                            onClick = { selected = Policy.relevant(items, question).map { it.id }.toSet(); answer = null }) { Text("Suggest relevant memories") }
                        if (items.isEmpty()) Text("No saved memories yet.")
                        for (item in items) {
                            val checked = item.id in selected
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked, { on -> selected = if (on) selected + item.id else selected - item.id; answer = null },
                                    enabled = !busy && (checked || selected.size < Policy.MAX_CONTEXT))
                                Column(Modifier.weight(1f)) { Text(item.label, style = MaterialTheme.typography.titleSmall); Text(item.value, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                        Button(enabled = !busy && question.isNotBlank() && selected.isNotEmpty(), modifier = Modifier.fillMaxWidth(), onClick = {
                            val chosen = items.filter { it.id in selected }
                            try { review = ReviewContext(chosen, Policy.prompt(question, chosen)); answer = null; notice = null }
                            catch (_: IllegalArgumentException) { notice = "Choose valid memories and a valid question." }
                        }) { Text("Review data to share") }
                        answer?.let { text ->
                            HorizontalDivider(); Text("Gemini answer", style = MaterialTheme.typography.titleMedium); Text(text)
                            Text("Temporary answer · Not saved to chat history.", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(enabled = !busy, onClick = { asking = false; answer = null; selected = emptySet() }) { Text("Manage saved memories") }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${rows.size}/${Policy.MAX_MEMORIES} saved", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            TextButton(enabled = !busy && rows.size < Policy.MAX_MEMORIES, onClick = { editing = EditMemory(null, "", "") }) { Text("+ New") }
                        }
                        OutlinedTextField(query, { query = it.take(Policy.MAX_VALUE) }, label = { Text("Search memories") },
                            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                        val matches = rows.filter { Policy.matches(it.asItem(), query) }
                        if (matches.isEmpty()) Text("No matching saved memories.")
                        for (row in matches) {
                            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(row.label, style = MaterialTheme.typography.titleSmall)
                                    Text(row.value, style = MaterialTheme.typography.bodyMedium)
                                    Row {
                                        TextButton(enabled = !busy, onClick = { editing = EditMemory(row.id, row.label, row.value) }) { Text("Edit") }
                                        TextButton(enabled = !busy, onClick = { deleting = row }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                                    }
                                }
                            }
                        }
                        OutlinedButton(enabled = !busy && rows.isNotEmpty(), onClick = { asking = true; selected = emptySet(); notice = null },
                            modifier = Modifier.fillMaxWidth()) { Text("Ask with memory") }
                        TextButton(enabled = !busy && rows.isNotEmpty(), onClick = { clearConfirm = true }) { Text("Delete all memories", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (busy) "Close" else "Done") } }
    )
}
