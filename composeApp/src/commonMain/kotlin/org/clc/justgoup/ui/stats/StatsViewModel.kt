package org.clc.justgoup.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.clc.justgoup.climbingSession.BoulderSessionStorage
import org.clc.justgoup.climbingSession.GymStats
import org.clc.justgoup.climbingSession.computeGymStats

class StatsViewModel(
    private val storage: BoulderSessionStorage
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
                val sessionPoints = points.sessionPoints.values.sorted()
                _averageSessionPoints.value = sessionPoints.takeIf { it.isNotEmpty() }?.average()
                _medianSessionPoints.value = sessionPoints.takeIf { it.isNotEmpty() }?.let { values ->
                    val middle = values.size / 2
                    if (values.size % 2 == 0) (values[middle - 1] + values[middle]) / 2
                    else values[middle]
                }
            }
        }
    }
}
