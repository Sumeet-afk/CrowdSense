package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.ClusterAttachment
import com.crowdsense.domain.model.ClusterConfig
import com.crowdsense.domain.model.ClusterOutput
import com.crowdsense.domain.model.DetectedGroup
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.PersonCluster
import com.crowdsense.domain.model.SignalSource
import com.crowdsense.domain.model.Track
import com.crowdsense.domain.model.TrackFlag
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Stage 5: Person clustering with anchor selection, HARD CANNOT-LINK constraints,
 * capacity limits, Hungarian secondary-to-anchor attachment, ambiguity detection,
 * slot-full leftover promotion, and informational group detection. Pure Kotlin.
 */
class PersonClusterer {

    private data class LogicalAudioSet(
        val id: String,
        val tracks: List<Track>,
        val representative: Track
    )

    private data class AnchorSlot(
        val clusterIndex: Int,
        val anchor: Track,
        val slotIndex: Int
    )

    fun cluster(
        tracks: List<Track>,
        nowMs: Long,
        config: ClusterConfig = ClusterConfig()
    ): ClusterOutput {
        if (tracks.isEmpty()) {
            return ClusterOutput(clusters = emptyList(), groups = emptyList())
        }

        // Separate Wi-Fi hotspot weak evidence from Bluetooth/BLE device tracks
        val hotspotTracks = tracks.filter { it.source == SignalSource.WIFI && it.isHotspotEvidence }
        val btTracks = tracks.filterNot { it.source == SignalSource.WIFI && it.isHotspotEvidence }

        // 1. Anchor selection
        val confidentPhones = btTracks.filter {
            it.classification.deviceClass == DeviceClass.PHONE &&
                it.classification.confidence >= config.anchorPhoneMinConfidence
        }

        val anchorTracks: List<Track> = when {
            confidentPhones.isNotEmpty() -> confidentPhones
            btTracks.any { it.classification.deviceClass == DeviceClass.LAPTOP_TABLET } -> {
                btTracks.filter { it.classification.deviceClass == DeviceClass.LAPTOP_TABLET }
            }
            btTracks.any {
                it.classification.deviceClass == DeviceClass.WEARABLE ||
                    it.classification.deviceClass == DeviceClass.AUDIO
            } -> {
                btTracks.filter {
                    it.classification.deviceClass == DeviceClass.WEARABLE ||
                        it.classification.deviceClass == DeviceClass.AUDIO
                }
            }
            else -> emptyList()
        }

        // Apply HARD CANNOT-LINK verification: every anchor stays its own distinct person cluster.
        // No affinity or correlation can ever merge two anchors.
        val anchorIds = anchorTracks.map { it.id }.toSet()
        val clusterBuilders = anchorTracks.mapIndexed { idx, anchor ->
            val anchorProb = anchorExistenceProbability(anchor, config)
            MutableClusterBuilder(
                id = "person_${idx + 1}",
                anchor = anchor,
                existenceProbability = anchorProb
            )
        }

        // Remaining non-anchor tracks
        val remaining = btTracks.filter { it.id !in anchorIds }
        val lowConfPhones = remaining.filter { it.classification.deviceClass == DeviceClass.PHONE }
        val wearables = remaining.filter { it.classification.deviceClass == DeviceClass.WEARABLE }
        val rawAudio = remaining.filter { it.classification.deviceClass == DeviceClass.AUDIO }
        val laptops = remaining.filter { it.classification.deviceClass == DeviceClass.LAPTOP_TABLET }
        val unknowns = remaining.filter { it.classification.deviceClass == DeviceClass.UNKNOWN }
        val otherRemaining = remaining.filter {
            it.classification.deviceClass != DeviceClass.PHONE &&
                it.classification.deviceClass != DeviceClass.WEARABLE &&
                it.classification.deviceClass != DeviceClass.AUDIO &&
                it.classification.deviceClass != DeviceClass.LAPTOP_TABLET &&
                it.classification.deviceClass != DeviceClass.UNKNOWN
        }

        // Merge left & right earbud advertisements into logical audio sets before attachment
        val audioSets = mergeEarbudPairs(rawAudio)

        val leftoverPersons = mutableListOf<PersonCluster>()
        var nextPersonSeq = clusterBuilders.size + 1

        // Low-confidence phones cannot merge onto confident phone anchors (1 PHONE per cluster);
        // they remain separate lower-confidence person candidates.
        for (phone in lowConfPhones) {
            leftoverPersons.add(
                PersonCluster(
                    id = "person_${nextPersonSeq++}",
                    anchorTrackId = phone.id,
                    anchorClass = DeviceClass.PHONE,
                    memberTrackIds = listOf(phone.id),
                    attachments = emptyList(),
                    existenceProbability = (phone.classification.confidence * config.phoneExistenceProb)
                        .coerceIn(0.45, config.phoneExistenceProb),
                    hasAmbiguousAttachment = false
                )
            )
        }

        // 2 & 3. Optimal attachment via Hungarian assignment per secondary class respecting capacity
        if (clusterBuilders.isNotEmpty()) {
            // Attach WEARABLES (up to maxWearablesPerCluster; 1st-slot preference, 2nd slot requires distinct fingerprint & unambiguous high affinity)
            val unattachedWearables = attachWearables(
                wearables = wearables,
                builders = clusterBuilders,
                config = config
            )
            for (w in unattachedWearables) {
                leftoverPersons.add(
                    standaloneCandidate("person_${nextPersonSeq++}", w, config)
                )
            }

            // Attach logical AUDIO sets (up to maxAudioPerCluster = 1)
            val unattachedAudio = attachAudioSets(
                audioSets = audioSets,
                builders = clusterBuilders,
                config = config
            )
            for (audioSet in unattachedAudio) {
                leftoverPersons.add(
                    PersonCluster(
                        id = "person_${nextPersonSeq++}",
                        anchorTrackId = audioSet.representative.id,
                        anchorClass = DeviceClass.AUDIO,
                        memberTrackIds = audioSet.tracks.map { it.id },
                        attachments = emptyList(),
                        existenceProbability = existenceProbForNonAnchor(audioSet.representative, config),
                        hasAmbiguousAttachment = false
                    )
                )
            }

            // Attach LAPTOP_TABLET (1 if high confidence, 2 if low confidence)
            val unattachedLaptops = attachLaptops(
                laptops = laptops,
                builders = clusterBuilders,
                config = config
            )
            for (l in unattachedLaptops) {
                leftoverPersons.add(
                    standaloneCandidate("person_${nextPersonSeq++}", l, config)
                )
            }

            // UNKNOWN tracks: never merged with each other; attach to an anchor ONLY if affinity is very high,
            // anchor still has capacity, and no other anchor is within ambiguityMargin.
            val unattachedUnknowns = attachUnknowns(
                unknowns = unknowns,
                builders = clusterBuilders,
                config = config
            )
            for (u in unattachedUnknowns) {
                leftoverPersons.add(
                    standaloneCandidate("person_${nextPersonSeq++}", u, config)
                )
            }
        } else {
            // No anchors available -> UNKNOWN and any other tracks remain separate low-probability persons
            for (audioSet in audioSets) {
                leftoverPersons.add(
                    PersonCluster(
                        id = "person_${nextPersonSeq++}",
                        anchorTrackId = audioSet.representative.id,
                        anchorClass = DeviceClass.AUDIO,
                        memberTrackIds = audioSet.tracks.map { it.id },
                        attachments = emptyList(),
                        existenceProbability = existenceProbForNonAnchor(audioSet.representative, config),
                        hasAmbiguousAttachment = false
                    )
                )
            }
            for (u in unknowns + laptops + wearables) {
                leftoverPersons.add(standaloneCandidate("person_${nextPersonSeq++}", u, config))
            }
        }

        for (other in otherRemaining) {
            leftoverPersons.add(standaloneCandidate("person_${nextPersonSeq++}", other, config))
        }

        // Merge Wi-Fi hotspot weak evidence (0.3) into nearby PHONE cluster if that cluster has no hotspot yet
        val hotspotLeftovers = mutableListOf<PersonCluster>()
        for (hotspot in hotspotTracks) {
            val candidatePhone = clusterBuilders
                .filter { it.anchor.classification.deviceClass == DeviceClass.PHONE && it.mergedHotspots.isEmpty() }
                .minByOrNull { abs(it.anchor.adjustedRssi - hotspot.adjustedRssi) }

            if (candidatePhone != null && abs(candidatePhone.anchor.adjustedRssi - hotspot.adjustedRssi) <= 12.0) {
                candidatePhone.mergedHotspots.add(hotspot.id)
                candidatePhone.memberIds.add(hotspot.id)
            } else {
                hotspotLeftovers.add(
                    PersonCluster(
                        id = "person_${nextPersonSeq++}",
                        anchorTrackId = hotspot.id,
                        anchorClass = DeviceClass.PHONE,
                        memberTrackIds = listOf(hotspot.id),
                        attachments = emptyList(),
                        existenceProbability = config.wifiHotspotExistenceProb,
                        hasAmbiguousAttachment = false,
                        mergedHotspotTrackIds = listOf(hotspot.id),
                        isHotspotOnlyCandidate = true
                    )
                )
            }
        }

        val preGroupClusters = clusterBuilders.map { it.build() } + leftoverPersons + hotspotLeftovers

        // 5. Informational Group Detection (must NOT alter person count)
        val (clustersWithGroups, detectedGroups) = detectGroups(
            clusters = preGroupClusters,
            tracksById = tracks.associateBy { it.id },
            nowMs = nowMs,
            config = config
        )

        return ClusterOutput(
            clusters = clustersWithGroups,
            groups = detectedGroups
        )
    }

