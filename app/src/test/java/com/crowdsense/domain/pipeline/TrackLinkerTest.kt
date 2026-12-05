package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.TrackFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackLinkerTest {

    @Test
    fun `scenario 2 - phone rotating MAC mid-session stays one track`() {
        val linker = TrackLinker()

        // First address active t = 0..20s
        for (t in 0L..20_000L step 1_000L) {
            linker.ingestSighting(TestFixtures.phoneSighting("mac_old", t, rssi = -63))
        }
        // Vanishes for 3 seconds (< 15s), then new MAC appears with same fingerprint & close RSSI
        for (t in 23_000L..40_000L step 1_000L) {
            linker.ingestSighting(TestFixtures.phoneSighting("mac_new", t, rssi = -64))
        }
        linker.reconcileHandoffLinks(40_000L)

        val tracks = linker.getAllTracks()
        assertEquals(1, tracks.size)
        val linked = tracks.first()
        assertEquals(setOf("mac_old", "mac_new"), linked.addressHashes)
        assertTrue(TrackFlag.LINKED in linked.flags)
        assertTrue(linker.getRecentLinkDecisions().any { it.accepted })
    }

    @Test
    fun `scenario 10 - four identical phones overlapping simultaneously remain 4 tracks with no links`() {
        val linker = TrackLinker()

        // Four identical-fingerprint phones all active concurrently from t=0..40s
        for (t in 0L..40_000L step 1_000L) {
            for (i in 1..4) {
                val rssi = TestFixtures.correlatedWave(t, baseRssi = -64)
                linker.ingestSighting(TestFixtures.phoneSighting("phone_addr_$i", t + i * 50L, rssi = rssi))
            }
        }
        linker.reconcileHandoffLinks(40_000L)

        val tracks = linker.getAllTracks()
        assertEquals(4, tracks.size)
        assertTrue(tracks.none { TrackFlag.LINKED in it.flags })
        assertTrue(linker.getRecentLinkDecisions().none { it.accepted })
    }

    @Test
    fun `bare non-distinguishing randomized ads are flagged LOW_IDENTITY and not linked`() {
        val linker = TrackLinker()

        for (t in 0L..10_000L step 1_000L) {
            linker.ingestSighting(TestFixtures.unknownSighting("anon_1", t, distinguishing = false))
        }
        for (t in 13_000L..25_000L step 1_000L) {
            linker.ingestSighting(TestFixtures.unknownSighting("anon_2", t, distinguishing = false))
        }
        linker.reconcileHandoffLinks(25_000L)

        val tracks = linker.getAllTracks()
        assertEquals(2, tracks.size)
        assertTrue(tracks.all { TrackFlag.LOW_IDENTITY in it.flags })
    }
}
