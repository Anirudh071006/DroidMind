
package com.droidmind.assistant.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolRisk
import com.droidmind.assistant.agent.model.AgentToolStatus

import com.droidmind.assistant.agent.tools.device.BatteryStatusTool
import com.droidmind.assistant.agent.tools.device.AppLaunchTool
import com.droidmind.assistant.agent.tools.device.SettingsTool
import com.droidmind.assistant.agent.tools.device.AlarmTool
import com.droidmind.assistant.agent.tools.device.TimerTool

import com.droidmind.assistant.agent.tools.utility.CalculatorTool
import com.droidmind.assistant.agent.tools.utility.DateTimeTool

import com.droidmind.assistant.agent.tools.web.WebSearchTool

import com.droidmind.assistant.di.AgentRegistryEntryPoint

import dagger.hilt.android.EntryPointAccessors

import kotlinx.coroutines.runBlocking

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentRegistryIntegrationTest {

    // ========================================
    // ACCESS REAL HILT DEPENDENCY GRAPH
    // ========================================

    private val context =
        InstrumentationRegistry
            .getInstrumentation()
            .targetContext
            .applicationContext

    private fun getEntryPoint():
        AgentRegistryEntryPoint {

        return EntryPointAccessors.fromApplication(

            context,

            AgentRegistryEntryPoint::class.java
        )
    }

    private val registry
        get() = getEntryPoint().agentToolRegistry()

    // ========================================
    // TC01: ALL EIGHT TOOLS REGISTERED
    // ========================================

    @Test
    fun allEightTools_areRegistered() {

        val expectedNames = setOf(

            "get_battery_status",

            "calculate",

            "get_date_time",

            "open_app",

            "open_settings",

            "set_alarm",

            "set_timer",

            "search_web"
        )

        val actualNames =
            registry.getAllDefinitions()
                .map { it.name }
                .toSet()

        assertEquals(
            8,
            registry.toolCount
        )

        assertEquals(
            expectedNames,
            actualNames
        )

        expectedNames.forEach { name ->

            assertTrue(
                registry.containsTool(name)
            )

            assertNotNull(
                registry.getTool(name)
            )
        }
    }

    // ========================================
    // TC02: VERIFY SINGLETON REGISTRY
    // ========================================

    @Test
    fun registry_isSingleton() {

        val firstRegistry =
            getEntryPoint().agentToolRegistry()

        val secondRegistry =
            getEntryPoint().agentToolRegistry()

        assertSame(
            firstRegistry,
            secondRegistry
        )
    }

    // ========================================
    // TC03: VERIFY SINGLETON VALIDATOR
    // ========================================

    @Test
    fun validator_isSingleton() {

        val firstValidator =
            getEntryPoint().agentArgumentValidator()

        val secondValidator =
            getEntryPoint().agentArgumentValidator()

        assertSame(
            firstValidator,
            secondValidator
        )
    }

    // ========================================
    // TC04: VERIFY REAL TOOL IMPLEMENTATIONS
    // ========================================

    @Test
    fun registry_containsCorrectImplementations() {

        assertTrue(

            registry.getTool("get_battery_status")
                is BatteryStatusTool
        )

        assertTrue(

            registry.getTool("calculate")
                is CalculatorTool
        )

        assertTrue(

            registry.getTool("get_date_time")
                is DateTimeTool
        )

        assertTrue(

            registry.getTool("open_app")
                is AppLaunchTool
        )

        assertTrue(

            registry.getTool("open_settings")
                is SettingsTool
        )

        assertTrue(

            registry.getTool("set_alarm")
                is AlarmTool
        )

        assertTrue(

            registry.getTool("set_timer")
                is TimerTool
        )

        assertTrue(

            registry.getTool("search_web")
                is WebSearchTool
        )
    }

    // ========================================
    // TC05: RISK AND CONFIRMATION METADATA
    // ========================================

    @Test
    fun toolSafetyMetadata_isCorrect() {

        val readOnlyTools = setOf(

            "get_battery_status",

            "calculate",

            "get_date_time"
        )

        val userVisibleTools = setOf(

            "open_app",

            "open_settings",

            "search_web"
        )

        val deviceStateTools = setOf(

            "set_alarm",

            "set_timer"
        )

        readOnlyTools.forEach { name ->

            val definition =
                requireNotNull(
                    registry.getDefinition(name)
                )

            assertEquals(

                AgentToolRisk.READ_ONLY,

                definition.risk
            )

            assertFalse(
                definition.requiresConfirmation
            )
        }

        userVisibleTools.forEach { name ->

            val definition =
                requireNotNull(
                    registry.getDefinition(name)
                )

            assertEquals(

                AgentToolRisk.USER_VISIBLE_ACTION,

                definition.risk
            )

            assertTrue(
                definition.requiresConfirmation
            )
        }

        deviceStateTools.forEach { name ->

            val definition =
                requireNotNull(
                    registry.getDefinition(name)
                )

            assertEquals(

                AgentToolRisk.DEVICE_STATE_CHANGE,

                definition.risk
            )

            assertTrue(
                definition.requiresConfirmation
            )
        }

        assertEquals(

            5,

            registry.getAllDefinitions()
                .count {
                    it.requiresConfirmation
                }
        )
    }

    // ========================================
    // TC06: VALID SCHEMAS FOR ALL EIGHT TOOLS
    // ========================================

    @Test
    fun validToolCalls_passRegistryValidation() {

        val calls = listOf(

            AgentToolCall(
                toolName = "get_battery_status"
            ),

            AgentToolCall(

                toolName = "calculate",

                arguments = buildJsonObject {

                    put("operation", "add")

                    put("left", 10)

                    put("right", 20)
                }
            ),

            AgentToolCall(
                toolName = "get_date_time"
            ),

            AgentToolCall(

                toolName = "open_app",

                arguments = buildJsonObject {

                    put("app_name", "YouTube")
                }
            ),

            AgentToolCall(

                toolName = "open_settings",

                arguments = buildJsonObject {

                    put("screen", "wifi")
                }
            ),

            AgentToolCall(

                toolName = "set_alarm",

                arguments = buildJsonObject {

                    put("hour", 7)

                    put("minute", 30)
                }
            ),

            AgentToolCall(

                toolName = "set_timer",

                arguments = buildJsonObject {

                    put("duration_seconds", 600)
                }
            ),

            AgentToolCall(

                toolName = "search_web",

                arguments = buildJsonObject {

                    put("query", "Kotlin tutorials")
                }
            )
        )

        calls.forEach { call ->

            val result =
                registry.validateCall(call)

            assertTrue(

                "${call.toolName}: ${result.errors}",

                result.isValid
            )
        }
    }

    // ========================================
    // TC07: INVALID TOOL CALLS REJECTED
    // ========================================

    @Test
    fun invalidToolCalls_areRejected() {

        val invalidCalls = listOf(

            // Unknown tool

            AgentToolCall(
                toolName = "unknown_tool"
            ),

            // Missing required argument

            AgentToolCall(
                toolName = "open_app"
            ),

            // Wrong parameter type

            AgentToolCall(

                toolName = "set_timer",

                arguments = buildJsonObject {

                    put(
                        "duration_seconds",
                        "600"
                    )
                }
            ),

            // Unexpected argument

            AgentToolCall(

                toolName = "get_battery_status",

                arguments = buildJsonObject {

                    put("force", true)
                }
            ),

            // Unauthorized confirmation bypass

            AgentToolCall(

                toolName = "set_alarm",

                arguments = buildJsonObject {

                    put("hour", 7)

                    put("minute", 30)

                    put("skip_ui", true)
                }
            ),

            // Unauthorized URL override

            AgentToolCall(

                toolName = "search_web",

                arguments = buildJsonObject {

                    put("query", "Kotlin")

                    put(
                        "url",
                        "https://example.com"
                    )
                }
            )
        )

        invalidCalls.forEach { call ->

            val result =
                registry.validateCall(call)

            assertFalse(
                result.isValid
            )

            assertTrue(
                result.errors.isNotEmpty()
            )
        }
    }

    // ========================================
    // TC08: EXECUTE SAFE READ-ONLY TOOL
    // ========================================

    @Test
    fun injectedCalculator_executesCorrectly() =
        runBlocking {

            val call = AgentToolCall(

                toolName = "calculate",

                arguments = buildJsonObject {

                    put("operation", "multiply")

                    put("left", 125)

                    put("right", 8)
                }
            )

            assertTrue(

                registry.validateCall(call).isValid
            )

            val tool = requireNotNull(

                registry.getTool(call.toolName)
            )

            assertEquals(

                AgentToolRisk.READ_ONLY,

                tool.definition.risk
            )

            assertFalse(

                tool.definition.requiresConfirmation
            )

            val result = tool.execute(call)

            assertEquals(

                AgentToolStatus.COMPLETED,

                result.status
            )

            assertEquals(

                call.id,

                result.callId
            )

            assertEquals(

                "1000",

                result.data["result"]
                    ?.jsonPrimitive
                    ?.content
            )
        }
}
