package com.crowdsense.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.VenueProfile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-venue calibration and empty-room baseline fingerprints (no hardware addresses).
 */
@Entity(tableName = "venue_profiles")
data class VenueProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coverage: Double,
    val coverageUncertainty: Double,
    val isCalibrated: Boolean,
    val calibrationSampleCount: Int = 0,
    val classWeightMultipliersJson: String,
    val baselineFingerprintsJson: String,
    val updatedAtMs: Long
) {
    fun toDomain(): VenueProfile {
        val weights = mutableMapOf<DeviceClass, Double>()
        if (classWeightMultipliersJson.isNotBlank()) {
            try {
                val obj = JSONObject(classWeightMultipliersJson)
                for (cls in DeviceClass.entries) {
                    if (obj.has(cls.name)) {
                        weights[cls] = obj.optDouble(cls.name, 1.0)
                    }
                }
            } catch (_: Exception) {
            }
        }
        val baselines = mutableSetOf<String>()
        if (baselineFingerprintsJson.isNotBlank()) {
            try {
                val arr = JSONArray(baselineFingerprintsJson)
                for (i in 0 until arr.length()) {
                    baselines.add(arr.getString(i))
                }
            } catch (_: Exception) {
            }
        }
        return VenueProfile(
            id = id,
            name = name,
            coverage = coverage,
            coverageUncertainty = coverageUncertainty,
            isCalibrated = isCalibrated,
            calibrationSampleCount = calibrationSampleCount,
            classWeightMultipliers = weights,
            baselineFingerprints = baselines,
            updatedAtMs = updatedAtMs
        )
    }

    companion object {
        fun fromDomain(profile: VenueProfile): VenueProfileEntity {
            val weightsObj = JSONObject()
            profile.classWeightMultipliers.forEach { (cls, mult) ->
                weightsObj.put(cls.name, mult)
            }
            val baselinesArr = JSONArray()
            profile.baselineFingerprints.sorted().forEach { baselinesArr.put(it) }
            return VenueProfileEntity(
                id = profile.id,
                name = profile.name,
                coverage = profile.coverage,
                coverageUncertainty = profile.coverageUncertainty,
                isCalibrated = profile.isCalibrated,
                calibrationSampleCount = profile.calibrationSampleCount,
                classWeightMultipliersJson = weightsObj.toString(),
                baselineFingerprintsJson = baselinesArr.toString(),
                updatedAtMs = profile.updatedAtMs
            )
        }
    }
}
