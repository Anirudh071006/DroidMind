
package com.droidmind.assistant.di

import com.droidmind.assistant.data.repository.ConversationRepositoryImpl
import com.droidmind.assistant.domain.repository.ConversationRepository

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindConversationRepository(
        implementation: ConversationRepositoryImpl
    ): ConversationRepository
}
