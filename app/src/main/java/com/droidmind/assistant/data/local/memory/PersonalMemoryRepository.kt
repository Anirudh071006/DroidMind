package com.droidmind.assistant.data.local.memory

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.droidmind.assistant.core.memory.MemoryPolicy
import java.io.File
import java.util.UUID

class PersonalMemoryRepository internal constructor(private val db: PersonalMemoryDatabase) {
    private val dao = db.memories()
    val memories = dao.observe()

    suspend fun save(id: String?, label: String, value: String) = db.withTransaction {
        val draft = MemoryPolicy.validate(label, value)
        val rows = dao.all()
        require(rows.none { it.id != id && it.label.equals(draft.label, true) && it.value.equals(draft.value, true) }) {
            "This memory already exists."
        }
        val row = PersonalMemoryEntity(id ?: UUID.randomUUID().toString(), draft.label, draft.value, System.currentTimeMillis())
        if (id == null) {
            require(rows.size < MemoryPolicy.MAX_MEMORIES) { "Memory limit reached." }
            dao.insert(row)
        } else {
            check(dao.update(row) == 1) { "Memory no longer exists." }
        }
    }
    suspend fun delete(id: String) { dao.delete(id) }
    suspend fun clear() { dao.clear() }
    suspend fun stillCurrent(items: List<MemoryPolicy.Item>): Boolean {
        val current = dao.all().associateBy { it.id }
        return items.all { item -> current[item.id]?.let { it.label == item.label && it.value == item.value } == true }
    }
    companion object {
        @Volatile private var instance: PersonalMemoryRepository? = null
        fun get(context: Context): PersonalMemoryRepository = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                val database = Room.databaseBuilder(app, PersonalMemoryDatabase::class.java,
                    File(app.noBackupFilesDir, "droidmind_personal_memory.db").absolutePath).build()
                PersonalMemoryRepository(database).also { instance = it }
            }
        }
    }
}

internal fun PersonalMemoryEntity.asItem() = MemoryPolicy.Item(id, label, value)
