package org.clc.justgoup.scoring

import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.min
import kotlin.math.pow

// Numerical stability
/** Avoid log(0) and log(1 - 1) when the predicted probability is exactly 0 or 1. */
private const val PROBABILITY_EPSILON = 1e-12

// Difficulty scaling (game-design parameters)
/** Base of the difficulty multiplier: each step in the exponent doubles the reward. */
private const val DIFFICULTY_BASE = 2.0

/** Increase beta by this amount to double the difficulty multiplier. */
private const val BETA_PER_DIFFICULTY_DOUBLING = 4.0

/** Maximum difficulty exponent; with base 2, the reward multiplier is capped at 32. */
private const val MAX_DIFFICULTY_EXPONENT = 5.0

// Information scaling (mathematical normalization)
/**
 * Rasch Fisher information is p * (1 - p), with a maximum of 0.25 at p = 0.5.
 * Multiplying by 4 normalizes that maximum to 1. This is not a tuning weight.
 */
private const val INFORMATION_NORMALIZER = 4.0

// Base rewards (game-design parameters)
/** Minimum successful BASE reward, expressed in difficulty-multiplier units. */
private const val SEND_BASE_FACTOR = 2.0

/** Contribution of normalized information to both successful and failed BASE rewards. */
private const val INFORMATION_BASE_WEIGHT = 0.25

// Surprise rewards (game-design parameters)
/** Maximum successful SURPRISE bonus as a fraction of successful BASE points. */
private const val SEND_SURPRISE_CAP = 0.25

/** Controls how strongly a low predicted success probability increases send SURPRISE. */
private const val SEND_SURPRISE_LOG_WEIGHT = 0.12

/** Maximum failed SURPRISE bonus, expressed in difficulty-multiplier units. */
private const val FAILURE_SURPRISE_CAP = 0.10

/** Controls how strongly an unexpected failure increases failure SURPRISE. */
private const val FAILURE_SURPRISE_LOG_WEIGHT = 0.05

// Persistence and repeat rewards (game-design parameters)
/** Number of failed attempts required to earn half the available GRIT reward. */
private const val DEFAULT_GRIT_HALF_FAILURES = 5.0

/** Fraction of each reward category paid for an already climbed boulder. */
private const val REPEAT_REWARD_MULTIPLIER = 0.25

class RewardModel(private val gritHalfFailures: Double = DEFAULT_GRIT_HALF_FAILURES) {
    init {
        require(gritHalfFailures.isFinite() && gritHalfFailures > 0) {
            "gritHalfFailures must be finite and positive"
        }
    }

    fun calculate(rasch: RaschResult, awardPoints: Boolean = true): PointLedger {
        require(rasch.attempts > 0 && rasch.beta.isFinite() && rasch.pBefore in 0.0..1.0)

        // All rewards use the probability before this boulder, not after its failures.
        val probability = rasch.pBefore.coerceIn(PROBABILITY_EPSILON, 1.0 - PROBABILITY_EPSILON)
        val difficultyMultiplier = DIFFICULTY_BASE.pow(
            (rasch.beta / BETA_PER_DIFFICULTY_DOUBLING).coerceIn(0.0, MAX_DIFFICULTY_EXPONENT)
        )
        val normalizedInformation = INFORMATION_NORMALIZER * probability * (1.0 - probability)

        val send = sendRewards(difficultyMultiplier, normalizedInformation, probability)
        val failure = failureRewards(difficultyMultiplier, normalizedInformation, probability)

        // Grit grows with failed attempts, but has diminishing returns and a cap.
        val failures = (rasch.attempts - if (rasch.sent) 1 else 0).toDouble()
        val gritCap = probability * (send.total - failure.base - failure.surprise).coerceAtLeast(0.0)
        val gritFraction = failures / (failures + gritHalfFailures)
        val grit = gritCap * gritFraction

        val outcome = if (rasch.sent) send else failure
        val multiplier = if (rasch.repeat) REPEAT_REWARD_MULTIPLIER else 1.0
        val entries = listOf(
            RewardType.BASE to outcome.base,
            RewardType.SURPRISE to outcome.surprise,
            RewardType.GRIT to grit,
        ).map { (type, gross) ->
            PointEntry(type, gross, if (awardPoints) gross * multiplier else 0.0)
        }.snapshot()

        return PointLedger(
            difficultyMultiplier = difficultyMultiplier,
            repeatMultiplier = multiplier,
            successOnlyGross = send.total,
            gritCapGross = gritCap,
            entries = entries,
            awardsEnabled = awardPoints,
        )
    }

    private fun sendRewards(
        difficulty: Double,
        normalizedInformation: Double,
        probability: Double,
    ): OutcomeRewards {
        val base = difficulty * (SEND_BASE_FACTOR + INFORMATION_BASE_WEIGHT * normalizedInformation)
        val surprise = base * min(SEND_SURPRISE_CAP, -SEND_SURPRISE_LOG_WEIGHT * ln(probability))
        return OutcomeRewards(base, surprise)
    }

    private fun failureRewards(
        difficulty: Double,
        normalizedInformation: Double,
        probability: Double,
    ): OutcomeRewards {
        val base = difficulty * INFORMATION_BASE_WEIGHT * normalizedInformation
        val surprise = difficulty * min(FAILURE_SURPRISE_CAP, -FAILURE_SURPRISE_LOG_WEIGHT * ln1p(-probability))
        return OutcomeRewards(base, surprise)
    }

    private data class OutcomeRewards(val base: Double, val surprise: Double) {
        val total: Double get() = base + surprise
    }
}
