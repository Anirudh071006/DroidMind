
package com.droidmind.assistant.di

import com.droidmind.assistant.agent.tools.AgentToolRegistry
import com.droidmind.assistant.agent.validation.AgentArgumentValidator

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AgentRegistryEntryPoint {

    fun agentToolRegistry(): AgentToolRegistry

    fun agentArgumentValidator(): AgentArgumentValidator
}
