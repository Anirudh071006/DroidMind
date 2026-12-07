
package com.droidmind.assistant.agent.tools.device

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolDefinition
import com.droidmind.assistant.agent.model.AgentToolResult
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus
import com.droidmind.assistant.agent.tools.AgentTool

import dagger.hilt.android.qualifiers.ApplicationContext

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

import javax.inject.Inject
import kotlin.math.roundToInt

class BatteryStatusTool @Inject constructor(
    @param:ApplicationContext
    private val context: Context

) : AgentTool {

    // ========================================
    // TOOL DEFINITION
    // ========================================

    override val definition =
        AgentToolDefinition(

            name = "get_battery_status",

            description =
                "Retrieves the current device battery " +
                        "percentage and charging status.",

            parameters = emptyList(),

            risk = AgentToolRisk.READ_ONLY,

            requiresConfirmation = false
        )

    // ========================================
    // EXECUTE BATTERY STATUS TOOL
    // ========================================

    override suspend fun execute(
        call: AgentToolCall
    ): AgentToolResult {

        // Defensive request validation

        if (
            call.toolName != definition.name ||
            call.arguments.isNotEmpty()
        ) {

            return failure(
                call = call,
                message = "Invalid battery status request.",
                status = AgentToolStatus.BLOCKED
            )
        }

        // Retrieve Android battery status

        val batteryIntent = try {

            context.registerReceiver(
                null,
                IntentFilter(
                    Intent.ACTION_BATTERY_CHANGED
                )
            )

        } catch (e: SecurityException) {

            return failure(
                call = call,
                message = "Access to battery status was denied.",
                status = AgentToolStatus.BLOCKED
            )
        }

        if (batteryIntent == null) {

            return failure(
                call = call,
                message = "Battery information is unavailable."
            )
        }

        // ====================================
        // RETRIEVE BATTERY LEVEL
        // ====================================

        val level = batteryIntent.getIntExtra(
            BatteryManager.EXTRA_LEVEL,
            -1
        )

        val scale = batteryIntent.getIntExtra(
            BatteryManager.EXTRA_SCALE,
            -1
        )

        if (
            scale <= 0 ||
            level < 0 ||
            level > scale
        ) {

            return failure(
                call = call,
                message = "Invalid battery level information."
            )
        }

        val percentage =
            (level * 100.0 / scale)
                .roundToInt()

        // ====================================
        // RETRIEVE CHARGING STATUS
        // ====================================

        val batteryStatus =
            batteryIntent.getIntExtra(

                BatteryManager.EXTRA_STATUS,

                BatteryManager.BATTERY_STATUS_UNKNOWN
            )

        val chargingStatus = when (batteryStatus) {

            BatteryManager.BATTERY_STATUS_CHARGING ->
                "charging"

            BatteryManager.BATTERY_STATUS_DISCHARGING ->
                "discharging"

            BatteryManager.BATTERY_STATUS_FULL ->
                "full"

            BatteryManager.BATTERY_STATUS_NOT_CHARGING ->
                "not_charging"

            else ->
                "unknown"
        }

        val isCharging = when (batteryStatus) {

            BatteryManager.BATTERY_STATUS_CHARGING ->
                true

            BatteryManager.BATTERY_STATUS_DISCHARGING,
            BatteryManager.BATTERY_STATUS_FULL,
            BatteryManager.BATTERY_STATUS_NOT_CHARGING ->
                false

            else ->
                null
        }

        // ====================================
        // RETRIEVE POWER SOURCE
        // ====================================

        val plugged = batteryIntent.getIntExtra(
            BatteryManager.EXTRA_PLUGGED,
            -1
        )

        val powerSource = when (plugged) {

            0 ->
                "battery"

            BatteryManager.BATTERY_PLUGGED_AC ->
                "ac"

            BatteryManager.BATTERY_PLUGGED_USB ->
                "usb"

            BatteryManager.BATTERY_PLUGGED_WIRELESS ->
                "wireless"

            else ->
                "unknown"
        }

        // ====================================
        // PREPARE HUMAN-READABLE RESPONSE
        // ====================================

        val statusMessage = when (chargingStatus) {

            "charging" ->
                "Your device is currently charging."

            "discharging" ->
                "Your device is currently discharging."

            "full" ->
                "Your battery is fully charged."

            "not_charging" ->
                "Your device is currently not charging."

            else ->
                "Charging status is unavailable."
        }

        // ====================================
        // STRUCTURED TOOL RESPONSE
        // ====================================

        return AgentToolResult(

            callId = call.id,

            toolName = definition.name,

            status = AgentToolStatus.COMPLETED,

            message =
                "Your battery level is $percentage%. " +
                        statusMessage,

            data = buildJsonObject {

                put(
                    "battery_percentage",
                    percentage
                )

                put(
                    "charging_status",
                    chargingStatus
                )

                if (isCharging != null) {

                    put(
                        "is_charging",
                        isCharging
                    )
                }

                put(
                    "power_source",
                    powerSource
                )
            }
        )
    }

    // ========================================
    // FAILURE RESPONSE
    // ========================================

    private fun failure(

        call: AgentToolCall,

        message: String,

        status: AgentToolStatus =
            AgentToolStatus.FAILED

    ): AgentToolResult {

        return AgentToolResult(

            callId = call.id,

            toolName = call.toolName,

            status = status,

            message = message
        )
    }
}
