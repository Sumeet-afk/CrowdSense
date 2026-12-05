package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.SignalSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceClassifierTest {

    private val classifier = DeviceClassifier()

    @Test
    fun `classifies phone, wearable, audio, laptop, tracker, and infrastructure accurately`() {
        val phone = classifier.classify(TestFixtures.phoneSighting("h1", 1000L))
        val watch = classifier.classify(TestFixtures.watchSighting("h2", 1000L))
        val earbuds = classifier.classify(TestFixtures.earbudSighting("h3", 1000L))
        val laptop = classifier.classify(TestFixtures.laptopSighting("h4", 1000L))
        val tracker = classifier.classify(TestFixtures.trackerSighting("h5", 1000L))
        val tv = classifier.classify(TestFixtures.tvSighting("h6", 1000L))
        val speaker = classifier.classify(TestFixtures.speakerSighting("h7", 1000L))

        assertEquals(DeviceClass.PHONE, phone.deviceClass)
        assertTrue(phone.confidence >= 0.6)
        assertEquals(DeviceClass.WEARABLE, watch.deviceClass)
        assertEquals(DeviceClass.AUDIO, earbuds.deviceClass)
        assertEquals(DeviceClass.LAPTOP_TABLET, laptop.deviceClass)
        assertEquals(DeviceClass.TRACKER, tracker.deviceClass)
        assertEquals(DeviceClass.INFRASTRUCTURE, tv.deviceClass)
        assertEquals(DeviceClass.INFRASTRUCTURE, speaker.deviceClass)
    }

    @Test
    fun `wifi hotspot is weak phone evidence while normal router is infrastructure`() {
        val hotspot = classifier.classify(
            RawSighting(
                addressHash = "w1",
                timestampMs = 1000L,
                rssi = -60,
                source = SignalSource.WIFI,
                wifiSsid = "iPhone 15",
                wifiIsHotspotHeuristic = true,
                wifiHotspotConfidence = 0.35
            )
        )
        val router = classifier.classify(
            RawSighting(
                addressHash = "w2",
                timestampMs = 1000L,
                rssi = -55,
                source = SignalSource.WIFI,
                wifiSsid = "CafeGuestWiFi",
                wifiIsHotspotHeuristic = false
            )
        )
        assertEquals(DeviceClass.PHONE, hotspot.deviceClass)
        assertTrue(hotspot.confidence <= 0.55)
        assertEquals(DeviceClass.INFRASTRUCTURE, router.deviceClass)
    }

    @Test
    fun `fingerprint ignores address hash and marks bare random ads as non-distinguishing`() {
        val s1 = TestFixtures.phoneSighting("addr_a", 1000L)
        val s2 = TestFixtures.phoneSighting("addr_b", 2000L)
        val r1 = classifier.classify(s1)
        val r2 = classifier.classify(s2)

        assertEquals(r1.fingerprint.signature, r2.fingerprint.signature)
        assertTrue(r1.fingerprint.isDistinguishing)

        val bare = classifier.classify(TestFixtures.unknownSighting("addr_c", 1000L, distinguishing = false))
        assertEquals(DeviceClass.UNKNOWN, bare.deviceClass)
        assertFalse(bare.fingerprint.isDistinguishing)

        val otherPhone = classifier.classify(
            TestFixtures.phoneSighting("addr_d", 1000L, payload = listOf(0x10, 0x05, 0x99, 0x88))
        )
        assertNotEquals(r1.fingerprint.signature, otherPhone.fingerprint.signature)
    }
}
