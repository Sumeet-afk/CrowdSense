package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.ScanSettings
import com.crowdsense.domain.model.VenueProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrowdPipelineIntegrationTest {

    @Test
    fun `scenario 10 end-to-end - four identical correlated phones produce 4 tracks, 4 clusters, 0 links`() {
        val pipeline = CrowdPipeline()
        val settings = ScanSettings(scanWindowSeconds = 120, dwellSeconds = 8, minSightings = 3)
        val venue = VenueProfile(id = "default", name = "Default", coverage = 0.95)

        for (t in 0L..45_000L step 1_000L) {
            for (i in 1..4) {
                val rssi = TestFixtures.correlatedWave(t, baseRssi = -63)
                pipeline.ingest(
                    TestFixtures.phoneSighting("same_model_phone_$i", t + i * 50L, rssi = rssi),
                    settings
                )
            }
        }

        val result = pipeline.evaluate(45_000L, settings, venue)
        assertEquals(4, result.activeTracks.size)
        assertEquals(4, result.clusterOutput.clusters.size)
        assertEquals(1, result.clusterOutput.groups.size)
        assertEquals(4, result.clusterOutput.groups.first().size)
        assertTrue(result.recentLinkDecisions.none { it.accepted })
        assertEquals(4, result.estimate.estimatedPeople)
    }

    @Test
    fun `empty room baseline excludes recorded infrastructure fingerprints`() {
        val pipeline = CrowdPipeline()
        val settings = ScanSettings(scanWindowSeconds = 120, dwellSeconds = 8, minSightings = 3)

        // Room currently has a beacon-like unknown device and a phone
        for (t in 0L..15_000L step 1_000L) {
            pipeline.ingest(
                TestFixtures.unknownSighting("room_device_1", t, rssi = -60, distinguishing = true),
                settings
            )
        }
        val baseline = pipeline.captureBaselineFingerprints(15_000L, settings)
        assertTrue(baseline.isNotEmpty())

        // Later, same device + 1 real visitor phone
        for (t in 20_000L..35_000L step 1_000L) {
            pipeline.ingest(
                TestFixtures.unknownSighting("room_device_1_rotated", t, rssi = -60, distinguishing = true),
                settings
            )
            pipeline.ingest(
                TestFixtures.phoneSighting("visitor_phone", t, rssi = -62),
                settings
            )
        }

        val venueWithBaseline = VenueProfile(
            id = "office",
            name = "Office",
            coverage = 0.95,
            baselineFingerprints = baseline
        )
        val result = pipeline.evaluate(35_000L, settings, venueWithBaseline)
        assertEquals(1, result.clusterOutput.clusters.size)
        assertEquals(1, result.estimate.breakdown.excludedBaselineCount)
    }
}
