package org.clc.justgoup.ui.climbingSessionDetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.clc.justgoup.climbingSession.BoulderSessionStorage
import org.clc.justgoup.climbingSession.ClimbingSession
import org.clc.justgoup.climbingSession.ClimbingSessionRepository
import org.clc.justgoup.points.ProgressionResult

class SessionDetailViewModel(
    private val repository: ClimbingSessionRepository,
    private val storage: BoulderSessionStorage,
    private val sessionId: String
) : ViewModel() {
    private val _session = MutableStateFlow<ClimbingSession?>(null)
    val session: StateFlow<ClimbingSession?> = _session

    private val _progression = MutableStateFlow(ProgressionResult.EMPTY)
    val progression: StateFlow<ProgressionResult> = _progression

    init {
        // Show this session immediately; shared history and points load separately.
        viewModelScope.launch {
            _session.value = repository.getSessionById(sessionId)
            storage.start()
            storage.sessions.collect { sessions ->
                _session.value = sessions.firstOrNull { it.id == sessionId }
            }
        }
        viewModelScope.launch {
            storage.points.collect { _progression.value = it }
        }
    }

    fun deleteBoulder(id: String) {
        viewModelScope.launch {
            storage.invalidateAfter { repository.deleteBoulderFromSession(id) }
        }
    }
}
