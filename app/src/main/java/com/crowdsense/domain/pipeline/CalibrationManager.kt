package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.CalibrationFitResult
import com.crowdsense.domain.model.CalibrationSample
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Stage 7: Fits venue-specific coverage parameter from user headcount samples via
 * least squares, computes before/after MAE and percent error, and performs
 * exponential online updates during learning mode. Pure Kotlin.
 */
class CalibrationManager {

    fun fitCoverage(
        samples: List<CalibrationSample>,
        priorCoverage: Double = 0.6
    ): CalibrationFitResult {
        val valid = samples.filter { it.trueCount > 0 && it.detectedPeople >= 0.0 }
        require(valid.isNotEmpty()) { "At least one sample with trueCount > 0 is required" }

        // Model: detected_i = coverage * trueCount_i -> least-squares through origin
        val numerator = valid.sumOf { it.detectedPeople * it.trueCount.toDouble() }
        val denominator = valid.sumOf { it.trueCount.toDouble() * it.trueCount.toDouble() }

        val fittedCoverage = if (denominator > 0.0) {
            (numerator / denominator).coerceIn(0.15, 1.0)
        } else {
            priorCoverage.coerceIn(0.15, 1.0)
        }

        val beforeErrors = valid.map { abs((it.detectedPeople / priorCoverage) - it.trueCount) }
        val afterErrors = valid.map { abs((it.detectedPeople / fittedCoverage) - it.trueCount) }

        val beforeMae = beforeErrors.average()
        val afterMae = afterErrors.average()

        val beforePct = valid.map { abs((it.detectedPeople / priorCoverage) - it.trueCount) / it.trueCount.toDouble() }
            .average() * 100.0
        val afterPct = valid.map { abs((it.detectedPeople / fittedCoverage) - it.trueCount) / it.trueCount.toDouble() }
            .average() * 100.0

        // Estimate uncertainty on coverage from residual variance of observed ratios
        val observedRatios = valid.map { (it.detectedPeople / it.trueCount.toDouble()).coerceIn(0.15, 1.0) }
        val ratioVariance = if (observedRatios.size >= 2) {
            observedRatios.sumOf { (it - fittedCoverage) * (it - fittedCoverage) } / (observedRatios.size - 1)
        } else {
            0.01
        }
        val covUncertainty = max(0.04, sqrt(ratioVariance)).coerceAtMost(0.25)

        return CalibrationFitResult(
            fittedCoverage = fittedCoverage,
            coverageUncertainty = covUncertainty,
            beforeMae = beforeMae,
            afterMae = afterMae,
            beforePercentError = beforePct,
            afterPercentError = afterPct,
            sampleCount = valid.size
        )
    }

    /**
     * Exponential moving update for online learning mode when the user enters an actual count correction.
     */
    fun exponentialUpdate(
        currentCoverage: Double,
        detectedPeople: Double,
        trueCount: Int,
        alpha: Double = 0.25
    ): Double {
        if (trueCount <= 0 || detectedPeople < 0.0) return currentCoverage
        val observed = (detectedPeople / trueCount.toDouble()).coerceIn(0.15, 1.0)
        val clampedAlpha = alpha.coerceIn(0.05, 0.8)
        return ((1.0 - clampedAlpha) * currentCoverage + clampedAlpha * observed).coerceIn(0.15, 1.0)
    }
}
