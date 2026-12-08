package com.crowdsense.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.app.TimePickerDialog
import androidx.compose.ui.platform.LocalContext
import java.time.DayOfWeek
import java.time.LocalTime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowdsense.R
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.HistoryRetention
import com.crowdsense.domain.model.RangePreset
import com.crowdsense.domain.model.ThemeMode
import com.crowdsense.domain.model.VenueTemplate
import com.crowdsense.ui.components.InfoExplanationBottomSheet
import com.crowdsense.ui.components.InfoIconButton
import com.crowdsense.ui.components.InfoTopic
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
    var activeInfoTopic by remember { mutableStateOf<InfoTopic?>(null) }
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }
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

        // ==================== BASIC SECTION ====================
        Text(
            text = stringResource(R.string.settings_section_basic),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )

        // Venue Template Picker + Scanning & Range
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_venue_template_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.settings_venue_template_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VenueTemplate.entries.forEach { template ->
                        val matches = settings.scanWindowSeconds == template.scanWindowSeconds &&
                            settings.dwellSeconds == template.dwellSeconds &&
                            settings.rangePreset == template.rangePreset
                        FilterChip(
                            selected = matches,
                            onClick = { viewModel.applyVenueTemplate(template) },
                            label = { Text(template.label) }
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text("Scanning & Range", style = MaterialTheme.typography.titleMedium)

                InfoLabelRow(
                    text = "Scan window: ${settings.scanWindowSeconds} s",
                    onInfoClick = {
                        activeInfoTopic = InfoTopic(
                            R.string.info_settings_scan_window_title,
                            R.string.info_settings_scan_window_body
                        )
                    }
                )
                Slider(
                    value = settings.scanWindowSeconds.toFloat(),
                    onValueChange = { viewModel.updateScanWindowSeconds(it.roundToInt()) },
                    valueRange = 30f..300f
                )

                InfoLabelRow(
                    text = "Dwell filter: ${settings.dwellSeconds} s (min ${settings.minSightings} sightings)",
                    onInfoClick = {
                        activeInfoTopic = InfoTopic(
                            R.string.info_settings_dwell_title,
                            R.string.info_settings_dwell_body
                        )
                    }
                )
                Slider(
                    value = settings.dwellSeconds.toFloat(),
                    onValueChange = { viewModel.updateDwellSeconds(it.roundToInt()) },
                    valueRange = 0f..45f
                )

                InfoLabelRow(
                    text = "Range Preset",
                    isLabelLarge = true,
                    onInfoClick = {
                        activeInfoTopic = InfoTopic(
                            R.string.info_settings_range_title,
                            R.string.info_settings_range_body
                        )
                    }
                )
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

        // Venue Profile & Empty Room Baseline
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Venue Profile", style = MaterialTheme.typography.titleMedium)
                        InfoIconButton(
                            onClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_venue_title,
                                    R.string.info_settings_venue_body
                                )
                            }
                        )
                    }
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

                val isFitCalibrated =
                    state.activeVenue.isCalibrated && state.activeVenue.calibrationSampleCount > 0
                Text(
                    text = String.format(
                        Locale.US,
                        "Coverage: %.0f%% (±%.0f%%) • %s • Baseline fingerprints: %d",
                        state.activeVenue.coverage * 100.0,
                        state.activeVenue.coverageUncertainty * 100.0,
                        if (isFitCalibrated) "Calibrated" else "Not calibrated",
                        state.activeVenue.baselineFingerprints.size
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                    InfoIconButton(
                        onClick = {
                            activeInfoTopic = InfoTopic(
                                R.string.info_settings_baseline_title,
                                R.string.info_settings_baseline_body
                            )
                        }
                    )
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.schedule_title), style = MaterialTheme.typography.titleMedium)
                    InfoIconButton(onClick = { activeInfoTopic = InfoTopic(R.string.info_schedule_title, R.string.info_schedule_body) })
                }
                if (!settings.scheduleTipSeen) {
                    TextButton(onClick = viewModel::markScheduleTipSeen) { Text(stringResource(R.string.schedule_tip)) }
                }
                ToggleRow(
                    label = stringResource(R.string.schedule_auto_start),
                    checked = settings.scanSchedule.autoStartEnabled,
                    onCheckedChange = viewModel::setAutoStart,
                    onInfoClick = { activeInfoTopic = InfoTopic(R.string.info_unrestricted_title, R.string.info_unrestricted_body) }
                )
                InfoIconButton(onClick = { activeInfoTopic = InfoTopic(R.string.info_exact_alarm_title, R.string.info_exact_alarm_body) })
                InfoIconButton(onClick = { activeInfoTopic = InfoTopic(R.string.info_charger_title, R.string.info_charger_body) })
                val context = LocalContext.current
                DayOfWeek.entries.forEach { day ->
                    val item = settings.scanSchedule.days[day] ?: com.crowdsense.domain.model.DaySchedule()
                    Column {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(dayLabel(day), Modifier.weight(1f))
                            Switch(checked = item.enabled, onCheckedChange = { viewModel.setDayEnabled(day, it) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(enabled = item.enabled, onClick = {
                                TimePickerDialog(context, { _, h, m -> viewModel.setDayTime(day, true, LocalTime.of(h,m)) }, item.startTime.hour, item.startTime.minute, true).show()
                            }) { Text(item.startTime.toString()) }
                            OutlinedButton(enabled = item.enabled, onClick = {
                                TimePickerDialog(context, { _, h, m -> viewModel.setDayTime(day, false, LocalTime.of(h,m)) }, item.stopTime.hour, item.stopTime.minute, true).show()
                            }) { Text(item.stopTime.toString()) }
                        }
                    }
                }
                OutlinedButton(onClick = viewModel::copyMondayToAllDays) { Text(stringResource(R.string.schedule_copy_monday)) }
            }
        }

        // Appearance, History Retention & Privacy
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Keep history for", style = MaterialTheme.typography.titleMedium)
                    InfoIconButton(
                        onClick = {
                            activeInfoTopic = InfoTopic(
                                R.string.info_settings_retention_title,
                                R.string.info_settings_retention_body
                            )
                        }
                    )
                }
                ToggleRow(
                    label = stringResource(R.string.auto_export_daily_title),
                    checked = settings.autoExportDailyReport,
                    onCheckedChange = viewModel::setAutoExportDaily,
                    onInfoClick = { activeInfoTopic = InfoTopic(R.string.info_auto_export_title, R.string.info_auto_export_body) }
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HistoryRetention.entries.forEach { retention ->
                        FilterChip(
                            selected = settings.historyRetention == retention,
                            onClick = { viewModel.updateHistoryRetention(retention) },
                            label = { Text(retention.label) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                ToggleRow(
                    label = stringResource(R.string.settings_demo_mode_title),
                    checked = settings.demoModeEnabled,
                    onCheckedChange = viewModel::toggleDemoMode,
                    onInfoClick = {
                        activeInfoTopic = InfoTopic(
                            R.string.info_settings_demo_mode_title,
                            R.string.info_settings_demo_mode_body
                        )
                    }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text("Privacy & Methodology", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "• Strictly on-device: no INTERNET permission, no cloud backend, no analytics.\n" +
                        "• Hardware MAC/BSSID addresses are SHA-256 hashed with a rotating per-session salt and discarded.\n" +
                        "• People without discoverable radios are not directly observable; estimates are probabilistic and depend on venue calibration.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = viewModel::replayWalkthrough,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Replay walkthrough")
                }
            }
        }

        // ==================== ADVANCED SECTION (Collapsed by default) ====================
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { advancedExpanded = !advancedExpanded }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_section_advanced),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.settings_advanced_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (advancedExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        AnimatedVisibility(visible = advancedExpanded) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Calibration Wizard, Online Learning & Manual Override
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InfoLabelRow(
                            text = "Calibration Wizard (enter true headcount 3–10 times)",
                            isLabelLarge = true,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_calibration_title,
                                    R.string.info_settings_calibration_body
                                )
                            }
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

                        ToggleRow(
                            label = "Online Learning Mode",
                            checked = settings.learningModeEnabled,
                            onCheckedChange = viewModel::toggleLearningMode,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_learning_title,
                                    R.string.info_settings_learning_body
                                )
                            }
                        )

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
                            InfoIconButton(
                                onClick = {
                                    activeInfoTopic = InfoTopic(
                                        R.string.info_settings_manual_override_title,
                                        R.string.info_settings_manual_override_body
                                    )
                                }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sources & Filters", style = MaterialTheme.typography.titleMedium)
                            InfoIconButton(
                                onClick = {
                                    activeInfoTopic = InfoTopic(
                                        R.string.info_settings_sources_title,
                                        R.string.info_settings_sources_body
                                    )
                                }
                            )
                        }
                        ToggleRow(
                            label = "BLE Scanner",
                            checked = settings.enableBle,
                            onCheckedChange = viewModel::toggleBle,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_sources_title,
                                    R.string.info_settings_sources_body
                                )
                            }
                        )
                        ToggleRow(
                            label = "Classic Bluetooth Discovery",
                            checked = settings.enableClassicBt,
                            onCheckedChange = viewModel::toggleClassicBt,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_sources_title,
                                    R.string.info_settings_sources_body
                                )
                            }
                        )
                        ToggleRow(
                            label = "Wi-Fi Hotspot & Venue AP Scanner",
                            checked = settings.enableWifi,
                            onCheckedChange = viewModel::toggleWifi,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_sources_title,
                                    R.string.info_settings_sources_body
                                )
                            }
                        )
                        ToggleRow(
                            label = "Exclude Static Infrastructure",
                            checked = settings.excludeStatic,
                            onCheckedChange = viewModel::toggleExcludeStatic,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_static_title,
                                    R.string.info_settings_static_body
                                )
                            }
                        )
                        ToggleRow(
                            label = "Include Trackers (AirTag/Tile/SmartTag)",
                            checked = settings.includeTrackers,
                            onCheckedChange = viewModel::toggleIncludeTrackers,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_trackers_title,
                                    R.string.info_settings_trackers_body
                                )
                            }
                        )
                        ToggleRow(
                            label = "Show Group Breakdown on Live",
                            checked = settings.showGroupBreakdown,
                            onCheckedChange = viewModel::toggleShowGroupBreakdown,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_group_breakdown_title,
                                    R.string.info_settings_group_breakdown_body
                                )
                            }
                        )
                    }
                }

                // Advanced Clustering & Class Probabilities
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Advanced Clustering & Weights", style = MaterialTheme.typography.titleMedium)
                        InfoLabelRow(
                            text = String.format(
                                Locale.US,
                                "Secondary attach threshold: %.2f",
                                settings.attachThreshold
                            ),
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_attach_title,
                                    R.string.info_settings_attach_body
                                )
                            }
                        )
                        Slider(
                            value = settings.attachThreshold.toFloat(),
                            onValueChange = { viewModel.updateAttachThreshold(it.toDouble()) },
                            valueRange = 0.35f..0.90f
                        )

                        InfoLabelRow(
                            text = "Class Existence Probabilities",
                            isLabelLarge = true,
                            onInfoClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_class_probs_title,
                                    R.string.info_settings_class_probs_body
                                )
                            }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Group Mode (Optional, Offline P2P)", style = MaterialTheme.typography.titleMedium)
                            InfoIconButton(
                                onClick = {
                                    activeInfoTopic = InfoTopic(
                                        R.string.info_settings_group_mode_title,
                                        R.string.info_settings_group_mode_body
                                    )
                                }
                            )
                        }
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

    InfoExplanationBottomSheet(
        topic = activeInfoTopic,
        onDismiss = { activeInfoTopic = null }
    )
}

@Composable
private fun InfoLabelRow(
    text: String,
    isLabelLarge: Boolean = false,
    onInfoClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = if (isLabelLarge) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        InfoIconButton(onClick = onInfoClick)
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onInfoClick: (() -> Unit)? = null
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
        if (onInfoClick != null) {
            InfoIconButton(onClick = onInfoClick)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}


@Composable
private fun dayLabel(day: DayOfWeek): String = stringResource(when (day) {
    DayOfWeek.MONDAY -> R.string.schedule_monday
    DayOfWeek.TUESDAY -> R.string.schedule_tuesday
    DayOfWeek.WEDNESDAY -> R.string.schedule_wednesday
    DayOfWeek.THURSDAY -> R.string.schedule_thursday
    DayOfWeek.FRIDAY -> R.string.schedule_friday
    DayOfWeek.SATURDAY -> R.string.schedule_saturday
    DayOfWeek.SUNDAY -> R.string.schedule_sunday
})
