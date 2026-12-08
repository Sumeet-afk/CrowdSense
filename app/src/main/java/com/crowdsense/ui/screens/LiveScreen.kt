package com.crowdsense.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowdsense.R
import com.crowdsense.domain.model.ConfidenceLevel
import com.crowdsense.domain.model.CrowdEstimate
import com.crowdsense.domain.model.DensityLevel
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.domain.model.VenueProfile
import com.crowdsense.ui.components.CrowdPermissions
import com.crowdsense.ui.components.EstimateChart
import com.crowdsense.ui.components.InfoExplanationBottomSheet
import com.crowdsense.ui.components.InfoIconButton
import com.crowdsense.ui.components.InfoTopic
import com.crowdsense.ui.components.PeopleDensityGauge
import com.crowdsense.ui.components.PermissionOnboardingCard
import com.crowdsense.ui.components.SetupHealthCheckCard
import com.crowdsense.ui.viewmodel.LiveViewModel
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun LiveScreen(
    viewModel: LiveViewModel,
    modifier: Modifier = Modifier,
    onOpenGuide: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showActualDialog by remember { mutableStateOf(false) }
    var permissionVersion by remember { mutableIntStateOf(0) }
    var activeInfoTopic by remember { mutableStateOf<InfoTopic?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionVersion++
                viewModel.refreshRadioStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionVersion++
        if (CrowdPermissions.hasMinimumScanningPermissions(context)) {
            viewModel.toggleScanning(context)
        }
    }

    val estimate = state.estimate
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(estimate?.timestampMs, state.isScanning) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val secondsAgo = ((nowMs - (estimate?.timestampMs ?: nowMs)) / 1000L).coerceAtLeast(0L)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SetupHealthCheckCard(
            radioStatus = state.radioStatus,
            includeGroupMode = state.settings.groupModeEnabled,
            refreshKey = permissionVersion,
            autoStartEnabled = state.settings.scanSchedule.autoStartEnabled,
            onOpenGuide = onOpenGuide
        )

        key(permissionVersion) {
            PermissionOnboardingCard(
                includeGroupMode = state.settings.groupModeEnabled,
                onPermissionsGranted = { permissionVersion++ }
            )
        }

        // Hero Estimate Card
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live indicator dot + Updated Xs ago + (i) button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiveStatusDot(isScanning = state.isScanning)
                        Text(
                            text = if (secondsAgo < 60L) {
                                stringResource(R.string.live_updated_seconds_ago, secondsAgo)
                            } else {
                                stringResource(
                                    R.string.live_updated_minutes_ago,
                                    secondsAgo / 60L,
                                    secondsAgo % 60L
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    InfoIconButton(
                        onClick = {
                            activeInfoTopic = InfoTopic(
                                R.string.info_live_estimate_title,
                                R.string.info_live_estimate_body
                            )
                        }
                    )
                }

                Text(
                    text = state.activeVenue.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Hero Animated Circular Gauge
                PeopleDensityGauge(
                    estimatedPeople = estimate?.estimatedPeople ?: 0,
                    rawEstimatedPeople = estimate?.rawEstimatedPeople ?: 0.0,
                    density = estimate?.densityLevel ?: DensityLevel.EMPTY,
                    confidence = estimate?.confidence ?: ConfidenceLevel.LOW,
                    isManualOverride = estimate?.manualOverrideCount != null
                )

                // Range subtitle
                val rangeSubtitle = if (estimate == null) {
                    stringResource(R.string.live_range_subtitle, 0, 0)
                } else if (estimate.manualOverrideCount != null) {
                    stringResource(R.string.live_manual_override_subtitle)
                } else {
                    stringResource(
                        R.string.live_range_subtitle,
                        estimate.intervalLow,
                        estimate.intervalHigh
                    )
                }
                Text(
                    text = rangeSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (estimate != null &&
                    state.settings.showGroupBreakdown &&
                    estimate.breakdown.groupCount > 0
                ) {
                    val personWord = if (estimate.estimatedPeople == 1) {
                        stringResource(R.string.live_person_singular)
                    } else {
                        stringResource(R.string.live_person_plural)
                    }
                    val groupWord = if (estimate.breakdown.groupCount == 1) "group" else "groups"
                    AssistChip(
                        onClick = {},
                        label = {
                            Text("${estimate.estimatedPeople} $personWord in ${estimate.breakdown.groupCount} $groupWord")
                        }
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // One large Start/Stop button that changes color and label when scanning
                val buttonContainerColor by animateColorAsState(
                    targetValue = if (state.isScanning) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    animationSpec = tween(durationMillis = 300),
                    label = "scan_button_bg"
                )
                val buttonContentColor by animateColorAsState(
                    targetValue = if (state.isScanning) {
                        MaterialTheme.colorScheme.onError
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    animationSpec = tween(durationMillis = 300),
                    label = "scan_button_fg"
                )

                Button(
                    onClick = {
                        if (state.isScanning ||
                            state.settings.demoModeEnabled ||
                            CrowdPermissions.hasMinimumScanningPermissions(context)
                        ) {
                            viewModel.toggleScanning(context)
                        } else {
                            val missing = CrowdPermissions.missingPermissions(
                                context,
                                state.settings.groupModeEnabled
                            )
                            permLauncher.launch(missing.toTypedArray())
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonContainerColor,
                        contentColor = buttonContentColor
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Icon(
                        imageVector = if (state.isScanning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.isScanning) {
                            stringResource(R.string.live_stop_scan)
                        } else {
                            stringResource(R.string.live_start_scan)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Compact secondary calibration/override actions
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showActualDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.live_actual_count))
                    }
                    if (estimate?.manualOverrideCount != null) {
                        TextButton(onClick = { viewModel.setManualOverride(null) }) {
                            Text(stringResource(R.string.live_clear_override))
                        }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Group Mode (Offline P2P): ${state.groupModeStatus.statusMessage}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        InfoIconButton(
                            onClick = {
                                activeInfoTopic = InfoTopic(
                                    R.string.info_settings_group_mode_title,
                                    R.string.info_settings_group_mode_body
                                )
                            }
                        )
                    }
                    if (contrib != null && contrib.peerCount > 0) {
                        val mergedWord = if (contrib.totalMergedPeople == 1) "person" else "people"
                        Text(
                            text = "Deduplicated venue-wide estimate: ~${contrib.totalMergedPeople} $mergedWord across ${contrib.peerCount + 1} devices",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Four Summary Tiles + Expandable Details Section
        if (estimate != null) {
            SummaryAndDetailsCard(
                estimate = estimate,
                activeVenue = state.activeVenue,
                onShowBreakdownInfo = {
                    activeInfoTopic = InfoTopic(
                        R.string.info_live_breakdown_title,
                        R.string.info_live_breakdown_body
                    )
                }
            )
        }

        // 10-minute Trend Card
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.live_trend_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    InfoIconButton(
                        onClick = {
                            activeInfoTopic = InfoTopic(
                                R.string.info_live_trend_title,
                                R.string.info_live_trend_body
                            )
                        }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                EstimateChart(estimates = state.chartHistory)
            }
        }
    }

    InfoExplanationBottomSheet(
        topic = activeInfoTopic,
        onDismiss = { activeInfoTopic = null }
    )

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
private fun LiveStatusDot(isScanning: Boolean) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val activeColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
    val dotColor = if (isScanning) activeColor else MaterialTheme.colorScheme.outline

    val infiniteTransition = rememberInfiniteTransition(label = "live_dot_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    Surface(
        color = if (isScanning) activeColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier.size(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseRadius = 3.5.dp.toPx()
                    if (isScanning) {
                        drawCircle(
                            color = dotColor.copy(alpha = pulseAlpha),
                            radius = baseRadius * pulseScale
                        )
                    }
                    drawCircle(
                        color = dotColor,
                        radius = baseRadius
                    )
                }
            }
            Text(
                text = if (isScanning) {
                    stringResource(R.string.live_status_live)
                } else {
                    stringResource(R.string.live_status_idle)
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isScanning) dotColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryAndDetailsCard(
    estimate: CrowdEstimate,
    activeVenue: VenueProfile,
    onShowBreakdownInfo: () -> Unit
) {
    val b = estimate.breakdown
    var detailsExpanded by remember { mutableStateOf(false) }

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
                Text(
                    text = stringResource(R.string.live_summary_title),
                    style = MaterialTheme.typography.titleMedium
                )
                InfoIconButton(onClick = onShowBreakdownInfo)
            }

            // Four default summary tiles (2x2 grid)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryMetricTile(
                    label = stringResource(R.string.live_tile_devices_seen),
                    value = b.rawTrackCount,
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricTile(
                    label = stringResource(R.string.live_tile_in_range),
                    value = b.activeInRangeTrackCount,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryMetricTile(
                    label = stringResource(R.string.live_tile_people),
                    value = estimate.estimatedPeople,
                    modifier = Modifier.weight(1f)
                )
                SummaryMetricTile(
                    label = stringResource(R.string.live_tile_groups),
                    value = b.groupCount,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(top = 2.dp))

            // Expandable Details section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { detailsExpanded = !detailsExpanded }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.live_details_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (detailsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(visible = detailsExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AnimatedMetricTile("Filtered", b.filteredTrackCount)
                        AnimatedMetricTile("Clusters", b.clusterCount)
                        AnimatedMetricTile("Static Excl.", b.excludedStaticCount)
                        AnimatedMetricTile("Trackers Excl.", b.excludedTrackerCount)
                        AnimatedMetricTile("Passers-by Excl.", b.excludedPasserByCount)
                        AnimatedMetricTile("Baseline Excl.", b.excludedBaselineCount)
                        AnimatedMetricTile("Wi-Fi APs", b.wifiApCount)
                        AnimatedMetricTile("Hotspots", b.wifiHotspotCount)
                        AnimatedMetricTile("MAC Linked", b.linkedTrackCount)
                        AnimatedMetricTile("Low Identity", b.lowIdentityCount)
                    }

                    Text(
                        text = stringResource(R.string.live_active_devices_by_class),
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
                            val cnt by animateIntAsState(
                                targetValue = b.perClassCounts[cls] ?: 0,
                                animationSpec = tween(durationMillis = 350),
                                label = "class_cnt_${cls.name}"
                            )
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
                            activeVenue.coverage * 100.0,
                            activeVenue.coverageUncertainty * 100.0
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: Int,
    modifier: Modifier = Modifier
) {
    val animatedValue by animateIntAsState(
        targetValue = value,
        animationSpec = tween(durationMillis = 420),
        label = "summary_tile_$label"
    )
    Surface(
        tonalElevation = 2.dp,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$animatedValue",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AnimatedMetricTile(label: String, value: Int) {
    val animatedValue by animateIntAsState(
        targetValue = value,
        animationSpec = tween(durationMillis = 380),
        label = "detail_tile_$label"
    )
    Surface(
        tonalElevation = 2.dp,
        shape = MaterialTheme.shapes.small
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$animatedValue",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFeatureSettings = "tnum"
                ),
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
