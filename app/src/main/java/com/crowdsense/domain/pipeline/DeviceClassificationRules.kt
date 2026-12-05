package com.crowdsense.domain.pipeline

import com.crowdsense.domain.model.DeviceClass

/**
 * Table-driven classification rules based on public Bluetooth SIG assigned numbers,
 * public company identifiers, standard GATT service UUIDs, GAP appearances,
 * Bluetooth Classic major/minor classes, and device name keywords.
 */
object DeviceClassificationRules {

    data class WeightedClassRule(
        val id: String,
        val deviceClass: DeviceClass,
        val weight: Double
    )

    data class NameKeywordRule(
        val id: String,
        val keyword: String,
        val deviceClass: DeviceClass,
        val weight: Double
    )

    data class AppearanceRangeRule(
        val id: String,
        val range: IntRange,
        val deviceClass: DeviceClass,
        val weight: Double
    )

    data class PayloadPrefixRule(
        val id: String,
        val companyId: Int,
        val firstByte: Int,
        val deviceClass: DeviceClass,
        val weight: Double
    )

    /** Public Bluetooth SIG Company Identifiers (16-bit). */
    val manufacturerRules: Map<Int, List<WeightedClassRule>> = mapOf(
        // Apple (0x004C) - phones, wearables, audio, laptops, trackers, Apple TV
        0x004C to listOf(
            WeightedClassRule("mfg_apple_phone", DeviceClass.PHONE, 0.30),
            WeightedClassRule("mfg_apple_audio", DeviceClass.AUDIO, 0.15),
            WeightedClassRule("mfg_apple_wearable", DeviceClass.WEARABLE, 0.15),
            WeightedClassRule("mfg_apple_laptop", DeviceClass.LAPTOP_TABLET, 0.12)
        ),
        // Samsung (0x0075)
        0x0075 to listOf(
            WeightedClassRule("mfg_samsung_phone", DeviceClass.PHONE, 0.30),
            WeightedClassRule("mfg_samsung_wearable", DeviceClass.WEARABLE, 0.15),
            WeightedClassRule("mfg_samsung_infra", DeviceClass.INFRASTRUCTURE, 0.12)
        ),
        // Google (0x00E0)
        0x00E0 to listOf(
            WeightedClassRule("mfg_google_phone", DeviceClass.PHONE, 0.25),
            WeightedClassRule("mfg_google_audio", DeviceClass.AUDIO, 0.20),
            WeightedClassRule("mfg_google_infra", DeviceClass.INFRASTRUCTURE, 0.15)
        ),
        // Microsoft (0x0006)
        0x0006 to listOf(
            WeightedClassRule("mfg_ms_laptop", DeviceClass.LAPTOP_TABLET, 0.40)
        ),
        // Xiaomi (0x038F)
        0x038F to listOf(
            WeightedClassRule("mfg_xiaomi_phone", DeviceClass.PHONE, 0.25),
            WeightedClassRule("mfg_xiaomi_wearable", DeviceClass.WEARABLE, 0.25)
        ),
        // Huawei (0x027D)
        0x027D to listOf(
            WeightedClassRule("mfg_huawei_phone", DeviceClass.PHONE, 0.25),
            WeightedClassRule("mfg_huawei_wearable", DeviceClass.WEARABLE, 0.20)
        ),
        // Garmin (0x0087)
        0x0087 to listOf(
            WeightedClassRule("mfg_garmin_wearable", DeviceClass.WEARABLE, 0.70)
        ),
        // Huami / Zepp / Amazfit (0x0157)
        0x0157 to listOf(
            WeightedClassRule("mfg_huami_wearable", DeviceClass.WEARABLE, 0.68)
        ),
        // Fitbit (0x02E1)
        0x02E1 to listOf(
            WeightedClassRule("mfg_fitbit_wearable", DeviceClass.WEARABLE, 0.70)
        ),
        // Polar Electro (0x006B)
        0x006B to listOf(
            WeightedClassRule("mfg_polar_wearable", DeviceClass.WEARABLE, 0.70)
        ),
        // Whoop (0x0643)
        0x0643 to listOf(
            WeightedClassRule("mfg_whoop_wearable", DeviceClass.WEARABLE, 0.70)
        ),
        // Oura (0x0781)
        0x0781 to listOf(
            WeightedClassRule("mfg_oura_wearable", DeviceClassRuleDeviceClassFix.WEARABLE, 0.70)
        ),
        // Sony (0x012D)
        0x012D to listOf(
            WeightedClassRule("mfg_sony_audio", DeviceClass.AUDIO, 0.35),
            WeightedClassRule("mfg_sony_infra", DeviceClass.INFRASTRUCTURE, 0.20)
        ),
        // Bose (0x009E)
        0x009E to listOf(
            WeightedClassRule("mfg_bose_audio", DeviceClass.AUDIO, 0.55)
        ),
        // Tile (0x00FE or Tile Inc 0x067C)
        0x067C to listOf(
            WeightedClassRule("mfg_tile_tracker", DeviceClass.TRACKER, 0.75)
        ),
        // LG Electronics (0x00C4)
        0x00C4 to listOf(
            WeightedClassRule("mfg_lg_infra", DeviceClass.INFRASTRUCTURE, 0.45)
        ),
        // Sonos (0x05A7)
        0x05A7 to listOf(
            WeightedClassRule("mfg_sonos_infra", DeviceClass.INFRASTRUCTURE, 0.75)
        ),
        // HP (0x0065)
        0x0065 to listOf(
            WeightedClassRule("mfg_hp_laptop", DeviceClass.LAPTOP_TABLET, 0.30),
            WeightedClassRule("mfg_hp_infra", DeviceClass.INFRASTRUCTURE, 0.25)
        ),
        // Lenovo (0x0171)
        0x0171 to listOf(
            WeightedClassRule("mfg_lenovo_laptop", DeviceClass.LAPTOP_TABLET, 0.45)
        ),
        // Dell (0x0078)
        0x0078 to listOf(
            WeightedClassRule("mfg_dell_laptop", DeviceClass.LAPTOP_TABLET, 0.45)
        )
    )