    private fun attachWearables(
        wearables: List<Track>,
        builders: List<MutableClusterBuilder>,
        config: ClusterConfig
    ): List<Track> {
        if (wearables.isEmpty() || config.maxWearablesPerCluster <= 0) return wearables

        // First pass: assign at most 1 wearable per anchor using Hungarian algorithm
        val firstPassScores = Array(wearables.size) { r ->
            DoubleArray(builders.size) { c ->
                computeAffinity(wearables[r], builders[c].anchor)
            }
        }
        val firstMatches = AssignmentSolver.maximizeAssignment(firstPassScores, config.attachThreshold)
        val assignedIndices = mutableSetOf<Int>()

        for ((wIdx, cIdx) in firstMatches) {
            val w = wearables[wIdx]
            val affinities = firstPassScores[wIdx]
            val (isAmb, secondBest) = checkAmbiguity(affinities, cIdx, config.ambiguityMargin)
            builders[cIdx].addAttachment(
                ClusterAttachment(
                    trackId = w.id,
                    deviceClass = DeviceClass.WEARABLE,
                    affinity = affinities[cIdx],
                    isAmbiguous = isAmb,
                    secondBestAffinity = secondBest
                ),
                fingerprintSig = w.fingerprint.signature
            )
            assignedIndices.add(wIdx)
        }

        val remainingAfterFirst = wearables.indices
            .filter { it !in assignedIndices }
            .map { wearables[it] }

        if (remainingAfterFirst.isEmpty() || config.maxWearablesPerCluster < 2) {
            return remainingAfterFirst
        }

        // Second pass (slot 2): only allow attaching a 2nd wearable if anchor has < maxWearablesPerCluster,
        // it is a distinct wearable fingerprint from the 1st wearable, NOT ambiguous across multiple anchors,
        // and has high affinity (>= max(attachThreshold + 0.15, 0.80)).
        val secondSlotThreshold = max(config.attachThreshold + 0.15, 0.80)
        val eligibleSecondAnchors = builders.withIndex().filter { (_, b) ->
            b.attachments.count { it.deviceClass == DeviceClass.WEARABLE } < config.maxWearablesPerCluster
        }
        if (eligibleSecondAnchors.isEmpty()) return remainingAfterFirst

        val secondScores = Array(remainingAfterFirst.size) { r ->
            val w = remainingAfterFirst[r]
            DoubleArray(eligibleSecondAnchors.size) { col ->
                val builder = eligibleSecondAnchors[col].value
                val existingWearableIds = builder.attachments
                    .filter { it.deviceClass == DeviceClass.WEARABLE }
                    .map { it.trackId }
                    .toSet()
                val sameSignaturePresent = builder.attachedTrackFingerprints.any {
                    it.first in existingWearableIds && it.second == w.fingerprint.signature
                }
                if (sameSignaturePresent) {
                    0.0
                } else {
                    val aff = computeAffinity(w, builder.anchor)
                    // Check across all anchors for ambiguity: inside a group, a leftover watch is ambiguous and becomes a 5th person
                    val allAffinities = DoubleArray(builders.size) { idx -> computeAffinity(w, builders[idx].anchor) }
                    val bestIdx = eligibleSecondAnchors[col].index
                    val (isAmb, _) = checkAmbiguity(allAffinities, bestIdx, config.ambiguityMargin)
                    if (isAmb) 0.0 else aff
                }
            }
        }

        val secondMatches = AssignmentSolver.maximizeAssignment(secondScores, secondSlotThreshold)
        val assignedSecond = mutableSetOf<Int>()
        for ((rIdx, colIdx) in secondMatches) {
            val w = remainingAfterFirst[rIdx]
            val builder = eligibleSecondAnchors[colIdx].value
            builder.addAttachment(
                ClusterAttachment(
                    trackId = w.id,
                    deviceClass = DeviceClass.WEARABLE,
                    affinity = secondScores[rIdx][colIdx],
                    isAmbiguous = false,
                    secondBestAffinity = null
                ),
                fingerprintSig = w.fingerprint.signature
            )
            assignedSecond.add(rIdx)
        }

        return remainingAfterFirst.indices
            .filter { it !in assignedSecond }
            .map { remainingAfterFirst[it] }
    }

