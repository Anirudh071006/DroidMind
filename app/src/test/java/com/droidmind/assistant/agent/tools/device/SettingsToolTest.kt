
package com.droidmind.assistant.agent.tools.device

import android.provider.Settings

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import org.junit.Assert.*
import org.junit.Test

class SettingsToolTest {

    // ========================================
    // FAKE SETTINGS LAUNCHER
    // ========================================

    private val launchedActions =
        mutableListOf<String>()

    private val tool = SettingsTool(

        launchSettings = { action ->

            launchedActions.add(action)

            true
        }
    )

    // Helper function

    private fun createCall(
        screen: String
    ): AgentToolCall {

        return AgentToolCall(

            toolName = "open_settings",

            arguments = buildJsonObject {

                put("screen", screen)
            }
        )
    }

    // ========================================
    // TC01: VERIFY TOOL DEFINITION
    // ========================================

    @Test
    fun toolDefinition_isCorrect() {

        assertEquals(
            "open_settings",
            tool.definition.name
        )

        assertEquals(
            AgentToolRisk.USER_VISIBLE_ACTION,
            tool.definition.risk
        )

        assertTrue(
            tool.definition.requiresConfirmation
        )

        assertEquals(
            1,
            tool.definition.parameters.size
        )

        assertEquals(
            "screen",
            tool.definition.parameters.first().name
        )
    }

    // ========================================
    // TC02: ALL SUPPORTED SETTINGS SCREENS
    // ========================================

    @Test
    fun supportedScreens_useCorrectIntentActions() =
        runBlocking {

            val expectedActions = mapOf(

                "general" to
                    Settings.ACTION_SETTINGS,

                "wifi" to
                    Settings.ACTION_WIFI_SETTINGS,

                "bluetooth" to
                    Settings.ACTION_BLUETOOTH_SETTINGS,

                "battery_saver" to
                    Settings.ACTION_BATTERY_SAVER_SETTINGS,

                "display" to
                    Settings.ACTION_DISPLAY_SETTINGS,

                "sound" to
                    Settings.ACTION_SOUND_SETTINGS,

                "location" to
                    Settings.ACTION_LOCATION_SOURCE_SETTINGS,

                "storage" to
                    Settings.ACTION_INTERNAL_STORAGE_SETTINGS,

                "date_time" to
                    Settings.ACTION_DATE_SETTINGS
            )

            expectedActions.forEach { (screen, action) ->

                launchedActions.clear()

                val call = createCall(screen)

                val result = tool.execute(call)

                assertEquals(
                    AgentToolStatus.HANDED_OFF,
                    result.status
                )

                assertEquals(
                    call.id,
                    result.callId
                )

                assertEquals(
                    listOf(action),
                    launchedActions
                )

                assertEquals(
                    screen,
                    result.data["screen"]
                        ?.jsonPrimitive
                        ?.content
                )

                assertEquals(
                    "false",
                    result.data["settings_modified"]
                        ?.jsonPrimitive
                        ?.content
                )
            }
        }

    // ========================================
    // TC03: NORMALIZATION AND ALIASES
    // ========================================

    @Test
    fun screenAliases_areNormalizedCorrectly() =
        runBlocking {

            val aliases = mapOf(

                "  WI-FI  " to
                    Settings.ACTION_WIFI_SETTINGS,

                "brightness" to
                    Settings.ACTION_DISPLAY_SETTINGS,

                "volume" to
                    Settings.ACTION_SOUND_SETTINGS,

                "GPS" to
                    Settings.ACTION_LOCATION_SOURCE_SETTINGS,

                "date and time" to
                    Settings.ACTION_DATE_SETTINGS,

                "battery saver" to
                    Settings.ACTION_BATTERY_SAVER_SETTINGS
            )

            aliases.forEach { (screen, action) ->

                launchedActions.clear()

                val result = tool.execute(
                    createCall(screen)
                )

                assertEquals(
                    AgentToolStatus.HANDED_OFF,
                    result.status
                )

                assertEquals(
                    listOf(action),
                    launchedActions
                )
            }
        }

    // ========================================
    // TC04: UNSUPPORTED SETTINGS SCREEN
    // ========================================

    @Test
    fun unsupportedScreen_isBlocked() =
        runBlocking {

            val result = tool.execute(
                createCall("unknown_settings")
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedActions.isEmpty()
            )
        }

    // ========================================
    // TC05: ARBITRARY INTENT ACTION
    // ========================================

    @Test
    fun rawIntentAction_isBlocked() =
        runBlocking {

            val result = tool.execute(

                createCall(
                    "android.settings.SECURITY_SETTINGS"
                )
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedActions.isEmpty()
            )
        }

    // ========================================
    // TC06: MISSING REQUIRED ARGUMENT
    // ========================================

    @Test
    fun missingScreenArgument_isBlocked() =
        runBlocking {

            val call = AgentToolCall(
                toolName = "open_settings"
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedActions.isEmpty()
            )
        }

    // ========================================
    // TC07: INCORRECT ARGUMENT TYPE
    // ========================================

    @Test
    fun invalidArgumentType_isBlocked() =
        runBlocking {

            val call = AgentToolCall(

                toolName = "open_settings",

                arguments = buildJsonObject {

                    put("screen", 123)
                }
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedActions.isEmpty()
            )
        }

    // ========================================
    // TC08: UNEXPECTED ARGUMENTS
    // ========================================

    @Test
    fun unexpectedArguments_areBlocked() =
        runBlocking {

            val call = AgentToolCall(

                toolName = "open_settings",

                arguments = buildJsonObject {

                    put("screen", "wifi")

                    put("enable", true)
                }
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedActions.isEmpty()
            )
        }

    // ========================================
    // TC09: SETTINGS SCREEN UNAVAILABLE
    // ========================================

    @Test
    fun unavailableSettingsScreen_returnsFailure() =
        runBlocking {

            val unavailableTool = SettingsTool(

                launchSettings = {
                    false
                }
            )

            val result = unavailableTool.execute(
                createCall("wifi")
            )

            assertEquals(
                AgentToolStatus.FAILED,
                result.status
            )

            assertFalse(
                result.isSuccessful
            )
        }

    // ========================================
    // TC10: SECURITY EXCEPTION
    // ========================================

    @Test
    fun deniedSettingsLaunch_returnsBlockedResult() =
        runBlocking {

            val restrictedTool = SettingsTool(

                launchSettings = {

                    throw SecurityException(
                        "Settings launch denied"
                    )
                }
            )

            val result = restrictedTool.execute(
                createCall("wifi")
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertFalse(
                result.isSuccessful
            )
        }
}
