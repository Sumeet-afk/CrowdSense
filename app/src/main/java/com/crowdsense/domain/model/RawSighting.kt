package com.crowdsense.domain.model

enum class SignalSource {
    BLE,
    CLASSIC_BT,
    WIFI
}

/**
 * Pure Kotlin representation of a single passive radio observation (Stage 0 output).
 * Raw MAC/BSSID addresses are NEVER stored here; [addressHash] is SHA-256(rawAddress + sessionSalt).
 */
data class RawSighting(
    val addressHash: String,
    val timestampMs: Long,
    val rssi: Int,
    val source: SignalSource,
    val manufacturerData: Map<Int, List<Int>> = emptyMap(),
    val serviceUuids: Set<String> = emptySet(),
    val serviceDataKeys: Set<String> = emptySet(),
    val txPowerLevel: Int? = null,
    val advertisingFlags: Int? = null,
    val appearance: Int? = null,
    val localName: String? = null,
    val isConnectable: Boolean? = null,
    val bluetoothMajorClass: Int? = null,
    val bluetoothDeviceClass: Int? = null,
    val wifiSsid: String? = null,
    val wifiIsHotspotHeuristic: Boolean = false,
    val wifiHotspotConfidence: Double = 0.0,
    val wifiFrequencyMhz: Int? = null,
    val estimatedAdvIntervalMs: Long? = null
)
