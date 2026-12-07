package com.crowdsense.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.crowdsense.R

/**
 * Simple Compose Canvas pipeline diagram: Devices -> Filters -> People.
 */
@Composable
fun HowItWorksDiagram(
    modifier: Modifier = Modifier
) {
    val devicesTitle = stringResource(R.string.guide_diagram_devices)
    val devicesSub = stringResource(R.string.guide_diagram_devices_sub)
    val filtersTitle = stringResource(R.string.guide_diagram_filters)
    val filtersSub = stringResource(R.string.guide_diagram_filters_sub)
    val peopleTitle = stringResource(R.string.guide_diagram_people)
    val peopleSub = stringResource(R.string.guide_diagram_people_sub)

    val boxFill = MaterialTheme.colorScheme.primaryContainer
    val boxStroke = MaterialTheme.colorScheme.primary
    val titleStyle = MaterialTheme.typography.labelLarge.copy(
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )
    val subStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
        textAlign = TextAlign.Center
    )
    val arrowColor = MaterialTheme.colorScheme.primary
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
    ) {
        val w = size.width
        val h = size.height
        val arrowGap = 24f
        val boxWidth = (w - (arrowGap * 2f)) / 3f
        val boxHeight = h - 16f
        val topY = 8f
        val maxTextWidth = (boxWidth - 16f).toInt().coerceAtLeast(1)

        val nodes = listOf(
            devicesTitle to devicesSub,
            filtersTitle to filtersSub,
            peopleTitle to peopleSub
        )

        nodes.forEachIndexed { idx, (title, sub) ->
            val left = idx * (boxWidth + arrowGap)
            drawRoundRect(
                color = boxFill,
                topLeft = Offset(left, topY),
                size = Size(boxWidth, boxHeight),
                cornerRadius = CornerRadius(18f, 18f)
            )
            drawRoundRect(
                color = boxStroke.copy(alpha = 0.45f),
                topLeft = Offset(left, topY),
                size = Size(boxWidth, boxHeight),
                cornerRadius = CornerRadius(18f, 18f),
                style = Stroke(width = 2.5f)
            )

            val titleLayout = textMeasurer.measure(
                text = title,
                style = titleStyle,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = maxTextWidth)
            )
            val subLayout = textMeasurer.measure(
                text = sub,
                style = subStyle,
                overflow = TextOverflow.Ellipsis,
                maxLines = 2,
                constraints = Constraints(maxWidth = maxTextWidth)
            )
            val totalTextH = titleLayout.size.height + subLayout.size.height + 6f
            val startTextY = topY + (boxHeight - totalTextH) / 2f

            drawText(
                textLayoutResult = titleLayout,
                topLeft = Offset(
                    x = left + (boxWidth - titleLayout.size.width) / 2f,
                    y = startTextY
                )
            )
            drawText(
                textLayoutResult = subLayout,
                topLeft = Offset(
                    x = left + (boxWidth - subLayout.size.width) / 2f,
                    y = startTextY + titleLayout.size.height + 6f
                )
            )

            // Draw connecting arrow to the next box
            if (idx < nodes.lastIndex) {
                val startX = left + boxWidth + 4f
                val endX = left + boxWidth + arrowGap - 4f
                val midY = topY + boxHeight / 2f
                drawLine(
                    color = arrowColor,
                    start = Offset(startX, midY),
                    end = Offset(endX, midY),
                    strokeWidth = 3.5f,
                    cap = StrokeCap.Round
                )
                val headSize = 7f
                val headPath = Path().apply {
                    moveTo(endX, midY)
                    lineTo(endX - headSize, midY - headSize)
                    moveTo(endX, midY)
                    lineTo(endX - headSize, midY + headSize)
                }
                drawPath(
                    path = headPath,
                    color = arrowColor,
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )
            }
        }
    }
}
