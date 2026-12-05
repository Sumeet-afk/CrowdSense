package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.ClassificationResult
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.DeviceFingerprint
import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.SignalSource
import java.security.MessageDigest
import java.util.Locale

/**
 * Stage 1: Builds a stable non-address fingerprint and classifies each sighting
 * using the table-driven [DeviceClassificationRules]. Pure Kotlin.
 */
class DeviceClassifier(
    private val rules: DeviceClassificationRules = DeviceClassificationRules
) {

    fun classify(sighting: RawSighting): ClassificationResult {
        val fingerprint = buildFingerprint(sighting)
        val scores = mutableMapOf<DeviceClass, Double>()
        DeviceClass.entries.forEach { scores[it] = 0.0 }
        val matchedRules = mutableListOf<String>()

        fun addScore(ruleId: String, deviceClass: DeviceClass, weight: Double) {
            scores[deviceClass] = (scores[deviceClass] ?: 0.0) + weight
            matchedRules.add(ruleId)
        }

        // Wi-Fi observations: only portable hotspots act as weak phone evidence; normal APs are infrastructure.
        if (sighting.source == SignalSource.WIFI) {
            if (sighting.wifiIsHotspotHeuristic) {
                val conf = sighting.wifiHotspotConfidence.coerceIn(0.2, 0.55)
                addScore("wifi_hotspot_heuristic", DeviceClass.PHONE, conf)
                return ClassificationResult(
                    deviceClass = DeviceClass.PHONE,
                    confidence = conf,
                    classScores = scores,
                    fingerprint = fingerprint,
                    matchedRules = matchedRules
                )
            } else {
                addScore("wifi_static_ap", DeviceClass.INFRASTRUCTURE, 0.90)
                return ClassificationResult(
                    deviceClass = DeviceClass.INFRASTRUCTURE,
                    confidence = 0.90,
                    classScores = scores,
                    fingerprint = fingerprint,
                    matchedRules = matchedRules
                )
            }
        }

        // 1. Manufacturer IDs & payload prefixes
        for ((companyId, payload) in sighting.manufacturerData) {
            rules.manufacturerRules[companyId]?.forEach { rule ->
                addScore(rule.id, rule.deviceClass, rule.weight)
            }
            val firstByte = payload.firstOrNull()
            if (firstByte != null) {
                rules.payloadPrefixRules
                    .filter { it.companyId == companyId && it.firstByte == firstByte }
                    .forEach { rule ->
                        addScore(rule.id, rule.deviceClass, rule.weight)
                    }
            }
        }

        // 2. Service UUIDs & Service Data keys
        val normalizedUuids = (sighting.serviceUuids + sighting.serviceDataKeys)
            .map { normalizeUuid16(it) }
            .toSet()
        for (uuid in normalizedUuids) {
            rules.serviceUuidRules[uuid]?.forEach { rule ->
                addScore(rule.id, rule.deviceClass, rule.weight)
            }
        }

        // 3. GAP Appearance
        sighting.appearance?.let { app ->
            rules.appearanceRules
                .filter { app in it.range }
                .forEach { rule ->
                    addScore(rule.id, rule.deviceClass, rule.weight)
                }
        }

        // 4. Bluetooth Classic Major & Minor Device Class
        sighting.bluetoothDeviceClass?.let { devClass ->
            rules.bluetoothDeviceClassOverrides[devClass]?.let { rule ->
                addScore(rule.id, rule.deviceClass, rule.weight)
            }
        }
        sighting.bluetoothMajorClass?.let { majorClass ->
            rules.bluetoothMajorClassRules[majorClass]?.let { rule ->
                addScore(rule.id, rule.deviceClass, rule.weight)
            }
        }

        // 5. Name keyword rules (word/substring heuristics)
        val normalizedName = sighting.localName?.trim()?.lowercase(Locale.US)
        if (!normalizedName.isNullOrEmpty()) {
            // Exact/boundary-friendly check for "tv"
            if (normalizedName == "tv" || normalizedName.startsWith("tv ") || normalizedName.endsWith(" tv")) {
                addScore("kw_exact_tv", DeviceClass.INFRASTRUCTURE, 0.80)
            }
            for (rule in rules.nameKeywordRules) {
                if (normalizedName.contains(rule.keyword)) {
                    addScore(rule.id, rule.deviceClass, rule.weight)
                }
            }
        }

        val bestEntry = scores
            .filterKeys { it != DeviceClass.UNKNOWN }
            .maxByOrNull { it.value }

        val bestClass: DeviceClass
        val confidence: Double
        if (bestEntry == null || bestEntry.value < 0.25) {
            bestClass = DeviceClass.UNKNOWN
            confidence = 0.25
        } else {
            bestClass = bestEntry.key
            val totalPositive = scores.values.sum().coerceAtLeast(1e-6)
            val dominance = bestEntry.value / totalPositive
            val rawMag = (bestEntry.value / (bestEntry.value + 0.35)).coerceIn(0.0, 0.99)
            confidence = (0.65 * rawMag + 0.35 * dominance).coerceIn(0.30, 0.98)
        }

        return ClassificationResult(
            deviceClass = bestClass,
            confidence = confidence,
            classScores = scores,
            fingerprint = fingerprint,
            matchedRules = matchedRules
        )
    }

    fun buildFingerprint(sighting: RawSighting): DeviceFingerprint {
        val sortedMfg = sighting.manufacturerData.keys.sorted()
        val prefixes = sortedMfg.associateWith { id ->
            sighting.manufacturerData[id].orEmpty().take(8)
        }
        val normUuids = sighting.serviceUuids.map { normalizeUuid16(it) }.toSortedSet()
        val normDataKeys = sighting.serviceDataKeys.map { normalizeUuid16(it) }.toSortedSet()
        val namePattern = normalizeNamePattern(sighting.localName ?: sighting.wifiSsid)
        val intervalBucket = sighting.estimatedAdvIntervalMs?.let { ((it + 25L) / 50L) * 50L }

        val isDistinguishing = prefixes.values.any { it.isNotEmpty() } ||
            normUuids.isNotEmpty() ||
            normDataKeys.isNotEmpty() ||
            sighting.appearance != null ||
            namePattern != null ||
            sighting.bluetoothMajorClass != null ||
            sighting.bluetoothDeviceClass != null ||
            (sighting.source == SignalSource.WIFI && sighting.wifiSsid != null)

        val canonical = buildString {
            append(sighting.source.name).append('|')
            append(sortedMfg.joinToString(",") { id ->
                "$id:${prefixes[id].orEmpty().joinToString(".")}"
            }).append('|')
            append(normUuids.joinToString(",")).append('|')
            append(normDataKeys.joinToString(",")).append('|')
            append(sighting.txPowerLevel ?: "").append('|')
            append(sighting.advertisingFlags ?: "").append('|')
            append(sighting.appearance ?: "").append('|')
            append(namePattern ?: "").append('|')
            append(intervalBucket ?: "").append('|')
            append(sighting.bluetoothMajorClass ?: "").append('|')
            append(sighting.bluetoothDeviceClass ?: "")
        }

        val sigHash = sha256Hex(canonical).take(24)

        return DeviceFingerprint(
            signature = sigHash,
            source = sighting.source,
            manufacturerIds = sortedMfg.toSet(),
            payloadPrefixes = prefixes,
            serviceUuids = normUuids,
            serviceDataKeys = normDataKeys,
            txPowerLevel = sighting.txPowerLevel,
            advertisingFlags = sighting.advertisingFlags,
            appearance = sighting.appearance,
            namePattern = namePattern,
            advIntervalBucketMs = intervalBucket,
            bluetoothMajorClass = sighting.bluetoothMajorClass,
            bluetoothDeviceClass = sighting.bluetoothDeviceClass,
            isDistinguishing = isDistinguishing
        )
    }

    private fun normalizeNamePattern(rawName: String?): String? {
        if (rawName.isNullOrBlank()) return null
        // Collapse digits so "Device 12" and similar patterns keep stable structure, while preserving exact model cues
        return rawName.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
    }

    private fun normalizeUuid16(uuid: String): String {
        val cleaned = uuid.trim().lowercase(Locale.US).removePrefix("0x")
        return if (cleaned.length >= 8 && cleaned.endsWith("-0000-1000-8000-00805f9b34fb")) {
            cleaned.substring(4, 8)
        } else if (cleaned.length == 8 && cleaned.startsWith("0000")) {
            cleaned.substring(4, 8)
        } else {
            cleaned
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
