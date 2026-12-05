package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.CalibrationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationManagerTest {

    private val manager = CalibrationManager()

    @Test
    fun `scenario 7 - calibration fitting converges to true coverage on synthetic data`() {
        val trueCoverage = 0.78
        val trueCounts = listOf(5, 10, 15, 20, 25)
        val samples = trueCounts.mapIndexed { idx, count ->
            // Slight realistic jitter around trueCoverage
            val jitter = if (idx % 2 == 0) 0.1 else -0.1
            CalibrationSample(
                timestampMs = (idx + 1) * 10_000L,
                detectedPeople = count * trueCoverage + jitter,
                trueCount = count
            )
        }

        val result = manager.fitCoverage(samples, priorCoverage = 0.60)
        assertEquals(trueCoverage, result.fittedCoverage, 0.03)
        assertTrue(result.afterMae < result.beforeMae)
        assertTrue(result.afterPercentError < result.beforePercentError)
    }

    @Test
    fun `exponential update shifts coverage smoothly toward observed ratio`() {
        val updated = manager.exponentialUpdate(
            currentCoverage = 0.60,
            detectedPeople = 8.0,
            trueCount = 10, // observed = 0.80
            alpha = 0.25
        )
        assertEquals(0.65, updated, 1e-6)
    }
}
