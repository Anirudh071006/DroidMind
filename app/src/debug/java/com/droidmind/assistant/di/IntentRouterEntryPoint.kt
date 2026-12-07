package com.droidmind.assistant.di

import com.droidmind.assistant.agent.router.IntentRouter
import com.droidmind.assistant.agent.tools.AgentToolRegistry
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface IntentRouterEntryPoint {
    fun intentRouter(): IntentRouter
    fun agentToolRegistry(): AgentToolRegistry
}
