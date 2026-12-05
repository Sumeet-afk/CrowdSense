package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.PresenceConfig
import com.crowdsense.domain.model.SignalSource
import com.crowdsense.domain.model.Track
import com.crowdsense.domain.model.TrackFlag

data class PresenceFilterResult(
    val keptTracks: List<Track>,
    val annotatedAllTracks: List<Track>,
    val excludedStaticCount: Int,
    val excludedTrackerCount: Int,
    val excludedPasserByCount: Int,
    val excludedBaselineCount: Int
)

/**
 * Stage 4: Removes passers-by (dwell filter), static infrastructure (static detector + class rules),
 * trackers (unless toggled on), and calibrated empty-room baseline fingerprints. Pure Kotlin.
 */
class PresenceFilter {

    fun filter(
        tracks: List<Track>,
        config: PresenceConfig,
        baselineFingerprints: Set<String>
    ): PresenceFilterResult {
        val dwellThresholdMs = config.dwellSeconds * 1000L
        val staticThresholdMs = config.staticMinutes * 60_000L

        val kept = mutableListOf<Track>()
        val annotated = mutableListOf<Track>()
        var staticCount = 0
        var trackerCount = 0
        var passerByCount = 0
        var baselineCount = 0

        for (track in tracks) {
            val flags = track.flags.toMutableSet()
            val devClass = track.classification.deviceClass

            // 1. Baseline empty-room exclusion (by non-address fingerprint only)
            if (track.fingerprint.signature in baselineFingerprints) {
                flags.add(TrackFlag.BASELINE_EXCLUDED)
                annotated.add(track.copy(flags = flags))
                baselineCount++
                continue
            }

            // 2. Infrastructure class exclusion
            if (devClass == DeviceClass.INFRASTRUCTURE) {
                flags.add(TrackFlag.STATIC)
                annotated.add(track.copy(flags = flags))
                staticCount++
                continue
            }

            // 3. Tracker class exclusion (unless explicitly enabled)
            if (devClass == DeviceClass.TRACKER && !config.includeTrackers) {
                flags.add(TrackFlag.TRACKER_EXCLUDED)
                annotated.add(track.copy(flags = flags))
                trackerCount++
                continue
            }

            // 4. Dwell filter (passers-by & one-off advertisers).
            // Wi-Fi hotspot scans are OS-throttled (~30s/scan), so a hotspot sighting is not held to BLE's multi-packet dwell.
            val isWifiHotspot = track.source == SignalSource.WIFI && track.isHotspotEvidence
            if (!isWifiHotspot) {
                if (track.dwellTimeMs < dwellThresholdMs || track.sightingCount < config.minSightings) {
                    flags.add(TrackFlag.PASSER_BY)
                    annotated.add(track.copy(flags = flags))
                    passerByCount++
                    continue
                }
            }

            // 5. Static detector: present > staticMinutes with low RSSI variance and no motion pattern
            if (config.excludeStatic &&
                track.dwellTimeMs >= staticThresholdMs &&
                track.rssiHistory.size >= 5 &&
                track.rssiStdDev() < config.staticStdDevMaxDb &&
                track.rssiRangeDb() < config.staticStdDevMaxDb * 3.0
            ) {
                flags.add(TrackFlag.STATIC)
                annotated.add(track.copy(flags = flags))
                staticCount++
                continue
            }

            val cleanTrack = track.copy(flags = flags)
            annotated.add(cleanTrack)
            kept.add(cleanTrack)
        }

        return PresenceFilterResult(
            keptTracks = kept,
            annotatedAllTracks = annotated,
            excludedStaticCount = staticCount,
            excludedTrackerCount = trackerCount,
            excludedPasserByCount = passerByCount,
            excludedBaselineCount = baselineCount
        )
    }
}
