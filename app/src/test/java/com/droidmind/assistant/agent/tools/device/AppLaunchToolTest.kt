
package com.droidmind.assistant.agent.tools.device

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import org.junit.Assert.*
import org.junit.Test

class AppLaunchToolTest {

    // ========================================
    // FAKE APPLICATION LAUNCHER
    // ========================================

    private val launchedPackages =
        mutableListOf<String>()

    private val tool = AppLaunchTool(

        launchApp = { packageName ->

            launchedPackages.add(packageName)

            true
        }
    )

    // Helper function

    private fun createCall(
        appName: String
    ): AgentToolCall {

        return AgentToolCall(

            toolName = "open_app",

            arguments = buildJsonObject {

                put("app_name", appName)
            }
        )
    }

    // ========================================
    // TC01: VERIFY TOOL DEFINITION
    // ========================================

    @Test
    fun toolDefinition_isCorrect() {

        assertEquals(
            "open_app",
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
    }

    // ========================================
    // TC02: SUPPORTED APPLICATION
    // ========================================

    @Test
    fun supportedApp_launchesCorrectPackage() =
        runBlocking {

            val call = createCall("YouTube")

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
                listOf("com.google.android.youtube"),
                launchedPackages
            )

            assertEquals(
                "YouTube",
                result.data["app_name"]
                    ?.jsonPrimitive
                    ?.content
            )
        }

    // ========================================
    // TC03: NORMALIZATION AND APP ALIASES
    // ========================================

    @Test
    fun appNameNormalization_worksCorrectly() =
        runBlocking {

            val result = tool.execute(
                createCall("  GOOGLE CHROME  ")
            )

            assertEquals(
                AgentToolStatus.HANDED_OFF,
                result.status
            )

            assertEquals(
                listOf("com.android.chrome"),
                launchedPackages
            )
        }

    // ========================================
    // TC04: UNSUPPORTED APPLICATION
    // ========================================

    @Test
    fun unsupportedApp_isBlocked() =
        runBlocking {

            val result = tool.execute(
                createCall("Unknown Application")
            )

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedPackages.isEmpty()
            )
        }

    // ========================================
    // TC05: MISSING ARGUMENT
    // ========================================

    @Test
    fun missingAppName_isBlocked() =
        runBlocking {

            val call = AgentToolCall(
                toolName = "open_app"
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedPackages.isEmpty()
            )
        }

    // ========================================
    // TC06: INCORRECT ARGUMENT TYPE
    // ========================================

    @Test
    fun invalidArgumentType_isBlocked() =
        runBlocking {

            val call = AgentToolCall(

                toolName = "open_app",

                arguments = buildJsonObject {

                    put("app_name", 123)
                }
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedPackages.isEmpty()
            )
        }

    // ========================================
    // TC07: UNKNOWN ARGUMENT
    // ========================================

    @Test
    fun unexpectedArguments_areBlocked() =
        runBlocking {

            val call = AgentToolCall(

                toolName = "open_app",

                arguments = buildJsonObject {

                    put("app_name", "YouTube")

                    put("force", true)
                }
            )

            val result = tool.execute(call)

            assertEquals(
                AgentToolStatus.BLOCKED,
                result.status
            )

            assertTrue(
                launchedPackages.isEmpty()
            )
        }

    // ========================================
    // TC08: APPLICATION UNAVAILABLE
    // ========================================

    @Test
    fun unavailableApp_returnsFailure() =
        runBlocking {

            val unavailableTool = AppLaunchTool(

                launchApp = {
                    false
                }
            )

            val result = unavailableTool.execute(
                createCall("YouTube")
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
    // TC09: SECURITY EXCEPTION
    // ========================================

    @Test
    fun deniedLaunch_returnsBlockedResult() =
        runBlocking {

            val restrictedTool = AppLaunchTool(

                launchApp = {

                    throw SecurityException(
                        "Launch denied"
                    )
                }
            )

            val result = restrictedTool.execute(
                createCall("YouTube")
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
