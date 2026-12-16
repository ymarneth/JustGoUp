package org.clc.justgoup.points

import com.justgoup.scoring.ProgressionState
import org.clc.justgoup.climbingSession.ClimbingSession

/** Points awarded to one boulder and the session it belongs to, keyed by boulder id. */
data class ScoredSession(
    val sessionId: String,
    val totalPoints: Double,
    val pointsByBoulder: Map<String, Double>,
)

/** Everything the UI needs: per-boulder points, per-session points, and the running total. */
data class ProgressionResult(
    val totalPoints: Double,
    val sessionPoints: Map<String, Double>,
    val boulderPoints: Map<String, Double>,
) {
    companion object {
        val EMPTY = ProgressionResult(0.0, emptyMap(), emptyMap())
    }
}

/**
 * Scores a climber's history by replaying every session, oldest-first, and persisting the
 * resulting [ProgressionState]. Recalculation always replays the complete history, so the result
 * stays consistent with the current sessions — no incremental state to keep in sync.
 *
 * The persisted state's config fingerprint lets [current] detect a scoring-config change and
 * recalculate; otherwise the cached points are returned without replaying.
 */
class ScoringEngine(
    private val store: ScoringStateStore,
    private val catalogLoader: suspend () -> com.justgoup.scoring.GradeCatalog = ::loadGradeCatalog,
) {
    // The catalog is loaded once, on first use, so DI construction stays synchronous.
    private var cachedAdapter: ScoringAdapter? = null

    private suspend fun adapter(): ScoringAdapter =
        cachedAdapter ?: ScoringAdapter(catalogLoader()).also { cachedAdapter = it }

    /**
     * Current points. Returns the cached result when the scoring config is unchanged, otherwise
     * recalculates from [sessions]. Call [recalculate] after any session mutation.
     */
    suspend fun current(sessions: List<ClimbingSession>): ProgressionResult {
        val fingerprint = adapter().newModel().configFingerprint
        val cached = store.load()
        return if (cached != null && cached.state.configFingerprint == fingerprint) {
            // Cache hit: per-boulder points are stored, so per-session points are summed from
            // them without replaying the scoring.
            cached.result.copy(sessionPoints = sessionPointsFrom(sessions, cached.result.boulderPoints))
        } else {
            recalculate(sessions)
        }
    }

    private fun sessionPointsFrom(
        sessions: List<ClimbingSession>,
        boulderPoints: Map<String, Double>,
    ): Map<String, Double> = sessions.associate { session ->
        session.id to session.boulders.sumOf { boulderPoints[it.id] ?: 0.0 }
    }

    /** Replay every session and persist the outcome. Used after mutations and by the menu action. */
    suspend fun recalculate(sessions: List<ClimbingSession>): ProgressionResult {
        val ordered = sessions.sortedBy { it.startTime }
        val adapter = adapter()
        val model = adapter.newModel()

        val scored = ordered.mapNotNull { adapter.scoreSessionByBoulder(model, it) }
        val boulderPoints = scored.flatMap { it.pointsByBoulder.entries }.associate { it.key to it.value }
        val sessionPoints = sessionPointsFrom(ordered, boulderPoints)
        val result = ProgressionResult(
            totalPoints = model.totalPoints,
            sessionPoints = sessionPoints,
            boulderPoints = boulderPoints,
        )
        store.save(ScoringState(model.saveState(), result))
        return result
    }
}

/** A persisted scoring outcome: the engine state plus the points derived from it. */
data class ScoringState(
    val state: ProgressionState,
    val result: ProgressionResult,
)

/** Persistence abstraction so the engine stays free of SQLDelight and is testable. */
interface ScoringStateStore {
    suspend fun load(): ScoringState?
    suspend fun save(state: ScoringState)
    suspend fun clear()
}
