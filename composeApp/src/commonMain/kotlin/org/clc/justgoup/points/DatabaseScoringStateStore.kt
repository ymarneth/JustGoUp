package org.clc.justgoup.points

import com.justgoup.scoring.ProgressionState
import org.clc.justgoup.cache.Database

/** SQLDelight-backed [ScoringStateStore]. The state is a single row (id = 1). */
internal class DatabaseScoringStateStore(
    private val database: Database,
) : ScoringStateStore {

    override suspend fun load(): ScoringState? {
        val row = database.getScoringState() ?: return null
        val boulderPoints = database.getAllBoulderPoints()
        return ScoringState(
            state = ProgressionState(
                theta = row.theta,
                totalPoints = row.totalPoints,
                completedSessions = row.completedSessions.toInt(),
                scoringVersion = row.scoringVersion,
                configFingerprint = row.configFingerprint,
            ),
            result = ProgressionResult(
                totalPoints = row.totalPoints,
                sessionPoints = emptyMap(), // recomputed on the next recalculate; not needed for the cache check
                boulderPoints = boulderPoints,
            ),
        )
    }

    override suspend fun save(state: ScoringState) {
        database.saveScoringState(
            theta = state.state.theta,
            totalPoints = state.state.totalPoints,
            completedSessions = state.state.completedSessions,
            scoringVersion = state.state.scoringVersion,
            configFingerprint = state.state.configFingerprint,
        )
        database.saveBoulderPoints(state.result.boulderPoints)
    }

    override suspend fun clear() {
        database.clearScoringState()
        database.saveBoulderPoints(emptyMap())
    }
}
