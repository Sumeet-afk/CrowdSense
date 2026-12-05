package com.crowdsense.data.scanner

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import com.crowdsense.data.hash.AddressHasher
import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.SignalSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stage 0 Wi-Fi scanner:
 * Respects Android's foreground scan throttle (~4 scans per 2 minutes).
 * Android cannot see Wi-Fi clients, only access points.
 * Uses Wi-Fi solely for (a) portable hotspot heuristics as weak person evidence and
 * (b) a venue-environment AP fingerprint. Never counts normal routers as people.
 */
@Singleton
class WifiScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addressHasher: AddressHasher
) : ScannerSource {

    override val source: SignalSource = SignalSource.WIFI

    @SuppressLint("MissingPermission")
    override fun observeSightings(): Flow<RawSighting> = callbackFlow {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wifiManager == null || !wifiManager.isWifiEnabled) {
            close()
            return@callbackFlow
        }

        fun processResults(results: List<ScanResult>) {
            val nowMs = System.currentTimeMillis()
            for (ap in results) {
                val rawBssid = ap.BSSID ?: continue
                val ssid = extractSsid(ap)
                val isLocallyAdministered = isLocallyAdministeredMac(rawBssid)
                val hotspotScore = scoreMobileHotspot(ssid, isLocallyAdministered)
                val isHotspot = hotspotScore >= 0.25

                // Hash BSSID immediately and discard raw value
                val bssidHash = addressHasher.hash(rawBssid)

                trySend(
                    RawSighting(
                        addressHash = bssidHash,
                        timestampMs = nowMs,
                        rssi = ap.level,
                        source = SignalSource.WIFI,
                        localName = ssid,
                        wifiSsid = ssid,
                        wifiIsHotspotHeuristic = isHotspot,
                        wifiHotspotConfidence = if (isHotspot) hotspotScore else 0.0,
                        wifiFrequencyMhz = ap.frequency
                    )
                )
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                    try {
                        processResults(wifiManager.scanResults.orEmpty())
                    } catch (_: SecurityException) {
                    }
                }
            }
        }

        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        // Emit cached results immediately if available
        try {
            processResults(wifiManager.scanResults.orEmpty())
        } catch (_: SecurityException) {
        }

        // Poll at ~32s interval to stay safely within 4 scans per 2 minutes
        val scanLoop = launch {
            while (isActive) {
                if (!wifiManager.isWifiEnabled) break
                try {
                    @Suppress("DEPRECATION")
                    wifiManager.startScan()
                } catch (_: SecurityException) {
                }
                delay(32_000L)
            }
        }

        awaitClose {
            scanLoop.cancel()
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSsid(result: ScanResult): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.wifiSsid?.toString()?.removeSurrounding("\"")?.takeIf { it.isNotBlank() }
        } else {
            result.SSID?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        }
    }

    private fun isLocallyAdministeredMac(bssid: String): Boolean {
        val firstOctet = bssid.substringBefore(':').toIntOrNull(16) ?: return false
        return (firstOctet and 0x02) != 0
    }

    private fun scoreMobileHotspot(ssid: String?, locallyAdministered: Boolean): Double {
        if (ssid.isNullOrBlank()) return 0.0
        val lower = ssid.lowercase(Locale.US)
        var score = 0.0
        val phoneKeywords = listOf(
            "iphone", "ipad", "galaxy", "pixel", "androidap", "android",
            "oneplus", "xiaomi", "redmi", "poco", "moto ", "huawei", "oppo", "vivo", "hotspot"
        )
        if (phoneKeywords.any { lower.contains(it) }) {
            score += 0.35
        }
        if (lower.contains("'s ") || lower.endsWith("’s iphone") || lower.contains("phone")) {
            score += 0.25
        }
        if (locallyAdministered && score > 0.0) {
            score += 0.10
        }
        return score.coerceIn(0.0, 0.55)
    }
}
