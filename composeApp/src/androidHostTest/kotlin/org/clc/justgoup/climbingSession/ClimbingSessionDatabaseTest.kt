package org.clc.justgoup.climbingSession

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import org.clc.justgoup.boulder.Boulder
import org.clc.justgoup.boulder.Grade
import org.clc.justgoup.boulder.VGrade
import org.clc.justgoup.cache.Database
import org.clc.justgoup.cache.DatabaseDriverFactory
import org.clc.justgoup.cache.JustGoUpDatabase
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Uses its own SQLite driver, so it does not cover the foreign key setting of the Android and iOS drivers. */
class ClimbingSessionDatabaseTest {

    private val driver = JdbcSqliteDriver(
        url = JdbcSqliteDriver.IN_MEMORY,
        properties = Properties().apply { put("foreign_keys", "true") }
    ).also { JustGoUpDatabase.Schema.create(it) }

    private val database = Database(object : DatabaseDriverFactory {
        override fun createDriver(): SqlDriver = driver
    })
    private val repository = ClimbingSessionRepositoryImpl(database)

    @AfterTest
    fun closeDatabase() = driver.close()

    @Test
    fun `deleting a session removes only its own boulders`() = runTest {
        repository.restoreSessions(listOf(session("s1", "b1", "b2"), session("s2", "b3")))

        repository.deleteSession("s1")

        assertNull(database.findBoulderById("b1"))
        assertNull(database.findBoulderById("b2"))
        assertNotNull(database.findBoulderById("b3"))
    }

    @Test
    fun `deleted sessions can be restored from a backup`() = runTest {
        repository.restoreSessions(listOf(session("s1", "b1", "b2"), session("s2", "b3")))
        val backup = repository.exportAllSessions()
        backup.forEach { repository.deleteSession(it.id) }

        val restoredCount = repository.restoreSessions(backup)

        assertEquals(2, restoredCount)
        assertEquals(backup, repository.exportAllSessions())
    }

    @Test
    fun `failed import changes nothing`() = runTest {
        repository.restoreSessions(listOf(session("s1", "b1")))
        database.saveScoringState(1.0, 10.0, 1, "test", null, mapOf("b1" to 10.0))
        val before = repository.exportAllSessions()

        // The last boulder reuses a duplicate id, so the import fails after s2 and part of s3 were written.
        assertFails {
            repository.restoreSessions(listOf(session("s2", "b2"), session("s3", "b3", "b1")))
        }

        assertEquals(before, repository.exportAllSessions())
        assertNotNull(database.getScoringState())
    }

    @Test
    fun `successful import clears the saved points`() = runTest {
        database.saveScoringState(1.0, 10.0, 1, "test", null, emptyMap())

        repository.restoreSessions(listOf(session("s1", "b1")))

        assertNull(database.getScoringState())
    }

    @Test
    fun `migration removes boulders without a session`() = runTest {
        repository.restoreSessions(listOf(session("s1", "b1"), session("s2", "b2")))
        // Recreate the state left by app versions that did not enable foreign keys.
        driver.execute(null, "PRAGMA foreign_keys = OFF", 0)
        repository.deleteSession("s1")
        assertNotNull(database.findBoulderById("b1"))

        JustGoUpDatabase.Schema.migrate(driver, oldVersion = 3, newVersion = 4)

        assertNull(database.findBoulderById("b1"))
        assertNotNull(database.findBoulderById("b2"))
    }

    private fun session(id: String, vararg boulderIds: String) = ClimbingSession(
        id = id,
        location = "Test Gym",
        startTime = LocalDateTime.parse("2026-07-08T09:00:00"),
        boulders = boulderIds.map { boulderId ->
            Boulder(
                id = boulderId,
                grade = Grade.VScale(VGrade(3)),
                attempts = 1,
                sent = true,
                createdAt = LocalDateTime.parse("2026-07-08T09:10:00")
            )
        }
    )
}
