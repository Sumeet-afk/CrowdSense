package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.SignalSource
import com.crowdsense.domain.model.Track
import kotlin.math.roundToInt

object TestFixtures {

    fun phoneSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int = -62,
        companyId: Int = 0x004C,
        payload: List<Int> = listOf(0x10, 0x05, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E, 0x6F),
        localName: String? = null
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        manufacturerData = mapOf(companyId to payload),
        serviceUuids = setOf("fd6f"),
        txPowerLevel = 8,
        advertisingFlags = 0x1A,
        localName = localName,
        isConnectable = true
    )

    fun watchSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int = -66,
        companyId: Int = 0x0087,
        payload: List<Int> = listOf(0x01, 0x02, 0x03, 0x04),
        localName: String? = "Garmin Forerunner"
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        manufacturerData = mapOf(companyId to payload),
        serviceUuids = setOf("180d"),
        appearance = 0x00C1,
        localName = localName,
        isConnectable = true
    )

    fun earbudSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int = -66,
        companyId: Int = 0x004C,
        payload: List<Int> = listOf(0x07, 0x19, 0x01, 0x0E, 0x20),
        localName: String? = null
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        manufacturerData = mapOf(companyId to payload),
        serviceUuids = setOf("fe2c"),
        appearance = 0x0941,
        localName = localName,
        isConnectable = true
    )

    fun laptopSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int = -60,
        localName: String? = "MacBook Pro"
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        manufacturerData = mapOf(0x0006 to listOf(0x01, 0x09, 0x20, 0x02)),
        appearance = 0x0080,
        localName = localName,
        isConnectable = true
    )

    fun trackerSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int = -65,
        localName: String? = null
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        manufacturerData = mapOf(0x004C to listOf(0x12, 0x19, 0x00, 0x01)),
        serviceUuids = setOf("fd44"),
        localName = localName,
        isConnectable = false
    )

    fun tvSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int = -55,
        localName: String = "Living Room TV"
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        manufacturerData = mapOf(0x0075 to listOf(0x42, 0x04, 0x01, 0x80)),
        localName = localName,
        isConnectable = true
    )

    fun speakerSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int = -58,
        localName: String = "Sonos Speaker"
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.CLASSIC_BT,
        bluetoothMajorClass = 0x0400,
        bluetoothDeviceClass = 0x0414,
        localName = localName
    )

    fun unknownSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int = -68,
        distinguishing: Boolean = false
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        manufacturerData = if (distinguishing) mapOf(0x0059 to listOf(0xAB, 0xCD)) else emptyMap(),
        advertisingFlags = 0x06
    )

    fun buildTrackSeries(
        linker: TrackLinker,
        addressHash: String,
        startMs: Long,
        endMs: Long,
        stepMs: Long = 1_000L,
        rssiAt: (Long) -> Int,
        factory: (String, Long, Int) -> RawSighting
    ): Track {
        var t = startMs
        var lastTrack: Track? = null
        while (t <= endMs) {
            lastTrack = linker.ingestSighting(factory(addressHash, t, rssiAt(t)))
            t += stepMs
        }
        return lastTrack!!
    }

    fun correlatedWave(tMs: Long, baseRssi: Int = -64, phaseOffset: Double = 0.0): Int {
        val sec = tMs / 1000.0
        val delta = kotlin.math.sin((sec + phaseOffset) * 0.25) * 8.0 +
            kotlin.math.cos((sec + phaseOffset) * 0.12) * 4.0
        return (baseRssi + delta).roundToInt()
    }
}
