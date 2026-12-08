package com.droidmind.assistant.notification

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.core.notification.NotificationIntelligence as I
import com.droidmind.assistant.core.notification.NotificationDashboardFilter as F
import com.droidmind.assistant.core.notification.NotificationChatQuery as Q
import com.droidmind.assistant.data.local.notification.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationDashboardIntegrationTest {
    private lateinit var db: NotificationMetadataDatabase
    private lateinit var repo: NotificationCaptureRepository
    private var granted = true
    private val now = 1_800_000_000_000L
    private val gmail = "com.google.android.gm"
    private val whatsapp = "com.whatsapp"
    @Before fun setup() {
        granted = true
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,
            NotificationMetadataDatabase::class.java).build()
        repo = NotificationCaptureRepository(db, { granted }, { now })
    }
    @After fun teardown() { db.close() }
    private suspend fun record(n: Int, app: String, category: String, time: Long = now) {
        assertTrue(repo.record(repo.state.value.generation,
            NotificationMetadataEntity(n.toString(16).padStart(64,'0'), app, time, category)))
    }
    @Test fun intersectionsAcrossAllRows() = runBlocking {
        assertTrue(repo.configure(true,setOf(gmail,whatsapp)))
        repeat(15) { record(it,gmail,"event") }
        record(16,gmail,"email"); record(17,whatsapp,"event")
        val result=repo.summarySnapshot(I.Period.LAST_7_DAYS,F(gmail,"event",I.Priority.REVIEW_FIRST))!!.summary
        assertEquals(15,result.total); assertEquals(mapOf("Gmail" to 15),result.byApp)
        assertEquals(17,repo.summarySnapshot(I.Period.LAST_7_DAYS)!!.summary.total)
    }
    @Test fun periodAndAppCombined() = runBlocking {
        repo.configure(true,setOf(gmail,whatsapp))
        record(1,gmail,"email"); record(2,gmail,"email",now-2*24*60*60*1000L); record(3,whatsapp,"msg")
        val request=Q.parse("Show my Gmail notification count last 24 hours") as Q.Request.Stats
        val summary=repo.summarySnapshot(request.period,request.filter)!!.summary
        assertEquals(1,summary.total); assertTrue(Q.format(request,summary).contains("Stored notification events: 1"))
    }
    @Test fun disabledRevokedAndUnselectedFailClosed() = runBlocking {
        repo.refresh(); assertNull(repo.summarySnapshot(I.Period.TODAY))
        repo.configure(true,setOf(gmail)); assertNull(repo.summarySnapshot(I.Period.TODAY,F(whatsapp)))
        granted=false; assertNull(repo.summarySnapshot(I.Period.TODAY,F(gmail)))
    }
    @Test fun clearInvalidatesFilteredSnapshot() = runBlocking {
        repo.configure(true,setOf(gmail)); record(1,gmail,"email")
        val snapshot=repo.summarySnapshot(I.Period.TODAY,F(gmail))!!
        assertTrue(repo.clear()); assertFalse(repo.canUseSummary(snapshot.generation))
        assertEquals(0,repo.summarySnapshot(I.Period.TODAY,F(gmail))!!.summary.total)
    }
}
