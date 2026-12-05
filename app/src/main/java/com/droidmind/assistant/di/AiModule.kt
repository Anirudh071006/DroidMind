
package com.droidmind.assistant.di

import com.droidmind.assistant.data.repository.GeminiRepositoryImpl
import com.droidmind.assistant.domain.repository.AiRepository

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AiModule {

    @Binds
    abstract fun bindAiRepository(
        implementation: GeminiRepositoryImpl
    ): AiRepository
}
