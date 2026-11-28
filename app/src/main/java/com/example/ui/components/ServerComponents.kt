package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ServerRunState
import com.example.ui.theme.AmberLed
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonLed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PhosphorGreen
import com.example.ui.theme.RecessedBay
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.sin

/**
 * Editorial Swiss Section Header with index number [01], title, and right-aligned technical spec code.
 */
@Composable
fun SwissSectionHeader(
    index: String,
    title: String,
    specCode: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = SignalOrange,
                    shape = RoundedCornerShape(1.dp)
                ) {
                    Text(
                        text = index,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = ObsidianBg,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        fontSize = 11.5.sp
                    ),
                    color = TextPrimary
                )
            }
            Text(
                text = specCode.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 0.8.sp,
                    fontSize = 10.sp
                ),
                color = TextMuted
            )
        }
        HorizontalDivider(thickness = 1.dp, color = CarbonBorder)
    }
}

/**
 * Physical LED Lamp Indicator with metallic bezel and subtle phosphor halo.
 */
@Composable
fun HardwareLedIndicator(
    label: String,
    active: Boolean,
    activeColor: Color = PhosphorGreen,
    pulseWhenActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    val effAlpha = if (active && pulseWhenActive) {
        val infiniteTransition = rememberInfiniteTransition(label = "led_pulse")
        val pulseAlpha by infiniteTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "led_alpha"
        )
        pulseAlpha
    } else {
        1f
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(modifier = Modifier.size(12.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            // Outer bezel ring
            drawCircle(
                color = Color(0xFF282D36),
                radius = radius
            )
            // Inner housing
            drawCircle(
                color = Color(0xFF070809),
                radius = radius * 0.78f
            )
            if (active) {
                // Soft glow
                drawCircle(
                    color = activeColor.copy(alpha = 0.28f * effAlpha),
                    radius = radius * 1.15f
                )
                // Core LED diode
                drawCircle(
                    color = activeColor.copy(alpha = effAlpha),
                    radius = radius * 0.56f
                )
                // Specular highlight dot
                drawCircle(
                    color = Color.White.copy(alpha = 0.7f * effAlpha),
                    radius = radius * 0.18f,
                    center = Offset(center.x - radius * 0.18f, center.y - radius * 0.18f)
                )
            } else {
                drawCircle(
                    color = Color(0xFF1E2229),
                    radius = radius * 0.52f
                )
            }
        }
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                fontSize = 10.sp
            ),
            color = if (active) TextPrimary else TextMuted
        )
    }
}

@Composable
fun StatusBeaconBadge(
    state: ServerRunState,
    modifier: Modifier = Modifier
) {
    val label = when (state) {
        ServerRunState.RUNNING -> "ONLINE // RUN"
        ServerRunState.STARTING -> "INIT // BOOT"
        ServerRunState.ERROR -> "FAULT // ERR"
        ServerRunState.STOPPED -> "STANDBY // OFF"
    }
    val ledColor by animateColorAsState(
        targetValue = when (state) {
            ServerRunState.RUNNING -> PhosphorGreen
            ServerRunState.STARTING -> AmberLed
            ServerRunState.ERROR -> CrimsonLed
            ServerRunState.STOPPED -> TextMuted
        },
        label = "beacon_color"
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(2.dp),
        color = RecessedBay,
        border = BorderStroke(1.dp, if (state == ServerRunState.RUNNING) PhosphorGreen.copy(alpha = 0.6f) else CarbonBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HardwareLedIndicator(
                label = label,
                active = state != ServerRunState.STOPPED,
                activeColor = ledColor,
                pulseWhenActive = state == ServerRunState.RUNNING || state == ServerRunState.STARTING
            )
        }
    }
}

/**
 * Tactile Hardware Dial + Segmented LED Telemetry Cell inside an exposed Swiss grid.
 */
