package com.crowdsense.data.group

import com.crowdsense.domain.model.GroupContribution
import com.crowdsense.domain.model.GroupModeStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

class NoOpGroupModeManager : GroupModeManager {
    private val _status = MutableStateFlow(GroupModeStatus(enabled = false, statusMessage = "Off"))
    override val status: StateFlow<GroupModeStatus> = _status.asStateFlow()

    override fun setEnabled(enabled: Boolean) {
        _status.value = GroupModeStatus(
            enabled = false,
            statusMessage = "Group mode disabled"
        )
    }

    override fun publishLocalDigest(
        localFingerprintHashes: Set<String>,
        localTrackCount: Int,
        localEstimatedPeople: Double
    ) = Unit

    override fun computeContribution(
        localFingerprintHashes: Set<String>,
        localEstimatedPeople: Double
    ): GroupContribution = GroupContribution(
        peerCount = 0,
        deduplicatedExtraPeople = 0.0,
        totalMergedPeople = localEstimatedPeople.roundToInt()
    )
}
