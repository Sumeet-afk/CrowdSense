package com.crowdsense.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowdsense.data.repository.CrowdRepository
import com.crowdsense.domain.model.CalibrationFitResult
import com.crowdsense.domain.model.CalibrationSample
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.GroupModeStatus
import com.crowdsense.domain.model.HistoryRetention
import com.crowdsense.domain.model.RangePreset
import com.crowdsense.domain.model.ScanSettings
import com.crowdsense.domain.model.DaySchedule
import com.crowdsense.domain.model.ScanSchedule
import java.time.DayOfWeek
import java.time.LocalTime
import com.crowdsense.domain.model.ThemeMode
import com.crowdsense.domain.model.VenueProfile
import com.crowdsense.domain.model.VenueTemplate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class SettingsUiState(
    val settings: ScanSettings = ScanSettings(),
    val venues: List<VenueProfile> = listOf(VenueProfile(id = "default", name = "Default Venue")),
    val activeVenue: VenueProfile = VenueProfile(id = "default", name = "Default Venue"),
    val groupModeStatus: GroupModeStatus = GroupModeStatus(enabled = false),
    val calibrationSamples: List<CalibrationSample> = emptyList(),
    val calibrationFitResult: CalibrationFitResult? = null,
    val statusMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: CrowdRepository
) : ViewModel() {

    private val calibrationSamples = MutableStateFlow<List<CalibrationSample>>(emptyList())
    private val calibrationFitResult = MutableStateFlow<CalibrationFitResult?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val baseFlow = combine(
        repository.settings,
        repository.venueProfiles,
        repository.groupModeStatus
    ) { settings, venues, groupStatus ->
        Triple(settings, venues, groupStatus)
    }

    private val calibrationFlow = combine(
        calibrationSamples,
        calibrationFitResult,
        statusMessage
    ) { samples, fit, msg ->
        Triple(samples, fit, msg)
    }

    val uiState: StateFlow<SettingsUiState> = combine(baseFlow, calibrationFlow) { base, cal ->
        val (settings, venues, groupStatus) = base
        val activeVenue = venues.firstOrNull { it.id == settings.activeVenueId } ?: venues.first()
        SettingsUiState(
            settings = settings,
            venues = venues,
            activeVenue = activeVenue,
            groupModeStatus = groupStatus,
            calibrationSamples = cal.first,
            calibrationFitResult = cal.second,
            statusMessage = cal.third
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun updateScanWindowSeconds(seconds: Int) = update {
        it.copy(scanWindowSeconds = seconds.coerceIn(30, 300))
    }

    fun updateDwellSeconds(seconds: Int) = update {
        it.copy(dwellSeconds = seconds.coerceIn(0, 60))
    }

    fun updateMinSightings(count: Int) = update {
        it.copy(minSightings = count.coerceIn(1, 20))
    }

    fun updateRangePreset(preset: RangePreset) = update {
        it.copy(rangePreset = preset)
    }

    fun applyVenueTemplate(template: VenueTemplate) {
        update {
            it.copy(
                scanWindowSeconds = template.scanWindowSeconds,
                dwellSeconds = template.dwellSeconds,
                rangePreset = template.rangePreset
            )
        }
        statusMessage.value = "Applied ${template.label} template " +
            "(${template.scanWindowSeconds}s window, ${template.dwellSeconds}s dwell, ${template.rangePreset.label})"
    }

    fun updateCustomRssi(thresholdDbm: Int) = update {
        it.copy(rangePreset = RangePreset.CUSTOM, customRssiThresholdDbm = thresholdDbm.coerceIn(-100, -40))
    }

    fun toggleBle(enabled: Boolean) = update { it.copy(enableBle = enabled) }
    fun toggleClassicBt(enabled: Boolean) = update { it.copy(enableClassicBt = enabled) }
    fun toggleWifi(enabled: Boolean) = update { it.copy(enableWifi = enabled) }
    fun toggleIncludeTrackers(include: Boolean) = update { it.copy(includeTrackers = include) }
    fun toggleExcludeStatic(exclude: Boolean) = update { it.copy(excludeStatic = exclude) }
    fun toggleShowGroupBreakdown(show: Boolean) = update { it.copy(showGroupBreakdown = show) }
    fun toggleGroupMode(enabled: Boolean) = update { it.copy(groupModeEnabled = enabled) }
    fun toggleLearningMode(enabled: Boolean) = update { it.copy(learningModeEnabled = enabled) }
    fun toggleDemoMode(enabled: Boolean) = update { it.copy(demoModeEnabled = enabled) }

    fun updateAttachThreshold(threshold: Double) = update {
        it.copy(attachThreshold = threshold.coerceIn(0.3, 0.95))
    }

    fun updateClassExistenceProb(deviceClass: DeviceClass, prob: Double) = update { current ->
        val updated = current.classExistenceProbs.toMutableMap()
        updated[deviceClass] = prob.coerceIn(0.1, 1.0)
        current.copy(classExistenceProbs = updated)
    }

    fun setManualOverride(count: Int?) = update {
        it.copy(manualHeadcountOverride = count?.coerceAtLeast(0))
    }

    fun updateThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    fun updateHistoryRetention(retention: HistoryRetention) = update {
        it.copy(historyRetention = retention)
    }

    fun setAutoExportDaily(enabled: Boolean) = update { it.copy(autoExportDailyReport = enabled) }
    fun setReportFolder(uri: String?) = update { it.copy(reportFolderUri = uri) }

    fun markScheduleTipSeen() = update { it.copy(scheduleTipSeen = true) }

    fun setAutoStart(enabled: Boolean) = update { it.copy(scanSchedule = it.scanSchedule.copy(autoStartEnabled = enabled)) }

    fun setDayEnabled(day: DayOfWeek, enabled: Boolean) = update {
        it.copy(scanSchedule = it.scanSchedule.copy(days = it.scanSchedule.days + (day to (it.scanSchedule.days[day] ?: DaySchedule()).copy(enabled = enabled))))
    }

    fun setDayTime(day: DayOfWeek, start: Boolean, time: LocalTime) = update {
        val current = it.scanSchedule.days[day] ?: DaySchedule()
        val changed = if (start) current.copy(startTime = time) else current.copy(stopTime = time)
        if (!changed.isValid()) {
            statusMessage.value = "Stop time must be after start time"
            it
        } else it.copy(scanSchedule = it.scanSchedule.copy(days = it.scanSchedule.days + (day to changed)))
    }

    fun copyMondayToAllDays() = update {
        val monday = it.scanSchedule.days[DayOfWeek.MONDAY] ?: DaySchedule()
        it.copy(scanSchedule = it.scanSchedule.copy(days = DayOfWeek.entries.associateWith { monday }))
    }

    fun replayWalkthrough() {
        viewModelScope.launch {
            repository.setWalkthroughCompleted(false)
        }
    }

    fun selectVenue(venueId: String) = update {
        calibrationSamples.value = emptyList()
        calibrationFitResult.value = null
        it.copy(activeVenueId = venueId)
    }

    fun createVenue(name: String) {
        viewModelScope.launch {
            val venue = repository.createVenueProfile(name)
            calibrationSamples.value = emptyList()
            calibrationFitResult.value = null
            statusMessage.value = "Created venue \"${venue.name}\""
        }
    }

    fun recordEmptyRoomBaseline() {
        viewModelScope.launch {
            val count = repository.recordEmptyRoomBaseline(uiState.value.activeVenue.id)
            statusMessage.value = "Recorded $count baseline device fingerprints (no addresses stored)"
        }
    }

    fun clearBaseline() {
        viewModelScope.launch {
            repository.clearVenueBaseline(uiState.value.activeVenue.id)
            statusMessage.value = "Cleared baseline fingerprints for ${uiState.value.activeVenue.name}"
        }
    }

    fun addCalibrationSample(trueCount: Int) {
        if (trueCount <= 0) {
            statusMessage.value = "Enter a true headcount greater than 0"
            return
        }
        val detected = repository.pipelineResult.value.estimate.detectedPeople
        val sample = CalibrationSample(
            timestampMs = System.currentTimeMillis(),
            detectedPeople = detected,
            trueCount = trueCount
        )
        calibrationSamples.value = (calibrationSamples.value + sample).takeLast(10)
        statusMessage.value = String.format(
            Locale.US,
            "Added sample %d: true=%d, detected=%.2f",
            calibrationSamples.value.size,
            trueCount,
            detected
        )
    }

    fun clearCalibrationSamples() {
        calibrationSamples.value = emptyList()
        calibrationFitResult.value = null
    }

    fun runCalibrationFit() {
        val samples = calibrationSamples.value
        if (samples.size < 3) {
            statusMessage.value = "Collect at least 3 samples (3 to 10 recommended)"
            return
        }
        viewModelScope.launch {
            val fit = repository.applyCalibrationFit(uiState.value.activeVenue.id, samples)
            calibrationFitResult.value = fit
            statusMessage.value = String.format(
                Locale.US,
                "Calibrated coverage: %.0f%% (MAE %.1f → %.1f)",
                fit.fittedCoverage * 100.0,
                fit.beforeMae,
                fit.afterMae
            )
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    private fun update(transform: (ScanSettings) -> ScanSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
        }
    }
}
