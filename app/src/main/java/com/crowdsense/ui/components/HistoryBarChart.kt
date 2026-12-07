package com.crowdsense.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.crowdsense.data.local.HistorySnapshotEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private data class ChartBarPoint(
    val timestampMs: Long,
    val estimated: Float,
    val intervalHigh: Float
)

@Composable
fun HistoryBarChart(
    snapshots: List<HistorySnapshotEntity>,
    isWeekView: Boolean = false,
    emptyMessage: String? = null,
    modifier: Modifier = Modifier
) {
    val barColor = MaterialTheme.colorScheme.primary
    val rangeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    val axisColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    val textMeasurer = rememberTextMeasurer()

    if (snapshots.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(160.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyMessage
                    ?: "Go to the Live tab, tap Start Scan, and wait 1 minute to record your first snapshot.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    // Snapshots arrive newest-first; order oldest -> newest and downsample into <= 48 bars if needed
    val bars = remember(snapshots) {
        val ordered = snapshots.reversed()
        if (ordered.size <= 48) {
            ordered.map {
                ChartBarPoint(
                    timestampMs = it.timestampMs,
                    estimated = it.estimatedPeople.toFloat(),
                    intervalHigh = it.intervalHigh.toFloat()
                )
            }
        } else {
            val bucketCount = 48
            val chunkSize = ordered.size.toFloat() / bucketCount
            (0 until bucketCount).map { idx ->
                val start = (idx * chunkSize).toInt().coerceIn(0, ordered.lastIndex)
                val end = (((idx + 1) * chunkSize).toInt()).coerceIn(start + 1, ordered.size)
                val slice = ordered.subList(start, end)
                ChartBarPoint(
                    timestampMs = slice[slice.size / 2].timestampMs,
                    estimated = slice.map { it.estimatedPeople }.average().toFloat(),
                    intervalHigh = slice.maxOf { it.intervalHigh }.toFloat()
                )
            }
        }
    }

    val maxVal = max(5f, (bars.maxOf { it.intervalHigh } + 1f))
    val timeFmt = remember(isWeekView) {
        SimpleDateFormat(if (isWeekView) "EEE HH:mm" else "HH:mm", Locale.US)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(172.dp)
    ) {
        val axisLabelH = 22.dp.toPx()
        val topPad = 6.dp.toPx()
        val chartH = (size.height - axisLabelH - topPad).coerceAtLeast(1f)
        val count = bars.size
        val slotWidth = size.width / count.toFloat()
        val barWidth = (slotWidth * 0.65f).coerceIn(3f, 24.dp.toPx())

        // Horizontal reference lines + top Y-axis label
        drawLine(
            color = axisColor.copy(alpha = 0.6f),
            start = Offset(0f, topPad),
            end = Offset(size.width, topPad),
            strokeWidth = 1f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        )
        drawLine(
            color = axisColor.copy(alpha = 0.6f),
            start = Offset(0f, topPad + chartH / 2f),
            end = Offset(size.width, topPad + chartH / 2f),
            strokeWidth = 1f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        )
        drawLine(
            color = axisColor,
            start = Offset(0f, topPad + chartH),
            end = Offset(size.width, topPad + chartH),
            strokeWidth = 1.5f
        )

        val maxLabelLayout = textMeasurer.measure("${maxVal.roundToInt()}", style = labelStyle)
        drawText(
            textLayoutResult = maxLabelLayout,
            topLeft = Offset(2f, topPad + 2f)
        )

        bars.forEachIndexed { idx, bar ->
            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
            val highH = (bar.intervalHigh / maxVal).coerceIn(0f, 1f) * chartH
            val estH = (bar.estimated / maxVal).coerceIn(0f, 1f) * chartH
            val baseY = topPad + chartH

            drawRoundRect(
                color = rangeColor,
                topLeft = Offset(left, baseY - highH),
                size = Size(barWidth, highH),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, baseY - estH),
                size = Size(barWidth, estH),
                cornerRadius = CornerRadius(4f, 4f)
            )
        }

        // Hour labels along X-axis
        val tickIndices = when {
            count == 1 -> listOf(0)
            count == 2 -> listOf(0, 1)
            count == 3 -> listOf(0, 1, 2)
            else -> listOf(0, count / 3, (2 * count) / 3, count - 1).distinct()
        }

        tickIndices.forEach { idx ->
            val centerX = idx * slotWidth + slotWidth / 2f
            val labelText = timeFmt.format(Date(bars[idx].timestampMs))
            val layout = textMeasurer.measure(labelText, style = labelStyle)
            val x = (centerX - layout.size.width / 2f)
                .coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f))
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(x, topPad + chartH + 4.dp.toPx())
            )
        }
    }
}
