package com.crowdsense.domain.model

enum class DeviceClass(val displayName: String) {
    PHONE("Phone"),
    WEARABLE("Wearable"),
    AUDIO("Audio"),
    LAPTOP_TABLET("Laptop / Tablet"),
    TRACKER("Tracker"),
    INFRASTRUCTURE("Infrastructure"),
    UNKNOWN("Unknown")
}

/**
 * Stable non-address fingerprint derived from advertisement structure and radio capabilities.
 */
data class DeviceFingerprint(
    val signature: String,
    val source: SignalSource,
    val manufacturerIds: Set<Int> = emptySet(),
    val payloadPrefixes: Map<Int, List<Int>> = emptyMap(),
    val serviceUuids: Set<String> = emptySet(),
    val serviceDataKeys: Set<String> = emptySet(),
    val txPowerLevel: Int? = null,
    val advertisingFlags: Int? = null,
    val appearance: Int? = null,
    val namePattern: String? = null,
    val advIntervalBucketMs: Long? = null,
    val bluetoothMajorClass: Int? = null,
    val bluetoothDeviceClass: Int? = null,
    val isDistinguishing: Boolean = false
)

data class ClassificationResult(
    val deviceClass: DeviceClass,
    val confidence: Double,
    val classScores: Map<DeviceClass, Double>,
    val fingerprint: DeviceFingerprint,
    val matchedRules: List<String> = emptyList()
)
