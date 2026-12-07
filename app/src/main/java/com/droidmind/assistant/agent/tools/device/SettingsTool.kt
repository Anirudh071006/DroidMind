
package com.droidmind.assistant.agent.tools.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.validation.AgentArgumentValidator

import dagger.hilt.android.qualifiers.ApplicationContext

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import java.util.Locale
import javax.inject.Inject

class SettingsTool internal constructor(

    private val launchSettings: suspend (String) -> Boolean

) : AgentTool {

    // ========================================
    // HILT CONSTRUCTOR
    // ========================================

    @Inject
    constructor(
        @ApplicationContext context: Context
    ) : this(

        launchSettings = { action ->

            withContext(Dispatchers.Main) {

                try {

                    val intent = Intent(action).apply {

                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK
                        )
                    }

                    context.startActivity(intent)

                    true

                } catch (e: ActivityNotFoundException) {

                    false
                }
            }
        }
    )

    private val validator = AgentArgumentValidator()

    // ========================================
    // TOOL DEFINITION
    // ========================================

    override val definition = AgentToolDefinition(

        name = "open_settings",

        description =
            "Opens a supported Android settings screen. " +
                    "Supported screens: general, wifi, bluetooth, " +
                    "battery_saver, display, sound, location, " +
                    "storage and date_time. " +
                    "Does not modify settings automatically. " +
                    "Requires user confirmation.",

        parameters = listOf(

            AgentToolParameter(

                name = "screen",

                description =
                    "Settings screen to open. Use one of: " +
                            "general, wifi, bluetooth, battery_saver, " +
                            "display, sound, location, storage, date_time.",

                type = AgentParameterType.STRING
            )
        ),

        risk = AgentToolRisk.USER_VISIBLE_ACTION,

        requiresConfirmation = true
    )

    // ========================================
    // EXECUTE SETTINGS TOOL
    // ========================================

    override suspend fun execute(
        call: AgentToolCall
    ): AgentToolResult {

        // Validate incoming arguments

        val validation =
            validator.validate(definition, call)

        if (!validation.isValid) {

            return failure(

                call = call,

                message =
                    validation.errors.joinToString("; "),

                status = AgentToolStatus.BLOCKED
            )
        }

        // Retrieve requested settings screen

        val requestedScreen =
            call.arguments.getValue("screen")
                .jsonPrimitive.content

        if (
            requestedScreen.isBlank() ||
            requestedScreen.length > 100
        ) {

            return failure(

                call = call,

                message = "Invalid settings screen name.",

                status = AgentToolStatus.BLOCKED
            )
        }

        // Normalize user or AI-provided screen name

        val normalizedScreen =
            requestedScreen.trim()
                .lowercase(Locale.ROOT)
                .replace(
                    NORMALIZATION_PATTERN,
                    "_"
                )

        // Retrieve trusted settings action

        val screen =
            SUPPORTED_SCREENS[normalizedScreen]

        if (screen == null) {

            return failure(

                call = call,

                message =
                    "This settings screen is not supported " +
                            "by DroidMind.",

                status = AgentToolStatus.BLOCKED
            )
        }

        // ====================================
        // LAUNCH ANDROID SETTINGS
        // ====================================

        return try {

            val launched =
                launchSettings(screen.action)

            if (!launched) {

                return failure(

                    call = call,

                    message =
                        "${screen.displayName} is unavailable " +
                                "on this device."
                )
            }

            AgentToolResult(

                callId = call.id,

                toolName = definition.name,

                status = AgentToolStatus.HANDED_OFF,

                message =
                    "Requested Android to open " +
                            "${screen.displayName}. " +
                            "You can adjust the settings there.",

                data = buildJsonObject {

                    put(
                        "screen",
                        screen.key
                    )

                    put(
                        "display_name",
                        screen.displayName
                    )

                    put(
                        "intent_action",
                        screen.action
                    )

                    put(
                        "launch_requested",
                        true
                    )

                    put(
                        "settings_modified",
                        false
                    )
                }
            )

        } catch (e: SecurityException) {

            failure(

                call = call,

                message =
                    "Android denied the settings launch request.",

                status = AgentToolStatus.BLOCKED
            )
        }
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

    // ========================================
    // TRUSTED SETTINGS SCREEN MODEL
    // ========================================

    private data class SupportedScreen(

        val key: String,

        val displayName: String,

        val action: String
    )

    // ========================================
    // SETTINGS SCREEN ALLOWLIST
    // ========================================

    private companion object {

        val NORMALIZATION_PATTERN =
            Regex("[\\s-]+")

        val GENERAL = SupportedScreen(

            key = "general",

            displayName = "General settings",

            action = Settings.ACTION_SETTINGS
        )

        val WIFI = SupportedScreen(

            key = "wifi",

            displayName = "Wi-Fi settings",

            action = Settings.ACTION_WIFI_SETTINGS
        )

        val BLUETOOTH = SupportedScreen(

            key = "bluetooth",

            displayName = "Bluetooth settings",

            action = Settings.ACTION_BLUETOOTH_SETTINGS
        )

        val BATTERY = SupportedScreen(

            key = "battery_saver",

            displayName = "Battery saver settings",

            action = Settings.ACTION_BATTERY_SAVER_SETTINGS
        )

        val DISPLAY = SupportedScreen(

            key = "display",

            displayName = "Display settings",

            action = Settings.ACTION_DISPLAY_SETTINGS
        )

        val SOUND = SupportedScreen(

            key = "sound",

            displayName = "Sound settings",

            action = Settings.ACTION_SOUND_SETTINGS
        )

        val LOCATION = SupportedScreen(

            key = "location",

            displayName = "Location settings",

            action = Settings.ACTION_LOCATION_SOURCE_SETTINGS
        )

        val STORAGE = SupportedScreen(

            key = "storage",

            displayName = "Storage settings",

            action = Settings.ACTION_INTERNAL_STORAGE_SETTINGS
        )

        val DATE_TIME = SupportedScreen(

            key = "date_time",

            displayName = "Date and time settings",

            action = Settings.ACTION_DATE_SETTINGS
        )

        val SUPPORTED_SCREENS = mapOf(

            "general" to GENERAL,

            "settings" to GENERAL,

            "phone_settings" to GENERAL,

            "wifi" to WIFI,

            "wi_fi" to WIFI,

            "bluetooth" to BLUETOOTH,

            "battery" to BATTERY,

            "battery_saver" to BATTERY,

            "display" to DISPLAY,

            "brightness" to DISPLAY,

            "sound" to SOUND,

            "volume" to SOUND,

            "location" to LOCATION,

            "gps" to LOCATION,

            "storage" to STORAGE,

            "date_time" to DATE_TIME,

            "date_and_time" to DATE_TIME
        )
    }
}
