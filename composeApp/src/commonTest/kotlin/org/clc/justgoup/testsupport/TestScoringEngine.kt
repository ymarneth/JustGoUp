package org.clc.justgoup.testsupport

import com.justgoup.scoring.Grade
import com.justgoup.scoring.GradeCatalog
import org.clc.justgoup.points.ScoringEngine
import org.clc.justgoup.points.ScoringState
import org.clc.justgoup.points.ScoringStateStore

/** In-memory [ScoringStateStore] for tests; starts empty (forcing a recalc). */
internal class FakeScoringStateStore : ScoringStateStore {
    var state: ScoringState? = null
    override suspend fun load(): ScoringState? = state
    override suspend fun save(state: ScoringState) { this.state = state }
    override suspend fun clear() { state = null }
}

/**
 * A [ScoringEngine] backed by a minimal one-grade catalog, so ViewModel tests can construct
 * it without the Compose resource loader. Tests that don't assert on scoring get zero points.
 */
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
