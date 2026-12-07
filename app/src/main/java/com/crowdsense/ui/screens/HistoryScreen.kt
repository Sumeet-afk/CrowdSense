package com.crowdsense.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crowdsense.R
import com.crowdsense.data.local.HistorySnapshotEntity
import com.crowdsense.domain.model.DeviceClass
import com.crowdsense.ui.components.HistoryBarChart
import com.crowdsense.ui.viewmodel.HistoryRange
import com.crowdsense.ui.viewmodel.HistorySummary
import com.crowdsense.ui.viewmodel.HistoryViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showClearConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsvToUri(context.contentResolver, uri)
        }
    }

    val dayGroups = remember(state.snapshots) {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        state.snapshots.groupBy { keyFmt.format(Date(it.timestampMs)) }
    }
    val todayLabel = stringResource(R.string.history_day_today)
    val yesterdayLabel = stringResource(R.string.history_day_yesterday)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Chart & Day/Week Toggle Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Occupancy History",
                            style = MaterialTheme.typography.titleMedium
                        )
                        SingleChoiceSegmentedButtonRow {
                            HistoryRange.entries.forEachIndexed { idx, range ->
                                SegmentedButton(
                                    selected = state.selectedRange == range,
                                    onClick = { viewModel.selectRange(range) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = HistoryRange.entries.size
                                    )
                                ) {
                                    Text(range.label)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val emptyChartMessage = if (state.selectedRange == HistoryRange.DAY &&
                        state.totalSnapshotCount > 0
                    ) {
                        stringResource(R.string.history_empty_day_switch_week)
                    } else {
                        null
                    }
                    HistoryBarChart(
                        snapshots = state.snapshots,
                        isWeekView = state.selectedRange == HistoryRange.WEEK,
                        emptyMessage = emptyChartMessage
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportLauncher.launch("crowdsense_history_$stamp.csv")
                            },
                            enabled = state.totalSnapshotCount > 0,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export CSV")
                        }
                        OutlinedButton(
                            onClick = { showClearConfirm = true },
                            enabled = state.totalSnapshotCount > 0
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                    state.message?.let { msg ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(onClick = viewModel::clearMessage) {
                                Text("OK")
                            }
                        }
                    }
                }
            }
        }

        // Summary Cards: Average, Peak with time, Quietest time
        state.summary?.let { summary ->
            item {
                HistorySummaryRow(
                    summary = summary,
                    isWeekView = state.selectedRange == HistoryRange.WEEK
                )
            }
        }

        if (state.snapshots.isEmpty()) {
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "How History Works",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (state.selectedRange == HistoryRange.DAY && state.totalSnapshotCount > 0) {
                                stringResource(R.string.history_empty_day_switch_week)
                            } else {
                                "Open the Live tab and tap Start Scan. CrowdSense saves one anonymous occupancy snapshot every minute while scanning is active. Once snapshots appear here, you can review trends or tap Export CSV."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            dayGroups.forEach { (dayKey, daySnapshots) ->
                item(key = "day_header_$dayKey") {
                    val headerText = formatDayHeader(
                        timestampMs = daySnapshots.first().timestampMs,
                        todayLabel = todayLabel,
                        yesterdayLabel = yesterdayLabel
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = headerText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${daySnapshots.size} ${if (daySnapshots.size == 1) "snapshot" else "snapshots"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(daySnapshots, key = { it.id }) { snapshot ->
                    SnapshotCard(snapshot = snapshot)
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Local History?") },
            text = { Text("This permanently deletes all saved 1-minute occupancy snapshots from this device.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.clearHistory()
                    showClearConfirm = false
                }) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HistorySummaryRow(
    summary: HistorySummary,
    isWeekView: Boolean
) {
    val timeFmt = remember(isWeekView) {
        SimpleDateFormat(if (isWeekView) "EEE HH:mm" else "HH:mm", Locale.US)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SummaryStatCard(
            title = stringResource(R.string.history_summary_average),
            value = String.format(Locale.US, "%.1f", summary.averagePeople),
            subtitle = "people",
            modifier = Modifier.weight(1f)
        )
        SummaryStatCard(
            title = stringResource(R.string.history_summary_peak),
            value = "~${summary.peakCount}",
            subtitle = timeFmt.format(Date(summary.peakTimestampMs)),
            modifier = Modifier.weight(1f)
        )
        SummaryStatCard(
            title = stringResource(R.string.history_summary_quietest),
            value = "~${summary.quietestCount}",
            subtitle = timeFmt.format(Date(summary.quietestTimestampMs)),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryStatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    ElevatedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatDayHeader(
    timestampMs: Long,
    todayLabel: String,
    yesterdayLabel: String
): String {
    val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val todayCal = Calendar.getInstance()
    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }

    val datePart = SimpleDateFormat("MMM d", Locale.US).format(Date(timestampMs))
    return when {
        sameCalendarDay(targetCal, todayCal) -> "$todayLabel • $datePart"
        sameCalendarDay(targetCal, yesterdayCal) -> "$yesterdayLabel • $datePart"
        else -> SimpleDateFormat("EEE, MMM d", Locale.US).format(Date(timestampMs))
    }
}

private fun sameCalendarDay(a: Calendar, b: Calendar): Boolean {
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

@Composable
private fun SnapshotCard(snapshot: HistorySnapshotEntity) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val classes = remember(snapshot.perClassCountsJson) { snapshot.parsePerClassCounts() }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val personWord = if (snapshot.estimatedPeople == 1) "person" else "people"
                Text(
                    text = "~${snapshot.estimatedPeople} $personWord (${snapshot.intervalLow}–${snapshot.intervalHigh})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = timeFmt.format(Date(snapshot.timestampMs)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${snapshot.densityLabel} • ${snapshot.confidenceLabel} confidence • Venue: ${snapshot.venueId}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Phones ${classes[DeviceClass.PHONE] ?: 0} • Watches ${classes[DeviceClass.WEARABLE] ?: 0} • " +
                    "Audio ${classes[DeviceClass.AUDIO] ?: 0} • Laptops ${classes[DeviceClass.LAPTOP_TABLET] ?: 0} • " +
                    "Groups ${snapshot.groupCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