    private fun attachAudioSets(
        audioSets: List<LogicalAudioSet>,
        builders: List<MutableClusterBuilder>,
        config: ClusterConfig
    ): List<LogicalAudioSet> {
        if (audioSets.isEmpty() || config.maxAudioPerCluster <= 0) return audioSets

        val slots = mutableListOf<AnchorSlot>()
        builders.forEachIndexed { idx, builder ->
            repeat(config.maxAudioPerCluster) { slot ->
                slots.add(AnchorSlot(idx, builder.anchor, slot))
            }
        }
        val scores = Array(audioSets.size) { r ->
            DoubleArray(slots.size) { c ->
                computeAffinity(audioSets[r].representative, slots[c].anchor)
            }
        }
        val matches = AssignmentSolver.maximizeAssignment(scores, config.attachThreshold)
        val assigned = mutableSetOf<Int>()

        for ((aIdx, slotIdx) in matches) {
            val audioSet = audioSets[aIdx]
            val clusterIdx = slots[slotIdx].clusterIndex
            val perAnchorAffinities = DoubleArray(builders.size) { idx ->
                computeAffinity(audioSet.representative, builders[idx].anchor)
            }
            val (isAmb, secondBest) = checkAmbiguity(perAnchorAffinities, clusterIdx, config.ambiguityMargin)
            for (trk in audioSet.tracks) {
                builders[clusterIdx].addAttachment(
                    ClusterAttachment(
                        trackId = trk.id,
                        deviceClass = DeviceClass.AUDIO,
                        affinity = perAnchorAffinities[clusterIdx],
                        isAmbiguous = isAmb,
                        secondBestAffinity = secondBest
                    )
                )
            }
            assigned.add(aIdx)
        }

        return audioSets.indices.filter { it !in assigned }.map { audioSets[it] }
    }

