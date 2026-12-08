package com.droidmind.assistant.di

import com.droidmind.assistant.domain.repository.AiRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationSummaryEntryPoint {
    fun aiRepository(): AiRepository
}