    /**
     * Publicly documented top-level advertisement type byte prefixes (no proprietary decryption).
     */
    val payloadPrefixRules: List<PayloadPrefixRule> = listOf(
        // Apple Continuity public type indicators (Company ID 0x004C)
        PayloadPrefixRule("apple_nearby_info", 0x004C, 0x10, DeviceClass.PHONE, 0.50),
        PayloadPrefixRule("apple_nearby_action", 0x004C, 0x0F, DeviceClass.PHONE, 0.35),
        PayloadPrefixRule("apple_handoff", 0x004C, 0x0C, DeviceClass.PHONE, 0.35),
        PayloadPrefixRule("apple_airdrop", 0x004C, 0x05, DeviceClass.PHONE, 0.35),
        PayloadPrefixRule("apple_prox_pairing", 0x004C, 0x07, DeviceClass.AUDIO, 0.65),
        PayloadPrefixRule("apple_findmy", 0x004C, 0x12, DeviceClass.TRACKER, 0.75),
        PayloadPrefixRule("apple_airplay_target", 0x004C, 0x09, DeviceClass.INFRASTRUCTURE, 0.70),
        PayloadPrefixRule("apple_ibeacon", 0x004C, 0x02, DeviceClass.INFRASTRUCTURE, 0.65)
    )

