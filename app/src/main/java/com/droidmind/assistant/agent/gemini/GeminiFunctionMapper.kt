
package com.droidmind.assistant.agent.gemini

import com.droidmind.assistant.agent.model.AgentParameterType
import com.droidmind.assistant.agent.model.AgentToolDefinition
import com.droidmind.assistant.agent.model.AgentToolParameter
import com.droidmind.assistant.agent.tools.AgentToolRegistry

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool

import javax.inject.Inject

class GeminiFunctionMapper @Inject constructor() {

    // ========================================
    // CONVERT SINGLE TOOL DEFINITION
    // ========================================

    fun toFunctionDeclaration(
        definition: AgentToolDefinition
    ): FunctionDeclaration {

        return FunctionDeclaration(

            name = definition.name,

            description = definition.description,

            parameters = toParameterSchemas(
                definition
            ),

            optionalParameters =
                getOptionalParameterNames(definition)
        )
    }

    // ========================================
    // CONVERT MULTIPLE TOOL DEFINITIONS
    // ========================================

    fun toFunctionDeclarations(
        definitions: List<AgentToolDefinition>
    ): List<FunctionDeclaration> {

        return definitions.map { definition ->

            toFunctionDeclaration(definition)
        }
    }

    // ========================================
    // CONVERT REGISTERED TOOLS
    // ========================================

    fun toFunctionDeclarations(
        registry: AgentToolRegistry
    ): List<FunctionDeclaration> {

        return toFunctionDeclarations(

            registry.getAllDefinitions()
        )
    }

    // ========================================
    // CREATE GEMINI TOOL CONFIGURATION
    // ========================================

    fun toGeminiTools(
        registry: AgentToolRegistry
    ): List<Tool> {

        val declarations =
            toFunctionDeclarations(registry)

        if (declarations.isEmpty()) {
            return emptyList()
        }

        return listOf(

            Tool.functionDeclarations(
                declarations
            )
        )
    }

    // ========================================
    // BUILD PARAMETER SCHEMAS
    // ========================================

    internal fun toParameterSchemas(
        definition: AgentToolDefinition
    ): Map<String, Schema> {

        return definition.parameters.associate {
            parameter ->

            parameter.name to toSchema(parameter)
        }
    }

    // ========================================
    // IDENTIFY OPTIONAL PARAMETERS
    // ========================================

    internal fun getOptionalParameterNames(
        definition: AgentToolDefinition
    ): List<String> {

        return definition.parameters

            .filter { parameter ->

                !parameter.required
            }

            .map { parameter ->

                parameter.name
            }
    }

    // ========================================
    // MAP DOMAIN TYPES TO GEMINI SCHEMA
    // ========================================

    internal fun toSchema(
        parameter: AgentToolParameter
    ): Schema {

        return when (parameter.type) {

            AgentParameterType.STRING -> {

                Schema.string(

                    description =
                        parameter.description
                )
            }

            AgentParameterType.INTEGER -> {

                Schema.integer(

                    description =
                        parameter.description
                )
            }

            AgentParameterType.NUMBER -> {

                Schema.double(

                    description =
                        parameter.description
                )
            }

            AgentParameterType.BOOLEAN -> {

                Schema.boolean(

                    description =
                        parameter.description
                )
            }
        }
    }
}