    private fun attachLaptops(
        laptops: List<Track>,
        builders: List<MutableClusterBuilder>,
        config: ClusterConfig
    ): List<Track> {
        if (laptops.isEmpty()) return laptops

        // Up to 1 high-confidence laptop, or up to 2 if laptop confidence is low
        val maxSlots = max(config.maxLaptopsHighConfPerCluster, config.maxLaptopsLowConfPerCluster)
        val slots = mutableListOf<AnchorSlot>()
        builders.forEachIndexed { idx, builder ->
            repeat(maxSlots) { slot ->
                slots.add(AnchorSlot(idx, builder.anchor, slot))
            }
        }
        val scores = Array(laptops.size) { r ->
            val laptop = laptops[r]
            DoubleArray(slots.size) { c ->
                val slot = slots[c]
                if (slot.slotIndex >= config.maxLaptopsHighConfPerCluster &&
                    laptop.classification.confidence >= config.laptopHighConfThreshold
                ) {
                    0.0
                } else {
                    computeAffinity(laptop, slot.anchor) - (slot.slotIndex * 0.05)
                }
            }
        }
        val matches = AssignmentSolver.maximizeAssignment(scores, config.attachThreshold)
        val assigned = mutableSetOf<Int>()
        for ((lIdx, slotIdx) in matches) {
            val laptop = laptops[lIdx]
            val clusterIdx = slots[slotIdx].clusterIndex
            val builder = builders[clusterIdx]
            val currentLaptops = builder.attachments.filter { it.deviceClass == DeviceClass.LAPTOP_TABLET }
            val allowed = if (laptop.classification.confidence < config.laptopHighConfThreshold) {
                config.maxLaptopsLowConfPerCluster
            } else {
                config.maxLaptopsHighConfPerCluster
            }
            if (currentLaptops.size >= allowed) continue

            val perAnchor = DoubleArray(builders.size) { idx ->
                computeAffinity(laptop, builders[idx].anchor)
            }
            val (isAmb, secondBest) = checkAmbiguity(perAnchor, clusterIdx, config.ambiguityMargin)
            builder.addAttachment(
                ClusterAttachment(
                    trackId = laptop.id,
                    deviceClass = DeviceClass.LAPTOP_TABLET,
                    affinity = perAnchor[clusterIdx],
                    isAmbiguous = isAmb,
                    secondBestAffinity = secondBest
                )
            )
            assigned.add(lIdx)
        }
        return laptops.indices.filter { it !in assigned }.map { laptops[it] }
    }

