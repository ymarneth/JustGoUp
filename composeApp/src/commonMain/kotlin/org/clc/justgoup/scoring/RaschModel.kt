package org.clc.justgoup.scoring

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
    // Keep 'k' for callers using named arguments.
    private val learningRate = k

    init {
        require(learningRate.isFinite() && learningRate > 0 && learningRate <= 1) {
            "k must be in (0, 1]"
        }
    }

    /**
     * Probability of sending the next attempt, given current ability and effective difficulty.
     * Rasch equation: p = 1 / (1 + exp(effectiveBeta - theta)).
     * Two algebraically equivalent branches avoid overflow for very large differences.
     */
    fun successProbability(theta: Double, effectiveBeta: Double): Double {
        require(theta.isFinite() && effectiveBeta.isFinite())
        val difference = theta - effectiveBeta
        return if (difference >= 0) 1.0 / (1.0 + exp(-difference))
               else exp(difference).let { it / (1.0 + it) }
    }

    /** Existing public name retained for source compatibility. */
    fun probability(theta: Double, beta: Double): Double = successProbability(theta, beta)

    /** Process the attempts for one boulder, updating ability after each weighted observation. */
    fun process(
        theta: Double,
        beta: Double,
        attempts: Int,
        sent: Boolean,
        repeat: Boolean,
        bounds: GradeBounds,
        // Repeats use an easier effective difficulty for prediction and learning.
        // The original beta remains in the result and controls rewards/rating bounds.
        predictionBeta: Double = beta,
    ): RaschResult {
        require(attempts > 0 && theta in bounds.thetaMin..bounds.thetaMax)
        require(beta.isFinite() && beta in bounds.previousBeta..bounds.nextBeta)
        require(predictionBeta.isFinite() && predictionBeta <= beta) {
            "Effective difficulty must not exceed the recorded grade"
        }

        val startingProbability = successProbability(theta, predictionBeta)
        val failures = attempts - if (sent) 1 else 0
        val repeatWeight = if (repeat) REPEAT_ABILITY_WEIGHT else 1.0
        var workingTheta = theta
        val steps = mutableListOf<AttemptStep>()

        fun recordAttempt(number: Int, success: Boolean, failuresBefore: Int) {
            val step = calculateAttemptStep(
                number, success, failuresBefore, workingTheta, predictionBeta, repeatWeight, bounds)
            workingTheta = step.thetaAfter
            steps += step
        }

        // Failures change theta with diminishing weight. Later failures only extend the trace.
        repeat(minOf(failures, MAX_FAILURE_UPDATES)) { index ->
            recordAttempt(index + 1, success = false, failuresBefore = index)
        }
        if (failures > MAX_FAILURE_UPDATES) {
            val currentProbability = successProbability(workingTheta, predictionBeta)
            steps += AttemptStep(MAX_FAILURE_UPDATES + 1, failures, false, 0.0,
                workingTheta, workingTheta, currentProbability, currentProbability)
        }

        // A final send retains 1/32 of normal influence after five or more failures.
        if (sent) recordAttempt(attempts, success = true, failuresBefore = failures)

        return RaschResult(beta, attempts, sent, repeat, theta, workingTheta, startingProbability,
            successProbability(workingTheta, predictionBeta), steps.snapshot())
    }

    /** One observation: predict success, weight it, then update ability and record the result. */
    private fun calculateAttemptStep(
        number: Int,
        success: Boolean,
        failuresBefore: Int,
        thetaBefore: Double,
        effectiveBeta: Double,
        repeatWeight: Double,
        bounds: GradeBounds,
    ): AttemptStep {
        val predictedSuccess = successProbability(thetaBefore, effectiveBeta)
        val weight = attemptWeight(repeatWeight, failuresBefore)
        val thetaAfter = updatedTheta(thetaBefore, predictedSuccess, success, weight, bounds)
        return AttemptStep(number, number, success, weight, thetaBefore, thetaAfter,
            predictedSuccess, successProbability(thetaAfter, effectiveBeta))
    }

    /** Failures progressively reduce how much each next observation changes ability. */
    private fun attemptWeight(repeatWeight: Double, failuresBefore: Int): Double =
        repeatWeight * FAILURE_WEIGHT_DECAY.pow(minOf(failuresBefore, MAX_FAILURE_UPDATES))

    /** Rasch update: theta += learningRate * weight * (observedOutcome - predictedSuccess). */
    private fun updatedTheta(
        thetaBefore: Double,
        predictedSuccess: Double,
        success: Boolean,
        weight: Double,
        bounds: GradeBounds,
    ): Double {
        val observedOutcome = if (success) 1.0 else 0.0
        val candidate = thetaBefore + learningRate * weight * (observedOutcome - predictedSuccess)
        // Bounds must not turn a failure into an increase, or a success into a decrease.
        val gradeBoundedTheta = if (success) minOf(candidate, maxOf(thetaBefore, bounds.nextBeta))
                                else maxOf(candidate, minOf(thetaBefore, bounds.previousBeta))
        return gradeBoundedTheta.coerceIn(bounds.thetaMin, bounds.thetaMax)
    }
}
