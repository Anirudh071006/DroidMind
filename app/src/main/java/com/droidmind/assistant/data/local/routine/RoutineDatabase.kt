package com.droidmind.assistant.data.local.routine

import androidx.room.*
import com.droidmind.assistant.core.routine.RoutineKind
import com.droidmind.assistant.core.routine.RoutineSpec
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey val id: String,
    val title: String, val kind: String, val hour: Int, val minute: Int, val daysMask: Int,
    val enabled: Boolean = false, val enabledAt: Long = 0L,
    val lastClaimedDay: Long = Long.MIN_VALUE
) {
    fun spec() = RoutineSpec(title, RoutineKind.valueOf(kind), hour, minute, daysMask)
}

@Entity(tableName = "routine_runs", primaryKeys = ["routineId", "localDay"],
    foreignKeys = [ForeignKey(entity = RoutineEntity::class, parentColumns = ["id"],
        childColumns = ["routineId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("startedAt")])
data class RoutineRunEntity(val routineId: String, val localDay: Long,
    val startedAt: Long, val status: String, val detail: String)

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines ORDER BY title COLLATE NOCASE, id")
    fun observeRoutines(): Flow<List<RoutineEntity>>
    @Query("SELECT * FROM routine_runs ORDER BY startedAt DESC LIMIT 200")
    fun observeRuns(): Flow<List<RoutineRunEntity>>
    @Query("SELECT * FROM routines WHERE enabled = 1 ORDER BY id")
    suspend fun enabled(): List<RoutineEntity>
    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun find(id: String): RoutineEntity?
    @Query("SELECT COUNT(*) FROM routines")
    suspend fun count(): Int
    @Insert suspend fun insert(row: RoutineEntity)
    @Update suspend fun update(row: RoutineEntity)
    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun delete(id: String)
    @Query("DELETE FROM routine_runs")
    suspend fun clearHistory()
    @Insert suspend fun insertRun(row: RoutineRunEntity)
    @Query("UPDATE routine_runs SET status = :status, detail = :detail WHERE routineId = :id AND localDay = :day AND status = 'STARTED'")
    suspend fun finish(id: String, day: Long, status: String, detail: String)
    @Query("UPDATE routine_runs SET status = 'INTERRUPTED', detail = 'Previous execution interrupted; not retried.' WHERE status = 'STARTED'")
    suspend fun recoverInterrupted()
    @Query("DELETE FROM routine_runs WHERE startedAt < :cutoff")
    suspend fun prune(cutoff: Long)
    @Query("DELETE FROM routine_runs WHERE (routineId, localDay) IN (SELECT routineId, localDay FROM routine_runs ORDER BY startedAt DESC, routineId, localDay LIMIT -1 OFFSET 200)")
    suspend fun trim()
}

@Database(entities = [RoutineEntity::class, RoutineRunEntity::class], version = 1, exportSchema = true)
abstract class RoutineDatabase : RoomDatabase() {
    abstract fun routines(): RoutineDao
}