@Composable
fun TactileDialTelemetryCell(
    code: String,
    label: String,
    valueText: String,
    unitText: String,
    subtitle: String,
    fraction: Float,
    accentColor: Color,
    useRadialDial: Boolean = true,
    history: List<Int> = emptyList(),
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val effectiveColor = when {
        clamped > 0.85f -> CrimsonLed
        clamped > 0.70f -> AmberLed
        else -> accentColor
    }

    Box(
        modifier = modifier
            .background(CarbonSurface)
            .drawSwissRegistrationBorder(CarbonBorder)
            .padding(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Spec Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$code // ${label.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = TextSecondary
                )
                HardwareLedIndicator(
                    label = if (clamped > 0.75f) "PEAK" else "NOM",
                    active = true,
                    activeColor = effectiveColor
                )
            }

            // Middle: Big Editorial Value + Hardware Dial or Waveform
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = valueText,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 27.sp,
                                lineHeight = 29.sp,
                                letterSpacing = (-0.8).sp
                            ),
                            color = TextPrimary,
                            maxLines = 1
                        )
                        if (unitText.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = unitText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = effectiveColor,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (useRadialDial) {
                    HardwareRadialDialCanvas(
                        fraction = clamped,
                        accentColor = effectiveColor,
                        modifier = Modifier.size(54.dp)
                    )
                } else if (history.isNotEmpty()) {
                    SparkBarChart(
                        values = history,
                        accentColor = effectiveColor,
                        modifier = Modifier
                            .width(60.dp)
                            .height(28.dp)
                    )
                }
            }

            // Bottom: 16-Segment Hardware LED Bar Meter
            SegmentedLedBarMeter(
                fraction = clamped,
                activeColor = effectiveColor,
                segments = 16,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
            )
        }
    }
}

@Composable
fun HardwareRadialDialCanvas(
    fraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 4.dp.toPx()
        val diameter = size.minDimension - strokeWidth * 2
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = diameter / 2f

        // Recessed dial face
        drawCircle(
            color = RecessedBay,
            radius = radius + strokeWidth * 0.6f,
            center = center
        )

        // Tick marks around 240 degree sweep (from 150 deg to 390 deg)
        val tickCount = 12
        for (i in 0..tickCount) {
            val angleDeg = 150f + (240f / tickCount) * i
            val rad = Math.toRadians(angleDeg.toDouble())
            val innerR = radius * 0.72f
            val outerR = radius * 0.90f
            val start = Offset(
                center.x + (innerR * cos(rad)).toFloat(),
                center.y + (innerR * sin(rad)).toFloat()
            )
            val end = Offset(
                center.x + (outerR * cos(rad)).toFloat(),
                center.y + (outerR * sin(rad)).toFloat()
            )
            val tickActive = (i.toFloat() / tickCount) <= fraction
            drawLine(
                color = if (tickActive) accentColor else Color(0xFF2B303A),
                start = start,
                end = end,
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Square
            )
        }

        // Background arc track
        drawArc(
            color = Color(0xFF20242C),
            startAngle = 150f,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = topLeft,
            size = Size(diameter, diameter),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )

        // Active sweep arc
        drawArc(
            color = accentColor,
            startAngle = 150f,
            sweepAngle = 240f * fraction.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = topLeft,
            size = Size(diameter, diameter),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )

        // Physical rotary pointer needle
        val needleDeg = 150f + 240f * fraction.coerceIn(0f, 1f)
        val needleRad = Math.toRadians(needleDeg.toDouble())
        val needleEnd = Offset(
            center.x + (radius * 0.65f * cos(needleRad)).toFloat(),
            center.y + (radius * 0.65f * sin(needleRad)).toFloat()
        )
        drawLine(
            color = TextPrimary,
            start = center,
            end = needleEnd,
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        // Center cap screw
        drawCircle(
            color = CarbonElevated,
            radius = 3.5.dp.toPx(),
            center = center
        )
        drawCircle(
            color = accentColor,
            radius = 1.5.dp.toPx(),
            center = center
        )
    }
}

@Composable
fun SegmentedLedBarMeter(
    fraction: Float,
    activeColor: Color,
    segments: Int = 16,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val gap = 2.dp.toPx()
        val segWidth = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(2f)
        val litCount = (fraction.coerceIn(0f, 1f) * segments).toInt()

        for (i in 0 until segments) {
            val left = i * (segWidth + gap)
            val isLit = i < litCount || (fraction > 0.01f && i == 0)
            val segColor = when {
                !isLit -> Color(0xFF1A1E24)
                i >= (segments * 0.85f).toInt() -> CrimsonLed
                i >= (segments * 0.70f).toInt() -> AmberLed
                else -> activeColor
            }
            drawRoundRect(
                color = segColor,
                topLeft = Offset(left, 0f),
                size = Size(segWidth, size.height),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }
    }
}

/**
 * Draws a crisp 1.dp Swiss architectural frame with corner registration ticks (+).
 */
