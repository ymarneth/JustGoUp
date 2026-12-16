package org.clc.justgoup.points

import com.justgoup.scoring.GradeCatalog
import justgoup.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * Loads the bundled grade lookup table (`files/grade_lookup.csv`) into a [GradeCatalog].
 *
 * The CSV ships as a Compose Multiplatform resource, so it is readable on both Android and iOS
 * without any platform file IO. Call this from a coroutine (resource reading is suspending).
 */
@OptIn(ExperimentalResourceApi::class)
suspend fun loadGradeCatalog(): GradeCatalog {
    val bytes = Res.readBytes("files/grade_lookup.csv")
    return GradeCatalog.fromCsv(bytes.decodeToString())
}
