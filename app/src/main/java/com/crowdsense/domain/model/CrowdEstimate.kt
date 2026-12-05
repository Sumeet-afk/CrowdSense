package com.crowdsense.domain.model

enum class DensityLevel(val label: String) {
    EMPTY("Empty"),
    LOW("Low"),
    MODERATE("Moderate"),
    BUSY("Busy"),
    CROWDED("Crowded")
}

enum class ConfidenceLevel(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High")
}

data class DensityThresholds(
    val lowMax: Double = 3.0,
    val moderateMax: Double = 10.0,
    val busyMax: Double = 25.0
)

data class PipelineBreakdown(
    val rawTrackCount: Int,
    val activeInRangeTrackCount: Int,
    val filteredTrackCount: Int,
    val clusterCount: Int,
    val perClassCounts: Map<DeviceClass, Int>,
    val excludedStaticCount: Int,
    val excludedTrackerCount: Int,
    val excludedPasserByCount: Int,
    val excludedBaselineCount: Int,
    val wifiApCount: Int,
    val wifiHotspotCount: Int,
    val groupCount: Int,
    val lowIdentityCount: Int,
    val linkedTrackCount: Int
)

data class CrowdEstimate(
    val timestampMs: Long,
    val estimatedPeople: Int,
    val rawEstimatedPeople: Double,
    val intervalLow: Int,
    val intervalHigh: Int,
    val detectedPeople: Double,
    val variance: Double,
    val coverageUsed: Double,
    val coverageUncertainty: Double,
    val confidence: ConfidenceLevel,
    val densityLevel: DensityLevel,
    val breakdown: PipelineBreakdown,
    val venueFingerprintHash: String? = null,
    val manualOverrideCount: Int? = null
)

data class PipelineResult(
    val estimate: CrowdEstimate,
    val allTracks: List<Track>,
    val activeTracks: List<Track>,
    val clusterOutput: ClusterOutput,
    val recentLinkDecisions: List<LinkDecision>,
    val venueApFingerprints: Set<String>
)
