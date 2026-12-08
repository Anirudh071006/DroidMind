package com.droidmind.assistant.routine

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.droidmind.assistant.core.routine.*
import com.droidmind.assistant.data.local.routine.*
import java.time.ZonedDateTime
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoutineTriggerIntegrationTest {
    @Test fun triggersFollowEnabledStateAndClaims() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, RoutineDatabase::class.java).build()
        try {
            var now = ZonedDateTime.parse("2026-12-08T15:19:00+05:30[Asia/Kolkata]")
            val candidates = mutableListOf<List<Instant>>()
            val repo = RoutineRepository(db, {}, { RoutineOutcome(RoutineRunStatus.COMPLETED, "Synthetic") }, { now },
                { rows, time -> candidates.add(rows.mapNotNull { RoutineNextOccurrence.find(it.spec(), time, it.enabled, it.enabledAt, it.lastClaimedDay) }); Unit })
            val spec = RoutineSpec("Study", RoutineKind.REMINDER, 15, 20, RoutinePolicy.DAILY)
            val id = repo.create(spec)
            assertTrue(candidates.isEmpty())
            repo.setEnabled(id,true)
            assertEquals(listOf(now.plusMinutes(1).toInstant()), candidates.last())
            now = now.plusMinutes(1)
            repo.runDue()
            assertEquals(listOf(now.plusDays(1).toInstant()), candidates.last())
            repo.setEnabled(id,false)
            assertTrue(candidates.last().isEmpty())
            repo.setEnabled(id,true)
            repo.edit(id,spec.copy(hour=16))
            assertTrue(candidates.last().isEmpty())
            repo.delete(id)
            assertTrue(candidates.last().isEmpty())
        } finally { db.close() }
    }
}