    private fun attachUnknowns(
        unknowns: List<Track>,
        builders: List<MutableClusterBuilder>,
        config: ClusterConfig
    ): List<Track> {
        if (unknowns.isEmpty() || builders.isEmpty()) return unknowns
        val veryHighThreshold = max(config.attachThreshold + 0.20, 0.80)
        val scores = Array(unknowns.size) { r ->
            val u = unknowns[r]
            val rawAff = DoubleArray(builders.size) { c -> computeAffinity(u, builders[c].anchor) }
            DoubleArray(builders.size) { c ->
                val (isAmb, _) = checkAmbiguity(rawAff, c, config.ambiguityMargin)
                val hasCapacity = builders[c].attachments.count { it.deviceClass == DeviceClass.UNKNOWN } < 1
                if (!hasCapacity || isAmb || rawAff[c] < veryHighThreshold) 0.0 else rawAff[c]
            }
        }
        val matches = AssignmentSolver.maximizeAssignment(scores, veryHighThreshold)
        val assigned = mutableSetOf<Int>()
        for ((uIdx, cIdx) in matches) {
            val u = unknowns[uIdx]
            builders[cIdx].addAttachment(
                ClusterAttachment(
                    trackId = u.id,
                    deviceClass = DeviceClass.UNKNOWN,
                    affinity = scores[uIdx][cIdx],
                    isAmbiguous = false,
                    secondBestAffinity = null
                )
            )
            assigned.add(uIdx)
        }
        return unknowns.indices.filter { it !in assigned }.map { unknowns[it] }
    }

    /**
     * Merges left and right earbud advertisements sharing the same fingerprint family
     * and similar RSSI (within 6 dB) into a single logical audio set.
     */
    private fun mergeEarbudPairs(audioTracks: List<Track>): List<LogicalAudioSet> {
        if (audioTracks.size <= 1) {
            return audioTracks.mapIndexed { idx, t -> LogicalAudioSet("aud_$idx", listOf(t), t) }
        }
        val used = BooleanArray(audioTracks.size)
        val sets = mutableListOf<LogicalAudioSet>()
        var seq = 0

        for (i in audioTracks.indices) {
            if (used[i]) continue
            used[i] = true
            val first = audioTracks[i]
            var partnerIdx: Int? = null
            var bestRssiDiff = Double.POSITIVE_INFINITY

            for (j in i + 1 until audioTracks.size) {
                if (used[j]) continue
                val second = audioTracks[j]
                if (sameFingerprintFamily(first, second)) {
                    val rssiDiff = abs(first.adjustedRssi - second.adjustedRssi)
                    if (rssiDiff <= 6.0 && rssiDiff < bestRssiDiff) {
                        bestRssiDiff = rssiDiff
                        partnerIdx = j
                    }
                }
            }

            if (partnerIdx != null) {
                used[partnerIdx] = true
                val partner = audioTracks[partnerIdx]
                val rep = if (first.sightingCount >= partner.sightingCount) first else partner
                sets.add(LogicalAudioSet("aud_${seq++}", listOf(first, partner), rep))
            } else {
                sets.add(LogicalAudioSet("aud_${seq++}", listOf(first), first))
            }
        }
        return sets
    }

