package org.clc.justgoup.ui.stats

import kotlin.math.floor
import kotlin.math.roundToInt

data class PointsBin(
    val lower: Double,
    val upper: Double,
    val count: Int,
)

/** Split finite points into ten equal-width bins, including the maximum in the last bin. */
fun pointsHistogramBins(points: List<Double>, binCount: Int = 10): List<PointsBin> {
    val values = points.filter { it.isFinite() }
    if (values.isEmpty()) return emptyList()
    require(binCount > 0)

    val min = values.min()
    val max = values.max()
    if (min == max) return listOf(PointsBin(min, max, values.size))

    val width = (max - min) / binCount
    val counts = IntArray(binCount)
    values.forEach { value ->
        val index = floor((value - min) / width).toInt().coerceIn(0, binCount - 1)
        counts[index]++
    }
    return counts.mapIndexed { index, count ->
        PointsBin(min + index * width, min + (index + 1) * width, count)
    }
}

fun PointsBin.rangeLabel(): String = "${lower.roundToInt()}–${upper.roundToInt()}"
