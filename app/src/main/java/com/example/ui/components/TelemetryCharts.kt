package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.GridHairline
import com.example.ui.theme.NeonCyan

@Composable
fun PostureGauge(
    score: Int,
    ratingLabel: String,
    modifier: Modifier = Modifier
) {
    val clamped = score.coerceIn(0, 100)
    val animatedFraction by animateFloatAsState(
        targetValue = clamped / 100f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "posture_arc"
    )
    val accent = when {
        clamped >= 90 -> EmeraldSignal
        clamped >= 70 -> NeonCyan
        clamped >= 45 -> AmberWarning
        else -> CoralError
    }

    Box(
        modifier = modifier
            .size(132.dp)
            .semantics {
                contentDescription = "Local network posture score $clamped out of 100, rated $ratingLabel"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 11.dp.toPx()
            val inset = strokeWidth / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Track arc (240° sweep)
            drawArc(
                color = GridHairline,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            // Value glow arc
            drawArc(
                color = accent.copy(alpha = 0.22f),
                startAngle = 150f,
                sweepAngle = 240f * animatedFraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth + 6.dp.toPx(), cap = StrokeCap.Round)
            )
            // Crisp active arc
            drawArc(
                color = accent,
                startAngle = 150f,
                sweepAngle = 240f * animatedFraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$clamped",
                style = MaterialTheme.typography.displaySmall,
                color = accent
            )
            Text(
                text = ratingLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TelemetryWaveform(
    values: List<Float>,
    accentColor: Color,
    minRange: Float,
    maxRange: Float,
    unitLabel: String,
    modifier: Modifier = Modifier
) {
    val safeRange = (maxRange - minRange).coerceAtLeast(1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .semantics {
                contentDescription = if (values.isEmpty()) {
                    "No live $unitLabel samples collected yet"
                } else {
                    "Live $unitLabel telemetry chart with ${values.size} samples"
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val padY = 8.dp.toPx()
        val usableH = (h - padY * 2).coerceAtLeast(1f)

        // Subtle horizontal gridlines
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = padY + usableH * frac
            drawLine(
                color = GridHairline.copy(alpha = 0.7f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        if (values.isEmpty()) return@Canvas

        val stepX = if (values.size > 1) w / (values.size - 1).toFloat() else w
        val points = values.mapIndexed { idx, v ->
            val norm = ((v - minRange) / safeRange).coerceIn(0f, 1f)
            val x = if (values.size == 1) w / 2f else idx * stepX
            val y = padY + usableH * (1f - norm)
            Offset(x, y)
        }

        if (points.size >= 2) {
            val linePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    lineTo(points[i].x, points[i].y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(points.last().x, h)
                lineTo(points.first().x, h)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.28f), Color.Transparent),
                    startY = 0f,
                    endY = h
                )
            )
            drawPath(
                path = linePath,
                color = accentColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        val last = points.last()
        drawCircle(color = accentColor.copy(alpha = 0.28f), radius = 7.dp.toPx(), center = last)
        drawCircle(color = accentColor, radius = 3.5.dp.toPx(), center = last)
    }
}
