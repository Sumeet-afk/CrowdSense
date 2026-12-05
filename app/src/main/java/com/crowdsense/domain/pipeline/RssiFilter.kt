package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.RssiSample
import com.crowdsense.domain.model.SignalSource
import com.crowdsense.domain.model.Track
import kotlin.math.abs

/**
 * Stage 3: Per-track 1D Kalman RSSI smoothing, outlier rejection, per-class TX-power
 * normalization, 120s ring-buffer maintenance, and scan-window / RSSI-range filtering.
 * Pure Kotlin.
 */
class RssiFilter(
    private val processNoiseQ: Double = 1.5,
    private val measurementNoiseR: Double = 9.0,
    private val wifiMeasurementNoiseR: Double = 14.0,
    private val outlierDeltaDb: Double = 18.0,
    private val historyWindowMs: Long = 120_000L,
    private val classTxOffsetsDb: Map<DeviceClass, Double> = defaultClassTxOffsets()
) {

    fun updateTrackRssi(track: Track, rawRssi: Int, timestampMs: Long): Track {
        val rNoise = if (track.source == SignalSource.WIFI) wifiMeasurementNoiseR else measurementNoiseR
        val prevEstimate = track.kalmanEstimate
        val prevCov = track.kalmanErrorCov

        val filtered: Double
        val newCov: Double
        if (track.sightingCount == 0) {
            filtered = rawRssi.toDouble()
            newCov = rNoise
        } else {
            val predEstimate = prevEstimate
            val predCov = prevCov + processNoiseQ
            val innovation = rawRssi.toDouble() - predEstimate
            // Outlier rejection: heavily down-weight single-sample multipath spikes once track is established
            val effectiveR = if (track.sightingCount >= 3 && abs(innovation) > outlierDeltaDb) {
                rNoise * 12.0
            } else {
                rNoise
            }
            val gain = predCov / (predCov + effectiveR)
            filtered = predEstimate + gain * innovation
            newCov = (1.0 - gain) * predCov
        }

        val offset = classTxOffsetsDb[track.classification.deviceClass] ?: 0.0
        val adjusted = filtered + offset

        val cutoff = timestampMs - historyWindowMs
        val updatedHistory = (track.rssiHistory + RssiSample(
            timestampMs = timestampMs,
            rawRssi = rawRssi,
            filteredRssi = filtered,
            adjustedRssi = adjusted
        )).filter { it.timestampMs >= cutoff }

        return track.copy(
            rawRssi = rawRssi,
            smoothedRssi = filtered,
            adjustedRssi = adjusted,
            kalmanEstimate = filtered,
            kalmanErrorCov = newCov,
            rssiHistory = updatedHistory
        )
    }

    /**
     * Filters tracks by scan-window expiry and RSSI range threshold.
     */
    fun filterActiveInRange(
        tracks: List<Track>,
        nowMs: Long,
        scanWindowSeconds: Int,
        rssiThresholdDbm: Int
    ): List<Track> {
        val minTimestamp = nowMs - scanWindowSeconds * 1000L
        return tracks.filter { track ->
            track.lastSeenMs >= minTimestamp && track.adjustedRssi >= rssiThresholdDbm.toDouble()
        }
    }

    companion object {
        fun defaultClassTxOffsets(): Map<DeviceClass, Double> = mapOf(
            DeviceClass.PHONE to 0.0,
            DeviceClass.WEARABLE to 4.0,
            DeviceClass.AUDIO to 4.0,
            DeviceClass.LAPTOP_TABLET to -2.0,
            DeviceClass.TRACKER to 5.0,
            DeviceClass.INFRASTRUCTURE to -2.0,
            DeviceClass.UNKNOWN to 0.0
        )
    }
}
