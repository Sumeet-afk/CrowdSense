package com.crowdsense.data.scanner

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stage 0 BLE scanner:
 * - SCAN_MODE_LOW_LATENCY, no ScanFilters
 * - Periodically restarts scan to avoid OS throttling / 30-min opportunistic timeout
 * - Parses full ScanRecord: manufacturer IDs + first 8 bytes, service UUIDs, service data keys,
 *   TX power level, flags, GAP appearance, local name, isConnectable, RSSI.
 * - Immediately hashes MAC address with per-session salt and discards raw address.
 */
@Singleton
class BleScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addressHasher: AddressHasher
) : ScannerSource {

    override val source: SignalSource = SignalSource.BLE

    @SuppressLint("MissingPermission")
    override fun observeSightings(): Flow<RawSighting> = callbackFlow {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            close()
            return@callbackFlow
        }

        val lastSeenByHash = LinkedHashMap<String, Long>(256, 0.75f, true)

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                emitResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                for (result in results) {
                    emitResult(result)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                // Keep flow alive; periodic restart job will attempt recovery if adapter remains on
            }

            private fun emitResult(result: ScanResult) {
                val rawAddr = result.device?.address ?: return
                val addressHash = addressHasher.hash(rawAddr)
                val nowMs = System.currentTimeMillis()

                val prevTs = synchronized(lastSeenByHash) {
                    val prev = lastSeenByHash[addressHash]
                    lastSeenByHash[addressHash] = nowMs
                    if (lastSeenByHash.size > 512) {
                        val oldest = lastSeenByHash.keys.firstOrNull()
                        if (oldest != null) lastSeenByHash.remove(oldest)
                    }
                    prev
                }
                val intervalMs = if (prevTs != null && nowMs - prevTs in 50L..5_000L) {
                    nowMs - prevTs
                } else {
                    null
                }

                val record = result.scanRecord
                val manufacturerMap = mutableMapOf<Int, List<Int>>()
                val sparseMfg = record?.manufacturerSpecificData
                if (sparseMfg != null) {
                    for (i in 0 until sparseMfg.size()) {
                        val companyId = sparseMfg.keyAt(i)
                        val data = sparseMfg.valueAt(i)
                        if (data != null) {
                            manufacturerMap[companyId] = data.take(8).map { it.toInt() and 0xFF }
                        }
                    }
                }

                val serviceUuids = record?.serviceUuids
                    ?.map { it.uuid.toString().lowercase() }
                    ?.toSet()
                    ?: emptySet()

                val serviceDataKeys = record?.serviceData
                    ?.keys
                    ?.map { it.uuid.toString().lowercase() }
                    ?.toSet()
                    ?: emptySet()

                val txPower = record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE }
                val flags = record?.advertiseFlags?.takeIf { it >= 0 }
                val appearance = record?.bytes?.let { parseGapAppearance(it) }
                val localName = try {
                    record?.deviceName ?: result.device?.name
                } catch (_: SecurityException) {
                    record?.deviceName
                }

                val connectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    result.isConnectable
                } else {
                    null
                }

                trySend(
                    RawSighting(
                        addressHash = addressHash,
                        timestampMs = nowMs,
                        rssi = result.rssi,
                        source = SignalSource.BLE,
                        manufacturerData = manufacturerMap,
                        serviceUuids = serviceUuids,
                        serviceDataKeys = serviceDataKeys,
                        txPowerLevel = txPower,
                        advertisingFlags = flags,
                        appearance = appearance,
                        localName = localName,
                        isConnectable = connectable,
                        estimatedAdvIntervalMs = intervalMs
                    )
                )
            }
        }

        val scanSettings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0L)
            .build()

        var isScanning = false

        fun startBle(): Boolean {
            val scanner = adapter.bluetoothLeScanner ?: return false
            return try {
                scanner.startScan(null, scanSettings, callback)
                isScanning = true
                true
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalStateException) {
                false
            }
        }

        fun stopBle() {
            if (!isScanning) return
            try {
                adapter.bluetoothLeScanner?.stopScan(callback)
            } catch (_: SecurityException) {
            } catch (_: IllegalStateException) {
            } finally {
                isScanning = false
            }
        }

        if (!startBle()) {
            close()
            return@callbackFlow
        }

        // Periodic scan restart every 4 minutes to prevent throttling / long-scan timeouts
        val restartJob = launch {
            while (isActive) {
                delay(240_000L)
                if (!adapter.isEnabled) break
                stopBle()
                delay(400L)
                startBle()
            }
        }

        awaitClose {
            restartJob.cancel()
            stopBle()
        }
    }

    /**
     * Parses GAP Appearance (AD Type 0x19, 16-bit little-endian) from raw BLE LTV advertisement bytes.
     */
    private fun parseGapAppearance(bytes: ByteArray): Int? {
        var idx = 0
        while (idx < bytes.size) {
            val length = bytes[idx].toInt() and 0xFF
            if (length == 0 || idx + length >= bytes.size) break
            val adType = bytes[idx + 1].toInt() and 0xFF
            if (adType == 0x19 && length >= 3) {
                val lsb = bytes[idx + 2].toInt() and 0xFF
                val msb = bytes[idx + 3].toInt() and 0xFF
                return (msb shl 8) or lsb
            }
            idx += length + 1
        }
        return null
    }
}
