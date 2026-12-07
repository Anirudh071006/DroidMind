package com.droidmind.assistant.agent.executor

import android.content.Context
import android.content.pm.PackageManager
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.planner.PlannedAgentStep
import com.droidmind.assistant.agent.tools.AgentToolRegistry
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

interface AgentPermissionChecker {
    fun hasAlarmPermission(): Boolean
}

class AndroidAgentPermissionChecker @Inject constructor(
    @ApplicationContext private val context: Context
) : AgentPermissionChecker {
    override fun hasAlarmPermission(): Boolean =
        context.checkSelfPermission("com.android.alarm.permission.SET_ALARM") ==
            PackageManager.PERMISSION_GRANTED
}

/** Fails closed for unknown tools or mismatched registry metadata. */
class AgentExecutionGuard @Inject constructor(
    private val registry: AgentToolRegistry,
    private val permissions: AgentPermissionChecker
) {
    internal fun rejection(step: PlannedAgentStep): String? {
        val call = step.call
        val expected = when (call.toolName) {
            "get_battery_status", "get_date_time", "calculate" -> AgentToolRisk.READ_ONLY
            "open_app", "open_settings", "search_web" -> AgentToolRisk.USER_VISIBLE_ACTION
            "set_alarm", "set_timer" -> AgentToolRisk.DEVICE_STATE_CHANGE
            else -> return "This tool is not authorized by the execution policy."
        }
        val definition = registry.getDefinition(call.toolName)
            ?: return "The requested tool is unavailable."
        if (registry.getTool(call.toolName) == null || !registry.validateCall(call).isValid) {
            return "The tool arguments are invalid."
        }
        if (step.risk != expected || definition.risk != expected ||
            step.requiresConfirmation != definition.requiresConfirmation ||
            (expected != AgentToolRisk.READ_ONLY && !definition.requiresConfirmation)) {
            return "Tool safety metadata does not match the execution policy."
        }
        if (expected == AgentToolRisk.DEVICE_STATE_CHANGE) {
            if (!permissions.hasAlarmPermission()) return "Alarm and timer permission is unavailable."
            if (call.toolName == "set_alarm") {
                val hour = call.arguments["hour"]?.jsonPrimitive?.intOrNull
                val minute = call.arguments["minute"]?.jsonPrimitive?.intOrNull
                if (hour == null || minute == null || hour !in 0..23 || minute !in 0..59) {
                    return "Invalid alarm time."
                }
            } else {
                val seconds = call.arguments["duration_seconds"]?.jsonPrimitive?.intOrNull
                if (seconds == null || seconds !in 1..86400) return "Invalid timer duration."
            }
        }
        return null
    }
}