    /** Standard Bluetooth SIG 16-bit GATT / Service UUIDs (normalized lowercase 4-hex). */
    val serviceUuidRules: Map<String, List<WeightedClassRule>> = mapOf(
        // Heart Rate Service
        "180d" to listOf(WeightedClassRule("svc_heart_rate", DeviceClass.WEARABLE, 0.65)),
        // Running Speed and Cadence
        "1814" to listOf(WeightedClassRule("svc_rsc", DeviceClass.WEARABLE, 0.60)),
        // Cycling Speed and Cadence
        "1816" to listOf(WeightedClassRule("svc_csc", DeviceClass.WEARABLE, 0.55)),
        // Fitness Machine
        "1826" to listOf(WeightedClassRule("svc_ftms", DeviceClass.INFRASTRUCTURE, 0.55)),
        // Blood Pressure / Pulse Oximeter
        "1810" to listOf(WeightedClassRule("svc_bp", DeviceClass.WEARABLE, 0.50)),
        "1822" to listOf(WeightedClassRule("svc_pulse_ox", DeviceClass.WEARABLE, 0.55)),
        // Xiaomi Mi Band / Wearables
        "fee0" to listOf(WeightedClassRule("svc_miband_0", DeviceClass.WEARABLE, 0.65)),
        "fee1" to listOf(WeightedClassRule("svc_miband_1", DeviceClass.WEARABLE, 0.65)),
        // Google Fast Pair (audio accessories primarily)
        "fe2c" to listOf(
            WeightedClassRule("svc_fast_pair_audio", DeviceClass.AUDIO, 0.55),
            WeightedClassRule("svc_fast_pair_phone", DeviceClass.PHONE, 0.15)
        ),
        // Audio Sink / AVRCP / Handsfree / LE Audio
        "110b" to listOf(WeightedClassRule("svc_a2dp_sink", DeviceClass.AUDIO, 0.65)),
        "110e" to listOf(WeightedClassRule("svc_avrcp", DeviceClass.AUDIO, 0.40)),
        "111e" to listOf(WeightedClassRule("svc_handsfree", DeviceClass.AUDIO, 0.55)),
        "184e" to listOf(WeightedClassRule("svc_le_audio", DeviceClass.AUDIO, 0.65)),
        "1853" to listOf(WeightedClassRule("svc_common_audio", DeviceClass.AUDIO, 0.65)),
        // Exposure Notification (phones)
        "fd6f" to listOf(WeightedClassRule("svc_exposure_notif", DeviceClass.PHONE, 0.70)),
        // Tile / Samsung SmartTag / Find My / Eddystone beacons
        "feed" to listOf(WeightedClassRule("svc_tile", DeviceClass.TRACKER, 0.75)),
        "feec" to listOf(WeightedClassRule("svc_tile_2", DeviceClass.TRACKER, 0.75)),
        "fd5a" to listOf(WeightedClassRule("svc_smarttag", DeviceClass.TRACKER, 0.75)),
        "fd44" to listOf(WeightedClassRule("svc_apple_findmy", DeviceClass.TRACKER, 0.75)),
        "feaa" to listOf(WeightedClassRule("svc_eddystone", DeviceClass.INFRASTRUCTURE, 0.75)),
        "fe9f" to listOf(WeightedClassRule("svc_google_cast_beacon", DeviceClass.INFRASTRUCTURE, 0.65)),
        // HID
        "1812" to listOf(WeightedClassRule("svc_hid", DeviceClass.INFRASTRUCTURE, 0.40))
    )

    /** Bluetooth SIG GAP Appearance ranges. */
    val appearanceRules: List<AppearanceRangeRule> = listOf(
        AppearanceRangeRule("gap_phone", 0x0040..0x007F, DeviceClass.PHONE, 0.80),
        AppearanceRangeRule("gap_computer", 0x0080..0x00BF, DeviceClass.LAPTOP_TABLET, 0.80),
        AppearanceRangeRule("gap_watch", 0x00C0..0x00FF, DeviceClass.WEARABLE, 0.80),
        AppearanceRangeRule("gap_clock", 0x0100..0x013F, DeviceClass.INFRASTRUCTURE, 0.70),
        AppearanceRangeRule("gap_display", 0x0140..0x017F, DeviceClass.INFRASTRUCTURE, 0.75),
        AppearanceRangeRule("gap_eyeglasses", 0x0240..0x027F, DeviceClass.WEARABLE, 0.75),
        AppearanceRangeRule("gap_hr_sensor", 0x0340..0x037F, DeviceClass.WEARABLE, 0.75),
        AppearanceRangeRule("gap_hid", 0x03C0..0x03FF, DeviceClass.INFRASTRUCTURE, 0.65),
        AppearanceRangeRule("gap_audio_sink", 0x0840..0x087F, DeviceClass.AUDIO, 0.75),
        AppearanceRangeRule("gap_earbuds", 0x0940..0x097F, DeviceClass.AUDIO, 0.80)
    )

