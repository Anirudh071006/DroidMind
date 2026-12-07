
package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.*
import com.droidmind.assistant.agent.tools.AgentTool
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import org.junit.Assert.*
import org.junit.Test

class GeminiFunctionMapperTest {

    private val mapper = GeminiFunctionMapper()

    // ========================================
    // SAMPLE ALARM DEFINITION
    // ========================================

    private val alarmDefinition =
        AgentToolDefinition(

            name = "set_alarm",

            description =
                "Requests Android Clock to create an alarm.",

            parameters = listOf(

                AgentToolParameter(

                    name = "hour",

                    description = "Alarm hour",

                    type = AgentParameterType.INTEGER
                ),

                AgentToolParameter(

                    name = "minute",

                    description = "Alarm minute",

                    type = AgentParameterType.INTEGER
                ),

                AgentToolParameter(

                    name = "label",

                    description = "Optional label",

                    type = AgentParameterType.STRING,

                    required = false
                ),

                AgentToolParameter(

                    name = "repeat_days",

                    description = "Repeating weekdays",

                    type = AgentParameterType.STRING,

                    required = false
                )
            ),

            risk = AgentToolRisk.DEVICE_STATE_CHANGE,

            requiresConfirmation = true
        )

    // ========================================
    // SAMPLE BATTERY DEFINITION
    // ========================================

    private val batteryDefinition =
        AgentToolDefinition(

            name = "get_battery_status",

            description =
                "Retrieves battery information.",

            parameters = emptyList(),

            risk = AgentToolRisk.READ_ONLY,

            requiresConfirmation = false
        )

    // ========================================
    // TEST DOUBLE
    // ========================================

    private class FakeTool(

        override val definition: AgentToolDefinition

    ) : AgentTool {

        override suspend fun execute(
            call: AgentToolCall
        ): AgentToolResult {

            error(
                "Schema mapping must never execute tools."
            )
        }
    }

    // ========================================
    // TC01: SINGLE FUNCTION DECLARATION
    // ========================================

    @Test
    fun singleDefinition_createsFunctionDeclaration() {

        val declaration =
            mapper.toFunctionDeclaration(
                alarmDefinition
            )

        assertNotNull(declaration)
    }

    // ========================================
    // TC02: PARAMETER SCHEMA MAP
    // ========================================

    @Test
    fun parameterSchemas_containAllDeclaredParameters() {

        val schemas =
            mapper.toParameterSchemas(
                alarmDefinition
            )

        assertEquals(
            4,
            schemas.size
        )

        assertEquals(

            setOf(
                "hour",
                "minute",
                "label",
                "repeat_days"
            ),

            schemas.keys
        )
    }

    // ========================================
    // TC03: OPTIONAL PARAMETERS
    // ========================================

    @Test
    fun optionalParameters_areIdentifiedCorrectly() {

        val optionalParameters =
            mapper.getOptionalParameterNames(
                alarmDefinition
            )

        assertEquals(

            listOf(
                "label",
                "repeat_days"
            ),

            optionalParameters
        )
    }

    // ========================================
    // TC04: REQUIRED PARAMETERS
    // ========================================

    @Test
    fun requiredParameters_areNotMarkedOptional() {

        val optionalParameters =
            mapper.getOptionalParameterNames(
                alarmDefinition
            )

        assertFalse(
            "hour" in optionalParameters
        )

        assertFalse(
            "minute" in optionalParameters
        )
    }

    // ========================================
    // TC05: TOOL WITHOUT PARAMETERS
    // ========================================

    @Test
    fun parameterlessTool_createsValidDeclaration() {

        val schemas =
            mapper.toParameterSchemas(
                batteryDefinition
            )

        assertTrue(
            schemas.isEmpty()
        )

        assertTrue(

            mapper.getOptionalParameterNames(
                batteryDefinition
            ).isEmpty()
        )

        assertNotNull(

            mapper.toFunctionDeclaration(
                batteryDefinition
            )
        )
    }

    // ========================================
    // TC06: ALL SUPPORTED PARAMETER TYPES
    // ========================================

    @Test
    fun allParameterTypes_createSchemas() {

        AgentParameterType.entries.forEach { type ->

            val parameter =
                AgentToolParameter(

                    name = "sample",

                    description = "Sample parameter",

                    type = type
                )

            val schema =
                mapper.toSchema(parameter)

            assertNotNull(schema)
        }
    }

    // ========================================
    // TC07: MULTIPLE FUNCTION DECLARATIONS
    // ========================================

    @Test
    fun multipleDefinitions_areMapped() {

        val declarations =
            mapper.toFunctionDeclarations(

                listOf(
                    batteryDefinition,
                    alarmDefinition
                )
            )

        assertEquals(
            2,
            declarations.size
        )
    }

    // ========================================
    // TC08: EMPTY DEFINITION LIST
    // ========================================

    @Test
    fun emptyDefinitions_returnEmptyList() {

        val declarations =
            mapper.toFunctionDeclarations(
                emptyList()
            )

        assertTrue(
            declarations.isEmpty()
        )
    }

    // ========================================
    // TC09: MAPPING DIRECTLY FROM REGISTRY
    // ========================================

    @Test
    fun registryTools_areConvertedToDeclarations() {

        val registry = AgentToolRegistry(

            tools = listOf(

                FakeTool(batteryDefinition),

                FakeTool(alarmDefinition)
            )
        )

        val declarations =
            mapper.toFunctionDeclarations(
                registry
            )

        assertEquals(

            registry.toolCount,

            declarations.size
        )
    }

    // ========================================
    // TC10: GEMINI TOOL CONFIGURATION
    // ========================================

    @Test
    fun registry_createsGeminiToolConfiguration() {

        val registry = AgentToolRegistry(

            tools = listOf(

                FakeTool(batteryDefinition),

                FakeTool(alarmDefinition)
            )
        )

        val tools =
            mapper.toGeminiTools(registry)

        assertEquals(
            1,
            tools.size
        )
    }

    // ========================================
    // TC11: EMPTY REGISTRY
    // ========================================

    @Test
    fun emptyRegistry_returnsNoGeminiTools() {

        val registry =
            AgentToolRegistry()

        assertTrue(

            mapper.toFunctionDeclarations(
                registry
            ).isEmpty()
        )

        assertTrue(

            mapper.toGeminiTools(
                registry
            ).isEmpty()
        )
    }
}
