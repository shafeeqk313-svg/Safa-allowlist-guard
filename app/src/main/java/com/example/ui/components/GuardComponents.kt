package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Clean geometric Islamic-inspired octagonal shield emblem drawn with Compose Canvas.
 * Contains no faces or visual clutter.
 */
@Composable
fun SafaShieldEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    shieldColor: Color = MaterialTheme.colorScheme.primary,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    innerColor: Color = MaterialTheme.colorScheme.surface
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f

        val outerShield = Path().apply {
            moveTo(cx, h * 0.06f)
            lineTo(w * 0.84f, h * 0.20f)
            lineTo(w * 0.84f, h * 0.54f)
            quadraticTo(w * 0.84f, h * 0.80f, cx, h * 0.94f)
            quadraticTo(w * 0.16f, h * 0.80f, w * 0.16f, h * 0.54f)
            lineTo(w * 0.16f, h * 0.20f)
            close()
        }
        drawPath(path = outerShield, color = shieldColor)

        val innerBorder = Path().apply {
            moveTo(cx, h * 0.14f)
            lineTo(w * 0.76f, h * 0.25f)
            lineTo(w * 0.76f, h * 0.53f)
            quadraticTo(w * 0.76f, h * 0.74f, cx, h * 0.85f)
            quadraticTo(w * 0.24f, h * 0.74f, w * 0.24f, h * 0.53f)
            lineTo(w * 0.24f, h * 0.25f)
            close()
        }
        drawPath(
            path = innerBorder,
            color = accentColor.copy(alpha = 0.65f),
            style = Stroke(width = w * 0.028f)
        )

        // Geometric padlock shackle
        val shackleWidth = w * 0.24f
        drawArc(
            color = innerColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - shackleWidth / 2f, h * 0.30f),
            size = Size(shackleWidth, h * 0.24f),
            style = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
        )

        // Padlock body
        val bodyW = w * 0.36f
        val bodyH = h * 0.26f
        drawRoundRect(
            color = innerColor,
            topLeft = Offset(cx - bodyW / 2f, h * 0.43f),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )

        // Keyhole in brushed accent brass
        drawCircle(
            color = accentColor,
            radius = w * 0.042f,
            center = Offset(cx, h * 0.535f)
        )
        drawLine(
            color = accentColor,
            start = Offset(cx, h * 0.55f),
            end = Offset(cx, h * 0.625f),
            strokeWidth = w * 0.036f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun PinDotsIndicator(
    pinLength: Int,
    maxLength: Int = 8,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val activeColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val displaySlots = maxOf(4, minOf(maxLength, if (pinLength <= 4) 4 else pinLength))
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(displaySlots) { index ->
            val filled = index < pinLength
            Box(
                modifier = Modifier
                    .size(if (filled) 15.dp else 13.dp)
                    .clip(CircleShape)
                    .background(if (filled) activeColor else Color.Transparent)
                    .border(
                        width = 1.8.dp,
                        color = if (filled) activeColor else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
fun NumericPinKeypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    enabled: Boolean = true,
    submitEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9")
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                row.forEach { digit ->
                    KeypadDigitButton(
                        digit = digit,
                        enabled = enabled,
                        onClick = { onDigit(digit) }
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier
                    .size(width = 76.dp, height = 58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = enabled, onClick = onBackspace)
                    .testTag("keypad_backspace"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            KeypadDigitButton(
                digit = "0",
                enabled = enabled,
                onClick = { onDigit("0") }
            )

            Surface(
                modifier = Modifier
                    .size(width = 76.dp, height = 58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(enabled = enabled && submitEnabled, onClick = onSubmit)
                    .testTag("keypad_submit"),
                shape = RoundedCornerShape(18.dp),
                color = if (enabled && submitEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Verify PIN",
                        tint = if (enabled && submitEnabled) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun KeypadDigitButton(
    digit: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(width = 76.dp, height = 58.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = "Digit $digit" }
            .testTag("keypad_digit_$digit"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp
    ) {
        Box(
            modifier = Modifier
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(18.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = digit,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                }
            )
        }
    }
}

@Composable
fun StatusPillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun SubtleMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
