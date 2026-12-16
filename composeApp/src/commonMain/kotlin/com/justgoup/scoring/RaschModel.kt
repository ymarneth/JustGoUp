package com.justgoup.scoring

import kotlin.math.exp
import kotlin.math.pow

/** Default size of an ability update after one observed attempt. */
const val DEFAULT_ABILITY_LEARNING_RATE = 0.20

/** Repeated boulders count 25% as strongly toward the ability estimate. */
private const val REPEAT_ABILITY_WEIGHT = 0.25

/** Each successive failed attempt halves the weight of the next update. */
private const val FAILURE_WEIGHT_DECAY = 0.5

/** Only the first five failures update ability; further failures are recorded without updating. */
private const val MAX_FAILURE_UPDATES = 5

class RaschModel(k: Double = DEFAULT_ABILITY_LEARNING_RATE) {
    // Keep the public constructor parameter 'k' for named-argument compatibility.
    private val learningRate = k

    init {
        require(learningRate.isFinite() && learningRate > 0 && learningRate <= 1) {
            "k must be in (0, 1]"
        }
    }

    /** First-attempt success probability at the supplied effective difficulty. */
    fun probability(theta: Double, beta: Double): Double {
        require(theta.isFinite() && beta.isFinite())
        val difference = theta - beta
        return if (difference >= 0) 1.0 / (1.0 + exp(-difference))
               else exp(difference).let { it / (1.0 + it) }
    }

    fun process(
        theta: Double,
        beta: Double,
        attempts: Int,
        sent: Boolean,
        repeat: Boolean,
        bounds: GradeBounds,
        // On repeats, the caller supplies the immediately preceding grade's beta.
        // The original beta remains in RaschResult and controls rewards/rating bounds.
        predictionBeta: Double = beta,
    ): RaschResult {
        require(attempts > 0 && theta in bounds.thetaMin..bounds.thetaMax)
        require(beta.isFinite() && beta in bounds.previousBeta..bounds.nextBeta)
        require(predictionBeta.isFinite() && predictionBeta <= beta) {
            "Effective difficulty must not exceed the recorded grade"
        }
        val startingProbability = probability(theta, predictionBeta)
        val failures = attempts - if (sent) 1 else 0
        val repeatWeight = if (repeat) REPEAT_ABILITY_WEIGHT else 1.0
        var workingTheta = theta
        val steps = mutableListOf<AttemptStep>()

        fun applyAttempt(number: Int, success: Boolean, failureCount: Int) {
            val thetaBeforeAttempt = workingTheta
            val probabilityBeforeAttempt = probability(thetaBeforeAttempt, predictionBeta)
            val weight = repeatWeight * FAILURE_WEIGHT_DECAY.pow(minOf(failureCount, MAX_FAILURE_UPDATES))
            val candidate = thetaBeforeAttempt + learningRate * weight *
                ((if (success) 1.0 else 0.0) - probabilityBeforeAttempt)
            // Bounds never turn a failure into an increase, or a success into a decrease.
            workingTheta = if (success) minOf(candidate, maxOf(thetaBeforeAttempt, bounds.nextBeta))
                           else maxOf(candidate, minOf(thetaBeforeAttempt, bounds.previousBeta))
            workingTheta = workingTheta.coerceIn(bounds.thetaMin, bounds.thetaMax)
            steps += AttemptStep(number, number, success, weight, thetaBeforeAttempt, workingTheta,
                probabilityBeforeAttempt, probability(workingTheta, predictionBeta))
        }

        repeat(minOf(failures, MAX_FAILURE_UPDATES)) { index -> applyAttempt(index + 1, false, index) }
        if (failures > MAX_FAILURE_UPDATES) {
            val probabilityAfterFailures = probability(workingTheta, predictionBeta)
            steps += AttemptStep(MAX_FAILURE_UPDATES + 1, failures, false, 0.0,
                workingTheta, workingTheta, probabilityAfterFailures, probabilityAfterFailures)
        }
        // A late send retains 1/32 of normal influence, even after arbitrarily many failures.
        if (sent) applyAttempt(attempts, true, failures)
        return RaschResult(beta, attempts, sent, repeat, theta, workingTheta, startingProbability,
            probability(workingTheta, predictionBeta), steps.snapshot())
    }
}
