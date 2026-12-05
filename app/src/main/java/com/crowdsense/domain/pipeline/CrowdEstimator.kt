package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.ClusterOutput
import com.crowdsense.domain.model.ConfidenceLevel
import com.crowdsense.domain.model.CrowdEstimate
import com.crowdsense.domain.model.DensityLevel
import com.crowdsense.domain.model.DensityThresholds
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.PipelineBreakdown
import com.crowdsense.domain.model.SignalSource
import com.crowdsense.domain.model.Track
import com.crowdsense.domain.model.TrackFlag
import com.crowdsense.domain.model.VenueProfile
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Stage 6: Converts person clusters into a probabilistic headcount estimate with an
 * 80% confidence interval, confidence level, density label, and full breakdown. Pure Kotlin.
 */
class CrowdEstimator {

    fun estimate(
        nowMs: Long,
        clusterOutput: ClusterOutput,
        allTracks: List<Track>,
        activeInRangeTracks: List<Track>,
        presenceResult: PresenceFilterResult,
        venueProfile: VenueProfile,
        densityThresholds: DensityThresholds = DensityThresholds(),
        manualOverrideCount: Int? = null,
        venueFingerprintHash: String? = null
    ): CrowdEstimate {
        val clusters = clusterOutput.clusters
        var detectedPeople = 0.0
        var detectionVariance = 0.0

        for (cluster in clusters) {
            val weightMult = venueProfile.classWeightMultipliers[cluster.anchorClass] ?: 1.0
            val p = (cluster.existenceProbability * weightMult).coerceIn(0.0, 1.0)
            detectedPeople += p
            detectionVariance += p * (1.0 - p)
        }

        val coverage = venueProfile.coverage.coerceIn(0.15, 1.0)
        val coverageUnc = venueProfile.coverageUncertainty.coerceIn(0.01, 0.35)

        val rawEstimated = if (detectedPeople <= 0.0) 0.0 else detectedPeople / coverage
        val estimatedPeople = manualOverrideCount ?: rawEstimated.roundToInt()

        // Delta-method variance propagation combining Bernoulli existence variance + coverage uncertainty
        val totalVariance = if (detectedPeople <= 0.0) {
            0.0
        } else {
            val termDet = detectionVariance / (coverage * coverage)
            val dNdC = detectedPeople / (coverage * coverage)
            val termCov = (dNdC * dNdC) * (coverageUnc * coverageUnc)
            termDet + termCov
        }
        val stdError = sqrt(totalVariance)
        val z80 = 1.28155

        val intervalLow = if (manualOverrideCount != null) {
            manualOverrideCount
        } else if (detectedPeople <= 0.0) {
            0
        } else {
            floor(rawEstimated - z80 * stdError).toInt().coerceAtLeast(1).coerceAtMost(estimatedPeople)
        }

        val intervalHigh = if (manualOverrideCount != null) {
            manualOverrideCount
        } else if (detectedPeople <= 0.0) {
            0
        } else {
            ceil(rawEstimated + z80 * stdError).toInt().coerceAtLeast(estimatedPeople)
        }

        val kept = presenceResult.keptTracks
        val perClass = DeviceClass.entries.associateWith { cls ->
            kept.count { it.classification.deviceClass == cls }
        }
        val wifiTracks = allTracks.filter { it.source == SignalSource.WIFI }
        val wifiHotspots = wifiTracks.count { it.isHotspotEvidence }
        val wifiAps = wifiTracks.size - wifiHotspots

        val breakdown = PipelineBreakdown(
            rawTrackCount = allTracks.size,
            activeInRangeTrackCount = activeInRangeTracks.size,
            filteredTrackCount = kept.size,
            clusterCount = clusters.size,
            perClassCounts = perClass,
            excludedStaticCount = presenceResult.excludedStaticCount,
            excludedTrackerCount = presenceResult.excludedTrackerCount,
            excludedPasserByCount = presenceResult.excludedPasserByCount,
            excludedBaselineCount = presenceResult.excludedBaselineCount,
            wifiApCount = wifiAps,
            wifiHotspotCount = wifiHotspots,
            groupCount = clusterOutput.groups.size,
            lowIdentityCount = kept.count { TrackFlag.LOW_IDENTITY in it.flags },
            linkedTrackCount = kept.count { TrackFlag.LINKED in it.flags }
        )

        val confidence = computeConfidence(
            keptTracks = kept,
            clustersCount = clusters.size,
            isCalibrated = venueProfile.isCalibrated,
            ambiguousCount = clusters.count { it.hasAmbiguousAttachment }
        )

        val density = mapDensity(rawEstimated, densityThresholds, manualOverrideCount)

        return CrowdEstimate(
            timestampMs = nowMs,
            estimatedPeople = estimatedPeople,
            rawEstimatedPeople = rawEstimated,
            intervalLow = intervalLow,
            intervalHigh = intervalHigh,
            detectedPeople = detectedPeople,
            variance = totalVariance,
            coverageUsed = coverage,
            coverageUncertainty = coverageUnc,
            confidence = confidence,
            densityLevel = density,
            breakdown = breakdown,
            venueFingerprintHash = venueFingerprintHash,
            manualOverrideCount = manualOverrideCount
        )
    }

    fun mapDensity(
        estimatedPeople: Double,
        thresholds: DensityThresholds = DensityThresholds(),
        manualOverride: Int? = null
    ): DensityLevel {
        val value = manualOverride?.toDouble() ?: estimatedPeople
        return when {
            value < 0.5 -> DensityLevel.EMPTY
            value <= thresholds.lowMax -> DensityLevel.LOW
            value <= thresholds.moderateMax -> DensityLevel.MODERATE
            value <= thresholds.busyMax -> DensityLevel.BUSY
            else -> DensityLevel.CROWDED
        }
    }

    private fun computeConfidence(
        keptTracks: List<Track>,
        clustersCount: Int,
        isCalibrated: Boolean,
        ambiguousCount: Int
    ): ConfidenceLevel {
        if (keptTracks.isEmpty()) {
            return if (isCalibrated) ConfidenceLevel.MEDIUM else ConfidenceLevel.LOW
        }
        val strongIdentityRatio = keptTracks.count { TrackFlag.LOW_IDENTITY !in it.flags }.toDouble() /
            keptTracks.size.toDouble()
        val ambiguityRatio = if (clustersCount == 0) 0.0 else ambiguousCount.toDouble() / clustersCount.toDouble()

        var score = 0.0
        if (isCalibrated) score += 0.40 else score += 0.15
        score += 0.35 * strongIdentityRatio
        score += 0.25 * (1.0 - ambiguityRatio).coerceIn(0.0, 1.0)
        if (keptTracks.size < 2 && !isCalibrated) score -= 0.15

        return when {
            score >= 0.72 -> ConfidenceLevel.HIGH
            score >= 0.45 -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }
    }
}
