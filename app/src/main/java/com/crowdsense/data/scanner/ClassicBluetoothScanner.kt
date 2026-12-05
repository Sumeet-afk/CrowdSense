package com.crowdsense.data.scanner

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.crowdsense.data.hash.AddressHasher
import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.SignalSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stage 0 Classic Bluetooth discovery scanner:
 * Runs [BluetoothAdapter.startDiscovery] in a loop via BroadcastReceiver
 * listening for ACTION_FOUND and ACTION_DISCOVERY_FINISHED.
 */
@Singleton
class ClassicBluetoothScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val addressHasher: AddressHasher
) : ScannerSource {

    override val source: SignalSource = SignalSource.CLASSIC_BT

    @SuppressLint("MissingPermission")
    override fun observeSightings(): Flow<RawSighting> = callbackFlow {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            close()
            return@callbackFlow
        }

        var active = true

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (!active || intent == null) return
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        val rawAddress = device?.address ?: return
                        val addressHash = addressHasher.hash(rawAddress)
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        if (rssi == Short.MIN_VALUE.toInt()) return

                        val btClass = try {
                            device.bluetoothClass
                        } catch (_: SecurityException) {
                            null
                        }
                        val name = try {
                            device.name
                        } catch (_: SecurityException) {
                            null
                        }

                        trySend(
                            RawSighting(
                                addressHash = addressHash,
                                timestampMs = System.currentTimeMillis(),
                                rssi = rssi,
                                source = SignalSource.CLASSIC_BT,
                                localName = name,
                                bluetoothMajorClass = btClass?.majorDeviceClass,
                                bluetoothDeviceClass = btClass?.deviceClass
                            )
                        )
                    }

                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        launch {
                            delay(2_000L)
                            if (active && adapter.isEnabled) {
                                try {
                                    adapter.startDiscovery()
                                } catch (_: SecurityException) {
                                }
                            }
                        }
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        try {
            if (adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
            adapter.startDiscovery()
        } catch (_: SecurityException) {
            // Permission missing; wait until cancelled or closed
        }

        awaitClose {
            active = false
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
            try {
                if (adapter.isDiscovering) {
                    adapter.cancelDiscovery()
                }
            } catch (_: SecurityException) {
            }
        }
    }
}
