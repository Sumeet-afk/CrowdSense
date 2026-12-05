package com.crowdsense.domain.model

import kotlin.math.sqrt

enum class TrackFlag {
    STATIC,
    LOW_IDENTITY,
    LINKED,
    AMBIGUOUS,
    BASELINE_EXCLUDED,
    PASSER_BY,
    TRACKER_EXCLUDED,
    HOTSPOT_ONLY
}

data class RssiSample(
    val timestampMs: Long,
    val rawRssi: Int,
    val filteredRssi: Double,
    val adjustedRssi: Double
)

data class LinkDecision(
    val timestampMs: Long,
    val fromTrackId: String,
    val toTrackId: String,
    val oldAddressHashPrefix: String,
    val newAddressHashPrefix: String,
    val score: Double,
    val timeGapMs: Long,
    val rssiDeltaDb: Double,
    val fingerprintSimilarity: Double,
    val accepted: Boolean,
    val reason: String
)

data class Track(
    val id: String,
    val addressHashes: Set<String>,
    val source: SignalSource,
    val fingerprint: DeviceFingerprint,
    val classification: ClassificationResult,
    val rawRssi: Int,
    val smoothedRssi: Double,
    val adjustedRssi: Double,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val sightingCount: Int,
    val rssiHistory: List<RssiSample>,
    val kalmanEstimate: Double,
    val kalmanErrorCov: Double,
    val flags: Set<TrackFlag> = emptySet(),
    val clusterId: String? = null,
    val isHotspotEvidence: Boolean = false,
    val wifiHotspotConfidence: Double = 0.0
) {
    val dwellTimeMs: Long
        get() = (lastSeenMs - firstSeenMs).coerceAtLeast(0L)

    fun rssiStdDev(): Double {
        if (rssiHistory.size < 2) return 0.0
        val mean = rssiHistory.map { it.filteredRssi }.average()
        val variance = rssiHistory.sumOf { (it.filteredRssi - mean) * (it.filteredRssi - mean) } / rssiHistory.size
        return sqrt(variance)
    }

    fun rssiRangeDb(): Double {
        if (rssiHistory.isEmpty()) return 0.0
        var minVal = Double.POSITIVE_INFINITY
        var maxVal = Double.NEGATIVE_INFINITY
        for (sample in rssiHistory) {
            if (sample.filteredRssi < minVal) minVal = sample.filteredRssi
            if (sample.filteredRssi > maxVal) maxVal = sample.filteredRssi
        }
        return maxVal - minVal
    }
}
