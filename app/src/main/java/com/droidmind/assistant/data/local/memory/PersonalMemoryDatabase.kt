package com.droidmind.assistant.data.local.memory

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "personal_memory")
data class PersonalMemoryEntity(
    @PrimaryKey val id: String,
    val label: String,
    val value: String,
    val updatedAt: Long
)

@Dao
interface PersonalMemoryDao {
    @Query("SELECT * FROM personal_memory ORDER BY updatedAt DESC, id ASC")
    fun observe(): Flow<List<PersonalMemoryEntity>>
    @Query("SELECT * FROM personal_memory ORDER BY updatedAt DESC, id ASC")
    suspend fun all(): List<PersonalMemoryEntity>
    @Insert
    suspend fun insert(row: PersonalMemoryEntity)
    @Update
    suspend fun update(row: PersonalMemoryEntity): Int
    @Query("DELETE FROM personal_memory WHERE id = :id")
    suspend fun delete(id: String): Int
    @Query("DELETE FROM personal_memory")
    suspend fun clear()
}

@Database(entities = [PersonalMemoryEntity::class], version = 1, exportSchema = true)
abstract class PersonalMemoryDatabase : RoomDatabase() {
    abstract fun memories(): PersonalMemoryDao
}
