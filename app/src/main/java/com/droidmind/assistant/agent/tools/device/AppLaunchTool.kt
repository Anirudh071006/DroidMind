
package com.droidmind.assistant.agent.tools.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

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

class AppLaunchTool internal constructor(

    private val launchApp: suspend (String) -> Boolean

) : AgentTool {

    // ========================================
    // HILT CONSTRUCTOR
    // ========================================

    @Inject
    constructor(
        @ApplicationContext context: Context
    ) : this(

        launchApp = { packageName ->

            withContext(Dispatchers.Main) {

                val launchIntent =
                    context.packageManager
                        .getLaunchIntentForPackage(
                            packageName
                        )

                if (launchIntent == null) {

                    false

                } else {

                    launchIntent.addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK
                    )

                    context.startActivity(
                        launchIntent
                    )

                    true
                }
            }
        }
    )

    private val validator = AgentArgumentValidator()

    // ========================================
    // TOOL DEFINITION
    // ========================================

    override val definition = AgentToolDefinition(

        name = "open_app",

        description =
            "Requests opening a supported installed application. " +
                    "Supported apps: YouTube, WhatsApp, WhatsApp Business, " +
                    "Instagram, Chrome, Gmail, Google Maps, Spotify, " +
                    "Telegram, Camera and Calculator. Requires user confirmation.",

        parameters = listOf(

            AgentToolParameter(

                name = "app_name",

                description =
                    "Name of the supported application to open.",

                type = AgentParameterType.STRING
            )
        ),

        risk = AgentToolRisk.USER_VISIBLE_ACTION,

        requiresConfirmation = true
    )

    // ========================================
    // EXECUTE APP LAUNCH TOOL
    // ========================================

    override suspend fun execute(
        call: AgentToolCall
    ): AgentToolResult {

        // Validate tool name and arguments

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

        // Retrieve requested app name

        val requestedApp =
            call.arguments.getValue("app_name")
                .jsonPrimitive.content

        if (
            requestedApp.isBlank() ||
            requestedApp.length > 100
        ) {

            return failure(

                call = call,

                message = "Invalid application name.",

                status = AgentToolStatus.BLOCKED
            )
        }

        // Normalize application name

        val normalizedName = requestedApp
            .trim()
            .lowercase(Locale.ROOT)

        // Retrieve application from allowlist

        val supportedApp =
            SUPPORTED_APPS[normalizedName]

        if (supportedApp == null) {

            return failure(

                call = call,

                message =
                    "This application is not supported by DroidMind.",

                status = AgentToolStatus.BLOCKED
            )
        }

        // ====================================
        // REQUEST ANDROID APP LAUNCH
        // ====================================

        return try {

            val packageCandidates =
                listOf(supportedApp.packageName) +
                        supportedApp.fallbackPackages

            val launchedPackage = packageCandidates
                .distinct()
                .firstOrNull { packageName ->
                    try {
                        launchApp(packageName)
                    } catch (e: ActivityNotFoundException) {
                        false
                    }
                }

            if (launchedPackage == null) {

                return failure(

                    call = call,

                    message =
                        "${supportedApp.displayName} is not " +
                                "installed or cannot be launched."
                )
            }

            AgentToolResult(

                callId = call.id,

                toolName = definition.name,

                status = AgentToolStatus.HANDED_OFF,

                message =
                    "Requested Android to open " +
                            "${supportedApp.displayName}.",

                data = buildJsonObject {

                    put(
                        "app_name",
                        supportedApp.displayName
                    )

                    put(
                        "package_name",
                        launchedPackage
                    )
                    put(
                        "launch_requested",
                        true
                    )
                }
            )

        } catch (e: ActivityNotFoundException) {

            failure(

                call = call,

                message =
                    "${supportedApp.displayName} " +
                            "could not be opened."
            )

        } catch (e: SecurityException) {

            failure(

                call = call,

                message =
                    "Android denied the application launch request.",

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
    // SUPPORTED APPLICATION MODEL
    // ========================================

    private data class SupportedApp(
        val displayName: String,
        val packageName: String,
        val fallbackPackages: List<String> = emptyList()
    )

    // ========================================
    // TRUSTED APPLICATION ALLOWLIST
    // ========================================

    private companion object {

        val SUPPORTED_APPS = mapOf(

            "youtube" to SupportedApp(
                "YouTube",
                "com.google.android.youtube"
            ),

            "whatsapp" to SupportedApp(
                "WhatsApp",
                "com.whatsapp"
            ),

            "whatsapp business" to SupportedApp(
                "WhatsApp Business",
                "com.whatsapp.w4b"
            ),

            "instagram" to SupportedApp(
                "Instagram",
                "com.instagram.android"
            ),

            "chrome" to SupportedApp(
                "Chrome",
                "com.android.chrome"
            ),

            "google chrome" to SupportedApp(
                "Chrome",
                "com.android.chrome"
            ),

            "gmail" to SupportedApp(
                "Gmail",
                "com.google.android.gm"
            ),

            "google maps" to SupportedApp(
                "Google Maps",
                "com.google.android.apps.maps"
            ),

            "maps" to SupportedApp(
                "Google Maps",
                "com.google.android.apps.maps"
            ),

            "spotify" to SupportedApp(
                "Spotify",
                "com.spotify.music"
            ),

            "telegram" to SupportedApp(
                "Telegram",
                "org.telegram.messenger"
            ),
            "camera" to SupportedApp(
                displayName = "Camera",
                packageName = "com.oppo.camera",
                fallbackPackages = listOf(
                    "com.android.camera",
                    "com.android.camera2",
                    "com.google.android.GoogleCamera",
                    "com.sec.android.app.camera"
                )
            ),

            "calculator" to SupportedApp(
                displayName = "Calculator",
                packageName = "com.coloros.calculator",
                fallbackPackages = listOf(
                    "com.android.calculator2",
                    "com.google.android.calculator",
                    "com.oplus.calculator",
                    "com.sec.android.app.popupcalculator",
                    "com.miui.calculator"
                )
            ),
        )
    }
}
