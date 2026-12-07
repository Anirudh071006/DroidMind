package com.droidmind.assistant.di

import com.droidmind.assistant.agent.router.HybridIntentRouter
import com.droidmind.assistant.agent.router.IntentRouter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class IntentRouterModule {
    @Binds
    abstract fun bindIntentRouter(implementation: HybridIntentRouter): IntentRouter
}
