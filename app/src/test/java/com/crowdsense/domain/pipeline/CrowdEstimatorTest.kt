package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.ClusterOutput
import com.crowdsense.domain.model.DensityLevel
import com.crowdsense.domain.model.DensityThresholds
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.PersonCluster
import com.crowdsense.domain.model.VenueProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrowdEstimatorTest {

    private val estimator = CrowdEstimator()

    @Test
    fun `scenario 8 - density thresholds map accurately`() {
        val thresholds = DensityThresholds(lowMax = 3.0, moderateMax = 10.0, busyMax = 25.0)
        assertEquals(DensityLevel.EMPTY, estimator.mapDensity(0.0, thresholds))
        assertEquals(DensityLevel.LOW, estimator.mapDensity(2.0, thresholds))
        assertEquals(DensityLevel.LOW, estimator.mapDensity(3.0, thresholds))
        assertEquals(DensityLevel.MODERATE, estimator.mapDensity(6.5, thresholds))
        assertEquals(DensityLevel.BUSY, estimator.mapDensity(18.0, thresholds))
        assertEquals(DensityLevel.CROWDED, estimator.mapDensity(30.0, thresholds))
    }

    @Test
    fun `produces probabilistic estimate and 80 percent uncertainty interval`() {
        val clusters = (1..6).map { idx ->
            PersonCluster(
                id = "person_$idx",
                anchorTrackId = "t_$idx",
                anchorClass = DeviceClass.PHONE,
                memberTrackIds = listOf("t_$idx"),
                attachments = emptyList(),
                existenceProbability = 0.95,
                hasAmbiguousAttachment = false
            )
        }
        val presenceRes = PresenceFilterResult(
            keptTracks = emptyList(),
            annotatedAllTracks = emptyList(),
            excludedStaticCount = 2,
            excludedTrackerCount = 1,
            excludedPasserByCount = 3,
            excludedBaselineCount = 0
        )

        val est = estimator.estimate(
            nowMs = 60_000L,
            clusterOutput = ClusterOutput(clusters, emptyList()),
            allTracks = emptyList(),
            activeInRangeTracks = emptyList(),
            presenceResult = presenceRes,
            venueProfile = VenueProfile(id = "default", name = "Default", coverage = 0.6, coverageUncertainty = 0.12)
        )

        // 6 * 0.95 / 0.6 = 9.5 -> ~10
        assertEquals(10, est.estimatedPeople)
        assertTrue(est.intervalLow <= est.estimatedPeople)
        assertTrue(est.intervalHigh >= est.estimatedPeople)
        assertTrue(est.intervalLow < est.intervalHigh)
        assertEquals(2, est.breakdown.excludedStaticCount)
        assertEquals(1, est.breakdown.excludedTrackerCount)
        assertEquals(3, est.breakdown.excludedPasserByCount)
    }
}
