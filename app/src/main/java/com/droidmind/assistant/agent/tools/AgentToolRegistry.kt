
package com.droidmind.assistant.agent.tools

import com.droidmind.assistant.agent.model.AgentToolCall
import com.droidmind.assistant.agent.model.AgentToolDefinition

import com.droidmind.assistant.agent.validation.AgentArgumentValidator
import com.droidmind.assistant.agent.validation.AgentValidationResult

class AgentToolRegistry(

    tools: Collection<AgentTool> = emptyList(),

    private val validator: AgentArgumentValidator =
        AgentArgumentValidator()

) {

    private val registeredTools:
            Map<String, AgentTool>

    private val registeredDefinitions:
            Map<String, AgentToolDefinition>

    init {

        val toolMap =
            linkedMapOf<String, AgentTool>()

        val definitionMap =
            linkedMapOf<String, AgentToolDefinition>()

        tools.forEach { tool ->

            val sourceDefinition = tool.definition

            val definition = sourceDefinition.copy(
                parameters =
                    sourceDefinition.parameters.toList()
            )

            validateDefinition(definition)

            require(definition.name !in toolMap) {

                "Duplicate tool name: ${definition.name}"
            }

            toolMap[definition.name] = tool

            definitionMap[definition.name] = definition
        }

        registeredTools = toolMap.toMap()

        registeredDefinitions = definitionMap.toMap()
    }

    // Total registered tools

    val toolCount: Int
        get() = registeredTools.size

    // Check tool availability

    fun containsTool(
        toolName: String
    ): Boolean {

        return toolName in registeredTools
    }

    // Retrieve tool implementation

    fun getTool(
        toolName: String
    ): AgentTool? {

        return registeredTools[toolName]
    }

    // Retrieve tool definition

    fun getDefinition(
        toolName: String
    ): AgentToolDefinition? {

        return registeredDefinitions[toolName]
            ?.let { definition ->

                definition.copy(
                    parameters =
                        definition.parameters.toList()
                )
            }
    }

    // Retrieve all tool definitions

    fun getAllDefinitions():
            List<AgentToolDefinition> {

        return registeredDefinitions.values.map {
                definition ->

            definition.copy(
                parameters =
                    definition.parameters.toList()
            )
        }
    }

    // Validate proposed tool call

    fun validateCall(
        call: AgentToolCall
    ): AgentValidationResult {

        val definition =
            registeredDefinitions[call.toolName]
                ?: return AgentValidationResult.failure(
                    "Unknown tool: ${call.toolName}"
                )

        return validator.validate(
            definition = definition,
            call = call
        )
    }

    // Validate tool definitions during registration

    private fun validateDefinition(
        definition: AgentToolDefinition
    ) {

        require(
            NAME_PATTERN.matches(definition.name)
        ) {

            "Invalid tool name: ${definition.name}"
        }

        require(
            definition.description.isNotBlank()
        ) {

            "Tool description cannot be empty."
        }

        val parameterNames = mutableSetOf<String>()

        definition.parameters.forEach { parameter ->

            require(
                NAME_PATTERN.matches(parameter.name)
            ) {

                "Invalid parameter name: ${parameter.name}"
            }

            require(
                parameter.description.isNotBlank()
            ) {

                "Parameter description cannot be empty."
            }

            require(
                parameterNames.add(parameter.name)
            ) {

                "Duplicate parameter: ${parameter.name}"
            }
        }
    }

    private companion object {

        val NAME_PATTERN =
            Regex("[a-z][a-z0-9_]{0,63}")
    }
}
