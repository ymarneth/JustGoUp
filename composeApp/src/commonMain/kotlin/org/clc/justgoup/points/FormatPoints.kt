package org.clc.justgoup.points

import kotlin.math.roundToInt

/** Render a points value with one decimal, e.g. `42.5`. Shared by all points UI. */
fun formatPoints(points: Double): String {
    val rounded = (points * 10).roundToInt() / 10.0
    return if (rounded == kotlin.math.floor(rounded)) {
        // Show one decimal even for whole numbers (42.0) for a consistent look.
        "${rounded.toInt()}.0"
    } else {
        rounded.toString()
    }
}
