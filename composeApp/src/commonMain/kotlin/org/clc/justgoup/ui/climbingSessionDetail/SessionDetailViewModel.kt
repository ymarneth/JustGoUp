package org.clc.justgoup.ui.climbingSessionDetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.clc.justgoup.climbingSession.ClimbingSession
import org.clc.justgoup.climbingSession.ClimbingSessionRepository
import org.clc.justgoup.points.ProgressionResult
import org.clc.justgoup.points.ScoringEngine

class SessionDetailViewModel(
    private val climbingSessionRepository: ClimbingSessionRepository,
    private val scoringEngine: ScoringEngine,
    private val sessionId: String
) : ViewModel() {
    private val _session = MutableStateFlow<ClimbingSession?>(null)
    val session: StateFlow<ClimbingSession?> = _session

    private val _progression = MutableStateFlow(ProgressionResult.EMPTY)
    val progression: StateFlow<ProgressionResult> = _progression

    init {
        viewModelScope.launch {
            refreshSession()
        }
    }

    fun deleteBoulder(id: String) {
        viewModelScope.launch {
            climbingSessionRepository.deleteBoulderFromSession(id)
            refreshSession()
        }
    }

    private suspend fun refreshSession() {
        // Render the visible session first; points can catch up after the full-history load.
        _session.value = climbingSessionRepository.getSessionById(sessionId)

        val allSessions = climbingSessionRepository.exportAllSessions()
        _progression.value = scoringEngine.current(allSessions)
    }
}
