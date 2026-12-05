package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.RangePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RssiFilterTest {

    @Test
    fun `kalman filter rejects single extreme multipath outlier spike`() {
        val linker = TrackLinker()
        var track = TestFixtures.buildTrackSeries(
            linker = linker,
            addressHash = "p1",
            startMs = 0L,
            endMs = 5_000L,
            rssiAt = { -65 },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )
        val beforeSpike = track.smoothedRssi
        track = linker.ingestSighting(TestFixtures.phoneSighting("p1", 6_000L, rssi = -20))
        // Outlier noise inflation keeps smoothed RSSI close to -65 instead of jumping to -42
        assertTrue(kotlin.math.abs(track.smoothedRssi - beforeSpike) < 10.0)
    }

    @Test
    fun `scenario 6 - window expiry and RSSI range presets filter tracks accurately`() {
        val rssiFilter = RssiFilter()
        val linker = TrackLinker(rssiFilter = rssiFilter)

        // Close phone active up to t=100s at -64 dBm
        TestFixtures.buildTrackSeries(
            linker, "close_phone", 80_000L, 100_000L,
            rssiAt = { -64 },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )
        // Far phone active up to t=100s at -84 dBm
        TestFixtures.buildTrackSeries(
            linker, "far_phone", 80_000L, 100_000L,
            rssiAt = { -84 },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )
        // Expired phone last seen at t=10s (outside 60s window when now=100s)
        TestFixtures.buildTrackSeries(
            linker, "expired_phone", 0L, 10_000L,
            rssiAt = { -60 },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )

        val all = linker.getAllTracks()
        val closeOnly = rssiFilter.filterActiveInRange(
            tracks = all,
            nowMs = 100_000L,
            scanWindowSeconds = 60,
            rssiThresholdDbm = RangePreset.CLOSE.thresholdDbm // -70 dBm
        )
        assertEquals(1, closeOnly.size)
        assertEquals(setOf("close_phone"), closeOnly.first().addressHashes)

        val wideIncluded = rssiFilter.filterActiveInRange(
            tracks = all,
            nowMs = 100_000L,
            scanWindowSeconds = 60,
            rssiThresholdDbm = RangePreset.WIDE.thresholdDbm // -90 dBm
        )
        assertEquals(2, wideIncluded.size)
    }
}
