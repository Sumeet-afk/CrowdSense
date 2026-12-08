package com.crowdsense.domain.model

enum class RangePreset(val label: String, val thresholdDbm: Int) {
    CLOSE("Small room (-70 dBm)", -70),
    MEDIUM("Hall (-80 dBm)", -80),
    WIDE("Open area (-90 dBm)", -90),
    CUSTOM("Custom", -80)
}

enum class VenueTemplate(
    val label: String,
    val scanWindowSeconds: Int,
    val dwellSeconds: Int,
    val rangePreset: RangePreset
) {
    CLASSROOM("Classroom", scanWindowSeconds = 120, dwellSeconds = 15, rangePreset = RangePreset.MEDIUM),
    SHOP("Shop", scanWindowSeconds = 60, dwellSeconds = 5, rangePreset = RangePreset.CLOSE),
    EVENT("Event", scanWindowSeconds = 150, dwellSeconds = 10, rangePreset = RangePreset.WIDE),
    OFFICE("Office", scanWindowSeconds = 180, dwellSeconds = 12, rangePreset = RangePreset.MEDIUM)
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class HistoryRetention(val label: String, val durationMs: Long?) {
    DAYS_30("30 days", 30L * 24L * 60L * 60L * 1000L),
    DAYS_90("90 days", 90L * 24L * 60L * 60L * 1000L),
    YEAR_1("1 year", 365L * 24L * 60L * 60L * 1000L),
    FOREVER("Forever", null)
}

data class PresenceConfig(
    val dwellSeconds: Int = 8,
    val minSightings: Int = 3,
    val staticMinutes: Int = 10,
    val staticStdDevMaxDb: Double = 2.0,
    val includeTrackers: Boolean = false,
    val excludeStatic: Boolean = true
)

data class ClusterConfig(
    val anchorPhoneMinConfidence: Double = 0.6,
    val attachThreshold: Double = 0.6,
    val ambiguityMargin: Double = 0.1,
    val maxPhonesPerCluster: Int = 1,
    val maxWearablesPerCluster: Int = 2,
    val maxAudioPerCluster: Int = 1,
    val maxLaptopsHighConfPerCluster: Int = 1,
    val maxLaptopsLowConfPerCluster: Int = 2,
    val laptopHighConfThreshold: Double = 0.7,
    val phoneExistenceProb: Double = 0.95,
    val wearableExistenceProb: Double = 0.7,
    val audioExistenceProb: Double = 0.7,
    val laptopExistenceProb: Double = 0.85,
    val unknownExistenceProb: Double = 0.4,
    val lowIdentityExistenceProb: Double = 0.3,
    val wifiHotspotExistenceProb: Double = 0.3,
    val groupCorrelationThreshold: Double = 0.7,
    val groupArrivalWindowMs: Long = 30_000L
)

data class ScanSettings(
    val scanWindowSeconds: Int = 120,
    val dwellSeconds: Int = 8,
    val minSightings: Int = 3,
    val rangePreset: RangePreset = RangePreset.MEDIUM,
    val customRssiThresholdDbm: Int = -80,
    val enableBle: Boolean = true,
    val enableClassicBt: Boolean = true,
    val enableWifi: Boolean = true,
    val includeTrackers: Boolean = false,
    val excludeStatic: Boolean = true,
    val attachThreshold: Double = 0.6,
    val showGroupBreakdown: Boolean = true,
    val groupModeEnabled: Boolean = false,
    val learningModeEnabled: Boolean = false,
    val demoModeEnabled: Boolean = false,
    val manualHeadcountOverride: Int? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val historyRetention: HistoryRetention = HistoryRetention.DAYS_30,
    val scanSchedule: ScanSchedule = ScanSchedule(),
    val scheduleTipSeen: Boolean = false,
    val autoExportDailyReport: Boolean = false,
    val reportFolderUri: String? = null,
    val activeVenueId: String = "default",
    val classExistenceProbs: Map<DeviceClass, Double> = defaultClassExistenceProbs(),
    val densityThresholds: DensityThresholds = DensityThresholds()
) {
    val effectiveRssiThresholdDbm: Int
        get() = if (rangePreset == RangePreset.CUSTOM) customRssiThresholdDbm else rangePreset.thresholdDbm

    fun toPresenceConfig(): PresenceConfig = PresenceConfig(
        dwellSeconds = dwellSeconds,
        minSightings = minSightings,
        includeTrackers = includeTrackers,
        excludeStatic = excludeStatic
    )

    fun toClusterConfig(): ClusterConfig = ClusterConfig(
        attachThreshold = attachThreshold,
        phoneExistenceProb = classExistenceProbs[DeviceClass.PHONE] ?: 0.95,
        wearableExistenceProb = classExistenceProbs[DeviceClass.WEARABLE] ?: 0.7,
        audioExistenceProb = classExistenceProbs[DeviceClass.AUDIO] ?: 0.7,
        laptopExistenceProb = classExistenceProbs[DeviceClass.LAPTOP_TABLET] ?: 0.85,
        unknownExistenceProb = classExistenceProbs[DeviceClass.UNKNOWN] ?: 0.4
    )

    companion object {
        fun defaultClassExistenceProbs(): Map<DeviceClass, Double> = mapOf(
            DeviceClass.PHONE to 0.95,
            DeviceClass.WEARABLE to 0.7,
            DeviceClass.AUDIO to 0.7,
            DeviceClass.LAPTOP_TABLET to 0.85,
            DeviceClass.UNKNOWN to 0.4
        )
    }
}
