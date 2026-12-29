package org.clc.justgoup.points

import org.clc.justgoup.scoring.GradeCatalog
import justgoup.composeapp.generated.resources.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** Load the bundled grade table from Compose resources. */
@OptIn(ExperimentalResourceApi::class)
suspend fun loadGradeCatalog(): GradeCatalog {
    val bytes = Res.readBytes("files/grade_lookup.csv")
    return GradeCatalog.fromCsv(bytes.decodeToString())
}
