package org.hermestalk.aac.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack

/**
 * Lightweight, reusable radial progress ring overlay shared by:
 * - F79: External eye-tracker / head-mouse hover-dwell progress
 * - F12: Single-tile visual countdown timer ring
 *
 * Automatically adapts contrast for Light, Dark, and OLED True Black themes and respects
 * system Reduced Motion by replacing sweeping motion cues with a clean high-contrast ring.
 */
@Composable
fun RadialProgressOverlay(
    progress: Float,
    modifier: Modifier = Modifier,
    ringColor: Color = defaultRadialRingColor(),
    trackColor: Color = defaultRadialTrackColor(),
    strokeWidth: Dp = 5.dp,
    ringDiameter: Dp? = null,
    isReducedMotion: Boolean = false,
    isPaused: Boolean = false,
    centerBadgeText: String? = null,
    backdropAlpha: Float = 0.14f
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledTrueBlack.current
    val effectiveRingColor = if (isPaused) ringColor.copy(alpha = 0.55f) else ringColor
    val effectiveBackdrop = when {
        backdropAlpha <= 0f -> Color.Transparent
        isOled -> Color.Black.copy(alpha = (backdropAlpha + 0.20f).coerceAtMost(0.55f))
        isDark -> Color.Black.copy(alpha = (backdropAlpha + 0.12f).coerceAtMost(0.45f))
        else -> Color.White.copy(alpha = (backdropAlpha + 0.12f).coerceAtMost(0.45f))
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(effectiveBackdrop)
    ) {
        val canvasModifier = if (ringDiameter != null) {
            Modifier.size(ringDiameter)
        } else {
            Modifier
                .fillMaxSize()
                .padding(8.dp)
        }

        Canvas(modifier = canvasModifier) {
            val strokePx = strokeWidth.toPx()
            val diameter = minOf(size.width, size.height) - strokePx
            if (diameter <= 2f) return@Canvas
            val topLeft = Offset(
                x = (size.width - diameter) / 2f,
                y = (size.height - diameter) / 2f
            )
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Under Reduced Motion, quantize arc updates to 10% steps to avoid smooth sweeping motion
            val displayProgress = if (isReducedMotion) {
                (kotlin.math.round(clampedProgress * 10f) / 10f).coerceIn(0f, 1f)
            } else {
                clampedProgress
            }

            if (displayProgress > 0.005f) {
                drawArc(
                    color = effectiveRingColor,
                    startAngle = -90f,
                    sweepAngle = 360f * displayProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        if (!centerBadgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .background(
                        color = if (isDark || isOled) {
                            Color.Black.copy(alpha = 0.82f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        },
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = centerBadgeText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = effectiveRingColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun defaultRadialRingColor(): Color {
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledTrueBlack.current
    return if (isDark || isOled) Color(0xFF22D3EE) else MaterialTheme.colorScheme.primary
}

@Composable
private fun defaultRadialTrackColor(): Color {
    val isDark = LocalIsDarkTheme.current
    val isOled = LocalOledTrueBlack.current
    return if (isDark || isOled) {
        Color.White.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    }
}