    /** Bluetooth Classic Major Device Classes (bits 12..8, masked with 0x1F00). */
    val bluetoothMajorClassRules: Map<Int, WeightedClassRule> = mapOf(
        0x0100 to WeightedClassRule("bt_major_computer", DeviceClass.LAPTOP_TABLET, 0.75),
        0x0200 to WeightedClassRule("bt_major_phone", DeviceClass.PHONE, 0.80),
        0x0300 to WeightedClassRule("bt_major_network", DeviceClass.INFRASTRUCTURE, 0.75),
        0x0400 to WeightedClassRule("bt_major_av", DeviceClass.AUDIO, 0.55),
        0x0500 to WeightedClassRule("bt_major_peripheral", DeviceClass.INFRASTRUCTURE, 0.65),
        0x0600 to WeightedClassRule("bt_major_imaging", DeviceClass.INFRASTRUCTURE, 0.80),
        0x0700 to WeightedClassRule("bt_major_wearable", DeviceClass.WEARABLE, 0.80)
    )

    /** Bluetooth Classic full Device Class codes (major + minor) that override generic AV as INFRASTRUCTURE. */
    val bluetoothDeviceClassOverrides: Map<Int, WeightedClassRule> = mapOf(
        0x0420 to WeightedClassRule("bt_dev_car_audio", DeviceClass.INFRASTRUCTURE, 0.85),
        0x0424 to WeightedClassRule("bt_dev_set_top_box", DeviceClass.INFRASTRUCTURE, 0.85),
        0x043C to WeightedClassRule("bt_dev_video_display", DeviceClass.INFRASTRUCTURE, 0.85),
        0x0414 to WeightedClassRule("bt_dev_loudspeaker", DeviceClass.INFRASTRUCTURE, 0.75),
        0x0404 to WeightedClassRule("bt_dev_wearable_headset", DeviceClass.AUDIO, 0.85),
        0x0408 to WeightedClassRule("bt_dev_handsfree", DeviceClass.AUDIO, 0.80),
        0x0418 to WeightedClassRule("bt_dev_headphones", DeviceClass.AUDIO, 0.85)
    )

