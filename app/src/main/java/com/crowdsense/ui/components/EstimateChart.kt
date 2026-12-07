package com.crowdsense.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.crowdsense.domain.model.CrowdEstimate
import kotlin.math.max

/**
 * Custom Compose Canvas line chart showing estimated people with a shaded 80% uncertainty band
 * over the last 10 minutes (no external chart libraries).
 */
@Composable
fun EstimateChart(
    estimates: List<CrowdEstimate>,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val bandColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)

    if (estimates.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(170.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Start scanning to plot the 10-minute estimate trend",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val maxY = max(5, estimates.maxOf { it.intervalHigh } + 2).toFloat()
    val minT = estimates.first().timestampMs
    val maxT = max(estimates.last().timestampMs, minT + 1_000L)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val maxInt = maxY.toInt()
            Text(
                text = "Max: $maxInt ${if (maxInt == 1) "person" else "people"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Shaded: 80% confidence band",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            val w = size.width
            val h = size.height
            val padY = 8f

            // Horizontal guide lines
            for (step in 0..3) {
                val y = padY + (h - 2 * padY) * (step / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
            }

            fun xFor(ts: Long): Float = ((ts - minT).toFloat() / (maxT - minT).toFloat()) * w
            fun yFor(v: Float): Float {
                val norm = (v / maxY).coerceIn(0f, 1f)
                return (h - padY) - norm * (h - 2 * padY)
            }

            // Shaded uncertainty band polygon
            val bandPath = Path().apply {
                val first = estimates.first()
                moveTo(xFor(first.timestampMs), yFor(first.intervalHigh.toFloat()))
                for (i in 1 until estimates.size) {
                    val p = estimates[i]
                    lineTo(xFor(p.timestampMs), yFor(p.intervalHigh.toFloat()))
                }
                for (i in estimates.indices.reversed()) {
                    val p = estimates[i]
                    lineTo(xFor(p.timestampMs), yFor(p.intervalLow.toFloat()))
                }
                close()
            }
            drawPath(path = bandPath, color = bandColor)

            // Main estimate line
            val linePath = Path().apply {
                val first = estimates.first()
                moveTo(xFor(first.timestampMs), yFor(first.rawEstimatedPeople.toFloat()))
                for (i in 1 until estimates.size) {
                    val p = estimates[i]
                    lineTo(xFor(p.timestampMs), yFor(p.rawEstimatedPeople.toFloat()))
                }
            }
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 4.5f, cap = StrokeCap.Round)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val spanMin = ((maxT - minT) / 60_000.0)
            Text(
                text = String.format("-%.1f min", spanMin),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Now",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
