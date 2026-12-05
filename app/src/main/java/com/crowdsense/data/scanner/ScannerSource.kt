package com.crowdsense.data.scanner

import com.crowdsense.domain.model.RawSighting
import com.crowdsense.domain.model.SignalSource
import kotlinx.coroutines.flow.Flow

interface ScannerSource {
    val source: SignalSource
    fun observeSightings(): Flow<RawSighting>
}
