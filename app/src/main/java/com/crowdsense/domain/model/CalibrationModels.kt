package com.crowdsense.domain.model

data class CalibrationSample(
    val timestampMs: Long,
    val detectedPeople: Double,
    val trueCount: Int
)

data class CalibrationFitResult(
    val fittedCoverage: Double,
    val coverageUncertainty: Double,
    val beforeMae: Double,
    val afterMae: Double,
    val beforePercentError: Double,
    val afterPercentError: Double,
    val sampleCount: Int
)

data class VenueProfile(
    val id: String,
    val name: String,
    val coverage: Double = 0.6,
    val coverageUncertainty: Double = 0.12,
    val isCalibrated: Boolean = false,
    val calibrationSampleCount: Int = 0,
    val classWeightMultipliers: Map<DeviceClass, Double> = emptyMap(),
    val baselineFingerprints: Set<String> = emptySet(),
    val updatedAtMs: Long = 0L
)
