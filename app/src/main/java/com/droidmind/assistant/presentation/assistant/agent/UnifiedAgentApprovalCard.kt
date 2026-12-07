package com.droidmind.assistant.presentation.assistant.agent

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.droidmind.assistant.agent.orchestrator.AgentApprovalPreview

@Composable
internal fun UnifiedAgentApprovalCard(approval: AgentApprovalPreview, enabled: Boolean, onDecision: (Boolean) -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Review requested action", style = MaterialTheme.typography.titleMedium)
            Text(approval.toolName.replace('_', ' '), style = MaterialTheme.typography.titleLarge)
            Text("Round ${approval.round} • Step ${approval.stepNumber} of ${approval.batchSize}")
            Text("Risk: ${approval.risk.name}", style = MaterialTheme.typography.labelMedium)
            Text("Original request", style = MaterialTheme.typography.labelMedium)
            SelectionContainer { Text(approval.userPrompt) }
            Text("Exact arguments", style = MaterialTheme.typography.labelMedium)
            SelectionContainer { Text(approval.arguments.toString()) }
            if (approval.sharesResultWithGemini) {
                Text("Approving allows this tool to run and its result to be sent to Gemini as part of the current batch.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("The action may open another app or change device state.")
            }
            Text("One-time approval. No automatic retry. Approval expires after five minutes.", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = enabled, onClick = { onDecision(false) }, modifier = Modifier.weight(1f)) { Text("Decline") }
                Button(enabled = enabled, onClick = { onDecision(true) }, modifier = Modifier.weight(1f)) { Text("Approve once") }
            }
        }
    }
}
