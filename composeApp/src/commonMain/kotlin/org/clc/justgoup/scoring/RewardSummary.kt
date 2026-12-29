package org.clc.justgoup.scoring

/** Awarded rewards for one scored boulder. Original grade and attempt data stay intact. */
data class BoulderReward(
    val gradeKey: String,
    val attempts: Int,
    val sent: Boolean,
    val flash: Boolean,
    val repeated: Boolean,
    val basePoints: Double,
    val surprisePoints: Double,
    val gritPoints: Double,
) {
    init {
        require(gradeKey.isNotBlank() && attempts > 0) { "Reward needs a valid grade and attempt count" }
        require(!flash || (sent && attempts == 1)) { "Invalid flash reward" }
        require(listOf(basePoints, surprisePoints, gritPoints).all { it.isFinite() && it >= 0.0 }) {
            "Awarded reward components must be finite and nonnegative"
        }
    }
    val totalPoints: Double get() = basePoints + surprisePoints + gritPoints
}

/** Counts and actual awarded points for any list of scored boulders. */
data class RewardSummary(
    val boulderCount: Int,
    val sentCount: Int,
    val flashCount: Int,
    val repeatCount: Int,
    val attemptCount: Long,
    val gradeCounts: Map<String, Int>,
    val basePoints: Double,
    val surprisePoints: Double,
    val gritPoints: Double,
) {
    val failedCount: Int get() = boulderCount - sentCount
    val totalPoints: Double get() = basePoints + surprisePoints + gritPoints
}

/** Pure aggregation; no probability, grade conversion or scoring is recomputed. */
class RewardSummarizer {
    fun summarize(rewards: List<BoulderReward>): RewardSummary = RewardSummary(
        boulderCount = rewards.size,
        sentCount = rewards.count { it.sent },
        flashCount = rewards.count { it.flash },
        repeatCount = rewards.count { it.repeated },
        attemptCount = rewards.sumOf { it.attempts.toLong() },
        gradeCounts = rewards.groupingBy { it.gradeKey }.eachCount()
            .entries.sortedBy { it.key }.associate { it.key to it.value },
        basePoints = rewards.sumOf { it.basePoints },
        surprisePoints = rewards.sumOf { it.surprisePoints },
        gritPoints = rewards.sumOf { it.gritPoints },
    )
}
