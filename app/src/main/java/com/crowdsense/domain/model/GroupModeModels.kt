package com.crowdsense.domain.model

data class GroupPeerDigest(
    val peerId: String,
    val saltedFingerprintHashes: Set<String>,
    val trackCount: Int,
    val estimatedPeople: Double,
    val timestampMs: Long
)

data class GroupContribution(
    val peerCount: Int,
    val deduplicatedExtraPeople: Double,
    val totalMergedPeople: Int
)

data class GroupModeStatus(
    val enabled: Boolean,
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val connectedPeers: Int = 0,
    val lastMergedEstimate: Int? = null,
    val statusMessage: String = "Off"
)
