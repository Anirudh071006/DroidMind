package com.droidmind.assistant.notification

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.core.notification.NotificationIntelligence as I
import com.droidmind.assistant.data.local.notification.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationIntelligenceIntegrationTest {
    private lateinit var db: NotificationMetadataDatabase
    private lateinit var repo: NotificationCaptureRepository
    private var granted = true
    private val now = 1_800_000_000_000L
    private val gmail = "com.google.android.gm"
    @Before fun setup() {
        granted = true
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,
            NotificationMetadataDatabase::class.java).build()
        repo = NotificationCaptureRepository(db, { granted }, { now })
    }
    @After fun teardown() { db.close() }
    @Test fun readsBeyondRecentPreview() = runBlocking {
        assertTrue(repo.configure(true,setOf(gmail)))
        repeat(15) { assertTrue(repo.record(repo.state.value.generation,
            NotificationMetadataEntity(it.toString(16).padStart(64,'0'),gmail,now,"email"))) }
        assertEquals(10,repo.state.value.recent.size)
        assertEquals(15,repo.summarySnapshot(I.Period.LAST_7_DAYS)!!.summary.total)
    }
    @Test fun defaultOffAndRevokedAccess() = runBlocking {
        repo.refresh(); assertNull(repo.summarySnapshot(I.Period.TODAY))
        repo.configure(true,setOf(gmail)); val snapshot = repo.summarySnapshot(I.Period.TODAY)!!
        assertTrue(repo.canUseSummary(snapshot.generation)); granted=false
        assertFalse(repo.canUseSummary(snapshot.generation)); assertNull(repo.summarySnapshot(I.Period.TODAY))
    }
    @Test fun clearInvalidatesReviewedSnapshot() = runBlocking {
        repo.configure(true,setOf(gmail)); val snapshot = repo.summarySnapshot(I.Period.TODAY)!!
        assertTrue(repo.clear()); assertFalse(repo.canUseSummary(snapshot.generation))
    }
    @Test fun selectionChangeInvalidatesReviewedSnapshot() = runBlocking {
        repo.configure(true,setOf(gmail)); val snapshot = repo.summarySnapshot(I.Period.TODAY)!!
        repo.configure(true,setOf("com.whatsapp")); assertFalse(repo.canUseSummary(snapshot.generation))
    }
}
