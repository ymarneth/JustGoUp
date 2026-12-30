package org.clc.justgoup.testsupport

import org.clc.justgoup.scoring.Grade
import org.clc.justgoup.scoring.GradeCatalog
import org.clc.justgoup.climbingSession.BoulderSessionStorage
import org.clc.justgoup.climbingSession.ClimbingSessionRepository
import org.clc.justgoup.points.ScoringEngine
import org.clc.justgoup.points.ScoringState
import org.clc.justgoup.points.ScoringStateStore

internal class FakeScoringStateStore : ScoringStateStore {
    var state: ScoringState? = null
    var failOnLoad = false
    override suspend fun load(): ScoringState? {
        if (failOnLoad) throw IllegalStateException("refresh failed")
        return state
    }
    override suspend fun save(state: ScoringState) { this.state = state }
}

/** Scoring engine with a minimal catalog for ViewModel tests. */
internal fun testScoringEngine(
    store: ScoringStateStore = FakeScoringStateStore(),
): ScoringEngine =
    ScoringEngine(store) {
        GradeCatalog.fromGrades(
            listOf(
                Grade(
                    lookupKey = "v-V0",
                    system = "V-Scale",
                    systemKey = "v",
                    grade = "V0",
                    category = "bouldering",
                    betaLower = -1.0,
                    betaMid = 0.0,
                    betaUpper = 1.0,
                )
            )
        )
    }

internal fun testSessionStorage(
    repository: ClimbingSessionRepository = FakeClimbingSessionRepository(),
): BoulderSessionStorage = BoulderSessionStorage(repository, testScoringEngine())
