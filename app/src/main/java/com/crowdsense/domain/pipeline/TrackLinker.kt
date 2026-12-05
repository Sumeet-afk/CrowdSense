package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.ClassificationResult
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.DeviceFingerprint
import com.crowdsense.domain.model.LinkDecision
import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.Track
import com.crowdsense.domain.model.TrackFlag
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Stage 2: Maintains active & recently vanished [Track] objects and resolves MAC address
 * rotations using handoff scoring + Hungarian assignment, while strictly enforcing the
 * SIMULTANEITY CANNOT-LINK constraint. Pure Kotlin.
 */
class TrackLinker(
    private val classifier: DeviceClassifier = DeviceClassifier(),
    private val rssiFilter: RssiFilter = RssiFilter(),
    private val maxHandoffGapMs: Long = 15_000L,
    private val minSilenceConfirmMs: Long = 1_200L,
    private val simultaneityOverlapMs: Long = 5_000L,
    private val simultaneityMinSightings: Int = 3,
    private val linkScoreThreshold: Double = 0.65,
    private val maxLinkLogSize: Int = 100
) {
    private var nextTrackSeq = 1
    private val tracksById = linkedMapOf<String, Track>()
    private val addressToTrackId = mutableMapOf<String, String>()
    private val sightingTimestampsByTrack = mutableMapOf<String, MutableList<Long>>()
    private val cannotLinkPairs = mutableSetOf<Pair<String, String>>()
    private val linkDecisions = ArrayDeque<LinkDecision>()

    fun reset() {
        nextTrackSeq = 1
        tracksById.clear()
        addressToTrackId.clear()
        sightingTimestampsByTrack.clear()
        cannotLinkPairs.clear()
        linkDecisions.clear()
    }

    fun ingestSighting(sighting: RawSighting): Track {
        val classification = classifier.classify(sighting)
        val existingTrackId = addressToTrackId[sighting.addressHash]

        if (existingTrackId != null) {
            val current = tracksById[existingTrackId]!!
            val updatedClassification = pickStrongerClassification(current.classification, classification)
            val updatedBase = current.copy(
                classification = updatedClassification,
                fingerprint = updatedClassification.fingerprint,
                lastSeenMs = max(current.lastSeenMs, sighting.timestampMs),
                sightingCount = current.sightingCount + 1,
                isHotspotEvidence = current.isHotspotEvidence || sighting.wifiIsHotspotHeuristic,
                wifiHotspotConfidence = max(current.wifiHotspotConfidence, sighting.wifiHotspotConfidence),
                flags = buildFlags(
                    current.flags,
                    updatedClassification.fingerprint.isDistinguishing,
                    current.addressHashes.size,
                    current.isHotspotEvidence || sighting.wifiIsHotspotHeuristic
                )
            )
            val smoothed = rssiFilter.updateTrackRssi(updatedBase, sighting.rssi, sighting.timestampMs)
            tracksById[existingTrackId] = smoothed
            sightingTimestampsByTrack.getOrPut(existingTrackId) { mutableListOf() }.add(sighting.timestampMs)
            updateSimultaneityConstraintsFor(existingTrackId)
            reconcileHandoffLinks(sighting.timestampMs)
            return tracksById[addressToTrackId[sighting.addressHash]!!]!!
        }

        // Brand-new address hash -> create provisional track and evaluate handoff links
        val newId = "trk_${nextTrackSeq++}"
        val initialFlags = buildFlags(
            existing = emptySet(),
            isDistinguishing = classification.fingerprint.isDistinguishing,
            addressCount = 1,
            isHotspot = sighting.wifiIsHotspotHeuristic
        )
        val initialTrack = Track(
            id = newId,
            addressHashes = setOf(sighting.addressHash),
            source = sighting.source,
            fingerprint = classification.fingerprint,
            classification = classification,
            rawRssi = sighting.rssi,
            smoothedRssi = sighting.rssi.toDouble(),
            adjustedRssi = sighting.rssi.toDouble(),
            firstSeenMs = sighting.timestampMs,
            lastSeenMs = sighting.timestampMs,
            sightingCount = 0,
            rssiHistory = emptyList(),
            kalmanEstimate = sighting.rssi.toDouble(),
            kalmanErrorCov = 9.0,
            flags = initialFlags,
            isHotspotEvidence = sighting.wifiIsHotspotHeuristic,
            wifiHotspotConfidence = sighting.wifiHotspotConfidence
        )
        val smoothedNew = rssiFilter.updateTrackRssi(initialTrack, sighting.rssi, sighting.timestampMs)
            .copy(sightingCount = 1)
        tracksById[newId] = smoothedNew
        addressToTrackId[sighting.addressHash] = newId
        sightingTimestampsByTrack[newId] = mutableListOf(sighting.timestampMs)

        reconcileHandoffLinks(sighting.timestampMs)
        return tracksById[addressToTrackId[sighting.addressHash]!!]!!
    }

    /**
     * Evaluates MAC rotation handoff links using Hungarian assignment between recently vanished
     * tracks (silent >= [minSilenceConfirmMs] and handoff gap in (0..maxHandoffGapMs]) and
     * newly appeared tracks that started strictly after the vanished track ended.
     */
    fun reconcileHandoffLinks(nowMs: Long) {
        val all = tracksById.values.toList()
        if (all.size < 2) return

        // Update simultaneity constraints across active tracks
        for (i in all.indices) {
            for (j in i + 1 until all.size) {
                checkAndRecordCannotLink(all[i], all[j])
            }
        }

        // Vanished tracks: silent at least minSilenceConfirmMs (confirming old MAC truly stopped)
        // and not expired beyond maxHandoffGapMs + 30s
        val vanished = all.filter { trk ->
            val silence = nowMs - trk.lastSeenMs
            silence in minSilenceConfirmMs..(maxHandoffGapMs + 30_000L)
        }
        // New candidate tracks: recently started (not yet confirmed simultaneous with the vanished track)
        val newcomers = all.filter { trk ->
            trk.sightingCount <= 10 && (nowMs - trk.firstSeenMs) <= (maxHandoffGapMs + 30_000L)
        }
        if (vanished.isEmpty() || newcomers.isEmpty()) return

        val scoreMatrix = Array(vanished.size) { DoubleArray(newcomers.size) }
        val decisionDetails = Array(vanished.size) { arrayOfNulls<LinkDecision>(newcomers.size) }

        for (i in vanished.indices) {
            val oldT = vanished[i]
            for (j in newcomers.indices) {
                val newT = newcomers[j]
                if (oldT.id == newT.id) continue
                if (isCannotLink(oldT.id, newT.id)) continue
                if (oldT.source != newT.source) continue

                // Strictly require handoff pattern: old disappeared before new appeared
                val gapMs = newT.firstSeenMs - oldT.lastSeenMs
                if (gapMs <= 0L || gapMs > maxHandoffGapMs) continue

                // Both must have compatible classes
                val classCompat = classCompatibility(oldT.classification.deviceClass, newT.classification.deviceClass)
                if (classCompat <= 0.0) continue

                // Must have distinguishing identity to link confidently across MAC rotation
                if (!oldT.fingerprint.isDistinguishing && !newT.fingerprint.isDistinguishing) continue

                val fpSim = fingerprintSimilarity(oldT.fingerprint, newT.fingerprint)
                val rssiDelta = abs(oldT.smoothedRssi - newT.smoothedRssi)
                if (rssiDelta > 14.0) continue

                val rssiProx = max(0.0, 1.0 - rssiDelta / 16.0)
                val gapScore = max(0.0, 1.0 - gapMs.toDouble() / maxHandoffGapMs.toDouble())
                val totalScore = 0.45 * fpSim + 0.25 * rssiProx + 0.15 * gapScore + 0.15 * classCompat

                scoreMatrix[i][j] = totalScore
                decisionDetails[i][j] = LinkDecision(
                    timestampMs = nowMs,
                    fromTrackId = oldT.id,
                    toTrackId = newT.id,
                    oldAddressHashPrefix = oldT.addressHashes.last().take(8),
                    newAddressHashPrefix = newT.addressHashes.first().take(8),
                    score = totalScore,
                    timeGapMs = gapMs,
                    rssiDeltaDb = rssiDelta,
                    fingerprintSimilarity = fpSim,
                    accepted = false,
                    reason = "Handoff candidate (gap=${gapMs}ms, dRSSI=${"%.1f".format(rssiDelta)}dB)"
                )
            }
        }

        val matches = AssignmentSolver.maximizeAssignment(scoreMatrix, linkScoreThreshold)
        val mergedNewIds = mutableSetOf<String>()

        for ((i, j) in matches) {
            val oldT = tracksById[vanished[i].id] ?: continue
            val newT = tracksById[newcomers[j].id] ?: continue
            if (newT.id in mergedNewIds) continue
            if (isCannotLink(oldT.id, newT.id)) continue

            val detail = decisionDetails[i][j]
            mergeTracks(oldT, newT)
            mergedNewIds.add(newT.id)
            if (detail != null) {
                recordDecision(
                    detail.copy(
                        accepted = true,
                        reason = "Linked MAC rotation (score=${"%.2f".format(detail.score)}, gap=${detail.timeGapMs}ms)"
                    )
                )
            }
        }

        // Also log high-interest rejected handoff candidates (e.g. near-threshold)
        for (i in vanished.indices) {
            for (j in newcomers.indices) {
                val d = decisionDetails[i][j] ?: continue
                if (newcomers[j].id !in mergedNewIds && d.score >= 0.40 && d.score < linkScoreThreshold) {
                    recordDecision(
                        d.copy(
                            accepted = false,
                            reason = "Below link threshold (${"%.2f".format(d.score)} < $linkScoreThreshold)"
                        )
                    )
                }
            }
        }
    }

    fun getAllTracks(): List<Track> = tracksById.values.toList()

    fun getRecentLinkDecisions(): List<LinkDecision> = linkDecisions.toList()

    fun pruneExpiredTracks(nowMs: Long, retainWindowMs: Long) {
        val expiredIds = tracksById.values
            .filter { nowMs - it.lastSeenMs > retainWindowMs }
            .map { it.id }
        for (id in expiredIds) {
            val trk = tracksById.remove(id) ?: continue
            for (addr in trk.addressHashes) {
                if (addressToTrackId[addr] == id) {
                    addressToTrackId.remove(addr)
                }
            }
            sightingTimestampsByTrack.remove(id)
            cannotLinkPairs.removeAll { it.first == id || it.second == id }
        }
    }

    private fun mergeTracks(oldT: Track, newT: Track) {
        val mergedHashes = oldT.addressHashes + newT.addressHashes
        val mergedHistory = (oldT.rssiHistory + newT.rssiHistory)
            .sortedBy { it.timestampMs }
            .filter { it.timestampMs >= max(oldT.lastSeenMs, newT.lastSeenMs) - 120_000L }

        val mergedClassification = pickStrongerClassification(oldT.classification, newT.classification)
        val mergedFlags = buildFlags(
            existing = oldT.flags + newT.flags + TrackFlag.LINKED,
            isDistinguishing = mergedClassification.fingerprint.isDistinguishing,
            addressCount = mergedHashes.size,
            isHotspot = oldT.isHotspotEvidence || newT.isHotspotEvidence
        )

        val updated = oldT.copy(
            addressHashes = mergedHashes,
            classification = mergedClassification,
            fingerprint = mergedClassification.fingerprint,
            rawRssi = newT.rawRssi,
            smoothedRssi = newT.smoothedRssi,
            adjustedRssi = newT.adjustedRssi,
            firstSeenMs = min(oldT.firstSeenMs, newT.firstSeenMs),
            lastSeenMs = max(oldT.lastSeenMs, newT.lastSeenMs),
            sightingCount = oldT.sightingCount + newT.sightingCount,
            rssiHistory = mergedHistory,
            kalmanEstimate = newT.kalmanEstimate,
            kalmanErrorCov = newT.kalmanErrorCov,
            flags = mergedFlags,
            isHotspotEvidence = oldT.isHotspotEvidence || newT.isHotspotEvidence,
            wifiHotspotConfidence = max(oldT.wifiHotspotConfidence, newT.wifiHotspotConfidence)
        )

        tracksById[oldT.id] = updated
        tracksById.remove(newT.id)
        for (addr in newT.addressHashes) {
            addressToTrackId[addr] = oldT.id
        }
        val oldTimes = sightingTimestampsByTrack.getOrPut(oldT.id) { mutableListOf() }
        val newTimes = sightingTimestampsByTrack.remove(newT.id).orEmpty()
        oldTimes.addAll(newTimes)
        oldTimes.sort()

        // Transfer cannot-link constraints from newT to oldT
        val transferred = cannotLinkPairs.mapNotNull { pair ->
            when {
                pair.first == newT.id -> orderedPair(oldT.id, pair.second)
                pair.second == newT.id -> orderedPair(oldT.id, pair.first)
                else -> null
            }
        }
        cannotLinkPairs.removeAll { it.first == newT.id || it.second == newT.id }
        cannotLinkPairs.addAll(transferred.filter { it.first != it.second })
    }

    private fun updateSimultaneityConstraintsFor(trackId: String) {
        val target = tracksById[trackId] ?: return
        for (other in tracksById.values) {
            if (other.id != trackId) {
                checkAndRecordCannotLink(target, other)
            }
        }
    }

    private fun checkAndRecordCannotLink(a: Track, b: Track) {
        if (isCannotLink(a.id, b.id)) return
        val timesA = sightingTimestampsByTrack[a.id] ?: return
        val timesB = sightingTimestampsByTrack[b.id] ?: return
        val (overlap, countA, countB) = AssignmentSolver.overlapSightingCounts(
            timesA = timesA,
            timesB = timesB,
            minOverlapMs = simultaneityOverlapMs
        )
        if (overlap > simultaneityOverlapMs &&
            countA >= simultaneityMinSightings &&
            countB >= simultaneityMinSightings
        ) {
            cannotLinkPairs.add(orderedPair(a.id, b.id))
        }
    }

    private fun isCannotLink(idA: String, idB: String): Boolean {
        return orderedPair(idA, idB) in cannotLinkPairs
    }

    private fun orderedPair(a: String, b: String): Pair<String, String> =
        if (a <= b) a to b else b to a

    private fun recordDecision(decision: LinkDecision) {
        if (linkDecisions.size >= maxLinkLogSize) {
            linkDecisions.removeFirst()
        }
        linkDecisions.addLast(decision)
    }

    private fun pickStrongerClassification(
        current: ClassificationResult,
        incoming: ClassificationResult
    ): ClassificationResult {
        if (current.deviceClass == DeviceClass.UNKNOWN && incoming.deviceClass != DeviceClass.UNKNOWN) {
            return incoming
        }
        return if (incoming.confidence > current.confidence + 0.05) incoming else current
    }

    private fun buildFlags(
        existing: Set<TrackFlag>,
        isDistinguishing: Boolean,
        addressCount: Int,
        isHotspot: Boolean
    ): Set<TrackFlag> {
        val mutable = existing.toMutableSet()
        if (!isDistinguishing) mutable.add(TrackFlag.LOW_IDENTITY) else mutable.remove(TrackFlag.LOW_IDENTITY)
        if (addressCount > 1) mutable.add(TrackFlag.LINKED)
        if (isHotspot) mutable.add(TrackFlag.HOTSPOT_ONLY)
        return mutable
    }

    internal fun fingerprintSimilarity(a: DeviceFingerprint, b: DeviceFingerprint): Double {
        if (a.signature == b.signature) return 1.0
        var weightSum = 0.0
        var matchSum = 0.0

        // Manufacturer IDs & payload prefixes
        val unionMfg = a.manufacturerIds + b.manufacturerIds
        if (unionMfg.isNotEmpty()) {
            weightSum += 0.35
            val inter = a.manufacturerIds.intersect(b.manufacturerIds)
            if (inter.isNotEmpty()) {
                var prefixMatch = 0.0
                for (id in inter) {
                    val pA = a.payloadPrefixes[id].orEmpty()
                    val pB = b.payloadPrefixes[id].orEmpty()
                    prefixMatch += bytePrefixSimilarity(pA, pB)
                }
                matchSum += 0.35 * (prefixMatch / unionMfg.size.toDouble())
            }
        }

        // Service UUIDs
        val unionUuids = a.serviceUuids + b.serviceUuids
        if (unionUuids.isNotEmpty()) {
            weightSum += 0.25
            val jaccard = a.serviceUuids.intersect(b.serviceUuids).size.toDouble() / unionUuids.size.toDouble()
            matchSum += 0.25 * jaccard
        }

        // TX power & flags
        if (a.txPowerLevel != null || b.txPowerLevel != null) {
            weightSum += 0.10
            if (a.txPowerLevel == b.txPowerLevel) matchSum += 0.10
        }
        if (a.advertisingFlags != null || b.advertisingFlags != null) {
            weightSum += 0.10
            if (a.advertisingFlags == b.advertisingFlags) matchSum += 0.10
        }

        // Appearance / name pattern / adv interval
        if (a.appearance != null || b.appearance != null) {
            weightSum += 0.10
            if (a.appearance == b.appearance) matchSum += 0.10
        }
        if (a.namePattern != null || b.namePattern != null) {
            weightSum += 0.10
            if (a.namePattern == b.namePattern) matchSum += 0.10
        }

        return if (weightSum == 0.0) 0.0 else (matchSum / weightSum).coerceIn(0.0, 1.0)
    }

    private fun bytePrefixSimilarity(a: List<Int>, b: List<Int>): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.2
        val len = min(a.size, b.size)
        var same = 0
        for (i in 0 until len) {
            if (a[i] == b[i]) same++
        }
        // First 2 bytes (type/subtype) carry higher stability across MAC rotations
        val headSame = if (a.first() == b.first()) 0.3 else 0.0
        val ratio = same.toDouble() / max(a.size, b.size).toDouble()
        return (0.7 * ratio + headSame).coerceIn(0.0, 1.0)
    }

    private fun classCompatibility(a: DeviceClass, b: DeviceClass): Double {
        if (a == b) return 1.0
        if (a == DeviceClass.UNKNOWN || b == DeviceClass.UNKNOWN) return 0.6
        return 0.0
    }
}
