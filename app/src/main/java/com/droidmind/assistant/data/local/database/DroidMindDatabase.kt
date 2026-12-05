
package com.droidmind.assistant.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase

import com.droidmind.assistant.data.local.dao.ConversationDao
import com.droidmind.assistant.data.local.dao.MessageDao
import com.droidmind.assistant.data.local.entity.ConversationEntity
import com.droidmind.assistant.data.local.entity.MessageEntity

// ============================================
// DROIDMIND ROOM DATABASE
// ============================================

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class DroidMindDatabase : RoomDatabase() {

    abstract fun conversationDao(): ConversationDao

    abstract fun messageDao(): MessageDao

    companion object {

        const val DATABASE_NAME = "droidmind.db"
    }
}
