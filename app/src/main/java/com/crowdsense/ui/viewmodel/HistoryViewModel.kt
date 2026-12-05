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

data class HistoryUiState(
    val snapshots: List<HistorySnapshotEntity> = emptyList(),
    val message: String? = null
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: CrowdRepository
) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.historySnapshots,
        message
    ) { snapshots, msg ->
        HistoryUiState(snapshots = snapshots, message = msg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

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
