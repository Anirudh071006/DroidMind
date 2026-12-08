package com.droidmind.assistant.routine

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.core.routine.*
import com.droidmind.assistant.data.local.routine.*
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoutineStorageIntegrationTest {
    private lateinit var db: RoutineDatabase
    private lateinit var repo: RoutineRepository
    private var now = ZonedDateTime.parse("2026-12-08T17:59:00+05:30[Asia/Kolkata]")
    private var calls = 0
    private val scheduled = mutableListOf<Boolean>()
    private val spec = RoutineSpec("Study", RoutineKind.REMINDER,18,0,RoutinePolicy.DAILY)
    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, RoutineDatabase::class.java).build()
        repo = RoutineRepository(db, { scheduled.add(it); Unit }, { calls++; RoutineOutcome(RoutineRunStatus.HANDED_OFF,"Test only") }, { now })
    }
    @After fun close() { db.close() }
    @Test fun createDisabled() = runBlocking {
        val id = repo.create(spec); assertFalse(db.routines().find(id)!!.enabled); assertTrue(scheduled.isEmpty())
        now = now.plusMinutes(1); repo.runDue(); assertEquals(0,calls)
    }
    @Test fun enableAndClaimOnce() = runBlocking {
        val id = repo.create(spec); assertTrue(repo.setEnabled(id,true)); assertEquals(listOf(true),scheduled)
        now = now.plusMinutes(1); repo.runDue(); repo.runDue(); assertEquals(1,calls)
        assertEquals("HANDED_OFF",repo.history.first().single().status)
    }
    @Test fun clearDoesNotReplay() = runBlocking {
        val id = repo.create(spec); repo.setEnabled(id,true); now = now.plusMinutes(1); repo.runDue()
        repo.clearHistory(); repo.runDue(); assertEquals(1,calls); assertTrue(repo.history.first().isEmpty())
    }
    @Test fun editDisablesAndDeleteCascades() = runBlocking {
        val id = repo.create(spec); repo.setEnabled(id,true); now = now.plusMinutes(1); repo.runDue()
        assertTrue(repo.edit(id,spec.copy(title="New study"))); assertFalse(db.routines().find(id)!!.enabled)
        assertEquals(false,scheduled.last()); repo.delete(id); assertTrue(repo.history.first().isEmpty())
    }
    @Test fun interruptedNotReplayed() = runBlocking {
        val id = repo.create(spec); repo.setEnabled(id,true); now = now.plusMinutes(1)
        val day = now.toLocalDate().toEpochDay(); val row = db.routines().find(id)!!
        db.routines().update(row.copy(lastClaimedDay=day)); db.routines().insertRun(RoutineRunEntity(id,day,now.toInstant().toEpochMilli(),"STARTED","test"))
        repo.runDue(); assertEquals(0,calls); assertEquals("INTERRUPTED",repo.history.first().single().status)
    }
}
