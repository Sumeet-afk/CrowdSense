package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.PipelineResult
import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.ScanSettings
import com.crowdsense.domain.model.SignalSource
import com.crowdsense.domain.model.VenueProfile
import java.security.MessageDigest

/**
 * Pure Kotlin orchestrator running Stages 1 through 6 on incoming [RawSighting] observations.
 */
class CrowdPipeline(
    private val classifier: DeviceClassifier = DeviceClassifier(),
    private val rssiFilter: RssiFilter = RssiFilter(),
    private val trackLinker: TrackLinker = TrackLinker(classifier, rssiFilter),
    private val presenceFilter: PresenceFilter = PresenceFilter(),
    private val personClusterer: PersonClusterer = PersonClusterer(),
    private val crowdEstimator: CrowdEstimator = CrowdEstimator()
) {
    private val seenVenueApFingerprints = linkedSetOf<String>()

    fun reset() {
        trackLinker.reset()
        seenVenueApFingerprints.clear()
    }

    fun ingest(sighting: RawSighting, settings: ScanSettings) {
        if (!isSourceEnabled(sighting.source, settings)) return
        if (sighting.source == SignalSource.WIFI && !sighting.wifiIsHotspotHeuristic) {
            val fp = classifier.buildFingerprint(sighting)
            seenVenueApFingerprints.add(fp.signature)
        }
        trackLinker.ingestSighting(sighting)
    }

    fun evaluate(
        nowMs: Long,
        settings: ScanSettings,
        venueProfile: VenueProfile
    ): PipelineResult {
        trackLinker.reconcileHandoffLinks(nowMs)
        val retainMs = maxOf(settings.scanWindowSeconds * 1000L, 12 * 60_000L)
        trackLinker.pruneExpiredTracks(nowMs, retainMs)

        val allTracks = trackLinker.getAllTracks()
        val activeInRange = rssiFilter.filterActiveInRange(
            tracks = allTracks,
            nowMs = nowMs,
            scanWindowSeconds = settings.scanWindowSeconds,
            rssiThresholdDbm = settings.effectiveRssiThresholdDbm
        )

        val presenceResult = presenceFilter.filter(
            tracks = activeInRange,
            config = settings.toPresenceConfig(),
            baselineFingerprints = venueProfile.baselineFingerprints
        )

        val clusterOutput = personClusterer.cluster(
            tracks = presenceResult.keptTracks,
            nowMs = nowMs,
            config = settings.toClusterConfig()
        )

        val clusterIdByTrack = mutableMapOf<String, String>()
        for (cluster in clusterOutput.clusters) {
            for (memberId in cluster.memberTrackIds) {
                clusterIdByTrack[memberId] = cluster.id
            }
        }

        val annotatedMap = presenceResult.annotatedAllTracks.associateBy { it.id }
        val finalAllTracks = allTracks.map { trk ->
            val annotated = annotatedMap[trk.id] ?: trk
            annotated.copy(clusterId = clusterIdByTrack[trk.id])
        }
        val finalActiveTracks = presenceResult.keptTracks.map { trk ->
            trk.copy(clusterId = clusterIdByTrack[trk.id])
        }

        val venueFpHash = if (seenVenueApFingerprints.isEmpty()) {
            null
        } else {
            sha256Short(seenVenueApFingerprints.sorted().joinToString("|"))
        }

        val estimate = crowdEstimator.estimate(
            nowMs = nowMs,
            clusterOutput = clusterOutput,
            allTracks = finalAllTracks,
            activeInRangeTracks = activeInRange,
            presenceResult = presenceResult,
            venueProfile = venueProfile,
            densityThresholds = settings.densityThresholds,
            manualOverrideCount = settings.manualHeadcountOverride,
            venueFingerprintHash = venueFpHash
        )

        return PipelineResult(
            estimate = estimate,
            allTracks = finalAllTracks,
            activeTracks = finalActiveTracks,
            clusterOutput = clusterOutput,
            recentLinkDecisions = trackLinker.getRecentLinkDecisions(),
            venueApFingerprints = seenVenueApFingerprints.toSet()
        )
    }

    /**
     * Captures non-address fingerprints of all currently visible active tracks for "Empty room" baseline.
     */
    fun captureBaselineFingerprints(
        nowMs: Long,
        settings: ScanSettings
    ): Set<String> {
        val allTracks = trackLinker.getAllTracks()
        val inRange = rssiFilter.filterActiveInRange(
            tracks = allTracks,
            nowMs = nowMs,
            scanWindowSeconds = settings.scanWindowSeconds,
            rssiThresholdDbm = settings.effectiveRssiThresholdDbm
        )
        return inRange.map { it.fingerprint.signature }.toSet()
    }

    private fun isSourceEnabled(source: SignalSource, settings: ScanSettings): Boolean = when (source) {
        SignalSource.BLE -> settings.enableBle
        SignalSource.CLASSIC_BT -> settings.enableClassicBt
        SignalSource.WIFI -> settings.enableWifi
    }

    private fun sha256Short(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(12)
    }
}
