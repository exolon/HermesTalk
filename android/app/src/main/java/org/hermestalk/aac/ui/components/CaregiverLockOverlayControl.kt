package org.hermestalk.aac.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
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

private const val SHORT_TAP_HINT_DURATION_MS = 2500L

/**
 * Unmistakable 2-second Caregiver Lock padlock with finger-occlusion protection:
 * - While holding, renders a high-contrast offset progress pill clearly BELOW the padlock
 *   (outside the user's fingertip touch area) with a live 0%->100% horizontal fill bar and label,
 *   plus subtle haptic feedback on press start and unlock completion.
 * - On short tap (< 2s), shows a 2.5s non-blocking hint pill ("Hold 2 seconds for Settings").
 * - On the first post-onboarding session before the user's first unlock, displays a small
 *   anchored callout pointer pointing directly at the padlock (tappable to dismiss permanently).
 */
@Composable
fun CaregiverHoldLockOverlayButton(
    holdDurationMs: Int,
    showFirstRunPointer: Boolean,
    dismissHintNonce: Long,
    onUnlocked: () -> Unit,
    onDismissFirstRunPointer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    var isHolding by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var showShortTapHint by remember { mutableStateOf(false) }
    var shortTapHintNonce by remember { mutableStateOf(0L) }
    var hintShownAtDismissNonce by remember { mutableStateOf(-1L) }

    val lockDescription = stringResource(R.string.settings_lock_cd)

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

    val popupOffsetY = with(density) { 52.dp.roundToPx() }

    Box(contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = if (isHolding) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
            },
            border = if (isHolding) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            } else {
                null
            },
            modifier = modifier
                .size(44.dp)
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
                            // Released before completing the 2s hold: surface the short-tap hint pill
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
                    tint = if (isHolding) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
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

        // First-run anchored pointer bubble (non-modal, no checkbox; dismisses permanently on tap or first unlock)
        if (!isHolding && !showShortTapHint && showFirstRunPointer) {
            val bubbleBg = MaterialTheme.colorScheme.primary
            val bubbleFg = MaterialTheme.colorScheme.onPrimary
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
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.clickable(onClick = onDismissFirstRunPointer)
                ) {
                    // Upward pointer triangle anchored beneath the padlock center
                    Canvas(
                        modifier = Modifier
                            .padding(end = 15.dp)
                            .size(width = 14.dp, height = 7.dp)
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
                        shape = RoundedCornerShape(14.dp),
                        color = bubbleBg,
                        shadowElevation = 6.dp,
                        modifier = Modifier.widthIn(max = 260.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.lock_first_run_pointer),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = bubbleFg,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}
