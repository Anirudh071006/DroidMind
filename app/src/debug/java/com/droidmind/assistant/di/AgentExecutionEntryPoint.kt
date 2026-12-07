package com.droidmind.assistant.di

import com.droidmind.assistant.agent.orchestrator.AgentOrchestrator
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AgentExecutionEntryPoint {
    fun orchestrator(): AgentOrchestrator
}
