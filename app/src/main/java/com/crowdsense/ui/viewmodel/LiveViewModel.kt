package com.crowdsense.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowdsense.data.repository.CrowdRepository
import com.crowdsense.data.repository.RadioStatus
import com.crowdsense.domain.model.CrowdEstimate
import com.crowdsense.domain.model.GroupContribution
import com.crowdsense.domain.model.GroupModeStatus
import com.crowdsense.domain.model.ScanSettings
import com.crowdsense.domain.model.VenueProfile
import com.crowdsense.service.CrowdScanService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class LiveUiState(
    val isScanning: Boolean = false,
    val estimate: CrowdEstimate? = null,
    val chartHistory: List<CrowdEstimate> = emptyList(),
    val radioStatus: RadioStatus = RadioStatus(),
    val settings: ScanSettings = ScanSettings(),
    val activeVenue: VenueProfile = VenueProfile(id = "default", name = "Default Venue"),
    val groupContribution: GroupContribution? = null,
    val groupModeStatus: GroupModeStatus = GroupModeStatus(enabled = false),
    val feedbackMessage: String? = null
)

@HiltViewModel
class LiveViewModel @Inject constructor(
    private val repository: CrowdRepository
) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)

    private val baseFlow = combine(
        repository.isScanning,
        repository.pipelineResult,
        repository.chartHistory,
        repository.radioStatus,
        repository.settings
    ) { scanning, pipelineResult, chart, radio, settings ->
        Triple(scanning to pipelineResult.estimate, chart to radio, settings)
    }

    private val extrasFlow = combine(
        repository.venueProfiles,
        repository.groupContribution,
        repository.groupModeStatus,
        feedback
    ) { venues, groupContrib, groupStatus, msg ->
        Quad(venues, groupContrib, groupStatus, msg)
    }

    val uiState: StateFlow<LiveUiState> = combine(baseFlow, extrasFlow) { base, extras ->
        val (scanPair, chartRadio, settings) = base
        val (scanning, estimate) = scanPair
        val (chart, radio) = chartRadio
        val activeVenue = extras.first.firstOrNull { it.id == settings.activeVenueId }
            ?: extras.first.first()

        LiveUiState(
            isScanning = scanning,
            estimate = estimate,
            chartHistory = chart,
            radioStatus = radio,
            settings = settings,
            activeVenue = activeVenue,
            groupContribution = extras.second,
            groupModeStatus = extras.third,
            feedbackMessage = extras.fourth
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveUiState())

    fun toggleScanning(context: Context) {
        if (uiState.value.settings.demoModeEnabled) {
            if (uiState.value.isScanning) {
                repository.stopScanning()
            } else {
                repository.startDemoSimulation()
            }
            return
        }
        if (uiState.value.isScanning) {
            CrowdScanService.stop(context)
        } else {
            CrowdScanService.start(context)
        }
    }

    fun submitActualCountCorrection(trueCount: Int) {
        if (trueCount < 0) return
        viewModelScope.launch {
            if (trueCount == 0) {
                val count = repository.recordEmptyRoomBaseline(uiState.value.settings.activeVenueId)
                feedback.value = "Recorded $count baseline fingerprints for empty room"
            } else {
                val updatedCov = repository.submitActualCountCorrection(trueCount)
                feedback.value = String.format(
                    Locale.US,
                    "Updated venue coverage to %.0f%% from actual count (%d)",
                    updatedCov * 100.0,
                    trueCount
                )
            }
        }
    }

    fun setManualOverride(overrideCount: Int?) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(manualHeadcountOverride = overrideCount) }
        }
    }

    fun refreshRadioStatus() {
        repository.refreshRadioStatus()
    }

    fun clearFeedback() {
        feedback.value = null
    }

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )
}
