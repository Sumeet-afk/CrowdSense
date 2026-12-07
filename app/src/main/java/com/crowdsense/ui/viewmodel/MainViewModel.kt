package com.crowdsense.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crowdsense.data.repository.CrowdRepository
import com.crowdsense.data.repository.RadioStatus
import com.crowdsense.domain.model.ThemeMode
import com.crowdsense.service.CrowdScanService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: CrowdRepository
) : ViewModel() {

    val consentAccepted: StateFlow<Boolean?> = repository.consentAccepted
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val walkthroughCompleted: StateFlow<Boolean?> = repository.walkthroughCompleted
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val themeMode: StateFlow<ThemeMode> = repository.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    val demoModeEnabled: StateFlow<Boolean> = repository.settings
        .map { it.demoModeEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val isScanning: StateFlow<Boolean> = repository.isScanning

    val radioStatus: StateFlow<RadioStatus> = repository.radioStatus

    fun acceptConsent() {
        viewModelScope.launch {
            repository.setConsentAccepted(true)
        }
    }

    fun completeWalkthrough() {
        viewModelScope.launch {
            repository.setWalkthroughCompleted(true)
        }
    }

    fun refreshRadioStatus() {
        repository.refreshRadioStatus()
    }

    fun startScanning(context: Context) {
        CrowdScanService.start(context)
    }

    fun stopScanning(context: Context) {
        CrowdScanService.stop(context)
    }
}
