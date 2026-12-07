package com.crowdsense.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.crowdsense.R
import com.crowdsense.domain.model.PersonCluster
import com.crowdsense.domain.model.Track
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Radar-style Compose Canvas illustrating approximate signal proximity (Near, Mid, Far)
 * based on each cluster's anchor RSSI. Angles are deterministic layout positions —
 * never physical direction or exact coordinates.
 */
@Composable
fun ProximityMapCard(
    clusters: List<PersonCluster>,
    tracksById: Map<String, Track>,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val nearColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
    val midColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val farColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val centerColor = MaterialTheme.colorScheme.primary
    val dotLabelColor = MaterialTheme.colorScheme.onSurface

    val nearLabel = stringResource(R.string.insights_proximity_ring_near)
    val midLabel = stringResource(R.string.insights_proximity_ring_mid)
    val farLabel = stringResource(R.string.insights_proximity_ring_far)
    val youLabel = stringResource(R.string.insights_proximity_you)

    val ringLabelStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium
    )
    val dotLabelStyle = MaterialTheme.typography.labelSmall.copy(
        color = dotLabelColor,
        fontWeight = FontWeight.Bold
    )
    val youLabelStyle = MaterialTheme.typography.labelSmall.copy(
        color = centerColor,
        fontWeight = FontWeight.Bold
    )
    val textMeasurer = rememberTextMeasurer()

    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.insights_proximity_map_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "$nearLabel • $midLabel • $farLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = stringResource(R.string.insights_proximity_map_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(252.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = min(size.width, size.height) * 0.44f
                val center = Offset(cx, cy)

                val ringFractions = listOf(0.34f, 0.67f, 1.0f)
                val ringNames = listOf(nearLabel, midLabel, farLabel)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))

                // Crosshair lines
                drawLine(
                    color = ringColor.copy(alpha = 0.45f),
                    start = Offset(cx - maxR, cy),
                    end = Offset(cx + maxR, cy),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
                drawLine(
                    color = ringColor.copy(alpha = 0.45f),
                    start = Offset(cx, cy - maxR),
                    end = Offset(cx, cy + maxR),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )

                // Concentric Near / Mid / Far rings
                ringFractions.forEachIndexed { idx, frac ->
                    val r = maxR * frac
                    drawCircle(
                        color = ringColor.copy(alpha = if (idx == 2) 0.9f else 0.6f),
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    val labelLayout = textMeasurer.measure(ringNames[idx], style = ringLabelStyle)
                    drawText(
                        textLayoutResult = labelLayout,
                        topLeft = Offset(
                            x = cx - labelLayout.size.width / 2f,
                            y = cy - r + 4.dp.toPx()
                        )
                    )
                }

                // Center "You" phone marker
                drawCircle(
                    color = centerColor.copy(alpha = 0.18f),
                    radius = 12.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = centerColor,
                    radius = 5.dp.toPx(),
                    center = center
                )
                val youLayout = textMeasurer.measure(youLabel, style = youLabelStyle)
                drawText(
                    textLayoutResult = youLayout,
                    topLeft = Offset(
                        x = cx - youLayout.size.width / 2f,
                        y = cy + 7.dp.toPx()
                    )
                )

                // Plot each detected person cluster by anchor RSSI signal strength
                clusters.forEachIndexed { idx, cluster ->
                    val anchorTrack = tracksById[cluster.anchorTrackId]
                        ?: cluster.memberTrackIds.mapNotNull { tracksById[it] }
                            .maxByOrNull { it.adjustedRssi }
                    val rssi = anchorTrack?.adjustedRssi ?: -80.0

                    // Map -45 dBm (closest) -> 0.14 maxR, -95 dBm (farthest) -> 0.94 maxR
                    val normDist = (((-45.0 - rssi) / 50.0).toFloat()).coerceIn(0.14f, 0.94f)
                    val r = normDist * maxR

                    // Deterministic angular placement based on anchor track ID hash
                    val hashUnit = (cluster.anchorTrackId.hashCode().toUInt().toFloat() / UInt.MAX_VALUE.toFloat())
                    val angle = (hashUnit * 2f * PI.toFloat()) + (idx * 0.25f)
                    val x = cx + r * cos(angle)
                    val y = cy + r * sin(angle)
                    val pos = Offset(x, y)

                    val zoneColor = when {
                        normDist <= 0.34f -> nearColor
                        normDist <= 0.67f -> midColor
                        else -> farColor
                    }

                    drawCircle(
                        color = zoneColor.copy(alpha = 0.24f),
                        radius = 13.dp.toPx(),
                        center = pos
                    )
                    drawCircle(
                        color = zoneColor,
                        radius = 6.5.dp.toPx(),
                        center = pos
                    )

                    val tag = "P${idx + 1}"
                    val tagLayout = textMeasurer.measure(tag, style = dotLabelStyle)
                    drawText(
                        textLayoutResult = tagLayout,
                        topLeft = Offset(
                            x = x - tagLayout.size.width / 2f,
                            y = y - tagLayout.size.height - 7.dp.toPx()
                        )
                    )
                }
            }

            if (clusters.isEmpty()) {
                Text(
                    text = stringResource(R.string.insights_proximity_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
