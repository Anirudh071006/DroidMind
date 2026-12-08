package com.droidmind.assistant.data.local.notification

import androidx.room.Database
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "notification_metadata", indices = [Index("postedAt")])
data class NotificationMetadataEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val postedAt: Long,
    val category: String
)

@Entity(tableName = "notification_capture_config")
data class NotificationCaptureConfig(
    @PrimaryKey val id: Int = 1,
    val enabled: Boolean = false,
    val selectedPackages: String = ""
)

@Dao
interface NotificationMetadataDao {
    @Query("SELECT * FROM notification_capture_config WHERE id = 1")
    suspend fun config(): NotificationCaptureConfig?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveConfig(config: NotificationCaptureConfig)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: NotificationMetadataEntity)

    @Query("SELECT * FROM notification_metadata ORDER BY postedAt DESC, id DESC LIMIT 10")
    suspend fun recent(): List<NotificationMetadataEntity>

    @Query("SELECT * FROM notification_metadata ORDER BY postedAt DESC, id DESC LIMIT 500")
    suspend fun summaryRows(): List<NotificationMetadataEntity>

    @Query("SELECT COUNT(*) FROM notification_metadata")
    suspend fun count(): Int

    @Query("DELETE FROM notification_metadata WHERE postedAt < :cutoff OR postedAt > :now")
    suspend fun prune(cutoff: Long, now: Long)

    @Query("DELETE FROM notification_metadata WHERE id IN (SELECT id FROM notification_metadata ORDER BY postedAt DESC, id DESC LIMIT -1 OFFSET :maxRows)")
    suspend fun trim(maxRows: Int)

    @Query("DELETE FROM notification_metadata")
    suspend fun clear()
}

// Separate from the conversation database. Schema export enabled for future migrations.
@Database(entities = [NotificationMetadataEntity::class, NotificationCaptureConfig::class],
    version = 1, exportSchema = true)
abstract class NotificationMetadataDatabase : RoomDatabase() {
    abstract fun notifications(): NotificationMetadataDao
}
