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

class StatsViewModel(
    private val storage: BoulderSessionStorage,
    private val scoringEngine: ScoringEngine,
) : ViewModel() {

    private val _gymStats = MutableStateFlow<List<GymStats>>(emptyList())
    val gymStats: StateFlow<List<GymStats>> = _gymStats

    private val _totalPoints = MutableStateFlow<Double?>(null)
    val totalPoints: StateFlow<Double?> = _totalPoints

    private val _theta = MutableStateFlow<Double?>(null)
    val theta: StateFlow<Double?> = _theta

    private val _averageSessionPoints = MutableStateFlow<Double?>(null)
    val averageSessionPoints: StateFlow<Double?> = _averageSessionPoints

    private val _medianSessionPoints = MutableStateFlow<Double?>(null)
    val medianSessionPoints: StateFlow<Double?> = _medianSessionPoints

    private val _sessionPoints = MutableStateFlow<List<Double>>(emptyList())
    val sessionPoints: StateFlow<List<Double>> = _sessionPoints

    private val _p25SessionPoints = MutableStateFlow<Double?>(null)
    val p25SessionPoints: StateFlow<Double?> = _p25SessionPoints

    private val _p75SessionPoints = MutableStateFlow<Double?>(null)
    val p75SessionPoints: StateFlow<Double?> = _p75SessionPoints

    private val _minSessionPoints = MutableStateFlow<Double?>(null)
    val minSessionPoints: StateFlow<Double?> = _minSessionPoints

    private val _maxSessionPoints = MutableStateFlow<Double?>(null)
    val maxSessionPoints: StateFlow<Double?> = _maxSessionPoints

    private val _gymSuccessStats = MutableStateFlow<GymSuccessStats?>(null)
    val gymSuccessStats: StateFlow<GymSuccessStats?> = _gymSuccessStats

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading

    init {
        viewModelScope.launch { storage.start() }
        viewModelScope.launch {
            storage.isLoading.collect { _isLoading.value = it }
        }
        viewModelScope.launch {
            storage.sessions.collect { sessions ->
                _gymStats.value = computeGymStats(sessions)
            }
        }
        viewModelScope.launch {
            storage.points.collect { points ->
                _totalPoints.value = points.totalPoints
                _theta.value = points.theta
                _sessionPoints.value = storage.sessions.value
                    .sortedBy { it.startTime }
                    .map { points.sessionPoints[it.id] ?: 0.0 }
                val sessionPoints = points.sessionPoints.values.sorted()
                _averageSessionPoints.value = sessionPoints.takeIf { it.isNotEmpty() }?.average()
                _medianSessionPoints.value = sessionPoints.takeIf { it.isNotEmpty() }?.let { values ->
                    val middle = values.size / 2
                    if (values.size % 2 == 0) (values[middle - 1] + values[middle]) / 2
                    else values[middle]
                }
                _p25SessionPoints.value = sessionPoints.takeIf { it.isNotEmpty() }?.let { percentile(it, 0.25) }
                _p75SessionPoints.value = sessionPoints.takeIf { it.isNotEmpty() }?.let { percentile(it, 0.75) }
                _minSessionPoints.value = sessionPoints.minOrNull()
                _maxSessionPoints.value = sessionPoints.maxOrNull()
                updateSuccessStats(points.theta)
            }
        }
    }

    private fun percentile(sorted: List<Double>, fraction: Double): Double {
        val index = fraction * (sorted.size - 1)
        val lower = index.toInt()
        val upper = minOf(lower + 1, sorted.lastIndex)
        return sorted[lower] + (sorted[upper] - sorted[lower]) * (index - lower)
    }

    private suspend fun updateSuccessStats(theta: Double) {
        val sessions = storage.sessions.value
        val gym = sessions.groupBy { it.location.trim() }
            .maxByOrNull { it.value.size }?.key
        if (gym == null) {
            _gymSuccessStats.value = null
            return
        }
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
            .maxWithOrNull(compareBy({ it.value }, { it.key?.ordinal }))?.key ?: run {
            _gymSuccessStats.value = null
            return
        }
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
        _gymSuccessStats.value = GymSuccessStats(gym, grades).takeIf { grades.isNotEmpty() }
    }
}