    /** Case-insensitive local name / SSID keyword rules. */
    val nameKeywordRules: List<NameKeywordRule> = listOf(
        // Phones
        NameKeywordRule("kw_iphone", "iphone", DeviceClass.PHONE, 0.80),
        NameKeywordRule("kw_pixel", "pixel ", DeviceClass.PHONE, 0.75),
        NameKeywordRule("kw_galaxy_s", "galaxy s", DeviceClass.PHONE, 0.75),
        NameKeywordRule("kw_galaxy_z", "galaxy z", DeviceClass.PHONE, 0.75),
        NameKeywordRule("kw_galaxy_a", "galaxy a", DeviceClass.PHONE, 0.70),
        NameKeywordRule("kw_oneplus", "oneplus", DeviceClass.PHONE, 0.70),
        NameKeywordRule("kw_redmi", "redmi", DeviceClass.PHONE, 0.70),
        NameKeywordRule("kw_phone", "phone", DeviceClass.PHONE, 0.55),

        // Wearables
        NameKeywordRule("kw_watch", "watch", DeviceClass.WEARABLE, 0.75),
        NameKeywordRule("kw_band", "band", DeviceClass.WEARABLE, 0.65),
        NameKeywordRule("kw_garmin", "garmin", DeviceClass.WEARABLE, 0.75),
        NameKeywordRule("kw_fitbit", "fitbit", DeviceClass.WEARABLE, 0.75),
        NameKeywordRule("kw_whoop", "whoop", DeviceClass.WEARABLE, 0.75),
        NameKeywordRule("kw_oura", "oura", DeviceClass.WEARABLE, 0.75),
        NameKeywordRule("kw_amazfit", "amazfit", DeviceClass.WEARABLE, 0.75),
        NameKeywordRule("kw_forerunner", "forerunner", DeviceClass.WEARABLE, 0.75),
        NameKeywordRule("kw_fenix", "fenix", DeviceClass.WEARABLE, 0.75),

        // Audio
        NameKeywordRule("kw_airpods", "airpods", DeviceClass.AUDIO, 0.85),
        NameKeywordRule("kw_earbuds", "earbuds", DeviceClass.AUDIO, 0.80),
        NameKeywordRule("kw_buds", "buds", DeviceClass.AUDIO, 0.75),
        NameKeywordRule("kw_beats", "beats", DeviceClass.AUDIO, 0.70),
        NameKeywordRule("kw_bose_qc", "bose", DeviceClass.AUDIO, 0.65),
        NameKeywordRule("kw_headphone", "headphone", DeviceClass.AUDIO, 0.80),
        NameKeywordRule("kw_headset", "headset", DeviceClass.AUDIO, 0.75),
        NameKeywordRule("kw_jabra", "jabra", DeviceClass.AUDIO, 0.75),
        NameKeywordRule("kw_freebuds", "freebuds", DeviceClass.AUDIO, 0.80),
        NameKeywordRule("kw_sony_wh", "wh-1000", DeviceClass.AUDIO, 0.85),
        NameKeywordRule("kw_sony_wf", "wf-1000", DeviceClass.AUDIO, 0.85),

        // Laptop / Tablet
        NameKeywordRule("kw_macbook", "macbook", DeviceClass.LAPTOP_TABLET, 0.85),
        NameKeywordRule("kw_ipad", "ipad", DeviceClass.LAPTOP_TABLET, 0.85),
        NameKeywordRule("kw_thinkpad", "thinkpad", DeviceClass.LAPTOP_TABLET, 0.85),
        NameKeywordRule("kw_surface", "surface", DeviceClass.LAPTOP_TABLET, 0.75),
        NameKeywordRule("kw_chromebook", "chromebook", DeviceClass.LAPTOP_TABLET, 0.80),
        NameKeywordRule("kw_galaxy_tab", "galaxy tab", DeviceClass.LAPTOP_TABLET, 0.80),
        NameKeywordRule("kw_laptop", "laptop", DeviceClass.LAPTOP_TABLET, 0.75),
        NameKeywordRule("kw_tablet", "tablet", DeviceClass.LAPTOP_TABLET, 0.75),

        // Trackers
        NameKeywordRule("kw_airtag", "airtag", DeviceClass.TRACKER, 0.90),
        NameKeywordRule("kw_smarttag", "smarttag", DeviceClass.TRACKER, 0.90),
        NameKeywordRule("kw_tile", "tile", DeviceClass.TRACKER, 0.75),
        NameKeywordRule("kw_chipolo", "chipolo", DeviceClass.TRACKER, 0.85),
        NameKeywordRule("kw_tracker", "tracker", DeviceClass.TRACKER, 0.70),

        // Infrastructure
        NameKeywordRule("kw_tv", " tv", DeviceClass.INFRASTRUCTURE, 0.80),
        NameKeywordRule("kw_tv_suffix", "tv]", DeviceClass.INFRASTRUCTURE, 0.80),
        NameKeywordRule("kw_bravia", "bravia", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_webos", "webos", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_roku", "roku", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_chromecast", "chromecast", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_firetv", "fire tv", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_appletv", "apple tv", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_sonos", "sonos", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_homepod", "homepod", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_echo", "echo ", DeviceClass.INFRASTRUCTURE, 0.80),
        NameKeywordRule("kw_speaker", "speaker", DeviceClass.INFRASTRUCTURE, 0.75),
        NameKeywordRule("kw_soundbar", "soundbar", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_printer", "printer", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_laserjet", "laserjet", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_beacon", "beacon", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_projector", "projector", DeviceClass.INFRASTRUCTURE, 0.85),
        NameKeywordRule("kw_car", "carplay", DeviceClass.INFRASTRUCTURE, 0.80)
    )
}

private typealias DeviceClassRuleDeviceClassFix = DeviceClass
