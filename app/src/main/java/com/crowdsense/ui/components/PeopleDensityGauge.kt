package com.crowdsense.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crowdsense.R
import com.crowdsense.domain.model.ConfidenceLevel
import com.crowdsense.domain.model.DensityLevel

@Composable
fun densityGaugeColor(density: DensityLevel): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (density) {
        DensityLevel.EMPTY,
        DensityLevel.LOW -> if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
        DensityLevel.MODERATE,
        DensityLevel.BUSY -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
        DensityLevel.CROWDED -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    }
}

@Composable
fun PeopleDensityGauge(
    estimatedPeople: Int,
    rawEstimatedPeople: Double,
    density: DensityLevel,
    confidence: ConfidenceLevel,
    isManualOverride: Boolean,
    modifier: Modifier = Modifier
) {
    val targetProgress = when {
        estimatedPeople <= 0 && rawEstimatedPeople <= 0.0 -> 0f
        else -> (rawEstimatedPeople.coerceAtLeast(estimatedPeople.toDouble()) / 30.0)
            .toFloat()
            .coerceIn(0.08f, 1f)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 600),
        label = "gauge_progress"
    )
    val targetColor = densityGaugeColor(density)
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 500),
        label = "gauge_color"
    )
    val animatedPeople by animateIntAsState(
        targetValue = estimatedPeople,
        animationSpec = tween(durationMillis = 480),
        label = "gauge_people"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val innerRingColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    Box(
        modifier = modifier.size(224.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 18.dp.toPx()
            val inset = strokePx / 2f + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Subtle inner hairline ring
            drawCircle(
                color = innerRingColor,
                radius = (arcSize.width / 2f) - strokePx * 0.8f,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Background 270-degree track
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Animated density foreground arc
            if (animatedProgress > 0.005f) {
                drawArc(
                    color = animatedColor,
                    startAngle = 135f,
                    sweepAngle = 270f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = density.label.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = animatedColor
            )
            Text(
                text = if (isManualOverride) "$animatedPeople" else "~$animatedPeople",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (animatedPeople == 1) {
                    stringResource(R.string.live_person_singular)
                } else {
                    stringResource(R.string.live_person_plural)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Small confidence badge nestled at the bottom opening of the gauge
        Surface(
            color = animatedColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
        ) {
            Text(
                text = stringResource(R.string.live_confidence_badge, confidence.label),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = animatedColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
