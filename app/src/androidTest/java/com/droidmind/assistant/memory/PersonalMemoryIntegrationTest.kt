package com.droidmind.assistant.memory

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.core.memory.MemoryPolicy
import com.droidmind.assistant.data.local.memory.PersonalMemoryDatabase
import com.droidmind.assistant.data.local.memory.PersonalMemoryRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersonalMemoryIntegrationTest {
    private fun database() = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext, PersonalMemoryDatabase::class.java).build()
    @Test fun createAndEdit() = runBlocking {
        val db = database()
        try {
            val repo = PersonalMemoryRepository(db)
            repo.save(null, "Study", "Kotlin")
            val row = db.memories().all().single()
            repo.save(row.id, "Study", "Android")
            assertEquals("Android", db.memories().all().single().value)
        } finally { db.close() }
    }
    @Test fun deleteAndClear() = runBlocking {
        val db = database()
        try {
            val repo = PersonalMemoryRepository(db)
            repo.save(null, "One", "Example one")
            repo.save(null, "Two", "Example two")
            repo.delete(db.memories().all().first().id)
            assertEquals(1, db.memories().all().size)
            repo.clear()
            assertTrue(db.memories().all().isEmpty())
        } finally { db.close() }
    }
    @Test fun duplicateRejected() = runBlocking {
        val db = database()
        try {
            val repo = PersonalMemoryRepository(db)
            repo.save(null, "Study", "Kotlin")
            try { repo.save(null, "study", "kotlin"); fail("Duplicate accepted") }
            catch (_: IllegalArgumentException) { }
            assertEquals(1, db.memories().all().size)
        } finally { db.close() }
    }
    @Test fun staleReviewRejectedAfterEdit() = runBlocking {
        val db = database()
        try {
            val repo = PersonalMemoryRepository(db)
            repo.save(null, "Study", "Kotlin")
            val row = db.memories().all().single()
            val review = listOf(MemoryPolicy.Item(row.id, row.label, row.value))
            assertTrue(repo.stillCurrent(review))
            repo.save(row.id, "Study", "Android")
            assertFalse(repo.stillCurrent(review))
        } finally { db.close() }
    }
}
