package org.clc.justgoup.points

import kotlin.math.roundToInt

/** Format points with one decimal, e.g. `42.5`. */
fun formatPoints(points: Double): String {
    val rounded = (points * 10).roundToInt() / 10.0
    return if (rounded == kotlin.math.floor(rounded)) {
        "${rounded.toInt()}.0"
    } else {
        rounded.toString()
    }
}
