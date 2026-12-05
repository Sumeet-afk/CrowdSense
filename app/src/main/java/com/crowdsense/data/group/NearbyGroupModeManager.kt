package com.crowdsense.data.group

import android.content.Context
import com.crowdsense.domain.model.GroupContribution
import com.crowdsense.domain.model.GroupModeStatus
import com.crowdsense.domain.model.GroupPeerDigest
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Stage 8 Google Nearby Connections (P2P_CLUSTER, strictly offline) implementation.
 * Exchanges only anonymized, salted, short-lived fingerprint hashes and aggregate counts.
 * Disabled by default; requires explicit opt-in on every participating device.
 */
@Singleton
class NearbyGroupModeManager @Inject constructor(
    @ApplicationContext private val context: Context
) : GroupModeManager {

    private val serviceId = "com.crowdsense.group.v1"
    private val client: ConnectionsClient by lazy { Nearby.getConnectionsClient(context) }

    private val localPeerTag = generateShortId()
    private val groupSalt = generateShortId()
    private val connectedEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val peerDigests = ConcurrentHashMap<String, GroupPeerDigest>()
    private var lastPublishMs = 0L

    private val _status = MutableStateFlow(GroupModeStatus(enabled = false, statusMessage = "Off"))
    override val status: StateFlow<GroupModeStatus> = _status.asStateFlow()

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            try {
                val obj = JSONObject(String(bytes, Charsets.UTF_8))
                val arr = obj.optJSONArray("hashes") ?: JSONArray()
                val hashes = buildSet {
                    for (i in 0 until arr.length()) {
                        add(arr.getString(i))
                    }
                }
                peerDigests[endpointId] = GroupPeerDigest(
                    peerId = endpointId,
                    saltedFingerprintHashes = hashes,
                    trackCount = obj.optInt("tracks", 0),
                    estimatedPeople = obj.optDouble("estimate", 0.0),
                    timestampMs = System.currentTimeMillis()
                )
            } catch (_: Exception) {
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            try {
                client.acceptConnection(endpointId, payloadCallback)
            } catch (_: Exception) {
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                connectedEndpoints.add(endpointId)
                refreshStatus("Connected to ${connectedEndpoints.size} peer(s)")
            } else {
                connectedEndpoints.remove(endpointId)
                peerDigests.remove(endpointId)
                refreshStatus("Peer connection failed")
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedEndpoints.remove(endpointId)
            peerDigests.remove(endpointId)
            refreshStatus(
                if (connectedEndpoints.isEmpty()) "Listening for nearby CrowdSense peers"
                else "Connected to ${connectedEndpoints.size} peer(s)"
            )
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            try {
                client.requestConnection(localPeerTag, endpointId, connectionLifecycleCallback)
            } catch (_: Exception) {
            }
        }

        override fun onEndpointLost(endpointId: String) = Unit
    }

    override fun setEnabled(enabled: Boolean) {
        if (!enabled) {
            stopAll()
            return
        }
        startCluster()
    }

    private fun startCluster() {
        val advOptions = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        val discOptions = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        try {
            client.startAdvertising(localPeerTag, serviceId, connectionLifecycleCallback, advOptions)
                .addOnSuccessListener {
                    _status.value = _status.value.copy(
                        enabled = true,
                        isAdvertising = true,
                        statusMessage = "Listening for nearby CrowdSense peers"
                    )
                }
                .addOnFailureListener { e ->
                    _status.value = _status.value.copy(
                        enabled = true,
                        isAdvertising = false,
                        statusMessage = "Nearby advertise unavailable: ${e.localizedMessage ?: "permission/radio"}"
                    )
                }
            client.startDiscovery(serviceId, discoveryCallback, discOptions)
                .addOnSuccessListener {
                    _status.value = _status.value.copy(enabled = true, isDiscovering = true)
                }
        } catch (_: SecurityException) {
            _status.value = GroupModeStatus(
                enabled = false,
                statusMessage = "Missing Nearby permissions"
            )
        }
    }

    private fun stopAll() {
        try {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        } catch (_: Exception) {
        }
        connectedEndpoints.clear()
        peerDigests.clear()
        _status.value = GroupModeStatus(enabled = false, statusMessage = "Off")
    }

    override fun publishLocalDigest(
        localFingerprintHashes: Set<String>,
        localTrackCount: Int,
        localEstimatedPeople: Double
    ) {
        if (!_status.value.enabled || connectedEndpoints.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastPublishMs < 4_000L) return
        lastPublishMs = now

        val saltedHashes = localFingerprintHashes.map { shortSaltedHash(it) }
        val payloadJson = JSONObject().apply {
            put("tracks", localTrackCount)
            put("estimate", localEstimatedPeople)
            put("hashes", JSONArray(saltedHashes))
        }
        val payload = Payload.fromBytes(payloadJson.toString().toByteArray(Charsets.UTF_8))
        try {
            client.sendPayload(connectedEndpoints.toList(), payload)
        } catch (_: Exception) {
        }
    }

    override fun computeContribution(
        localFingerprintHashes: Set<String>,
        localEstimatedPeople: Double
    ): GroupContribution {
        if (!_status.value.enabled) {
            return GroupContribution(0, 0.0, localEstimatedPeople.roundToInt())
        }
        val now = System.currentTimeMillis()
        // Prune stale peer digests > 45s old
        peerDigests.entries.removeIf { now - it.value.timestampMs > 45_000L }

        if (peerDigests.isEmpty()) {
            return GroupContribution(connectedEndpoints.size, 0.0, localEstimatedPeople.roundToInt())
        }

        val knownSet = localFingerprintHashes.map { shortSaltedHash(it) }.toMutableSet()
        var extraPeople = 0.0
        for (digest in peerDigests.values) {
            val totalPeerHashes = digest.saltedFingerprintHashes.size.coerceAtLeast(1)
            val novelHashes = digest.saltedFingerprintHashes.count { it !in knownSet }
            knownSet.addAll(digest.saltedFingerprintHashes)
            val novelFraction = novelHashes.toDouble() / totalPeerHashes.toDouble()
            extraPeople += digest.estimatedPeople * novelFraction
        }

        val merged = (localEstimatedPeople + extraPeople).roundToInt()
        _status.value = _status.value.copy(
            connectedPeers = connectedEndpoints.size,
            lastMergedEstimate = merged
        )
        return GroupContribution(
            peerCount = connectedEndpoints.size,
            deduplicatedExtraPeople = extraPeople,
            totalMergedPeople = merged
        )
    }

    private fun refreshStatus(message: String) {
        _status.value = _status.value.copy(
            connectedPeers = connectedEndpoints.size,
            statusMessage = message
        )
    }

    private fun shortSaltedHash(fp: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$fp:$groupSalt".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun generateShortId(): String {
        val bytes = ByteArray(6)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
