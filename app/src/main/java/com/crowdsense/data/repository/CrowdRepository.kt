package com.crowdsense.data.repository

import android.bluetooth.BluetoothManager
import android.content.Context
import android.location.LocationManager
import android.net.wifi.WifiManager
import androidx.core.location.LocationManagerCompat
import com.crowdsense.data.group.GroupModeManager
import com.crowdsense.data.hash.AddressHasher
import com.crowdsense.data.local.HistoryDao
import com.crowdsense.data.local.HistorySnapshotEntity
import com.crowdsense.data.local.ScanGapDao
import com.crowdsense.data.local.ScanGapEntity
import com.crowdsense.data.local.PreferencesStorage
import com.crowdsense.data.local.VenueProfileDao
import com.crowdsense.data.local.VenueProfileEntity
import com.crowdsense.data.scanner.BleScanner
import com.crowdsense.data.scanner.ClassicBluetoothScanner
import com.crowdsense.data.scanner.DemoSimulator
import com.crowdsense.data.scanner.WifiScanner
import com.crowdsense.service.ScanScheduler
import com.crowdsense.domain.model.CalibrationFitResult
import com.crowdsense.domain.model.CalibrationSample
import com.crowdsense.domain.model.ClusterOutput
import com.crowdsense.domain.model.ConfidenceLevel
import com.crowdsense.domain.model.CrowdEstimate
import com.crowdsense.domain.model.DensityLevel
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.GroupContribution
import com.crowdsense.domain.model.GroupModeStatus
import com.crowdsense.domain.model.PipelineBreakdown
import com.crowdsense.domain.model.PipelineResult
import com.crowdsense.domain.model.ScanSettings
import com.crowdsense.domain.model.VenueProfile
import com.crowdsense.domain.pipeline.CalibrationManager
import com.crowdsense.domain.pipeline.CrowdPipeline
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class RadioStatus(
    val bluetoothEnabled: Boolean = true,
    val wifiEnabled: Boolean = true,
    val locationServicesEnabled: Boolean = true
)

