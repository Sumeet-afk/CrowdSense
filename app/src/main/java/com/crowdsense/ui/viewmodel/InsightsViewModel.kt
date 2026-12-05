package com.crowdsense.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowdsense.data.repository.CrowdRepository
import com.crowdsense.domain.model.DetectedGroup
import com.crowdsense.domain.model.LinkDecision
import com.crowdsense.domain.model.PersonCluster
import com.crowdsense.domain.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class InsightsUiState(
    val isScanning: Boolean = false,
    val nowMs: Long = System.currentTimeMillis(),
    val activeTracks: List<Track> = emptyList(),
    val allTracks: List<Track> = emptyList(),
    val tracksById: Map<String, Track> = emptyMap(),
    val clusters: List<PersonCluster> = emptyList(),
    val groupsById: Map<String, DetectedGroup> = emptyMap(),
    val linkDecisions: List<LinkDecision> = emptyList(),
    val showGroupBreakdown: Boolean = true
)

@HiltViewModel
class InsightsViewModel @Inject constructor(
    repository: CrowdRepository
) : ViewModel() {

    val uiState: StateFlow<InsightsUiState> = combine(
        repository.isScanning,
        repository.pipelineResult,
        repository.settings
    ) { scanning, result, settings ->
        val sortedAll = result.allTracks.sortedWith(
            compareByDescending<Track> { it.clusterId != null }
                .thenByDescending { it.adjustedRssi }
        )
        InsightsUiState(
            isScanning = scanning,
            nowMs = result.estimate.timestampMs,
            activeTracks = result.activeTracks.sortedByDescending { it.adjustedRssi },
            allTracks = sortedAll,
            tracksById = result.allTracks.associateBy { it.id },
            clusters = result.clusterOutput.clusters,
            groupsById = result.clusterOutput.groups.associateBy { it.id },
            linkDecisions = result.recentLinkDecisions.asReversed(),
            showGroupBreakdown = settings.showGroupBreakdown
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())
}
