package org.clc.justgoup.scoring

/**
 * Minimal persisted scoring state for one climber, captured only between sessions.
 * The app owns session IDs, duplicate prevention, and database transactions.
 */
data class ProgressionState(
    val theta: Double,
    val totalPoints: Double,
    val completedSessions: Int,
    val scoringVersion: String = SCORING_VERSION,
    // Null represents a legacy snapshot: it can be parsed but must be recalculated.
    val configFingerprint: String? = null,
) {
    init {
        require(theta.isFinite()) { "Saved theta must be finite" }
        require(totalPoints.isFinite() && totalPoints >= 0.0) { "Saved points must be finite and nonnegative" }
        require(completedSessions >= 0) { "Saved completedSessions must be nonnegative" }
        require(scoringVersion.isNotBlank()) { "Saved scoringVersion is required" }
        require(configFingerprint == null || configFingerprint.isNotBlank()) {
            "Saved configFingerprint must not be blank"
        }
    }
}

/** Catch this to rebuild state from the complete, finalized session history. */
class IncompatibleScoringStateException(message: String) : IllegalArgumentException(message)

/** Increment when the scoring policy or persisted-state contract changes. */
const val SCORING_VERSION = "bouldering-v8"