    private fun sameFingerprintFamily(a: Track, b: Track): Boolean {
        if (a.fingerprint.signature == b.fingerprint.signature) return true
        val sharedMfg = a.fingerprint.manufacturerIds.intersect(b.fingerprint.manufacturerIds)
        if (sharedMfg.isNotEmpty() && a.fingerprint.serviceUuids == b.fingerprint.serviceUuids) return true
        if (a.fingerprint.namePattern != null && a.fingerprint.namePattern == b.fingerprint.namePattern) return true
        return false
    }

    internal fun computeAffinity(secondary: Track, anchor: Track): Double {
        val samplesSec = secondary.rssiHistory.map { it.timestampMs to it.filteredRssi }
        val samplesAnc = anchor.rssiHistory.map { it.timestampMs to it.filteredRssi }
        val pearson = AssignmentSolver.pearsonOnOneSecondGrid(
            samplesA = samplesSec,
            samplesB = samplesAnc,
            minSamples = 10,
            minSpanMs = 30_000L
        )

        val rssiSim = max(0.0, 1.0 - abs(secondary.adjustedRssi - anchor.adjustedRssi) / 15.0)
        val timingDiffMs = abs(secondary.firstSeenMs - anchor.firstSeenMs) +
            abs(secondary.lastSeenMs - anchor.lastSeenMs)
        val timingSim = max(0.0, 1.0 - timingDiffMs.toDouble() / 60_000.0)

        val classPrior = when (secondary.classification.deviceClass) {
            DeviceClass.WEARABLE -> 0.95
            DeviceClass.AUDIO -> 0.95
            DeviceClass.LAPTOP_TABLET -> 0.72
            DeviceClass.UNKNOWN -> 0.55
            else -> 0.40
        }

        return if (pearson != null) {
            val corrScore = pearson.coerceIn(0.0, 1.0)
            (0.45 * corrScore + 0.25 * rssiSim + 0.15 * timingSim + 0.15 * classPrior).coerceIn(0.0, 1.0)
        } else {
            // Short observation (< 30s): rely conservatively on RSSI proximity, timing & prior
            (0.45 * rssiSim + 0.30 * timingSim + 0.25 * classPrior).coerceIn(0.0, 1.0)
        }
    }

    private fun checkAmbiguity(
        affinities: DoubleArray,
        chosenIndex: Int,
        margin: Double
    ): Pair<Boolean, Double?> {
        if (affinities.size <= 1) return false to null
        val chosen = affinities[chosenIndex]
        val secondBest = affinities
            .filterIndexed { idx, _ -> idx != chosenIndex }
            .maxOrNull() ?: return false to null
        val ambiguous = (chosen - secondBest) < margin && secondBest > 0.0
        return ambiguous to secondBest
    }

    private fun detectGroups(
        clusters: List<PersonCluster>,
        tracksById: Map<String, Track>,
        nowMs: Long,
        config: ClusterConfig
    ): Pair<List<PersonCluster>, List<DetectedGroup>> {
        if (clusters.size < 2) return clusters to emptyList()

        // Consider anchor-based clusters for group correlation
        val n = clusters.size
        val adj = Array(n) { mutableListOf<Pair<Int, Double>>() }

        for (i in 0 until n) {
            val trkA = tracksById[clusters[i].anchorTrackId] ?: continue
            for (j in i + 1 until n) {
                val trkB = tracksById[clusters[j].anchorTrackId] ?: continue
                if (abs(trkA.firstSeenMs - trkB.firstSeenMs) > config.groupArrivalWindowMs) continue
                // Must be co-present recently
                if (abs(trkA.lastSeenMs - trkB.lastSeenMs) > 20_000L && nowMs - min(trkA.lastSeenMs, trkB.lastSeenMs) > 20_000L) {
                    continue
                }
                val corr = AssignmentSolver.pearsonOnOneSecondGrid(
                    samplesA = trkA.rssiHistory.map { it.timestampMs to it.filteredRssi },
                    samplesB = trkB.rssiHistory.map { it.timestampMs to it.filteredRssi },
                    minSamples = 10,
                    minSpanMs = 30_000L
                )
                if (corr != null && corr > config.groupCorrelationThreshold) {
                    adj[i].add(j to corr)
                    adj[j].add(i to corr)
                }
            }
        }

        val visited = BooleanArray(n)
        val clusterGroupMap = mutableMapOf<Int, String>()
        val groups = mutableListOf<DetectedGroup>()
        var groupSeq = 1

        for (i in 0 until n) {
            if (visited[i] || adj[i].isEmpty()) continue
            val component = mutableListOf<Int>()
            val queue = ArrayDeque<Int>()
            queue.add(i)
            visited[i] = true
            val edgeCorrs = mutableListOf<Double>()

            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                component.add(cur)
                for ((nxt, corr) in adj[cur]) {
                    if (cur < nxt) edgeCorrs.add(corr)
                    if (!visited[nxt]) {
                        visited[nxt] = true
                        queue.add(nxt)
                    }
                }
            }

            if (component.size >= 2) {
                val groupId = "grp_${groupSeq++}"
                component.forEach { clusterGroupMap[it] = groupId }
                groups.add(
                    DetectedGroup(
                        id = groupId,
                        clusterIds = component.map { clusters[it].id },
                        size = component.size,
                        averagePairwiseCorrelation = if (edgeCorrs.isEmpty()) 0.0 else edgeCorrs.average()
                    )
                )
            }
        }

