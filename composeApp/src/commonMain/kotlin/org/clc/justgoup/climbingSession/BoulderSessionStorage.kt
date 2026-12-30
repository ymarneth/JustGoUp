package org.clc.justgoup.climbingSession

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.clc.justgoup.points.ProgressionResult
import org.clc.justgoup.points.ScoringEngine

/** Shared session and points cache. */
class BoulderSessionStorage(
    private val repository: ClimbingSessionRepository,
    private val scoringEngine: ScoringEngine,
) {
    private val mutex = Mutex()
    private val _sessions = MutableStateFlow<List<ClimbingSession>>(emptyList())
    val sessions: StateFlow<List<ClimbingSession>> = _sessions.asStateFlow()

    private val _points = MutableStateFlow(ProgressionResult.EMPTY)
    val points: StateFlow<ProgressionResult> = _points.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private var started = false

    /** Load once; later calls are no-ops. */
    suspend fun start() {
        refresh(force = false)
    }

    /** Reload sessions and return the newly calculated points. */
    suspend fun invalidate(): ProgressionResult = refresh(force = true)

    /** Commit a mutation, then refresh in the same order. */
    suspend fun <T> invalidateAfter(mutation: suspend () -> T): T = withContext(NonCancellable) {
        mutex.withLock {
            val result = mutation()
            try {
                refreshLocked(force = true)
            } catch (_: Throwable) {
                // The mutation is already committed; a later refresh can retry.
            }
            result
        }
    }

    private suspend fun refresh(force: Boolean): ProgressionResult =
        // A caller disappearing must not leave the shared cache half refreshed.
        withContext(NonCancellable) {
            mutex.withLock {
                refreshLocked(force)
                _points.value
            }
        }

    private suspend fun refreshLocked(force: Boolean) {
        if (!force && started) return
        _isLoading.value = true
        try {
            val sessions = repository.exportAllSessions()
            val points = if (force) scoringEngine.recalculate(sessions)
            else scoringEngine.current(sessions)
            _sessions.value = sessions
            _points.value = points
            started = true
            _isLoading.value = false
        } catch (error: Throwable) {
            // Keep the previous state and allow a later start/invalidation to retry.
            started = false
            _isLoading.value = false
            throw error
        }
    }
}
