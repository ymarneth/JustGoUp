package org.clc.justgoup.points

import org.clc.justgoup.scoring.ProgressionState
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
                theta = row.theta,
                sessionPoints = emptyMap(), // Rebuilt from sessions on a cache hit.
                boulderPoints = boulderPoints.mapValues {
                    BoulderPoints(base = it.value, surprise = 0.0, grit = 0.0, hasBreakdown = false)
                },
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
            boulderPoints = state.result.boulderPoints.mapValues { it.value.total },
        )
    }
}
