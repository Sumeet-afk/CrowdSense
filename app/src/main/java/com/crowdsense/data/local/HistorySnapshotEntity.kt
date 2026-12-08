package com.crowdsense.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.crowdsense.domain.model.DeviceClass
import org.json.JSONObject

/**
 * Aggregate 1-minute crowd snapshot persisted locally in Room.
 * Strictly stores aggregate counts only — never MAC/BSSID addresses or device identifiers.
 */
@Entity(tableName = "history_snapshots")
data class HistorySnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long,
    val estimatedPeople: Int,
    val intervalLow: Int,
    val intervalHigh: Int,
    val detectedPeople: Double,
    val confidenceLabel: String,
    val densityLabel: String,
    val perClassCountsJson: String,
    val groupCount: Int,
    val wifiHotspotCount: Int,
    val wifiApCount: Int,
    val venueId: String,
    val arrivals: Int = 0,
    val departures: Int = 0,
    val devicesPresent: Int = 0,
    val scanActivePercent: Int = 100,
    val sessionId: String = ""
) {
    fun parsePerClassCounts(): Map<DeviceClass, Int> {
        val result = mutableMapOf<DeviceClass, Int>()
        if (perClassCountsJson.isBlank()) return result
        return try {
            val obj = JSONObject(perClassCountsJson)
            for (cls in DeviceClass.entries) {
                if (obj.has(cls.name)) {
                    result[cls] = obj.optInt(cls.name, 0)
                }
            }
            result
        } catch (_: Exception) {
            result
        }
    }

    companion object {
        fun encodePerClassCounts(counts: Map<DeviceClass, Int>): String {
            val obj = JSONObject()
            counts.forEach { (cls, count) -> obj.put(cls.name, count) }
            return obj.toString()
        }
    }
}
