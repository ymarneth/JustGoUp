package org.clc.justgoup.points

import com.justgoup.scoring.AttemptInput
import com.justgoup.scoring.GradeCatalog
import com.justgoup.scoring.ProgressionModel
import com.justgoup.scoring.ProgressionState
import com.justgoup.scoring.RewardSummary
import com.justgoup.scoring.RewardSummarizer
import com.justgoup.scoring.SessionResult
import org.clc.justgoup.boulder.Boulder
import org.clc.justgoup.boulder.FrenchGrade
import org.clc.justgoup.boulder.Grade
import org.clc.justgoup.boulder.VGrade
import org.clc.justgoup.climbingSession.ClimbingSession

/**
 * Maps JustGoUp domain models onto the scoring engine's [AttemptInput] and drives a
 * [ProgressionModel]. Each boulder's grade is resolved to a lookup key in the bundled
 * [GradeCatalog]; unresolvable grades ([Grade.None], or grades outside the catalog) are
 * skipped, matching the engine's "unknown grades are excluded from scoring" contract.
 *
 * Grade resolution:
 * - V-scale (`VB`, `V0`..`V10`, optional `+`) maps directly. The domain `beginner` flag means `VB`.
 * - French (`3a`..`9c`, optional `+`) maps to uppercase Font keys (`6A+`).
 * - French **minus** grades map to their base grade (`7b-` → `7B`), since the catalog has no
 *   Font minus rows.
 */
class ScoringAdapter(
    private val catalog: GradeCatalog,
    private val allowMixedSystems: Boolean = true,
) {
    private val referenceGrades = catalog.grades

    /** A fresh model for one climber. Restore prior state with [ProgressionModel.loadState]. */
    fun newModel(savedState: ProgressionState? = null): ProgressionModel {
        val model = ProgressionModel(catalog, allowMixedSystems = allowMixedSystems)
        savedState?.let { model.loadState(it) }
        return model
    }

    /**
     * Score a full session in one shot. Returns null when no boulder in the session
     * resolves to a known grade (nothing to score).
     */
    fun scoreSession(model: ProgressionModel, session: ClimbingSession): SessionResult? {
        val attempts = session.boulders.mapNotNull(::toAttemptInput)
        if (attempts.isEmpty()) return null
        return model.logSession(session.id, attempts)
    }

    /** Aggregate rewards across any number of scored sessions. */
    fun summarize(results: List<SessionResult>): RewardSummary =
        RewardSummarizer().summarize(results.flatMap { it.rewards() })

    /**
     * Score a session and map each awarded point total back to its boulder id.
     * The engine is id-agnostic, so resolved boulders are zipped with the engine's climbs
     * in order. Returns null when nothing in the session is scorable.
     */
    fun scoreSessionByBoulder(model: ProgressionModel, session: ClimbingSession): ScoredSession? {
        val resolved = session.boulders.sortedBy { it.createdAt }.mapNotNull { boulder ->
            toAttemptInput(boulder)?.let { boulder.id to it }
        }
        if (resolved.isEmpty()) return null
        val result = model.logSession(session.id, resolved.map { it.second })
        val pointsByBoulder = resolved.map { it.first }
            .zip(result.climbs.map { it.points.total })
            .toMap()
        return ScoredSession(session.id, result.totalPoints, pointsByBoulder)
    }

    /** Convert a [Boulder] to an [AttemptInput], or null if its grade isn't in the catalog. */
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

    /** The catalog lookup key for a domain [Grade], or null if it has no scoring equivalent. */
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
