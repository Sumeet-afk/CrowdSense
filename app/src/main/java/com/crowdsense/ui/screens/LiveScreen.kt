package com.crowdsense.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowdsense.domain.model.CrowdEstimate
import com.crowdsense.domain.model.DensityLevel
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.ui.components.CrowdPermissions
import com.crowdsense.ui.components.EstimateChart
import com.crowdsense.ui.components.PermissionOnboardingCard
import com.crowdsense.ui.components.RadioStatusBanners
import com.crowdsense.ui.theme.DensityBusyColor
import com.crowdsense.ui.theme.DensityCrowdedColor
import com.crowdsense.ui.theme.DensityEmptyColor
import com.crowdsense.ui.theme.DensityLowColor
import com.crowdsense.ui.theme.DensityModerateColor
import com.crowdsense.ui.viewmodel.LiveViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveScreen(
    viewModel: LiveViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showActualDialog by remember { mutableStateOf(false) }
    var permissionVersion by remember { mutableStateOf(0) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionVersion++
        if (CrowdPermissions.hasMinimumScanningPermissions(context)) {
            viewModel.toggleScanning(context)
        }
    }

    val estimate = state.estimate
    val animatedPeople by animateIntAsState(
        targetValue = estimate?.estimatedPeople ?: 0,
        animationSpec = tween(durationMillis = 450),
        label = "animated_people"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Permission onboarding card (keyed by permissionVersion to refresh after grant)
        if (permissionVersion >= 0) {
            PermissionOnboardingCard(
                includeGroupMode = state.settings.groupModeEnabled,
                onPermissionsGranted = { permissionVersion++ }
            )
        }

        RadioStatusBanners(
            radioStatus = state.radioStatus,
            onRefresh = viewModel::refreshRadioStatus
        )

        // Main Estimate Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Estimated Nearby People (${state.activeVenue.name})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = if (estimate?.manualOverrideCount != null) "$animatedPeople" else "~$animatedPeople",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                if (estimate != null) {
                    val rangeText = if (estimate.manualOverrideCount != null) {
                        "Manual headcount override active"
                    } else {
                        "80% range: ${estimate.intervalLow} to ${estimate.intervalHigh} • ${estimate.confidence.label} confidence"
                    }
                    Text(
                        text = rangeText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DensityBadge(density = estimate.densityLevel)
                        if (state.settings.showGroupBreakdown && estimate.breakdown.groupCount > 0) {
                            AssistChip(
                                onClick = {},
                                label = {
                                    Text("${estimate.estimatedPeople} people in ${estimate.breakdown.groupCount} group(s)")
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (state.isScanning) {
                                viewModel.toggleScanning(context)
                            } else if (CrowdPermissions.hasMinimumScanningPermissions(context)) {
                                viewModel.toggleScanning(context)
                            } else {
                                val missing = CrowdPermissions.missingPermissions(
                                    context,
                                    state.settings.groupModeEnabled
                                )
                                permLauncher.launch(missing.toTypedArray())
                            }
                        },
                        colors = if (state.isScanning) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (state.isScanning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.isScanning) "Stop Scan" else "Start Scan")
                    }

                    OutlinedButton(onClick = { showActualDialog = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Actual count")
                    }
                }

                if (estimate?.manualOverrideCount != null) {
                    TextButton(onClick = { viewModel.setManualOverride(null) }) {
                        Text("Clear manual override")
                    }
                }
            }
        }

        state.feedbackMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = viewModel::clearFeedback) {
                        Text("Dismiss")
                    }
                }
            }
        }

        if (state.groupModeStatus.enabled) {
            val contrib = state.groupContribution
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Group Mode (Offline P2P): ${state.groupModeStatus.statusMessage}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (contrib != null && contrib.peerCount > 0) {
                        Text(
                            text = "Deduplicated venue-wide estimate: ~${contrib.totalMergedPeople} people across ${contrib.peerCount + 1} devices",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // 10-minute Chart Card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Last 10 Minutes Trend",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                EstimateChart(estimates = state.chartHistory)
            }
        }

        // Breakdown Cards
        if (estimate != null) {
            BreakdownGrid(estimate = estimate)
        }
    }

    if (showActualDialog) {
        ActualCountDialog(
            currentEstimate = estimate?.estimatedPeople ?: 0,
            onSubmitCalibration = { count ->
                viewModel.submitActualCountCorrection(count)
                showActualDialog = false
            },
            onSetManualOverride = { count ->
                viewModel.setManualOverride(count)
                showActualDialog = false
            },
            onDismiss = { showActualDialog = false }
        )
    }
}

@Composable
private fun DensityBadge(density: DensityLevel) {
    val bg: Color = when (density) {
        DensityLevel.EMPTY -> DensityEmptyColor
        DensityLevel.LOW -> DensityLowColor
        DensityLevel.MODERATE -> DensityModerateColor
        DensityLevel.BUSY -> DensityBusyColor
        DensityLevel.CROWDED -> DensityCrowdedColor
    }
    Surface(
        color = bg.copy(alpha = 0.16f),
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = "Density: ${density.label}",
            color = bg,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BreakdownGrid(estimate: CrowdEstimate) {
    val b = estimate.breakdown
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Pipeline Breakdown",
                style = MaterialTheme.typography.titleMedium
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MetricTile("Raw Tracks", "${b.rawTrackCount}")
                MetricTile("In Range", "${b.activeInRangeTrackCount}")
                MetricTile("Filtered", "${b.filteredTrackCount}")
                MetricTile("Clusters", "${b.clusterCount}")
                MetricTile("Groups", "${b.groupCount}")
                MetricTile("Static Excl.", "${b.excludedStaticCount}")
                MetricTile("Trackers Excl.", "${b.excludedTrackerCount}")
                MetricTile("Passers-by Excl.", "${b.excludedPasserByCount}")
                MetricTile("Wi-Fi APs", "${b.wifiApCount}")
                MetricTile("Hotspots", "${b.wifiHotspotCount}")
                MetricTile("MAC Linked", "${b.linkedTrackCount}")
                MetricTile("Low Identity", "${b.lowIdentityCount}")
            }

            Text(
                text = "Active Devices by Class",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    DeviceClass.PHONE,
                    DeviceClass.WEARABLE,
                    DeviceClass.AUDIO,
                    DeviceClass.LAPTOP_TABLET,
                    DeviceClass.TRACKER,
                    DeviceClass.UNKNOWN
                ).forEach { cls ->
                    val cnt = b.perClassCounts[cls] ?: 0
                    AssistChip(
                        onClick = {},
                        label = { Text("${cls.displayName}: $cnt") }
                    )
                }
            }

            Text(
                text = String.format(
                    Locale.US,
                    "Detected sum: %.2f • Coverage: %.0f%% ± %.0f%%",
                    estimate.detectedPeople,
                    estimate.coverageUsed * 100.0,
                    estimate.coverageUncertainty * 100.0
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String) {
    Surface(
        tonalElevation = 2.dp,
        shape = MaterialTheme.shapes.small
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActualCountDialog(
    currentEstimate: Int,
    onSubmitCalibration: (Int) -> Unit,
    onSetManualOverride: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(currentEstimate.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Actual Headcount Correction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter how many people are actually nearby. You can update venue coverage (learning) or pin a manual override.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Actual people") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val count = text.toIntOrNull()
                    if (count != null) onSubmitCalibration(count)
                }
            ) {
                Text("Update Coverage")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        val count = text.toIntOrNull()
                        if (count != null) onSetManualOverride(count)
                    }
                ) {
                    Text("Manual Pin")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
