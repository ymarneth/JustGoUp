package org.clc.justgoup.scoring

// Each input is one independent, finalized boulder sequence. No boulder IDs or project history.
// An explicit flash on a repeat is valid for imported logbooks: flash describes this send,
// whereas repeat describes familiarity/history. Reward/rating use repeat, not flash.
data class AttemptInput(
    val system: String,
    val grade: String,
    val attempts: Int,
    val sent: Boolean,
    val repeat: Boolean = false,
    // Without history this is an assumption; callers can explicitly mark a first-try send as not a flash.
    val flash: Boolean = sent && attempts == 1 && !repeat,
) {
    init {
        require(system.isNotBlank() && grade.isNotBlank()) { "System and grade are required" }
        require(attempts > 0) { "attempts must be positive" }
        require(!flash || (sent && attempts == 1)) { "Flash requires a first-attempt send" }
    }
}

data class Grade(
    val lookupKey: String,
    val system: String,
    val systemKey: String,
    val grade: String,
    val category: String,
    val betaLower: Double,
    val betaMid: Double,
    val betaUpper: Double,
)

data class GradeBounds(
    val previousBeta: Double,
    val nextBeta: Double,
    val thetaMin: Double,
    val thetaMax: Double,
) {
    init {
        require(listOf(previousBeta, nextBeta, thetaMin, thetaMax).all { it.isFinite() })
        require(thetaMin <= previousBeta && previousBeta < nextBeta && nextBeta <= thetaMax)
    }
}

// Consecutive zero-weight failures share a range; even a billion attempts needs at most seven rows.
data class AttemptStep(
    val firstAttempt: Int,
    val lastAttempt: Int,
    val success: Boolean,
    val weight: Double,
    val thetaBefore: Double,
    val thetaAfter: Double,
    val pBefore: Double,
    val pAfter: Double,
) {
    val delta: Double get() = thetaAfter - thetaBefore
}

data class RaschResult(
    val beta: Double,
    val attempts: Int,
    val sent: Boolean,
    val repeat: Boolean,
    val thetaBefore: Double,
    val thetaAfter: Double,
    val pBefore: Double,
    val pAfter: Double,
    val steps: List<AttemptStep>,
)

enum class RewardType { BASE, SURPRISE, GRIT }
data class PointEntry(val type: RewardType, val gross: Double, val awarded: Double)

data class PointLedger(
    val difficultyMultiplier: Double,
    val repeatMultiplier: Double,
    val successOnlyGross: Double,
    val gritCapGross: Double,
    val entries: List<PointEntry>,
    val version: String = SCORING_VERSION,
    val awardsEnabled: Boolean = true,
) {
    val total: Double get() = entries.sumOf { it.awarded }
    val successOnlyAwarded: Double get() = if (awardsEnabled) successOnlyGross * repeatMultiplier else 0.0
    val gritCapAwarded: Double get() = if (awardsEnabled) gritCapGross * repeatMultiplier else 0.0

    /** Reward paid for a single component (zero during calibration). */
    fun awarded(type: RewardType): Double = entries.single { it.type == type }.awarded
}

data class ClimbResult(
    val input: AttemptInput,
    val grade: Grade,
    val rasch: RaschResult,
    val points: PointLedger,
) {
    val repeat: Boolean get() = input.repeat
    val flash: Boolean get() = input.flash

    /** A single scored boulder's paid rewards and metadata. */
    fun reward(): BoulderReward = BoulderReward(
        gradeKey = grade.lookupKey,
        attempts = input.attempts,
        sent = input.sent,
        flash = input.flash,
        repeated = input.repeat,
        basePoints = points.awarded(RewardType.BASE),
        surprisePoints = points.awarded(RewardType.SURPRISE),
        gritPoints = points.awarded(RewardType.GRIT),
    )
}

// A cumulative session snapshot. Do not sum totalPoints across snapshots of the same session.
data class SessionResult(
    val sessionId: String,
    val systemKey: String,
    val finalized: Boolean,
    val thetaBefore: Double,
    val workingThetaAfter: Double,
    val thetaAfter: Double,
    val climbs: List<ClimbResult>,
    val calibration: Boolean = false,
) {
    val totalPoints: Double get() = climbs.sumOf { it.points.total }
    val rawDelta: Double get() = workingThetaAfter - thetaBefore
    val savedDelta: Double get() = thetaAfter - thetaBefore

    /** All boulder rewards so far, also for an unfinished session. */
    fun rewards(): List<BoulderReward> = climbs.map { it.reward() }.snapshot()

    /** Sum paid Base/Surprise/Grit points and counts for this session. */
    fun rewardSummary(): RewardSummary = RewardSummarizer().summarize(rewards())
}


// A defensive copy protects stored snapshots from later mutation by callers.
internal fun <T> Iterable<T>.snapshot(): List<T> = toList()
