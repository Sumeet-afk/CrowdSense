package com.crowdsense.domain.model

enum class RangePreset(val label: String, val thresholdDbm: Int) {
    CLOSE("Close (-70 dBm)", -70),
    MEDIUM("Medium (-80 dBm)", -80),
    WIDE("Wide (-90 dBm)", -90),
    CUSTOM("Custom", -80)
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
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
    val manualHeadcountOverride: Int? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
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
