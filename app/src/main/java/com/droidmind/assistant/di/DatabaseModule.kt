
package com.droidmind.assistant.di

import android.content.Context

import androidx.room.Room

import com.droidmind.assistant.data.local.dao.ConversationDao
import com.droidmind.assistant.data.local.dao.MessageDao
import com.droidmind.assistant.data.local.database.DroidMindDatabase

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

import javax.inject.Singleton

// ============================================
// ROOM DATABASE DEPENDENCY INJECTION
// ============================================

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    // ========================================
    // PROVIDE ROOM DATABASE
    // ========================================

    @Provides
    @Singleton
    fun provideDroidMindDatabase(
        @ApplicationContext context: Context
    ): DroidMindDatabase {

        return Room.databaseBuilder(
            context,
            DroidMindDatabase::class.java,
            DroidMindDatabase.DATABASE_NAME
        ).build()
    }

    // ========================================
    // PROVIDE CONVERSATION DAO
    // ========================================

    @Provides
    @Singleton
    fun provideConversationDao(
        database: DroidMindDatabase
    ): ConversationDao {

        return database.conversationDao()
    }

    // ========================================
    // PROVIDE MESSAGE DAO
    // ========================================

    @Provides
    @Singleton
    fun provideMessageDao(
        database: DroidMindDatabase
    ): MessageDao {

        return database.messageDao()
    }
}
