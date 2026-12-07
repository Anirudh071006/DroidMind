
package com.droidmind.assistant.di

import com.droidmind.assistant.data.repository.GeminiAgentRepositoryImpl
import com.droidmind.assistant.domain.repository.AgentAiRepository

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AgentAiModule {

    // ========================================
    // AGENT AI REPOSITORY BINDING
    // ========================================

    @Binds
    abstract fun bindAgentAiRepository(

        implementation: GeminiAgentRepositoryImpl

    ): AgentAiRepository
}
