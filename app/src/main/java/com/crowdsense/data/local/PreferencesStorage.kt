package com.crowdsense.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.HistoryRetention
import com.crowdsense.domain.model.RangePreset
import com.crowdsense.domain.model.ScanSettings
import com.crowdsense.domain.model.ScanSchedule
import com.crowdsense.domain.model.DaySchedule
import java.time.DayOfWeek
import java.time.LocalTime
import com.crowdsense.domain.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.crowdSenseDataStore: DataStore<Preferences> by preferencesDataStore(name = "crowdsense_prefs")

private fun readSchedule(autoStart: Boolean, encoded: String?): ScanSchedule {
    val days = DayOfWeek.entries.associateWith { DaySchedule() }.toMutableMap()
    encoded.orEmpty().split(";").filter { it.isNotBlank() }.forEach { row ->
        val parts = row.split(",")
        if (parts.size == 4) runCatching {
            val day = DayOfWeek.of(parts[0].toInt())
            days[day] = DaySchedule(parts[1].toBoolean(), LocalTime.parse(parts[2]), LocalTime.parse(parts[3]))
        }
    }
    return ScanSchedule(autoStart, days)
}

@Singleton
class PreferencesStorage @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val CONSENT_ACCEPTED = booleanPreferencesKey("consent_accepted")
        val WALKTHROUGH_COMPLETED = booleanPreferencesKey("walkthrough_completed")
        val SCAN_WINDOW_SEC = intPreferencesKey("scan_window_sec")
        val DWELL_SEC = intPreferencesKey("dwell_sec")
        val MIN_SIGHTINGS = intPreferencesKey("min_sightings")
        val RANGE_PRESET = stringPreferencesKey("range_preset")
        val CUSTOM_RSSI = intPreferencesKey("custom_rssi")
        val ENABLE_BLE = booleanPreferencesKey("enable_ble")
        val ENABLE_CLASSIC_BT = booleanPreferencesKey("enable_classic_bt")
        val ENABLE_WIFI = booleanPreferencesKey("enable_wifi")
        val INCLUDE_TRACKERS = booleanPreferencesKey("include_trackers")
        val EXCLUDE_STATIC = booleanPreferencesKey("exclude_static")
        val ATTACH_THRESHOLD = doublePreferencesKey("attach_threshold")
        val SHOW_GROUP_BREAKDOWN = booleanPreferencesKey("show_group_breakdown")
        val GROUP_MODE_ENABLED = booleanPreferencesKey("group_mode_enabled")
        val LEARNING_MODE_ENABLED = booleanPreferencesKey("learning_mode_enabled")
        val DEMO_MODE_ENABLED = booleanPreferencesKey("demo_mode_enabled")
        val MANUAL_OVERRIDE = intPreferencesKey("manual_override")
        val HAS_MANUAL_OVERRIDE = booleanPreferencesKey("has_manual_override")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HISTORY_RETENTION = stringPreferencesKey("history_retention")
        val AUTO_START_ENABLED = booleanPreferencesKey("auto_start_enabled")
        val SCHEDULE_DAYS = stringPreferencesKey("schedule_days")
        val SCHEDULE_TIP_SEEN = booleanPreferencesKey("schedule_tip_seen")
        val AUTO_EXPORT_DAILY = booleanPreferencesKey("auto_export_daily")
        val REPORT_FOLDER_URI = stringPreferencesKey("report_folder_uri")
        val ACTIVE_VENUE_ID = stringPreferencesKey("active_venue_id")
        val PROB_PHONE = doublePreferencesKey("prob_phone")
        val PROB_WEARABLE = doublePreferencesKey("prob_wearable")
        val PROB_AUDIO = doublePreferencesKey("prob_audio")
        val PROB_LAPTOP = doublePreferencesKey("prob_laptop")
        val PROB_UNKNOWN = doublePreferencesKey("prob_unknown")
    }

    val consentAccepted: Flow<Boolean> = context.crowdSenseDataStore.data.map { prefs ->
        prefs[Keys.CONSENT_ACCEPTED] ?: false
    }

    val walkthroughCompleted: Flow<Boolean> = context.crowdSenseDataStore.data.map { prefs ->
        prefs[Keys.WALKTHROUGH_COMPLETED] ?: false
    }

    val settings: Flow<ScanSettings> = context.crowdSenseDataStore.data.map { prefs ->
        val rangePreset = prefs[Keys.RANGE_PRESET]?.let { name ->
            RangePreset.entries.firstOrNull { it.name == name }
        } ?: RangePreset.MEDIUM

        val themeMode = prefs[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.SYSTEM

        val probs = mapOf(
            DeviceClass.PHONE to (prefs[Keys.PROB_PHONE] ?: 0.95),
            DeviceClass.WEARABLE to (prefs[Keys.PROB_WEARABLE] ?: 0.70),
            DeviceClass.AUDIO to (prefs[Keys.PROB_AUDIO] ?: 0.70),
            DeviceClass.LAPTOP_TABLET to (prefs[Keys.PROB_LAPTOP] ?: 0.85),
            DeviceClass.UNKNOWN to (prefs[Keys.PROB_UNKNOWN] ?: 0.40)
        )

        val manualOverride = if (prefs[Keys.HAS_MANUAL_OVERRIDE] == true) {
            prefs[Keys.MANUAL_OVERRIDE]
        } else {
            null
        }

        val historyRetention = prefs[Keys.HISTORY_RETENTION]?.let { name ->
            HistoryRetention.entries.firstOrNull { it.name == name }
        } ?: HistoryRetention.DAYS_30

        ScanSettings(
            scanWindowSeconds = prefs[Keys.SCAN_WINDOW_SEC] ?: 120,
            dwellSeconds = prefs[Keys.DWELL_SEC] ?: 8,
            minSightings = prefs[Keys.MIN_SIGHTINGS] ?: 3,
            rangePreset = rangePreset,
            customRssiThresholdDbm = prefs[Keys.CUSTOM_RSSI] ?: -80,
            enableBle = prefs[Keys.ENABLE_BLE] ?: true,
            enableClassicBt = prefs[Keys.ENABLE_CLASSIC_BT] ?: true,
            enableWifi = prefs[Keys.ENABLE_WIFI] ?: true,
            includeTrackers = prefs[Keys.INCLUDE_TRACKERS] ?: false,
            excludeStatic = prefs[Keys.EXCLUDE_STATIC] ?: true,
            attachThreshold = prefs[Keys.ATTACH_THRESHOLD] ?: 0.60,
            showGroupBreakdown = prefs[Keys.SHOW_GROUP_BREAKDOWN] ?: true,
            groupModeEnabled = prefs[Keys.GROUP_MODE_ENABLED] ?: false,
            learningModeEnabled = prefs[Keys.LEARNING_MODE_ENABLED] ?: false,
            demoModeEnabled = prefs[Keys.DEMO_MODE_ENABLED] ?: false,
            manualHeadcountOverride = manualOverride,
            themeMode = themeMode,
            historyRetention = historyRetention,
            scanSchedule = readSchedule(prefs[Keys.AUTO_START_ENABLED] ?: false, prefs[Keys.SCHEDULE_DAYS]),
            scheduleTipSeen = prefs[Keys.SCHEDULE_TIP_SEEN] ?: false,
            autoExportDailyReport = prefs[Keys.AUTO_EXPORT_DAILY] ?: false,
            reportFolderUri = prefs[Keys.REPORT_FOLDER_URI],
            activeVenueId = prefs[Keys.ACTIVE_VENUE_ID] ?: "default",
            classExistenceProbs = probs
        )
    }

    suspend fun setConsentAccepted(accepted: Boolean) {
        context.crowdSenseDataStore.edit { it[Keys.CONSENT_ACCEPTED] = accepted }
    }

    suspend fun setWalkthroughCompleted(completed: Boolean) {
        context.crowdSenseDataStore.edit { it[Keys.WALKTHROUGH_COMPLETED] = completed }
    }

    suspend fun updateSettings(transform: (ScanSettings) -> ScanSettings) {
        context.crowdSenseDataStore.edit { prefs ->
            val current = ScanSettings(
                scanWindowSeconds = prefs[Keys.SCAN_WINDOW_SEC] ?: 120,
                dwellSeconds = prefs[Keys.DWELL_SEC] ?: 8,
                minSightings = prefs[Keys.MIN_SIGHTINGS] ?: 3,
                rangePreset = prefs[Keys.RANGE_PRESET]?.let { name ->
                    RangePreset.entries.firstOrNull { it.name == name }
                } ?: RangePreset.MEDIUM,
                customRssiThresholdDbm = prefs[Keys.CUSTOM_RSSI] ?: -80,
                enableBle = prefs[Keys.ENABLE_BLE] ?: true,
                enableClassicBt = prefs[Keys.ENABLE_CLASSIC_BT] ?: true,
                enableWifi = prefs[Keys.ENABLE_WIFI] ?: true,
                includeTrackers = prefs[Keys.INCLUDE_TRACKERS] ?: false,
                excludeStatic = prefs[Keys.EXCLUDE_STATIC] ?: true,
                attachThreshold = prefs[Keys.ATTACH_THRESHOLD] ?: 0.60,
                showGroupBreakdown = prefs[Keys.SHOW_GROUP_BREAKDOWN] ?: true,
                groupModeEnabled = prefs[Keys.GROUP_MODE_ENABLED] ?: false,
                learningModeEnabled = prefs[Keys.LEARNING_MODE_ENABLED] ?: false,
                demoModeEnabled = prefs[Keys.DEMO_MODE_ENABLED] ?: false,
                manualHeadcountOverride = if (prefs[Keys.HAS_MANUAL_OVERRIDE] == true) {
                    prefs[Keys.MANUAL_OVERRIDE]
                } else {
                    null
                },
                themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                    ThemeMode.entries.firstOrNull { it.name == name }
                } ?: ThemeMode.SYSTEM,
                historyRetention = prefs[Keys.HISTORY_RETENTION]?.let { name ->
                    HistoryRetention.entries.firstOrNull { it.name == name }
                } ?: HistoryRetention.DAYS_30,
                scanSchedule = readSchedule(prefs[Keys.AUTO_START_ENABLED] ?: false, prefs[Keys.SCHEDULE_DAYS]),
            scheduleTipSeen = prefs[Keys.SCHEDULE_TIP_SEEN] ?: false,
            autoExportDailyReport = prefs[Keys.AUTO_EXPORT_DAILY] ?: false,
            reportFolderUri = prefs[Keys.REPORT_FOLDER_URI],
                activeVenueId = prefs[Keys.ACTIVE_VENUE_ID] ?: "default",
                classExistenceProbs = mapOf(
                    DeviceClass.PHONE to (prefs[Keys.PROB_PHONE] ?: 0.95),
                    DeviceClass.WEARABLE to (prefs[Keys.PROB_WEARABLE] ?: 0.70),
                    DeviceClass.AUDIO to (prefs[Keys.PROB_AUDIO] ?: 0.70),
                    DeviceClass.LAPTOP_TABLET to (prefs[Keys.PROB_LAPTOP] ?: 0.85),
                    DeviceClass.UNKNOWN to (prefs[Keys.PROB_UNKNOWN] ?: 0.40)
                )
            )
            val next = transform(current)
            prefs[Keys.SCAN_WINDOW_SEC] = next.scanWindowSeconds
            prefs[Keys.DWELL_SEC] = next.dwellSeconds
            prefs[Keys.MIN_SIGHTINGS] = next.minSightings
            prefs[Keys.RANGE_PRESET] = next.rangePreset.name
            prefs[Keys.CUSTOM_RSSI] = next.customRssiThresholdDbm
            prefs[Keys.ENABLE_BLE] = next.enableBle
            prefs[Keys.ENABLE_CLASSIC_BT] = next.enableClassicBt
            prefs[Keys.ENABLE_WIFI] = next.enableWifi
            prefs[Keys.INCLUDE_TRACKERS] = next.includeTrackers
            prefs[Keys.EXCLUDE_STATIC] = next.excludeStatic
            prefs[Keys.ATTACH_THRESHOLD] = next.attachThreshold
            prefs[Keys.SHOW_GROUP_BREAKDOWN] = next.showGroupBreakdown
            prefs[Keys.GROUP_MODE_ENABLED] = next.groupModeEnabled
            prefs[Keys.LEARNING_MODE_ENABLED] = next.learningModeEnabled
            prefs[Keys.DEMO_MODE_ENABLED] = next.demoModeEnabled
            if (next.manualHeadcountOverride != null) {
                prefs[Keys.HAS_MANUAL_OVERRIDE] = true
                prefs[Keys.MANUAL_OVERRIDE] = next.manualHeadcountOverride
            } else {
                prefs[Keys.HAS_MANUAL_OVERRIDE] = false
                prefs.remove(Keys.MANUAL_OVERRIDE)
            }
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.HISTORY_RETENTION] = next.historyRetention.name
            prefs[Keys.AUTO_START_ENABLED] = next.scanSchedule.autoStartEnabled
            prefs[Keys.SCHEDULE_TIP_SEEN] = next.scheduleTipSeen
            prefs[Keys.SCHEDULE_DAYS] = next.scanSchedule.days.entries.joinToString(";") { (day, value) ->
                "${day.value},${value.enabled},${value.startTime},${value.stopTime}"
            }
            prefs[Keys.AUTO_EXPORT_DAILY] = next.autoExportDailyReport
            next.reportFolderUri?.let { prefs[Keys.REPORT_FOLDER_URI] = it } ?: prefs.remove(Keys.REPORT_FOLDER_URI)
            prefs[Keys.ACTIVE_VENUE_ID] = next.activeVenueId
            prefs[Keys.PROB_PHONE] = next.classExistenceProbs[DeviceClass.PHONE] ?: 0.95
            prefs[Keys.PROB_WEARABLE] = next.classExistenceProbs[DeviceClass.WEARABLE] ?: 0.70
            prefs[Keys.PROB_AUDIO] = next.classExistenceProbs[DeviceClass.AUDIO] ?: 0.70
            prefs[Keys.PROB_LAPTOP] = next.classExistenceProbs[DeviceClass.LAPTOP_TABLET] ?: 0.85
            prefs[Keys.PROB_UNKNOWN] = next.classExistenceProbs[DeviceClass.UNKNOWN] ?: 0.40
        }
    }
}
