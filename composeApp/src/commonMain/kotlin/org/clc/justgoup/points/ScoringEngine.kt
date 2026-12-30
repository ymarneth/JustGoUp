package org.clc.justgoup.points

import org.clc.justgoup.scoring.ProgressionState
import org.clc.justgoup.climbingSession.ClimbingSession

data class BoulderPoints(
    val base: Double,
    val surprise: Double,
    val grit: Double,
    val hasBreakdown: Boolean = true,
) {
    val total: Double get() = base + surprise + grit
}

data class ScoredSession(
    val pointsByBoulder: Map<String, BoulderPoints>,
)

/** Total, per-session, and per-boulder points. */
data class ProgressionResult(
    val totalPoints: Double,
    val theta: Double,
    val sessionPoints: Map<String, Double>,
    val boulderPoints: Map<String, BoulderPoints>,
) {
    companion object {
        val EMPTY = ProgressionResult(0.0, 0.0, emptyMap(), emptyMap())
    }
}

/** Replay sessions oldest-first and cache the result. */
class ScoringEngine(
    private val store: ScoringStateStore,
    private val catalogLoader: suspend () -> org.clc.justgoup.scoring.GradeCatalog = ::loadGradeCatalog,
) {
    // Load the catalog once.
    private var cachedAdapter: ScoringAdapter? = null

    private suspend fun adapter(): ScoringAdapter =
        cachedAdapter ?: ScoringAdapter(catalogLoader()).also { cachedAdapter = it }

    /** Predicted first-try success probability for a domain grade. */
    suspend fun successProbability(theta: Double, grade: org.clc.justgoup.boulder.Grade): Double? =
        adapter().successProbability(theta, grade)

    /** Return cached points, or recalculate when the scoring config changed. */
    suspend fun current(sessions: List<ClimbingSession>): ProgressionResult {
        val fingerprint = adapter().newModel().configFingerprint
        val cached = store.load()
        return if (cached != null && cached.state.configFingerprint == fingerprint) {
            // Rebuild session totals from cached boulder points.
            cached.result.copy(sessionPoints = sessionPointsFrom(sessions, cached.result.boulderPoints))
        } else {
            recalculate(sessions)
        }
    }

    private fun sessionPointsFrom(
        sessions: List<ClimbingSession>,
        boulderPoints: Map<String, BoulderPoints>,
    ): Map<String, Double> = sessions.associate { session ->
        session.id to session.boulders.sumOf { boulderPoints[it.id]?.total ?: 0.0 }
    }

    /** Replay all sessions and save the result. */
    suspend fun recalculate(sessions: List<ClimbingSession>): ProgressionResult {
        val ordered = sessions.sortedBy { it.startTime }
        val adapter = adapter()
        val model = adapter.newModel()

        val scored = ordered.mapNotNull { adapter.scoreSessionByBoulder(model, it) }
        val boulderPoints = scored.flatMap { it.pointsByBoulder.entries }.associate { it.key to it.value }
        val sessionPoints = sessionPointsFrom(ordered, boulderPoints)
        val result = ProgressionResult(
            totalPoints = model.totalPoints,
            theta = model.theta,
            sessionPoints = sessionPoints,
            boulderPoints = boulderPoints,
        )
        store.save(ScoringState(model.saveState(), result))
        return result
    }
}

data class ScoringState(
    val state: ProgressionState,
    val result: ProgressionResult,
)

interface ScoringStateStore {
    suspend fun load(): ScoringState?
    suspend fun save(state: ScoringState)
}
