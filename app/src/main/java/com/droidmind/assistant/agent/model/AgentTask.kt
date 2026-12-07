
package com.droidmind.assistant.agent.model

import java.util.UUID

// ============================================
// AGENT TASK STATUS
// ============================================

enum class AgentTaskStatus {

    PENDING,

    PLANNING,

    READY,

    AWAITING_CONFIRMATION,

    EXECUTING,

    COMPLETED,

    PARTIALLY_COMPLETED,

    FAILED,

    CANCELLED
}

// ============================================
// AGENT TASK MODEL
// ============================================

data class AgentTask(

    val id: String =
        UUID.randomUUID().toString(),

    val userPrompt: String,

    val toolCalls: List<AgentToolCall> =
        emptyList(),

    val results: List<AgentToolResult> =
        emptyList(),

    val status: AgentTaskStatus =
        AgentTaskStatus.PENDING,

    val createdAt: Long =
        System.currentTimeMillis(),

    val updatedAt: Long = createdAt

) {

    // Total number of planned steps

    val totalSteps: Int

        get() = toolCalls.size

    // Number of processed steps

    val processedSteps: Int

        get() = results.size

    // Number of successfully processed steps

    val successfulSteps: Int

        get() = results.count {
            it.isSuccessful
        }

    // Task execution progress (0.0 to 1.0)

    val progress: Float

        get() = if (totalSteps == 0) {

            0f

        } else {

            (
                    processedSteps.toFloat() /
                            totalSteps
                    ).coerceIn(0f, 1f)
        }

    // Check whether task execution has ended

    val isFinished: Boolean

        get() =
            status == AgentTaskStatus.COMPLETED ||
                    status == AgentTaskStatus.PARTIALLY_COMPLETED ||
                    status == AgentTaskStatus.FAILED ||
                    status == AgentTaskStatus.CANCELLED
}
