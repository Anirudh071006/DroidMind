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
class RoutineDashboardIntegrationTest {
    private lateinit var db: RoutineDatabase
    private lateinit var repo: RoutineRepository
    private val now = ZonedDateTime.parse("2026-12-08T17:45:00+05:30[Asia/Kolkata]")
    private var schedulerFails = false
    private var time = now
    private val schedules = mutableListOf<Boolean>()
    private val draft = RoutineSpec("Study", RoutineKind.REMINDER, 18, 0, RoutinePolicy.WEEKDAYS)

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, RoutineDatabase::class.java).build()
        repo = RoutineRepository(db, { enabled -> if (schedulerFails) error("Fake scheduling failure"); schedules.add(enabled); Unit },
            { RoutineOutcome(RoutineRunStatus.BLOCKED, "Synthetic permission denial") }, { time })
    }
    @After fun close() { db.close() }

    @Test fun creationAndEditingRequireExplicitEnable() = runBlocking {
        val id = repo.create(draft)
        assertFalse(repo.routines.first().single().enabled)
        assertTrue(repo.setEnabled(id,true))
        assertTrue(repo.edit(id, draft.copy(title="Study revised", daysMask=65)))
        val row = repo.routines.first().single()
        assertEquals("Study revised",row.title); assertEquals(65,row.daysMask); assertFalse(row.enabled)
        assertEquals(listOf(true,false),schedules)
    }
    @Test fun enableFailsClosedWhenSchedulerFails() = runBlocking {
        val id = repo.create(draft); schedulerFails = true
        var failed = false
        try { repo.setEnabled(id,true) } catch (_: IllegalStateException) { failed = true }
        assertTrue(failed); assertFalse(repo.routines.first().single().enabled)
    }
    @Test fun blockedRunVisibleAndClearDoesNotReplay() = runBlocking {
        val id = repo.create(draft); repo.setEnabled(id,true); time = now.plusMinutes(15)
        repo.runDue(); assertEquals("BLOCKED",repo.history.first().single().status)
        repo.clearHistory(); repo.runDue(); assertTrue(repo.history.first().isEmpty())
    }
    @Test fun reconcileReflectsEnabledState() = runBlocking {
        val id = repo.create(draft); repo.reconcile(); assertEquals(false,schedules.last())
        repo.setEnabled(id,true); repo.reconcile(); assertEquals(true,schedules.last())
        repo.setEnabled(id,false); repo.reconcile(); assertEquals(false,schedules.last())
    }
}
