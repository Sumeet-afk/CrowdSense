package com.crowdsense.ui.viewmodel

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowdsense.data.local.HistorySnapshotEntity
import com.crowdsense.data.repository.CrowdRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class HistoryRange(val label: String, val durationMs: Long) {
    DAY("Day", 24L * 60L * 60_000L),
    WEEK("Week", 7L * 24L * 60L * 60_000L)
}

data class HistorySummary(
    val averagePeople: Double,
    val peakCount: Int,
    val peakTimestampMs: Long,
    val quietestCount: Int,
    val quietestTimestampMs: Long
)

data class HistoryUiState(
    val selectedRange: HistoryRange = HistoryRange.DAY,
    val snapshots: List<HistorySnapshotEntity> = emptyList(),
    val totalSnapshotCount: Int = 0,
    val summary: HistorySummary? = null,
    val message: String? = null,
    val hasScanGaps: Boolean = false
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: CrowdRepository
) : ViewModel() {

    private val selectedRange = MutableStateFlow(HistoryRange.DAY)
    private val message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.historySnapshots,
        selectedRange,
        message,
        repository.scanGaps
    ) { allSnapshots, range, msg, gaps ->
        val cutoffMs = System.currentTimeMillis() - range.durationMs
        val filtered = allSnapshots.filter { it.timestampMs >= cutoffMs }
        val summary = if (filtered.isEmpty()) {
            null
        } else {
            val avg = filtered.map { it.estimatedPeople }.average()
            val peak = filtered.maxBy { it.estimatedPeople }
            val quietest = filtered.minBy { it.estimatedPeople }
            HistorySummary(
                averagePeople = avg,
                peakCount = peak.estimatedPeople,
                peakTimestampMs = peak.timestampMs,
                quietestCount = quietest.estimatedPeople,
                quietestTimestampMs = quietest.timestampMs
            )
        }
        HistoryUiState(
            selectedRange = range,
            snapshots = filtered,
            totalSnapshotCount = allSnapshots.size,
            summary = summary,
            message = msg,
            hasScanGaps = gaps.isNotEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun selectRange(range: HistoryRange) {
        selectedRange.value = range
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            message.value = "History cleared"
        }
    }

    fun exportCsvToUri(contentResolver: ContentResolver, uri: Uri) {
        viewModelScope.launch {
            try {
                val csv = repository.exportHistoryCsv()
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }
                message.value = "CSV exported"
            } catch (e: Exception) {
                message.value = "Export failed: ${e.localizedMessage ?: "unknown error"}"
            }
        }
    }

    fun clearMessage() {
        message.value = null
    }
}
