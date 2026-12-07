package com.droidmind.assistant.di

import com.droidmind.assistant.agent.executor.*
import com.droidmind.assistant.agent.orchestrator.*
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AgentExecutionModule {
    @Binds @Singleton
    abstract fun bindOrchestrator(implementation: DefaultAgentOrchestrator): AgentOrchestrator

    @Binds
    abstract fun bindPermissionChecker(implementation: AndroidAgentPermissionChecker): AgentPermissionChecker

    companion object {
        @Provides @AgentMainDispatcher
        fun provideAgentDispatcher(): CoroutineDispatcher = Dispatchers.Main.immediate
    }
}
