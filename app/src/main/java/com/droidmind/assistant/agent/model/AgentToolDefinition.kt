
package com.droidmind.assistant.agent.model

// ============================================
// SUPPORTED PARAMETER TYPES
// ============================================

enum class AgentParameterType {

    STRING,

    INTEGER,

    NUMBER,

    BOOLEAN
}

// ============================================
// TOOL RISK CLASSIFICATION
// ============================================

enum class AgentToolRisk {

    READ_ONLY,

    USER_VISIBLE_ACTION,

    DEVICE_STATE_CHANGE,

    SENSITIVE_ACTION
}

// ============================================
// INDIVIDUAL TOOL PARAMETER
// ============================================

data class AgentToolParameter(

    val name: String,

    val description: String,

    val type: AgentParameterType,

    val required: Boolean = true
)

// ============================================
// COMPLETE TOOL DEFINITION
// ============================================

data class AgentToolDefinition(

    val name: String,

    val description: String,

    val parameters: List<AgentToolParameter> =
        emptyList(),

    val risk: AgentToolRisk,

    val requiresConfirmation: Boolean = true
)
