package org.clc.justgoup.climbingSession

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import org.clc.justgoup.boulder.Boulder
import org.clc.justgoup.boulder.Grade
import org.clc.justgoup.boulder.VGrade
import org.clc.justgoup.testsupport.FakeClimbingSessionRepository
import org.clc.justgoup.testsupport.FakeScoringStateStore
import org.clc.justgoup.testsupport.testScoringEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BoulderSessionStorageTest {

    @Test
    fun `invalidate returns fresh points`() = runTest {
        val repository = FakeClimbingSessionRepository(sessionsToExport = (1..4).map(::session))
        val storage = BoulderSessionStorage(repository, testScoringEngine())
        storage.start()
        val previousTotal = storage.points.value.totalPoints

        repository.exportedSessions = (1..5).map(::session)
        val result = storage.invalidate()

        assertTrue(result.totalPoints > previousTotal)
        assertEquals(result.totalPoints, storage.points.value.totalPoints)
        assertEquals(result.sessionPoints["s5"], result.boulderPoints["b5"]?.total)
    }

    @Test
    fun `mutation succeeds when refresh fails and later refresh retries`() = runTest {
        val repository = FakeClimbingSessionRepository(sessionsToExport = (1..4).map(::session))
        val store = FakeScoringStateStore()
        val storage = BoulderSessionStorage(repository, testScoringEngine(store))
        storage.start()
        val previousPoints = storage.points.value

        store.failOnLoad = true
        val result = storage.invalidateAfter { "committed" }

        assertEquals("committed", result)
        assertEquals(previousPoints, storage.points.value)

        store.failOnLoad = false
        storage.start()
        assertTrue(storage.points.value.totalPoints > 0.0)
    }

    @Test
    fun `mutation errors propagate`() = runTest {
        val storage = BoulderSessionStorage(FakeClimbingSessionRepository(), testScoringEngine())

        assertFailsWith<IllegalStateException> {
            storage.invalidateAfter<Unit> { throw IllegalStateException("mutation failed") }
        }
    }
}

private fun session(index: Int) = ClimbingSession(
    id = "s$index",
    location = "Gym",
    startTime = LocalDateTime.parse("2026-01-${index.toString().padStart(2, '0')}T09:00:00"),
    boulders = listOf(
        Boulder(
            id = "b$index",
            grade = Grade.VScale(VGrade(value = 0)),
            attempts = 1,
            sent = true,
        )
    ),
)
