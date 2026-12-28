package org.hermestalk.aac.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.theme.DriveUpdateAccentDark
import org.hermestalk.aac.ui.theme.DriveUpdateAccentLight
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme

private const val SHORT_TAP_HINT_DURATION_MS = 2500L

/**
 * Unmistakable 2-second Caregiver Lock padlock with finger-occlusion protection & first-run discovery (U02):
 * - While holding, renders a high-contrast offset progress pill clearly BELOW the padlock
 *   (outside the user's fingertip touch area) with a live 0%->100% horizontal fill bar and label,
 *   plus subtle haptic feedback on press start and unlock completion.
 * - On short tap (< 2s), triggers a brief scale + ring pulse on the padlock and shows a 2.5s
 *   non-blocking hint pill ("Hold 2s for Settings").
 * - Before the caregiver's first unlock (including right after skipping the Setup Wizard),
 *   displays a high-contrast Material 3 coachmark bubble pointing directly at the padlock with
 *   an explicit "Got it / Το κατάλαβα" dismiss button without blocking board or Message Strip taps.
 */
@Composable
fun CaregiverHoldLockOverlayButton(
    holdDurationMs: Int,
    showFirstRunPointer: Boolean,
    dismissHintNonce: Long,
    onUnlocked: () -> Unit,
    onDismissFirstRunPointer: () -> Unit,
    showDriveUpdateDot: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    var isHolding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var showShortTapHint by remember { mutableStateOf(false) }
    var shortTapHintNonce by remember { mutableLongStateOf(0L) }
    var hintShownAtDismissNonce by remember { mutableLongStateOf(-1L) }

    val pulseScale = remember { Animatable(1f) }
    val pulseRingProgress = remember { Animatable(0f) }

    val lockDescription = stringResource(R.string.settings_lock_cd)

    // Brief scale + expanding ring pulse whenever the locked padlock receives a short tap (< 2s)
    LaunchedEffect(shortTapHintNonce) {
        if (shortTapHintNonce > 0L) {
            pulseRingProgress.snapTo(0f)
            launch {
                pulseScale.animateTo(1.18f, animationSpec = tween(110, easing = FastOutSlowInEasing))
                pulseScale.animateTo(1f, animationSpec = tween(180, easing = FastOutSlowInEasing))
            }
            pulseRingProgress.animateTo(1f, animationSpec = tween(360, easing = FastOutSlowInEasing))
            pulseRingProgress.snapTo(0f)
        }
    }

    // Auto-dismiss short-tap hint after 2.5 seconds
    LaunchedEffect(showShortTapHint, shortTapHintNonce) {
        if (showShortTapHint) {
            delay(SHORT_TAP_HINT_DURATION_MS)
            showShortTapHint = false
        }
    }

    // Dismiss short-tap hint immediately if the user touches elsewhere on the board
    LaunchedEffect(dismissHintNonce) {
        if (showShortTapHint && dismissHintNonce > hintShownAtDismissNonce) {
            showShortTapHint = false
        }
    }

    val popupOffsetY = with(density) { 48.dp.roundToPx() }
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(contentAlignment = Alignment.Center) {
        // Expanding pulse ring on short tap
        val ringFraction = pulseRingProgress.value
        if (ringFraction > 0f && ringFraction < 1f) {
            Canvas(modifier = Modifier.size(56.dp)) {
                val radius = (size.minDimension * 0.36f) + (size.minDimension * 0.20f * ringFraction)
                val alpha = (1f - ringFraction).coerceIn(0f, 1f) * 0.85f
                drawCircle(
                    color = primaryColor.copy(alpha = alpha),
                    radius = radius,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = when {
                isHolding -> MaterialTheme.colorScheme.primaryContainer
                showFirstRunPointer -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
            },
            border = when {
                isHolding -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                showFirstRunPointer -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                else -> null
            },
            modifier = modifier
                .size(44.dp)
                .scale(pulseScale.value)
                .semantics { contentDescription = lockDescription }
                .pointerInput(holdDurationMs) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        isHolding = true
                        showShortTapHint = false
                        holdProgress = 0.02f
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                        val totalMs = holdDurationMs.coerceAtLeast(500).toLong()
                        val stepMs = 32L
                        var unlockedInGesture = false

                        val timerJob = scope.launch {
                            var elapsed = 0L
                            while (elapsed < totalMs) {
                                delay(stepMs)
                                elapsed += stepMs
                                holdProgress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                            }
                            unlockedInGesture = true
                            isHolding = false
                            holdProgress = 0f
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onUnlocked()
                        }

                        val up = waitForUpOrCancellation()
                        timerJob.cancel()
                        isHolding = false
                        holdProgress = 0f

                        if (!unlockedInGesture && up != null) {
                            // Released before completing the 2s hold: pulse padlock + surface short-tap hint pill
                            hintShownAtDismissNonce = dismissHintNonce
                            shortTapHintNonce += 1L
                            showShortTapHint = true
                        }
                    }
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (holdProgress > 0f) {
                    CircularProgressIndicator(
                        progress = { holdProgress },
                        strokeWidth = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (isHolding || showFirstRunPointer) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (showDriveUpdateDot && !isHolding) {
            val dotColor = if (LocalIsDarkTheme.current) DriveUpdateAccentDark else DriveUpdateAccentLight
            Surface(
                shape = CircleShape,
                color = dotColor,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(8.dp)
            ) {}
        }

        // Offset live progress pill (visible while holding — completely clear of user's fingertip)
        if (isHolding) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(x = 0, y = popupOffsetY),
                properties = PopupProperties(
                    focusable = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                    clippingEnabled = true
                )
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                    modifier = Modifier.width(220.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.inversePrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.lock_hold_progress_label),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.inverseOnSurface
                            )
                        }
                        LinearProgressIndicator(
                            progress = { holdProgress },
                            color = MaterialTheme.colorScheme.inversePrimary,
                            trackColor = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.24f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                        )
                    }
                }
            }
        }

        // Short-tap hint pill (2.5s non-blocking feedback on early release)
        if (!isHolding && showShortTapHint) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(x = 0, y = popupOffsetY),
                properties = PopupProperties(
                    focusable = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                    clippingEnabled = true
                )
            ) {
                AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.45f)),
                        modifier = Modifier.widthIn(max = 280.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.inversePrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.lock_short_tap_hint),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.inverseOnSurface
                            )
                        }
                    }
                }
            }
        }

        // First-run high-contrast coachmark bubble (U02):
        // Non-focusable so Pinned Core & Message Strip taps pass straight through; explicit "Got it" button.
        if (!isHolding && !showShortTapHint && showFirstRunPointer) {
            val bubbleBg = MaterialTheme.colorScheme.inverseSurface
            val bubbleFg = MaterialTheme.colorScheme.inverseOnSurface
            val accentColor = MaterialTheme.colorScheme.inversePrimary
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(x = 0, y = popupOffsetY - with(density) { 4.dp.roundToPx() }),
                properties = PopupProperties(
                    focusable = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                    clippingEnabled = true
                )
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    // Upward directional pointer anchored beneath the padlock center
                    Canvas(
                        modifier = Modifier
                            .padding(end = 14.dp)
                            .size(width = 16.dp, height = 8.dp)
                    ) {
                        val path = Path().apply {
                            moveTo(size.width / 2f, 0f)
                            lineTo(size.width, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(path = path, color = bubbleBg)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = bubbleBg,
                        shadowElevation = 10.dp,
                        border = BorderStroke(1.25.dp, accentColor.copy(alpha = 0.7f)),
                        modifier = Modifier.widthIn(max = 284.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.lock_first_run_pointer),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = bubbleFg
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilledTonalButton(
                                    onClick = onDismissFirstRunPointer,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = accentColor,
                                        contentColor = bubbleBg
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.lock_first_run_got_it),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
