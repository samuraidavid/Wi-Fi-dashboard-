package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DeviceEntity
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.GridHairline
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PanelSlate
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private data class LogicalNodeLayout(
    val device: DeviceEntity,
    val angleRad: Float,
    val ringFraction: Float
)

/**
 * Network Topology radar-inspired Canvas visualization.
 * IMPORTANT: Represents LOGICAL network membership around the gateway router — NOT physical direction or distance.
 */
@Composable
fun NetworkTopologyCanvas(
    devices: List<DeviceEntity>,
    gatewayIp: String?,
    isScanning: Boolean,
    showOffline: Boolean,
    onDeviceTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
    selectedDeviceId: Long? = null
) {
    val visibleDevices = remember(devices, showOffline) {
        if (showOffline) devices else devices.filter { it.isOnline }
    }

    // Evenly space devices logically on deterministic rings (never claims physical direction/distance)
    val layouts = remember(visibleDevices) {
        val online = visibleDevices.filter { it.isOnline }
        val offline = visibleDevices.filter { !it.isOnline }
        val result = mutableListOf<LogicalNodeLayout>()
        online.forEachIndexed { idx, device ->
            val angle = ((2.0 * PI) * idx / online.size.coerceAtLeast(1) - PI / 2.0).toFloat()
            val ring = if (device.isTrusted) 0.48f else 0.72f
            result.add(LogicalNodeLayout(device, angle, ring))
        }
        offline.forEachIndexed { idx, device ->
            val angle = ((2.0 * PI) * idx / offline.size.coerceAtLeast(1) - PI / 3.0).toFloat()
            result.add(LogicalNodeLayout(device, angle, 0.90f))
        }
        result
    }

    val sweepAngle = if (isScanning) {
        val transition = rememberInfiniteTransition(label = "radar_sweep")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sweep_angle"
        )
        angle
    } else {
        -45f
    }

    val textMeasurer = rememberTextMeasurer()
    val nodeLabelStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 9.sp,
            color = Color(0xFFE6F1FF)
        )
    }
    val ringLabelStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 8.sp,
            color = TextSecondary.copy(alpha = 0.7f)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .semantics {
                contentDescription = "Network topology graph showing router at center and ${visibleDevices.size} devices logically arranged around it. Not a physical location map."
            }
            .pointerInput(layouts) {
                detectTapGestures { tapOffset ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val center = Offset(w / 2f, h / 2f)
                    val maxRadius = (min(w, h) / 2f) - 24.dp.toPx()
                    val hitThreshold = 26.dp.toPx()
                    val hit = layouts.firstOrNull { layout ->
                        val r = maxRadius * layout.ringFraction
                        val pos = Offset(
                            x = center.x + r * cos(layout.angleRad),
                            y = center.y + r * sin(layout.angleRad)
                        )
                        hypot(tapOffset.x - pos.x, tapOffset.y - pos.y) <= hitThreshold
                    }
                    if (hit != null) {
                        onDeviceTap(hit.device.id)
                    }
                }
            }
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = (min(size.width, size.height) / 2f) - 24.dp.toPx()
        if (maxRadius <= 0f) return@Canvas

        // Soft radial background atmosphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(NeonCyan.copy(alpha = 0.14f), PanelSlate.copy(alpha = 0.1f), Color.Transparent),
                center = center,
                radius = maxRadius * 1.18f
            ),
            radius = maxRadius * 1.18f,
            center = center
        )

        // Outer decorative NOC polar tick ring (visual styling only — NOT bearing/direction)
        val outerRing = maxRadius * 0.99f
        drawCircle(
            color = GridHairline.copy(alpha = 0.55f),
            radius = outerRing,
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )
        for (deg in 0 until 360 step 15) {
            val rad = Math.toRadians(deg.toDouble())
            val isMajor = deg % 45 == 0
            val innerTick = outerRing - (if (isMajor) 8.dp.toPx() else 4.dp.toPx())
            drawLine(
                color = if (isMajor) NeonCyan.copy(alpha = 0.45f) else GridHairline,
                start = Offset(center.x + innerTick * cos(rad).toFloat(), center.y + innerTick * sin(rad).toFloat()),
                end = Offset(center.x + outerRing * cos(rad).toFloat(), center.y + outerRing * sin(rad).toFloat()),
                strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
            )
        }

        // Concentric logical rings (Trusted, Unknown/Online, Offline/Historical)
        val ringFractions = listOf(0.48f to "TRUSTED", 0.72f to "UNKNOWN", 0.90f to "OFFLINE")
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        ringFractions.forEach { (fraction, label) ->
            val r = maxRadius * fraction
            drawCircle(
                color = GridHairline,
                radius = r,
                center = center,
                style = Stroke(width = 1.dp.toPx(), pathEffect = if (fraction > 0.8f) dash else null)
            )
            val measured = textMeasurer.measure(label, ringLabelStyle)
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(center.x - measured.size.width / 2f, center.y - r + 4.dp.toPx())
            )
        }

        // Crosshair axes
        drawLine(
            color = GridHairline.copy(alpha = 0.6f),
            start = Offset(center.x - maxRadius, center.y),
            end = Offset(center.x + maxRadius, center.y),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = GridHairline.copy(alpha = 0.6f),
            start = Offset(center.x, center.y - maxRadius),
            end = Offset(center.x, center.y + maxRadius),
            strokeWidth = 1.dp.toPx()
        )

        // Sweep wedge (active animation while scanning)
        rotate(degrees = sweepAngle, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.82f to Color.Transparent,
                    0.96f to NeonCyan.copy(alpha = if (isScanning) 0.28f else 0.08f),
                    1f to NeonCyan.copy(alpha = if (isScanning) 0.50f else 0.16f),
                    center = center
                ),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = true,
                topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                size = androidx.compose.ui.geometry.Size(maxRadius * 2, maxRadius * 2)
            )
            drawLine(
                color = NeonCyan.copy(alpha = if (isScanning) 0.80f else 0.28f),
                start = center,
                end = Offset(center.x + maxRadius, center.y),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        // Connection lines & logical device nodes
        layouts.forEach { layout ->
            val r = maxRadius * layout.ringFraction
            val pos = Offset(
                x = center.x + r * cos(layout.angleRad),
                y = center.y + r * sin(layout.angleRad)
            )
            val nodeColor = when {
                !layout.device.isOnline -> TextSecondary
                layout.device.isTrusted -> EmeraldSignal
                else -> AmberWarning
            }
            val isSelected = layout.device.id == selectedDeviceId
            drawLine(
                color = nodeColor.copy(alpha = if (isSelected) 0.85f else if (layout.device.isOnline) 0.45f else 0.2f),
                start = center,
                end = pos,
                strokeWidth = if (isSelected) 2.dp.toPx() else 1.2.dp.toPx(),
                pathEffect = if (!layout.device.isOnline) dash else null
            )

            // Selected HUD reticle ring
            if (isSelected) {
                drawCircle(
                    color = NeonCyan,
                    radius = 18.dp.toPx(),
                    center = pos,
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f))
                )
            }

            // Outer halo
            drawCircle(
                color = nodeColor.copy(alpha = if (layout.device.isOnline) 0.24f else 0.10f),
                radius = 14.dp.toPx(),
                center = pos
            )
            // Inner dot
            drawCircle(
                color = nodeColor,
                radius = 6.5.dp.toPx(),
                center = pos
            )
            drawCircle(
                color = Color(0xFF070D17),
                radius = 2.dp.toPx(),
                center = pos
            )

            val shortLabel = layout.device.ipAddress.substringAfterLast('.').let { ".$it" }
            val textResult = textMeasurer.measure(shortLabel, nodeLabelStyle)
            drawText(
                textLayoutResult = textResult,
                topLeft = Offset(
                    pos.x - textResult.size.width / 2f,
                    pos.y + 11.dp.toPx()
                )
            )
        }

        // Central router node
        drawCircle(
            color = NeonCyan.copy(alpha = 0.22f),
            radius = 22.dp.toPx(),
            center = center
        )
        drawCircle(
            color = PanelSlate,
            radius = 15.dp.toPx(),
            center = center
        )
        drawCircle(
            color = NeonCyan,
            radius = 15.dp.toPx(),
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(
            color = NeonCyan,
            radius = 4.5.dp.toPx(),
            center = center
        )
        val gwLabel = textMeasurer.measure(gatewayIp?.substringAfterLast('.')?.let { "GW .$it" } ?: "ROUTER", nodeLabelStyle)
        drawText(
            textLayoutResult = gwLabel,
            topLeft = Offset(center.x - gwLabel.size.width / 2f, center.y + 18.dp.toPx())
        )
    }
}
