package org.clc.justgoup.points

import org.clc.justgoup.scoring.AttemptInput
import org.clc.justgoup.scoring.GradeCatalog
import org.clc.justgoup.scoring.ProgressionModel
import org.clc.justgoup.scoring.ProgressionState
import org.clc.justgoup.boulder.Boulder
import org.clc.justgoup.boulder.FrenchGrade
import org.clc.justgoup.boulder.Grade
import org.clc.justgoup.boulder.VGrade
import org.clc.justgoup.climbingSession.ClimbingSession

/**
 * Convert domain boulders to scoring attempts.
 * Unknown grades are skipped; French grades use uppercase Font keys and minus grades use their base.
 */
class ScoringAdapter(
    private val catalog: GradeCatalog,
    private val allowMixedSystems: Boolean = true,
) {
    private val referenceGrades = catalog.grades

    /** Predicted first-try success probability for a domain grade. */
    fun successProbability(theta: Double, grade: Grade): Double? {
        val key = gradeLookupKey(grade) ?: return null
        val beta = referenceGrades[key]?.betaMid ?: return null
        return org.clc.justgoup.scoring.RaschModel().successProbability(theta, beta)
    }

    /** Create a model, optionally restored from [savedState]. */
    fun newModel(savedState: ProgressionState? = null): ProgressionModel {
        val model = ProgressionModel(catalog, allowMixedSystems = allowMixedSystems)
        savedState?.let { model.loadState(it) }
        return model
    }

    /** Score a session in chronological order and map points to boulder ids. */
    fun scoreSessionByBoulder(model: ProgressionModel, session: ClimbingSession): ScoredSession? {
        val resolved = session.boulders.sortedBy { it.createdAt }.mapNotNull { boulder ->
            toAttemptInput(boulder)?.let { boulder.id to it }
        }
        if (resolved.isEmpty()) return null
        val result = model.logSession(session.id, resolved.map { it.second })
        val pointsByBoulder = resolved.map { it.first }
            .zip(result.climbs.map {
                BoulderPoints(
                    base = it.points.awarded(org.clc.justgoup.scoring.RewardType.BASE),
                    surprise = it.points.awarded(org.clc.justgoup.scoring.RewardType.SURPRISE),
                    grit = it.points.awarded(org.clc.justgoup.scoring.RewardType.GRIT),
                )
            })
            .toMap()
        return ScoredSession(pointsByBoulder)
    }

    fun toAttemptInput(boulder: Boulder): AttemptInput? {
        val key = gradeLookupKey(boulder.grade) ?: return null
        if (!referenceGrades.containsKey(key)) return null
        val (system, grade) = key.split("-", limit = 2)
        return AttemptInput(
            system = system,
            grade = grade,
            attempts = boulder.attempts.coerceAtLeast(1),
            sent = boulder.sent,
            repeat = boulder.repeated,
            flash = boulder.flash && boulder.sent && boulder.attempts == 1,
        )
    }

    private fun gradeLookupKey(grade: Grade): String? = when (grade) {
        Grade.None -> null
        is Grade.VScale -> "v-${vGradeKey(grade.value)}"
        is Grade.French -> "font-${frenchGradeKey(grade.value)}"
    }

    private fun vGradeKey(grade: VGrade): String = when {
        grade.beginner -> "VB"
        grade.plus -> "V${grade.value}+"
        else -> "V${grade.value}"
    }

    // The catalog uses uppercase Font keys (6A+); the domain model stores lowercase letters.
    // Minus grades collapse to the base grade (no Font minus rows in the catalog).
    private fun frenchGradeKey(grade: FrenchGrade): String = buildString {
        append(grade.number)
        grade.letter?.let { append(it.uppercaseChar()) }
        if (grade.modifier == FrenchGrade.Modifier.Plus) append("+")
    }
}
