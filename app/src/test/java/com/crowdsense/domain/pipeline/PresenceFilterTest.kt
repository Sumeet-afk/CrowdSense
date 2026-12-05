package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.PresenceConfig
import com.crowdsense.domain.model.TrackFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresenceFilterTest {

    private val presenceFilter = PresenceFilter()

    @Test
    fun `scenario 3 - TV and speaker present for 15 minutes are excluded as static`() {
        val linker = TrackLinker()
        val fifteenMinMs = 15 * 60_000L

        TestFixtures.buildTrackSeries(
            linker, "tv_1", 0L, fifteenMinMs, stepMs = 10_000L,
            rssiAt = { -55 },
            factory = { h, t, r -> TestFixtures.tvSighting(h, t, rssi = r) }
        )
        TestFixtures.buildTrackSeries(
            linker, "spk_1", 0L, fifteenMinMs, stepMs = 10_000L,
            rssiAt = { -58 },
            factory = { h, t, r -> TestFixtures.speakerSighting(h, t, rssi = r) }
        )
        // Also test an unidentified device (unknown class) that stays completely static for 15 minutes
        TestFixtures.buildTrackSeries(
            linker, "static_unk", 0L, fifteenMinMs, stepMs = 10_000L,
            rssiAt = { -61 },
            factory = { h, t, r -> TestFixtures.unknownSighting(h, t, rssi = r, distinguishing = true) }
        )

        val res = presenceFilter.filter(
            tracks = linker.getAllTracks(),
            config = PresenceConfig(),
            baselineFingerprints = emptySet()
        )
        assertTrue(res.keptTracks.isEmpty())
        assertEquals(3, res.excludedStaticCount)
        assertTrue(res.annotatedAllTracks.all { TrackFlag.STATIC in it.flags })
    }

    @Test
    fun `scenario 4 - device seen for only 3 seconds is filtered as passer-by`() {
        val linker = TrackLinker()
        TestFixtures.buildTrackSeries(
            linker, "passer_1", 0L, 3_000L, stepMs = 1_000L,
            rssiAt = { -68 },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )
        val res = presenceFilter.filter(
            tracks = linker.getAllTracks(),
            config = PresenceConfig(dwellSeconds = 8, minSightings = 3),
            baselineFingerprints = emptySet()
        )
        assertTrue(res.keptTracks.isEmpty())
        assertEquals(1, res.excludedPasserByCount)
        assertTrue(TrackFlag.PASSER_BY in res.annotatedAllTracks.first().flags)
    }

    @Test
    fun `tracker toggle and baseline fingerprints exclude matching devices`() {
        val linker = TrackLinker()
        val trackerTrack = TestFixtures.buildTrackSeries(
            linker, "tag_1", 0L, 15_000L,
            rssiAt = { -64 },
            factory = { h, t, r -> TestFixtures.trackerSighting(h, t, rssi = r) }
        )
        val phoneTrack = TestFixtures.buildTrackSeries(
            linker, "ph_1", 0L, 15_000L,
            rssiAt = { -64 },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )

        // Default: tracker excluded
        val defaultRes = presenceFilter.filter(
            linker.getAllTracks(),
            PresenceConfig(includeTrackers = false),
            emptySet()
        )
        assertEquals(1, defaultRes.keptTracks.size)
        assertEquals(1, defaultRes.excludedTrackerCount)

        // With tracker toggle ON
        val withTrackerRes = presenceFilter.filter(
            linker.getAllTracks(),
            PresenceConfig(includeTrackers = true),
            emptySet()
        )
        assertEquals(2, withTrackerRes.keptTracks.size)

        // Baseline exclusion by fingerprint (no addresses)
        val baselineRes = presenceFilter.filter(
            listOf(trackerTrack, phoneTrack),
            PresenceConfig(includeTrackers = true),
            baselineFingerprints = setOf(phoneTrack.fingerprint.signature)
        )
        assertEquals(1, baselineRes.keptTracks.size)
        assertEquals(1, baselineRes.excludedBaselineCount)
    }
}
