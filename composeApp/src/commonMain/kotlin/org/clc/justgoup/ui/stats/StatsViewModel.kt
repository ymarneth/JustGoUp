package org.clc.justgoup.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.clc.justgoup.boulder.Grade
import org.clc.justgoup.boulder.GradingSystem
import org.clc.justgoup.boulder.toDisplayString
import org.clc.justgoup.climbingSession.BoulderSessionStorage
import org.clc.justgoup.climbingSession.GymStats
import org.clc.justgoup.climbingSession.computeGymStats
import org.clc.justgoup.points.ScoringEngine

data class GradeSuccess(
    val grade: String,
    val probability: Double,
)

data class GymSuccessStats(
    val gym: String,
    val grades: List<GradeSuccess>,
)

data class LocationStats(
    val gym: GymStats,
    val success: GymSuccessStats?,
    val points: List<Double>,
)

class StatsViewModel(
    private val storage: BoulderSessionStorage,
    private val scoringEngine: ScoringEngine,
) : ViewModel() {

    private val _locationStats = MutableStateFlow<List<LocationStats>>(emptyList())
    val locationStats: StateFlow<List<LocationStats>> = _locationStats

    private val _totalPoints = MutableStateFlow<Double?>(null)
    val totalPoints: StateFlow<Double?> = _totalPoints

    private val _theta = MutableStateFlow<Double?>(null)
    val theta: StateFlow<Double?> = _theta

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    init {
        viewModelScope.launch { storage.start() }
        viewModelScope.launch {
            storage.isLoading.collect { _isLoading.value = it }
        }
        viewModelScope.launch {
            storage.points.collect { points ->
                _totalPoints.value = points.totalPoints
                _theta.value = points.theta
                val sessions = storage.sessions.value
                _locationStats.value = computeGymStats(sessions).map { gym ->
                    LocationStats(
                        gym = gym,
                        success = successStats(sessions, gym.gym, points.theta),
                        points = sessions.filter { it.location.trim() == gym.gym }
                            .sortedByDescending { it.startTime }
                            .map { points.sessionPoints[it.id] ?: 0.0 },
                    )
                }
            }
        }
    }

    private suspend fun successStats(
        sessions: List<org.clc.justgoup.climbingSession.ClimbingSession>,
        gym: String,
        theta: Double,
    ): GymSuccessStats? {
        val boulderGrades = sessions.filter { it.location.trim() == gym }
            .flatMap { it.boulders }
            .map { it.grade }
        val dominantSystem = boulderGrades.groupingBy {
            when (it) {
                is Grade.VScale -> GradingSystem.V_SCALE
                is Grade.French -> GradingSystem.FRENCH
                Grade.None -> null
            }
        }.eachCount().filterKeys { it != null }
            .maxWithOrNull(compareBy({ it.value }, { it.key?.ordinal }))?.key ?: return null
        val grades = boulderGrades.filter {
            when (dominantSystem) {
                GradingSystem.V_SCALE -> it is Grade.VScale
                GradingSystem.FRENCH -> it is Grade.French
            }
        }.distinct().sortedWith { first, second ->
            when (dominantSystem) {
                GradingSystem.V_SCALE -> {
                    val a = (first as Grade.VScale).value
                    val b = (second as Grade.VScale).value
                    compareValuesBy(a, b, { !it.beginner }, { it.value }, { it.plus })
                }
                GradingSystem.FRENCH -> {
                    val a = (first as Grade.French).value
                    val b = (second as Grade.French).value
                    compareValuesBy(a, b, { it.number }, { it.letter }, { it.modifier?.ordinal })
                }
            }
        }.mapNotNull { grade ->
            scoringEngine.successProbability(theta, grade)?.let {
                GradeSuccess(grade.toDisplayString(), it)
            }
        }
        return GymSuccessStats(gym, grades).takeIf { grades.isNotEmpty() }
    }
}
