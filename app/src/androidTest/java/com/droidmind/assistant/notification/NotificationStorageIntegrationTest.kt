package com.droidmind.assistant.notification

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.data.local.notification.*
import com.droidmind.assistant.core.notification.NotificationCapturePolicy as Policy
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationStorageIntegrationTest {
    private lateinit var db: NotificationMetadataDatabase
    private lateinit var repo: NotificationCaptureRepository
    private var granted = true
    private val now = 1_800_000_000_000L
    private val gmail = "com.google.android.gm"
    private val whatsapp = "com.whatsapp"
    private fun row(index: Int = 1, app: String = gmail, time: Long = now) =
        NotificationMetadataEntity(index.toString(16).padStart(64, '0'), app, time, "email")

    @Before fun setup() {
        granted = true
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, NotificationMetadataDatabase::class.java).build()
        repo = NotificationCaptureRepository(db, { granted }, { now })
    }
    @After fun teardown() { db.close() }

    @Test fun defaultOffAndExplicitConsent() = runBlocking {
        repo.refresh(); assertFalse(repo.state.value.enabled)
        assertFalse(repo.record(repo.state.value.generation, row()))
        assertTrue(repo.configure(true, setOf(gmail)))
        assertTrue(repo.record(repo.state.value.generation, row()))
        assertEquals(1, repo.state.value.count)
    }
    @Test fun duplicateAndUnselected() = runBlocking {
        repo.configure(true, setOf(gmail)); val gen = repo.state.value.generation
        assertTrue(repo.record(gen, row())); assertTrue(repo.record(gen, row()))
        assertFalse(repo.record(gen, row(2, whatsapp)))
        assertEquals(1, repo.state.value.count)
    }
    @Test fun clearInvalidatesQueuedEvents() = runBlocking {
        repo.configure(true, setOf(gmail)); val gen = repo.state.value.generation
        repo.record(gen, row()); assertTrue(repo.clear())
        assertFalse(repo.record(gen, row(2))); assertEquals(0, repo.state.value.count)
    }
    @Test fun disablingAndRevocation() = runBlocking {
        repo.configure(true, setOf(gmail)); repo.record(repo.state.value.generation, row())
        granted = false
        assertFalse(repo.record(repo.state.value.generation, row(2)))
        repo.refresh(); assertFalse(repo.state.value.enabled); assertEquals(0, repo.state.value.count)
        assertFalse(repo.configure(true, setOf(gmail)))
        granted = true; repo.configure(true, setOf(gmail)); repo.record(repo.state.value.generation, row())
        assertTrue(repo.configure(false, setOf(gmail))); assertEquals(0, repo.state.value.count)
    }
    @Test fun configPersistsAcrossRepositoryRecreation() = runBlocking {
        repo.configure(true, setOf(gmail)); repo.record(repo.state.value.generation, row())
        val second = NotificationCaptureRepository(db, { granted }, { now }); second.refresh()
        assertTrue(second.state.value.enabled); assertEquals(setOf(gmail), second.state.value.selected)
        assertEquals(1, second.state.value.count)
    }
    @Test fun retentionAndLimit() = runBlocking {
        repo.configure(true, setOf(gmail)); val gen = repo.state.value.generation
        assertFalse(repo.record(gen, row(time = now - Policy.RETENTION_MS - 1)))
        val dao = db.notifications()
        dao.upsert(row(1000, time = now - Policy.RETENTION_MS - 1))
        for (i in 1..505) dao.upsert(row(i))
        repo.refresh(); assertEquals(500, dao.count()); assertEquals(10, repo.state.value.recent.size)
    }
    @Test fun changedSelectionDeletesOldHistory() = runBlocking {
        repo.configure(true, setOf(gmail)); val gen = repo.state.value.generation
        repo.record(gen, row()); repo.configure(true, setOf(whatsapp))
        assertEquals(0, repo.state.value.count); assertFalse(repo.record(gen, row(2)))
    }
}