        val updatedClusters = clusters.mapIndexed { idx, c ->
            c.copy(groupId = clusterGroupMap[idx])
        }
        return updatedClusters to groups
    }

    private fun anchorExistenceProbability(anchor: Track, config: ClusterConfig): Double {
        if (TrackFlag.LOW_IDENTITY in anchor.flags) {
            return config.lowIdentityExistenceProb
        }
        return when (anchor.classification.deviceClass) {
            DeviceClass.PHONE -> config.phoneExistenceProb
            DeviceClass.LAPTOP_TABLET -> config.laptopExistenceProb
            DeviceClass.WEARABLE -> config.wearableExistenceProb
            DeviceClass.AUDIO -> config.audioExistenceProb
            else -> config.unknownExistenceProb
        }
    }

    private fun existenceProbForNonAnchor(track: Track, config: ClusterConfig): Double {
        if (TrackFlag.LOW_IDENTITY in track.flags) {
            return config.lowIdentityExistenceProb
        }
        return when (track.classification.deviceClass) {
            DeviceClass.PHONE -> config.phoneExistenceProb
            DeviceClass.WEARABLE -> config.wearableExistenceProb
            DeviceClass.AUDIO -> config.audioExistenceProb
            DeviceClass.LAPTOP_TABLET -> config.laptopExistenceProb
            DeviceClass.UNKNOWN -> config.unknownExistenceProb
            else -> config.unknownExistenceProb
        }
    }

    private fun standaloneCandidate(
        id: String,
        track: Track,
        config: ClusterConfig
    ): PersonCluster = PersonCluster(
        id = id,
        anchorTrackId = track.id,
        anchorClass = track.classification.deviceClass,
        memberTrackIds = listOf(track.id),
        attachments = emptyList(),
        existenceProbability = existenceProbForNonAnchor(track, config),
        hasAmbiguousAttachment = false
    )

    private class MutableClusterBuilder(
        val id: String,
        val anchor: Track,
        val existenceProbability: Double
    ) {
        val memberIds = mutableListOf(anchor.id)
        val attachments = mutableListOf<ClusterAttachment>()
        val mergedHotspots = mutableListOf<String>()
        val attachedTrackFingerprints = mutableListOf<Pair<String, String>>()

        fun addAttachment(attachment: ClusterAttachment, fingerprintSig: String = "") {
            attachments.add(attachment)
            memberIds.add(attachment.trackId)
            attachedTrackFingerprints.add(attachment.trackId to fingerprintSig)
        }

        fun build(): PersonCluster = PersonCluster(
            id = id,
            anchorTrackId = anchor.id,
            anchorClass = anchor.classification.deviceClass,
            memberTrackIds = memberIds.toList(),
            attachments = attachments.toList(),
            existenceProbability = existenceProbability,
            hasAmbiguousAttachment = attachments.any { it.isAmbiguous },
            mergedHotspotTrackIds = mergedHotspots.toList()
        )
    }
}