fun Modifier.drawSwissRegistrationBorder(
    borderColor: Color = CarbonBorder,
    tickColor: Color = TextMuted
): Modifier = this.drawBehind {
    val stroke = 1.dp.toPx()
    val tick = 4.dp.toPx()

    // Outer 1.dp border
    drawRect(
        color = borderColor,
        topLeft = Offset.Zero,
        size = size,
        style = Stroke(width = stroke)
    )

    // 4 Corner Registration Marks
    // Top-Left
    drawLine(tickColor, Offset(0f, 0f), Offset(tick, 0f), strokeWidth = stroke * 1.4f)
    drawLine(tickColor, Offset(0f, 0f), Offset(0f, tick), strokeWidth = stroke * 1.4f)
    // Top-Right
    drawLine(tickColor, Offset(size.width - tick, 0f), Offset(size.width, 0f), strokeWidth = stroke * 1.4f)
    drawLine(tickColor, Offset(size.width, 0f), Offset(size.width, tick), strokeWidth = stroke * 1.4f)
    // Bottom-Left
    drawLine(tickColor, Offset(0f, size.height - tick), Offset(0f, size.height), strokeWidth = stroke * 1.4f)
    drawLine(tickColor, Offset(0f, size.height), Offset(tick, size.height), strokeWidth = stroke * 1.4f)
    // Bottom-Right
    drawLine(tickColor, Offset(size.width - tick, size.height), Offset(size.width, size.height), strokeWidth = stroke * 1.4f)
    drawLine(tickColor, Offset(size.width, size.height - tick), Offset(size.width, size.height), strokeWidth = stroke * 1.4f)
}

/**
 * Tactile Hardware DIP Switch / Toggle Button for rack settings.
 */
@Composable
fun HardwareDipSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(2.dp),
        color = RecessedBay,
        border = BorderStroke(1.dp, if (checked) PhosphorGreen.copy(alpha = 0.7f) else CarbonBorder),
        modifier = modifier
            .clickable { onCheckedChange(!checked) }
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .background(if (!checked) CarbonElevated else Color.Transparent)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "OFF",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp
                    ),
                    color = if (!checked) TextPrimary else TextMuted
                )
            }
            Box(
                modifier = Modifier
                    .background(if (checked) PhosphorGreen else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ON",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp
                    ),
                    color = if (checked) ObsidianBg else TextMuted
                )
            }
        }
    }
}

@Composable
fun SparkBarChart(
    values: List<Int>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (values.isEmpty()) return@Canvas
        val barCount = values.size.coerceAtLeast(1)
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        values.forEachIndexed { idx, v ->
            val frac = (v.coerceIn(5, 100) / 100f)
            val barH = size.height * frac
            val left = idx * (barWidth + gap)
            drawRect(
                color = accentColor.copy(alpha = if (idx == values.lastIndex) 1f else 0.45f),
                topLeft = Offset(left, size.height - barH),
                size = Size(barWidth, barH)
            )
        }
    }
}

@Composable
fun PortConfigDialog(
    currentPort: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var portText by remember { mutableStateOf(currentPort.toString()) }
    val parsed = portText.toIntOrNull()
    val valid = parsed != null && parsed in 1024..65535

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(2.dp),
        title = {
            Text(
                "SW-1 // KONFIGURASI PORT TCP",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Tetapkan port TCP server antara 1024 hingga 65535 (default: 8080).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text("PORT TCP", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("port_input_field")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let(onConfirm) },
                enabled = valid,
                shape = RoundedCornerShape(2.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                modifier = Modifier.testTag("port_save_button")
            ) {
                Text("APPLY [ENTER]", color = ObsidianBg, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = JetBrainsMonoFontFamily, color = TextSecondary)
            }
        }
    )
}

@Composable
fun PinConfigDialog(
    pinEnabled: Boolean,
    currentPin: String,
    onDismiss: () -> Unit,
    onConfirm: (Boolean, String) -> Unit
) {
    var enabled by remember { mutableStateOf(pinEnabled) }
    var pinText by remember { mutableStateOf(currentPin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(2.dp),
        title = {
            Text(
                "SW-2 // KEAMANAN ACCESS PIN",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kunci Web Dashboard dengan PIN", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        modifier = Modifier.testTag("pin_dialog_switch")
                    )
                }
                OutlinedTextField(
                    value = pinText,
                    onValueChange = { pinText = it.take(12) },
                    label = { Text("PIN TOKEN", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_input_field")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(enabled, pinText.ifBlank { "1234" }) },
                shape = RoundedCornerShape(2.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SignalOrange),
                modifier = Modifier.testTag("pin_save_button")
            ) {
                Text("APPLY [ENTER]", color = ObsidianBg, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = JetBrainsMonoFontFamily, color = TextSecondary)
            }
        }
    )
}
