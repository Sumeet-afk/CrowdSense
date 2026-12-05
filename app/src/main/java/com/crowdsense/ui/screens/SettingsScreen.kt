package com.crowdsense.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.RangePreset
import com.crowdsense.domain.model.ThemeMode
import com.crowdsense.ui.viewmodel.SettingsViewModel
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    var showNewVenueDialog by remember { mutableStateOf(false) }
    var showGroupOptInDialog by remember { mutableStateOf(false) }
    var calInput by remember { mutableStateOf("") }
    var manualOverrideInput by remember(settings.manualHeadcountOverride) {
        mutableStateOf(settings.manualHeadcountOverride?.toString() ?: "")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        state.statusMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearStatusMessage) { Text("OK") }
                }
            }
        }

        // Scanning & Range
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Scanning & Range", style = MaterialTheme.typography.titleMedium)

                Text(
                    "Scan window: ${settings.scanWindowSeconds} s",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.scanWindowSeconds.toFloat(),
                    onValueChange = { viewModel.updateScanWindowSeconds(it.roundToInt()) },
                    valueRange = 30f..300f
                )

                Text(
                    "Dwell filter: ${settings.dwellSeconds} s (min ${settings.minSightings} sightings)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.dwellSeconds.toFloat(),
                    onValueChange = { viewModel.updateDwellSeconds(it.roundToInt()) },
                    valueRange = 0f..45f
                )

                Text("Range Preset", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RangePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.rangePreset == preset,
                            onClick = { viewModel.updateRangePreset(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }

                if (settings.rangePreset == RangePreset.CUSTOM) {
                    Text(
                        "Custom RSSI threshold: ${settings.customRssiThresholdDbm} dBm",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.customRssiThresholdDbm.toFloat(),
                        onValueChange = { viewModel.updateCustomRssi(it.roundToInt()) },
                        valueRange = -100f..-40f
                    )
                }
            }
        }

        // Sources & Filters
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Sources & Filters", style = MaterialTheme.typography.titleMedium)
                ToggleRow("BLE Scanner", settings.enableBle, viewModel::toggleBle)
                ToggleRow("Classic Bluetooth Discovery", settings.enableClassicBt, viewModel::toggleClassicBt)
                ToggleRow("Wi-Fi Hotspot & Venue AP Scanner", settings.enableWifi, viewModel::toggleWifi)
                ToggleRow("Exclude Static Infrastructure", settings.excludeStatic, viewModel::toggleExcludeStatic)
                ToggleRow("Include Trackers (AirTag/Tile/SmartTag)", settings.includeTrackers, viewModel::toggleIncludeTrackers)
                ToggleRow("Show Group Breakdown on Live", settings.showGroupBreakdown, viewModel::toggleShowGroupBreakdown)
            }
        }

        // Venue Profiles, Empty Room Baseline & Calibration Wizard
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Venue Profiles & Calibration", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showNewVenueDialog = true }) { Text("+ New Venue") }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.venues.forEach { venue ->
                        FilterChip(
                            selected = venue.id == state.activeVenue.id,
                            onClick = { viewModel.selectVenue(venue.id) },
                            label = { Text(venue.name) }
                        )
                    }
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "Coverage: %.0f%% (±%.0f%%) • %s • Baseline fingerprints: %d",
                        state.activeVenue.coverage * 100.0,
                        state.activeVenue.coverageUncertainty * 100.0,
                        if (state.activeVenue.isCalibrated) "Calibrated" else "Default prior",
                        state.activeVenue.baselineFingerprints.size
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = viewModel::recordEmptyRoomBaseline,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Empty Room Baseline")
                    }
                    OutlinedButton(
                        onClick = viewModel::clearBaseline,
                        enabled = state.activeVenue.baselineFingerprints.isNotEmpty()
                    ) {
                        Text("Clear")
                    }
                }

                Text(
                    text = "Calibration Wizard (enter true headcount 3–10 times)",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = calInput,
                        onValueChange = { calInput = it.filter { c -> c.isDigit() } },
                        label = { Text("True count") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        calInput.toIntOrNull()?.let { count ->
                            viewModel.addCalibrationSample(count)
                            calInput = ""
                        }
                    }) {
                        Text("Add (${state.calibrationSamples.size}/10)")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = viewModel::runCalibrationFit,
                        enabled = state.calibrationSamples.size >= 3,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Fit Coverage")
                    }
                    OutlinedButton(
                        onClick = viewModel::clearCalibrationSamples,
                        enabled = state.calibrationSamples.isNotEmpty()
                    ) {
                        Text("Reset")
                    }
                }

                state.calibrationFitResult?.let { fit ->
                    Text(
                        text = String.format(
                            Locale.US,
                            "Fit (${fit.sampleCount} samples): coverage=%.0f%% • MAE %.1f → %.1f • Error %.0f%% → %.0f%%",
                            fit.fittedCoverage * 100.0,
                            fit.beforeMae,
                            fit.afterMae,
                            fit.beforePercentError,
                            fit.afterPercentError
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                ToggleRow("Online Learning Mode", settings.learningModeEnabled, viewModel::toggleLearningMode)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = manualOverrideInput,
                        onValueChange = { manualOverrideInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Manual headcount override") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        viewModel.setManualOverride(manualOverrideInput.toIntOrNull())
                    }) {
                        Text(if (manualOverrideInput.isBlank()) "Clear" else "Apply")
                    }
                }
            }
        }

        // Advanced Clustering & Class Probabilities
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Advanced Clustering & Weights", style = MaterialTheme.typography.titleMedium)
                Text(
                    String.format(Locale.US, "Secondary attach threshold: %.2f", settings.attachThreshold),
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.attachThreshold.toFloat(),
                    onValueChange = { viewModel.updateAttachThreshold(it.toDouble()) },
                    valueRange = 0.35f..0.90f
                )

                listOf(
                    DeviceClass.PHONE,
                    DeviceClass.WEARABLE,
                    DeviceClass.AUDIO,
                    DeviceClass.LAPTOP_TABLET,
                    DeviceClass.UNKNOWN
                ).forEach { cls ->
                    val prob = settings.classExistenceProbs[cls] ?: 0.5
                    Text(
                        String.format(Locale.US, "%s existence probability: %.2f", cls.displayName, prob),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = prob.toFloat(),
                        onValueChange = { viewModel.updateClassExistenceProb(cls, it.toDouble()) },
                        valueRange = 0.10f..1.00f
                    )
                }
            }
        }

        // Stage 8 Group Mode (Off by Default)
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Group Mode (Optional, Offline P2P)", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Uses Google Nearby Connections (P2P_CLUSTER, offline) to exchange only anonymized, salted, short-lived fingerprint hashes and aggregate counts across opted-in CrowdSense phones.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ToggleRow(
                    label = "Enable Group Mode",
                    checked = settings.groupModeEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) showGroupOptInDialog = true else viewModel.toggleGroupMode(false)
                    }
                )
                Text(
                    text = "Status: ${state.groupModeStatus.statusMessage}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Theme & Privacy
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.updateThemeMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Privacy & Methodology", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "• Strictly on-device: no INTERNET permission, no cloud backend, no analytics.\n" +
                        "• Hardware MAC/BSSID addresses are SHA-256 hashed with a rotating per-session salt and discarded.\n" +
                        "• People without discoverable radios are not directly observable; estimates are probabilistic and depend on venue calibration.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showNewVenueDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewVenueDialog = false },
            title = { Text("Create Venue Profile") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Venue name (e.g. Cafe, Studio)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createVenue(name)
                    showNewVenueDialog = false
                }) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewVenueDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showGroupOptInDialog) {
        AlertDialog(
            onDismissRequest = { showGroupOptInDialog = false },
            title = { Text("Opt In to Offline Group Mode?") },
            text = {
                Text(
                    "CrowdSense will advertise and discover nearby CrowdSense phones using offline Nearby Connections (P2P_CLUSTER). " +
                        "Only salted, short-lived fingerprint hashes and aggregate counts are shared — never raw addresses or personal data."
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.toggleGroupMode(true)
                    showGroupOptInDialog = false
                }) {
                    Text("Opt In & Enable")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGroupOptInDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
