package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.ClusterConfig
import com.crowdsense.domain.model.DeviceClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonClustererTest {

    private val clusterer = PersonClusterer()

    @Test
    fun `scenario 1 - one person with phone, watch, and earbuds gives one cluster`() {
        val linker = TrackLinker()
        val endMs = 45_000L

        TestFixtures.buildTrackSeries(
            linker, "p1", 0L, endMs,
            rssiAt = { t -> TestFixtures.correlatedWave(t, -62) },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )
        TestFixtures.buildTrackSeries(
            linker, "w1", 0L, endMs,
            rssiAt = { t -> TestFixtures.correlatedWave(t, -66) },
            factory = { h, t, r -> TestFixtures.watchSighting(h, t, rssi = r) }
        )
        TestFixtures.buildTrackSeries(
            linker, "e1_left", 0L, endMs,
            rssiAt = { t -> TestFixtures.correlatedWave(t, -66) },
            factory = { h, t, r -> TestFixtures.earbudSighting(h, t, rssi = r) }
        )
        TestFixtures.buildTrackSeries(
            linker, "e1_right", 0L, endMs,
            rssiAt = { t -> TestFixtures.correlatedWave(t, -67) },
            factory = { h, t, r -> TestFixtures.earbudSighting(h, t, rssi = r) }
        )

        val out = clusterer.cluster(linker.getAllTracks(), endMs, ClusterConfig())
        assertEquals(1, out.clusters.size)
        val person = out.clusters.first()
        assertEquals(DeviceClass.PHONE, person.anchorClass)
        assertEquals(4, person.memberTrackIds.size)
    }

    @Test
    fun `scenario 5 - two people sitting together with similar RSSI stay 2 clusters`() {
        val linker = TrackLinker()
        val endMs = 40_000L

        TestFixtures.buildTrackSeries(
            linker, "p1", 0L, endMs,
            rssiAt = { -63 },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )
        TestFixtures.buildTrackSeries(
            linker, "p2", 200L, endMs,
            rssiAt = { -63 },
            factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
        )

        val out = clusterer.cluster(linker.getAllTracks(), endMs, ClusterConfig())
        assertEquals(2, out.clusters.size)
    }

    @Test
    fun `scenario 9 - four people walking together with high RSSI correlation give 4 persons in 1 group`() {
        val linker = TrackLinker()
        val endMs = 45_000L

        for (i in 1..4) {
            TestFixtures.buildTrackSeries(
                linker, "walker_$i", (i * 100L), endMs,
                rssiAt = { t -> TestFixtures.correlatedWave(t, baseRssi = -64) },
                factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
            )
        }

        val out = clusterer.cluster(linker.getAllTracks(), endMs, ClusterConfig())
        assertEquals(4, out.clusters.size)
        assertEquals(1, out.groups.size)
        assertEquals(4, out.groups.first().size)
        assertTrue(out.clusters.all { it.groupId == out.groups.first().id })
    }

    @Test
    fun `scenario 11 - four phones plus four watches give 4 persons, each with at most one watch`() {
        val linker = TrackLinker()
        val endMs = 45_000L

        for (i in 1..4) {
            TestFixtures.buildTrackSeries(
                linker, "p_$i", (i * 100L), endMs,
                rssiAt = { t -> TestFixtures.correlatedWave(t, baseRssi = -64) },
                factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
            )
            TestFixtures.buildTrackSeries(
                linker, "w_$i", (i * 100L), endMs,
                rssiAt = { t -> TestFixtures.correlatedWave(t, baseRssi = -68) },
                factory = { h, t, r -> TestFixtures.watchSighting(h, t, rssi = r) }
            )
        }

        val out = clusterer.cluster(linker.getAllTracks(), endMs, ClusterConfig())
        assertEquals(4, out.clusters.size)
        out.clusters.forEach { cluster ->
            val watchCount = cluster.attachments.count { it.deviceClass == DeviceClass.WEARABLE }
            assertTrue("Each person has at most 1 watch, got $watchCount", watchCount <= 1)
        }
        assertTrue(out.clusters.any { it.hasAmbiguousAttachment })
    }

    @Test
    fun `scenario 12 - four phones plus five watches give 5 persons (leftover watch is person candidate)`() {
        val linker = TrackLinker()
        val endMs = 45_000L

        for (i in 1..4) {
            TestFixtures.buildTrackSeries(
                linker, "p_$i", (i * 100L), endMs,
                rssiAt = { t -> TestFixtures.correlatedWave(t, baseRssi = -64) },
                factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
            )
        }
        for (i in 1..5) {
            TestFixtures.buildTrackSeries(
                linker, "w_$i", (i * 120L), endMs,
                rssiAt = { t -> TestFixtures.correlatedWave(t, baseRssi = -68) },
                factory = { h, t, r -> TestFixtures.watchSighting(h, t, rssi = r) }
            )
        }

        val outDefault = clusterer.cluster(linker.getAllTracks(), endMs, ClusterConfig())
        assertEquals(5, outDefault.clusters.size)

        val outStrictCap = clusterer.cluster(
            linker.getAllTracks(),
            endMs,
            ClusterConfig(maxWearablesPerCluster = 1)
        )
        assertEquals(5, outStrictCap.clusters.size)
    }

    @Test
    fun `scenario 13 - two UNKNOWN devices with high correlation are NOT merged with each other`() {
        val linker = TrackLinker()
        val endMs = 45_000L

        TestFixtures.buildTrackSeries(
            linker, "unk_1", 0L, endMs,
            rssiAt = { t -> TestFixtures.correlatedWave(t, -65) },
            factory = { h, t, r -> TestFixtures.unknownSighting(h, t, rssi = r, distinguishing = true) }
        )
        TestFixtures.buildTrackSeries(
            linker, "unk_2", 100L, endMs,
            rssiAt = { t -> TestFixtures.correlatedWave(t, -65) },
            factory = { h, t, r -> TestFixtures.unknownSighting(h, t, rssi = r, distinguishing = true) }
        )

        val out = clusterer.cluster(linker.getAllTracks(), endMs, ClusterConfig())
        assertEquals(2, out.clusters.size)
        assertTrue(out.clusters.all { it.anchorClass == DeviceClass.UNKNOWN })
    }

    @Test
    fun `scenario 14 - group of 10 correlated phones stays count 10 and emits Group of 10`() {
        val linker = TrackLinker()
        val endMs = 45_000L

        for (i in 1..10) {
            TestFixtures.buildTrackSeries(
                linker, "grp_phone_$i", (i * 80L), endMs,
                rssiAt = { t -> TestFixtures.correlatedWave(t, -62) },
                factory = { h, t, r -> TestFixtures.phoneSighting(h, t, rssi = r) }
            )
        }

        val out = clusterer.cluster(linker.getAllTracks(), endMs, ClusterConfig())
        assertEquals(10, out.clusters.size)
        assertEquals(1, out.groups.size)
        assertEquals(10, out.groups.first().size)
        assertNotNull(out.clusters.first().groupId)
    }
}