@Singleton
class CrowdRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bleScanner: BleScanner,
    private val classicScanner: ClassicBluetoothScanner,
    private val wifiScanner: WifiScanner,
    private val addressHasher: AddressHasher,
    private val pipeline: CrowdPipeline,
    private val calibrationManager: CalibrationManager,
    private val historyDao: HistoryDao,
    private val scanGapDao: ScanGapDao,
    private val venueProfileDao: VenueProfileDao,
    private val preferencesStorage: PreferencesStorage,
    private val groupModeManager: GroupModeManager
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pipelineMutex = Mutex()

    val consentAccepted: Flow<Boolean> = preferencesStorage.consentAccepted
    val walkthroughCompleted: Flow<Boolean> = preferencesStorage.walkthroughCompleted
    val settings: StateFlow<ScanSettings> = preferencesStorage.settings.stateIn(
        scope = repoScope,
        started = SharingStarted.Eagerly,
        initialValue = ScanSettings()
    )

    val venueProfiles: StateFlow<List<VenueProfile>> = venueProfileDao.observeAllProfiles()
        .map { entities ->
            if (entities.isEmpty()) listOf(defaultVenueProfile())
            else entities.map { it.toDomain() }
        }
        .stateIn(repoScope, SharingStarted.Eagerly, listOf(defaultVenueProfile()))

    val historySnapshots: Flow<List<HistorySnapshotEntity>> = historyDao.observeRecentSnapshots()
    val scanGaps = scanGapDao.observeGaps()

    fun beginScanInterval(nowMs: Long = System.currentTimeMillis()) {
        repoScope.launch {
            scanGapDao.getOpenInterval()?.let { open -> scanGapDao.close(open.id, nowMs, "unexpected_stop") }
            scanGapDao.insert(ScanGapEntity(startMs = nowMs, endMs = null, reason = "active"))
        }
    }

    fun endScanInterval(nowMs: Long = System.currentTimeMillis()) {
        repoScope.launch {
            scanGapDao.getOpenInterval()?.let { scanGapDao.close(it.id, nowMs, "clean_stop") }
        }
    }
    val groupModeStatus: StateFlow<GroupModeStatus> = groupModeManager.status

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _radioStatus = MutableStateFlow(RadioStatus())
    val radioStatus: StateFlow<RadioStatus> = _radioStatus.asStateFlow()

    private val _pipelineResult = MutableStateFlow(emptyPipelineResult())
    val pipelineResult: StateFlow<PipelineResult> = _pipelineResult.asStateFlow()

    private val _chartHistory = MutableStateFlow<List<CrowdEstimate>>(emptyList())
    val chartHistory: StateFlow<List<CrowdEstimate>> = _chartHistory.asStateFlow()

    private val _groupContribution = MutableStateFlow<GroupContribution?>(null)
    val groupContribution: StateFlow<GroupContribution?> = _groupContribution.asStateFlow()

    private var scanJob: Job? = null
    private var lastSnapshotSavedMs = 0L

    init {
        repoScope.launch {
            ensureDefaultVenueExists()
            refreshRadioStatus()
            pruneExpiredHistory()
            syncIdleEstimateWithActiveVenue()
            if (preferencesStorage.settings.first().demoModeEnabled) {
                startDemoSimulation()
            }
        }
        repoScope.launch {
            while (isActive) {
                delay(24L * 60L * 60L * 1000L)
                pruneExpiredHistory()
            }
        }
    }

    suspend fun setConsentAccepted(accepted: Boolean) {
        preferencesStorage.setConsentAccepted(accepted)
    }

    suspend fun setWalkthroughCompleted(completed: Boolean) {
        preferencesStorage.setWalkthroughCompleted(completed)
    }

    suspend fun updateSettings(transform: (ScanSettings) -> ScanSettings) {
        val previous = settings.value
        preferencesStorage.updateSettings(transform)
        val updated = preferencesStorage.settings.first()
        ScanScheduler(context).reschedule()
        groupModeManager.setEnabled(updated.groupModeEnabled && _isScanning.value && !updated.demoModeEnabled)
        if (updated.historyRetention != previous.historyRetention) {
            pruneExpiredHistory()
        }
        if (updated.demoModeEnabled && !previous.demoModeEnabled) {
            stopScanning()
            startDemoSimulation()
        } else if (!updated.demoModeEnabled && previous.demoModeEnabled) {
            stopScanning()
            pipelineMutex.withLock {
                pipeline.reset()
            }
            _chartHistory.value = emptyList()
            _pipelineResult.value = emptyPipelineResult()
            syncIdleEstimateWithActiveVenue()
        } else if (!_isScanning.value) {
            syncIdleEstimateWithActiveVenue()
        }
    }

    fun startScanning() {
        if (settings.value.demoModeEnabled) {
            startDemoSimulation()
            return
        }
        if (_isScanning.value) return
        // Rotate session salt on every start so individuals can never be tracked across sessions
        addressHasher.rotateSalt()
        refreshRadioStatus()
        _isScanning.value = true

        scanJob?.cancel()
        scanJob = repoScope.launch {
            pipelineMutex.withLock {
                pipeline.reset()
            }
            lastSnapshotSavedMs = 0L
            val currentSettings = settings.value
            if (currentSettings.groupModeEnabled) {
                groupModeManager.setEnabled(true)
            }

            // Collect Stage 0 BLE sightings
            val bleJob = launch {
                bleScanner.observeSightings()
                    .catch { }
                    .collect { sighting ->
                        val s = settings.value
                        if (s.enableBle) {
                            pipelineMutex.withLock { pipeline.ingest(sighting, s) }
                        }
                    }
            }

            // Collect Stage 0 Bluetooth Classic sightings
            val classicJob = launch {
                classicScanner.observeSightings()
                    .catch { }
                    .collect { sighting ->
                        val s = settings.value
                        if (s.enableClassicBt) {
                            pipelineMutex.withLock { pipeline.ingest(sighting, s) }
                        }
                    }
            }

            // Collect Stage 0 Wi-Fi sightings
            val wifiJob = launch {
                wifiScanner.observeSightings()
                    .catch { }
                    .collect { sighting ->
                        val s = settings.value
                        if (s.enableWifi) {
                            pipelineMutex.withLock { pipeline.ingest(sighting, s) }
                        }
                    }
            }

            // Periodic 1-second pipeline evaluation + 1-minute Room snapshot persistence
            try {
                while (isActive) {
                    delay(1_000L)
                    refreshRadioStatus()
                    val nowMs = System.currentTimeMillis()
                    val s = settings.value
                    val activeVenue = getActiveVenueProfile(s.activeVenueId)

                    val result = pipelineMutex.withLock {
                        pipeline.evaluate(nowMs, s, activeVenue)
                    }
                    _pipelineResult.value = result

                    // Keep last 10 minutes of estimates for the Live chart
                    val cutoff = nowMs - 10 * 60_000L
                    _chartHistory.value = (_chartHistory.value + result.estimate)
                        .filter { it.timestampMs >= cutoff }

                    // Stage 8 optional offline Group Mode exchange
                    if (s.groupModeEnabled) {
                        val fpSet = result.activeTracks.map { it.fingerprint.signature }.toSet()
                        groupModeManager.publishLocalDigest(
                            localFingerprintHashes = fpSet,
                            localTrackCount = result.activeTracks.size,
                            localEstimatedPeople = result.estimate.rawEstimatedPeople
                        )
                        _groupContribution.value = groupModeManager.computeContribution(
                            localFingerprintHashes = fpSet,
                            localEstimatedPeople = result.estimate.rawEstimatedPeople
                        )
                    } else {
                        _groupContribution.value = null
                    }

                    // Persist 1-minute Room snapshot (aggregates only)
                    if (nowMs - lastSnapshotSavedMs >= 60_000L) {
                        lastSnapshotSavedMs = nowMs
                        val activePercent = (scanGapDao.activeDuration(nowMs - 60_000L, nowMs) / 600L).toInt().coerceIn(0, 100)
                        saveHistorySnapshot(result.estimate, activeVenue.id, activePercent)
                    }
                }
            } finally {
                bleJob.cancel()
                classicJob.cancel()
                wifiJob.cancel()
            }
        }
    }

    fun startDemoSimulation() {
        if (_isScanning.value) return
        _isScanning.value = true
        scanJob?.cancel()
        scanJob = repoScope.launch {
            pipelineMutex.withLock {
                pipeline.reset()
                val seedNow = System.currentTimeMillis()
                val seedSettings = settings.value
                // Pre-seed 10 seconds of sightings so the dwell filter passes immediately in Demo mode
                for (offsetMs in 10_000L downTo 2_000L step 2_000L) {
                    val t = seedNow - offsetMs
                    for (sighting in DemoSimulator.generateSightings(t)) {
                        pipeline.ingest(sighting, seedSettings)
                    }
                }
            }

            while (isActive) {
                val nowMs = System.currentTimeMillis()
                val s = settings.value
                val activeVenue = getActiveVenueProfile(s.activeVenueId)
                val result = pipelineMutex.withLock {
                    for (sighting in DemoSimulator.generateSightings(nowMs)) {
                        pipeline.ingest(sighting, s)
                    }
                    pipeline.evaluate(nowMs, s, activeVenue)
                }
                _pipelineResult.value = result

                val cutoff = nowMs - 10 * 60_000L
                _chartHistory.value = (_chartHistory.value + result.estimate)
                    .filter { it.timestampMs >= cutoff }

                delay(1_000L)
            }
        }
    }

    fun stopScanning() {
        _isScanning.value = false
        scanJob?.cancel()
        scanJob = null
        groupModeManager.setEnabled(false)
        _groupContribution.value = null
    }

    fun refreshRadioStatus() {
        val btAdapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val locMgr = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        _radioStatus.value = RadioStatus(
            bluetoothEnabled = btAdapter?.isEnabled == true,
            wifiEnabled = wifiMgr?.isWifiEnabled == true,
            locationServicesEnabled = locMgr != null && LocationManagerCompat.isLocationEnabled(locMgr)
        )
    }

    suspend fun recordEmptyRoomBaseline(venueId: String): Int {
        val nowMs = System.currentTimeMillis()
        val s = settings.value
        val captured = pipelineMutex.withLock {
            pipeline.captureBaselineFingerprints(nowMs, s)
        }
        val existing = getActiveVenueProfile(venueId)
        val updated = existing.copy(
            baselineFingerprints = existing.baselineFingerprints + captured,
            updatedAtMs = nowMs
        )
        venueProfileDao.upsert(VenueProfileEntity.fromDomain(updated))
        return captured.size
    }

    suspend fun clearVenueBaseline(venueId: String) {
        val existing = getActiveVenueProfile(venueId)
        venueProfileDao.upsert(
            VenueProfileEntity.fromDomain(
                existing.copy(baselineFingerprints = emptySet(), updatedAtMs = System.currentTimeMillis())
            )
        )
    }

    suspend fun applyCalibrationFit(
        venueId: String,
        samples: List<CalibrationSample>
    ): CalibrationFitResult {
        val existing = getActiveVenueProfile(venueId)
        val fit = calibrationManager.fitCoverage(samples, priorCoverage = existing.coverage)
        val updated = existing.copy(
            coverage = fit.fittedCoverage,
            coverageUncertainty = fit.coverageUncertainty,
            isCalibrated = true,
            calibrationSampleCount = fit.sampleCount,
            updatedAtMs = System.currentTimeMillis()
        )
        venueProfileDao.upsert(VenueProfileEntity.fromDomain(updated))
        if (!_isScanning.value) {
            syncIdleEstimateWithActiveVenue()
        }
        return fit
    }

    suspend fun submitActualCountCorrection(trueCount: Int): Double {
        val currentEst = _pipelineResult.value.estimate
        val activeVenue = getActiveVenueProfile(settings.value.activeVenueId)
        val newCoverage = calibrationManager.exponentialUpdate(
            currentCoverage = activeVenue.coverage,
            detectedPeople = currentEst.detectedPeople,
            trueCount = trueCount
        )
        venueProfileDao.upsert(
            VenueProfileEntity.fromDomain(
                activeVenue.copy(
                    coverage = newCoverage,
                    isCalibrated = activeVenue.isCalibrated,
                    calibrationSampleCount = activeVenue.calibrationSampleCount,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        )
        if (!_isScanning.value) {
            syncIdleEstimateWithActiveVenue()
        }
        return newCoverage
    }

    suspend fun createVenueProfile(name: String): VenueProfile {
        val clean = name.trim().ifBlank { "Venue" }
        val id = clean.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_') +
            "_" + (System.currentTimeMillis() % 10_000L)
        val profile = VenueProfile(
            id = id,
            name = clean,
            coverage = 0.6,
            coverageUncertainty = 0.12,
            isCalibrated = false,
            updatedAtMs = System.currentTimeMillis()
        )
        venueProfileDao.upsert(VenueProfileEntity.fromDomain(profile))
        updateSettings { it.copy(activeVenueId = id) }
        return profile
    }

    suspend fun clearHistory() {
        historyDao.clearAll()
    }

    suspend fun exportHistoryCsv(): String {
        val rows = historyDao.getAllSnapshotsOrdered()
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
        val header = "timestamp_iso,timestamp_ms,estimated_people,interval_low,interval_high,detected_people,confidence,density,groups,wifi_hotspots,wifi_aps,venue_id,phones,wearables,audio,laptops,trackers,unknown\n"
        val sb = StringBuilder(header)
        for (row in rows) {
            val classes = row.parsePerClassCounts()
            sb.append(sdf.format(Date(row.timestampMs))).append(',')
                .append(row.timestampMs).append(',')
                .append(row.estimatedPeople).append(',')
                .append(row.intervalLow).append(',')
                .append(row.intervalHigh).append(',')
                .append(String.format(Locale.US, "%.2f", row.detectedPeople)).append(',')
                .append(row.confidenceLabel).append(',')
                .append(row.densityLabel).append(',')
                .append(row.groupCount).append(',')
                .append(row.wifiHotspotCount).append(',')
                .append(row.wifiApCount).append(',')
                .append(row.venueId).append(',')
                .append(classes[DeviceClass.PHONE] ?: 0).append(',')
                .append(classes[DeviceClass.WEARABLE] ?: 0).append(',')
                .append(classes[DeviceClass.AUDIO] ?: 0).append(',')
                .append(classes[DeviceClass.LAPTOP_TABLET] ?: 0).append(',')
                .append(classes[DeviceClass.TRACKER] ?: 0).append(',')
                .append(classes[DeviceClass.UNKNOWN] ?: 0).append('\n')
        }
        return sb.toString()
    }

    suspend fun getActiveVenueProfile(venueId: String): VenueProfile {
        return venueProfileDao.getById(venueId)?.toDomain() ?: defaultVenueProfile()
    }

    suspend fun pruneExpiredHistory() {
        val retention = preferencesStorage.settings.first().historyRetention
        val durationMs = retention.durationMs ?: return
        val cutoffMs = System.currentTimeMillis() - durationMs
        historyDao.deleteOlderThan(cutoffMs)
    }

    private suspend fun syncIdleEstimateWithActiveVenue() {
        val venueId = preferencesStorage.settings.first().activeVenueId
        val activeVenue = getActiveVenueProfile(venueId)
        val current = _pipelineResult.value
        _pipelineResult.value = current.copy(
            estimate = current.estimate.copy(
                coverageUsed = activeVenue.coverage,
                coverageUncertainty = activeVenue.coverageUncertainty
            )
        )
    }

    private suspend fun ensureDefaultVenueExists() {
        if (venueProfileDao.getById("default") == null) {
            venueProfileDao.upsert(VenueProfileEntity.fromDomain(defaultVenueProfile()))
        }
    }

    private suspend fun saveHistorySnapshot(estimate: CrowdEstimate, venueId: String, activePercent: Int) {
        historyDao.insert(
            HistorySnapshotEntity(
                timestampMs = estimate.timestampMs,
                estimatedPeople = estimate.estimatedPeople,
                intervalLow = estimate.intervalLow,
                intervalHigh = estimate.intervalHigh,
                detectedPeople = estimate.detectedPeople,
                confidenceLabel = estimate.confidence.label,
                densityLabel = estimate.densityLevel.label,
                perClassCountsJson = HistorySnapshotEntity.encodePerClassCounts(estimate.breakdown.perClassCounts),
                groupCount = estimate.breakdown.groupCount,
                wifiHotspotCount = estimate.breakdown.wifiHotspotCount,
                wifiApCount = estimate.breakdown.wifiApCount,
                venueId = venueId,
                scanActivePercent = activePercent
            )
        )
    }

    private fun defaultVenueProfile(): VenueProfile = VenueProfile(
        id = "default",
        name = "Default Venue",
        coverage = 0.6,
        coverageUncertainty = 0.12,
        isCalibrated = false
    )

    private fun emptyPipelineResult(): PipelineResult {
        val emptyBreakdown = PipelineBreakdown(
            rawTrackCount = 0,
            activeInRangeTrackCount = 0,
            filteredTrackCount = 0,
            clusterCount = 0,
            perClassCounts = DeviceClass.entries.associateWith { 0 },
            excludedStaticCount = 0,
            excludedTrackerCount = 0,
            excludedPasserByCount = 0,
            excludedBaselineCount = 0,
            wifiApCount = 0,
            wifiHotspotCount = 0,
            groupCount = 0,
            lowIdentityCount = 0,
            linkedTrackCount = 0
        )
        return PipelineResult(
            estimate = CrowdEstimate(
                timestampMs = System.currentTimeMillis(),
                estimatedPeople = 0,
                rawEstimatedPeople = 0.0,
                intervalLow = 0,
                intervalHigh = 0,
                detectedPeople = 0.0,
                variance = 0.0,
                coverageUsed = 0.6,
                coverageUncertainty = 0.12,
                confidence = ConfidenceLevel.LOW,
                densityLevel = DensityLevel.EMPTY,
                breakdown = emptyBreakdown
            ),
            allTracks = emptyList(),
            activeTracks = emptyList(),
            clusterOutput = ClusterOutput(emptyList(), emptyList()),
            recentLinkDecisions = emptyList(),
            venueApFingerprints = emptySet()
        )
    }
}
