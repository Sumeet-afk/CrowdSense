package com.crowdsense.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.crowdsense.data.local.HistorySnapshotEntity
import kotlin.math.max

@Composable
fun HistoryBarChart(
    snapshots: List<HistorySnapshotEntity>,
    modifier: Modifier = Modifier
) {
    val barColor = MaterialTheme.colorScheme.primary
    val rangeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)

    if (snapshots.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No saved 1-minute snapshots yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    // Snapshots arrive newest-first; plot oldest -> newest (last 30)
    val ordered = snapshots.take(30).reversed()
    val maxVal = max(5, ordered.maxOf { it.intervalHigh } + 1).toFloat()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val count = ordered.size
        val slotWidth = size.width / count.toFloat()
        val barWidth = (slotWidth * 0.65f).coerceAtLeast(4f)

        ordered.forEachIndexed { idx, snap ->
            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
            val highH = (snap.intervalHigh / maxVal).coerceIn(0f, 1f) * size.height
            val estH = (snap.estimatedPeople / maxVal).coerceIn(0f, 1f) * size.height

            drawRoundRect(
                color = rangeColor,
                topLeft = Offset(left, size.height - highH),
                size = Size(barWidth, highH),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, size.height - estH),
                size = Size(barWidth, estH),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }
    }
}
