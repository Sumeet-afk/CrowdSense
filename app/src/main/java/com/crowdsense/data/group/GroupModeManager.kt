package com.crowdsense.data.group

import com.crowdsense.domain.model.GroupContribution
import com.crowdsense.domain.model.GroupModeStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * Stage 8 (Optional, off by default): Multi-phone offline deduplication interface.
 */
interface GroupModeManager {
    val status: StateFlow<GroupModeStatus>
    fun setEnabled(enabled: Boolean)
    fun publishLocalDigest(
        localFingerprintHashes: Set<String>,
        localTrackCount: Int,
        localEstimatedPeople: Double
    )
    fun computeContribution(
        localFingerprintHashes: Set<String>,
        localEstimatedPeople: Double
    ): GroupContribution
}
