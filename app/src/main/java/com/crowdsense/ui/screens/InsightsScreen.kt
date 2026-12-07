package com.crowdsense.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.LinkDecision
import com.crowdsense.domain.model.PersonCluster
import com.crowdsense.domain.model.Track
import com.crowdsense.ui.components.ProximityMapCard
import com.crowdsense.ui.viewmodel.InsightsViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ProximityMapCard(
                clusters = state.clusters,
                tracksById = state.tracksById
            )
        }

        item {
            Text(
                text = "Person Clusters (${state.clusters.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (state.clusters.isEmpty()) {
            item {
                val msg = if (state.isScanning) {
                    "Listening for nearby devices. Keep scanning for at least 8 seconds so passers-by are filtered out and person clusters appear here."
                } else {
                    "Go to the Live tab and tap Start Scan. After a few seconds, detected people and their attached devices (watch, earbuds, laptop) will appear here."
                }
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(state.clusters, key = { _, c -> c.id }) { idx, cluster ->
                val groupSize = cluster.groupId?.let { state.groupsById[it]?.size }
                PersonClusterCard(
                    index = idx + 1,
                    cluster = cluster,
                    tracksById = state.tracksById,
                    groupSize = if (state.showGroupBreakdown) groupSize else null
                )
            }
        }

        item {
            Text(
                text = "Observed Tracks (${state.allTracks.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (state.allTracks.isEmpty()) {
            item {
                val msg = if (state.isScanning) {
                    "Waiting for nearby Bluetooth or Wi-Fi advertisements. Make sure Bluetooth and Location are enabled on this phone."
                } else {
                    "Tap Start Scan on the Live tab to inspect individual signal tracks, RSSI smoothing, device classifications, and filter flags."
                }
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(state.allTracks, key = { _, t -> t.id }) { _, track ->
                TrackDebugCard(track = track)
            }
        }

        item {
            Text(
                text = "Recent MAC-Rotation Link Decisions (${state.linkDecisions.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (state.linkDecisions.isEmpty()) {
            item {
                Text(
                    text = "While scanning is active, any Bluetooth MAC-rotation handoff attempts (accepted or rejected) will be logged here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(state.linkDecisions) { _, decision ->
                LinkDecisionCard(decision = decision)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonClusterCard(
    index: Int,
    cluster: PersonCluster,
    tracksById: Map<String, Track>,
    groupSize: Int?
) {
    val deviceSummary = cluster.memberTrackIds.mapNotNull { id ->
        val cls = tracksById[id]?.classification?.deviceClass
        when (cls) {
            DeviceClass.PHONE -> "phone"
            DeviceClass.WEARABLE -> "watch"
            DeviceClass.AUDIO -> "earbuds"
            DeviceClass.LAPTOP_TABLET -> "laptop"
            DeviceClass.TRACKER -> "tracker"
            DeviceClass.UNKNOWN -> "unknown"
            else -> null
        }
    }.distinct().ifEmpty { listOf(cluster.anchorClass.displayName.lowercase(Locale.US)) }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Person $index: ${deviceSummary.joinToString(" + ")}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = String.format(Locale.US, "p=%.2f", cluster.existenceProbability),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (groupSize != null && groupSize >= 2) {
                    SuggestionChip(onClick = {}, label = { Text("Group of $groupSize") })
                }
                if (cluster.hasAmbiguousAttachment) {
                    SuggestionChip(onClick = {}, label = { Text("AMBIGUOUS") })
                }
                if (cluster.isHotspotOnlyCandidate) {
                    SuggestionChip(onClick = {}, label = { Text("Hotspot candidate") })
                }
                cluster.attachments.forEach { att ->
                    val label = "${att.deviceClass.displayName} (${String.format(Locale.US, "%.2f", att.affinity)})" +
                        if (att.isAmbiguous) " *" else ""
                    SuggestionChip(onClick = {}, label = { Text(label) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackDebugCard(track: Track) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${track.id} • ${track.classification.deviceClass.displayName} (${(track.classification.confidence * 100).toInt()}%)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = String.format(Locale.US, "%.1f dBm", track.adjustedRssi),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "Source: ${track.source.name} • Dwell: ${track.dwellTimeMs / 1000}s • " +
                    "Sightings: ${track.sightingCount} • Cluster: ${track.clusterId ?: "—"} • FP: ${track.fingerprint.signature.take(8)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (track.flags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    track.flags.forEach { flag ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Text(
                                text = flag.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkDecisionCard(decision: LinkDecision) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${decision.fromTrackId} ← ${decision.toTrackId}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (decision.accepted) "LINKED" else "REJECTED",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (decision.accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            Text(
                text = decision.reason,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = String.format(
                    Locale.US,
                    "Hashes: %s… → %s… • FP sim: %.2f • ΔRSSI: %.1f dB",
                    decision.oldAddressHashPrefix,
                    decision.newAddressHashPrefix,
                    decision.fingerprintSimilarity,
                    decision.rssiDeltaDb
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
