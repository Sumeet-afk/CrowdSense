package com.crowdsense.data.scanner

import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.SignalSource
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Generates deterministic simulated [RawSighting] observations for Demo mode
 * so the real CrowdPipeline can be demonstrated without physical devices nearby.
 */
object DemoSimulator {

    fun generateSightings(timestampMs: Long): List<RawSighting> {
        val sec = (timestampMs / 1000.0)
        val wave1 = (sin(sec * 0.25) * 2.5).roundToInt()
        val groupWave = (sin(sec * 0.35 + 1.0) * 3.0).roundToInt()
        val wave2 = (sin(sec * 0.20 + 2.1) * 2.0).roundToInt()
        val wave3 = (sin(sec * 0.18 + 3.4) * 3.0).roundToInt()

        val sightings = mutableListOf(
            // Person 1 (Near): Phone + Watch + Earbuds moving together
            phoneSighting("demo_p1_phone", timestampMs, -55 + wave1, localName = "Demo Phone 1"),
            watchSighting("demo_p1_watch", timestampMs, -57 + wave1),
            earbudSighting("demo_p1_audio", timestampMs, -56 + wave1),

            // Person 2 & 3 (Mid): Correlated arrival & RSSI movement (Group of 2)
            phoneSighting("demo_p2_phone", timestampMs, -68 + groupWave, localName = "Demo Phone 2"),
            phoneSighting("demo_p3_phone", timestampMs, -70 + groupWave, localName = "Demo Phone 3"),

            // Person 4 (Mid): Phone + Laptop
            phoneSighting("demo_p4_phone", timestampMs, -73 + wave2, localName = "Demo Phone 4"),
            laptopSighting("demo_p4_laptop", timestampMs, -75 + wave2),

            // Person 5 (Far): Phone near edge of Hall / Open area
            phoneSighting("demo_p5_phone", timestampMs, -84 + wave3, localName = "Demo Phone 5"),

            // Static infrastructure (Smart TV)
            staticTvSighting("demo_static_tv", timestampMs, -60),

            // Tracker tag (excluded unless Include Trackers is enabled)
            trackerSighting("demo_tracker_tag", timestampMs, -67)
        )

        // Periodic brief passer-by (4 seconds every 30s -> filtered by dwell filter)
        val cycleSec = ((timestampMs / 1000L) % 30L).toInt()
        if (cycleSec in 5..8) {
            val cycleId = timestampMs / 30_000L
            sightings += phoneSighting(
                addressHash = "demo_passerby_$cycleId",
                timestampMs = timestampMs,
                rssi = -76
            )
        }

        return sightings
    }

    private fun phoneSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int,
        localName: String? = null
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi.coerceIn(-98, -35),
        source = SignalSource.BLE,
        manufacturerData = mapOf(0x004C to listOf(0x10, 0x05, 0x1A, 0x2B, 0x3C, 0x4D, 0x5E, 0x6F)),
        serviceUuids = setOf("fd6f"),
        txPowerLevel = 8,
        advertisingFlags = 0x1A,
        localName = localName,
        isConnectable = true
    )

    private fun watchSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi.coerceIn(-98, -35),
        source = SignalSource.BLE,
        manufacturerData = mapOf(0x0087 to listOf(0x01, 0x02, 0x03, 0x04)),
        serviceUuids = setOf("180d"),
        appearance = 0x00C1,
        localName = "Demo Watch",
        isConnectable = true
    )

    private fun earbudSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi.coerceIn(-98, -35),
        source = SignalSource.BLE,
        manufacturerData = mapOf(0x004C to listOf(0x07, 0x19, 0x01, 0x0E, 0x20)),
        serviceUuids = setOf("fe2c"),
        appearance = 0x0941,
        localName = "Demo Earbuds",
        isConnectable = true
    )

    private fun laptopSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi.coerceIn(-98, -35),
        source = SignalSource.BLE,
        manufacturerData = mapOf(0x0006 to listOf(0x01, 0x09, 0x20, 0x02)),
        appearance = 0x0080,
        localName = "Demo Laptop",
        isConnectable = true
    )

    private fun staticTvSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        localName = "Lobby Smart TV",
        appearance = 0x0280,
        isConnectable = false
    )

    private fun trackerSighting(
        addressHash: String,
        timestampMs: Long,
        rssi: Int
    ): RawSighting = RawSighting(
        addressHash = addressHash,
        timestampMs = timestampMs,
        rssi = rssi,
        source = SignalSource.BLE,
        manufacturerData = mapOf(0x004C to listOf(0x12, 0x19, 0x00, 0x01, 0x02)),
        localName = "AirTag",
        isConnectable = false
    )
}
