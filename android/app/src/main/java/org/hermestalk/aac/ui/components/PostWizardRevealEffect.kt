package org.hermestalk.aac.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure JVM timing and trigger policy for the one-shot post-wizard board reveal animation:
 * - Fires ONLY once when exiting the Onboarding Wizard (Finish or Skip), never on cold launches,
 *   upgrades, or screen rotations.
 * - Calm staggered entrance (`alpha: 0f -> 1f`, `translationY: 14dp -> 0dp`, `FastOutSlowInEasing`,
 *   30 ms stagger across Message Strip, Pinned Core, and visible fringe rows, completing in <= 470 ms).
 * - Respects Reduced Motion (app setting + OS animator scale): skips translation and stagger immediately.
 */
data class PostWizardRevealSlotTiming(
    val delayMs: Int,
    val durationMs: Int,
    val translationYDp: Float,
    val animateAlpha: Boolean
)

object PostWizardRevealPolicy {
    const val STAGGER_MS: Int = 30
    const val SLOT_DURATION_MS: Int = 260
    const val INITIAL_TRANSLATION_Y_DP: Float = 14f
    const val MAX_STAGGER_SLOTS: Int = 8

    fun shouldTriggerReveal(
        revealNonce: Long,
        lastConsumedNonce: Long,
        isOnboardingOpen: Boolean
    ): Boolean = revealNonce > 0L && revealNonce > lastConsumedNonce && !isOnboardingOpen

    fun timingForSlot(
        slotIndex: Int,
        isReducedMotion: Boolean
    ): PostWizardRevealSlotTiming {
        if (isReducedMotion) {
            return PostWizardRevealSlotTiming(
                delayMs = 0,
                durationMs = 0,
                translationYDp = 0f,
                animateAlpha = false
            )
        }
        val clampedSlot = slotIndex.coerceIn(0, MAX_STAGGER_SLOTS - 1)
        return PostWizardRevealSlotTiming(
            delayMs = clampedSlot * STAGGER_MS,
            durationMs = SLOT_DURATION_MS,
            translationYDp = INITIAL_TRANSLATION_Y_DP,
            animateAlpha = true
        )
    }

    fun totalDurationMs(
        slotCount: Int = MAX_STAGGER_SLOTS,
        isReducedMotion: Boolean
    ): Int {
        if (isReducedMotion) return 0
        val clampedCount = slotCount.coerceIn(1, MAX_STAGGER_SLOTS)
        return ((clampedCount - 1) * STAGGER_MS) + SLOT_DURATION_MS
    }
}

data class PostWizardRevealState(
    val activeNonce: Long = 0L,
    val isReducedMotion: Boolean = false
) {
    val isActive: Boolean
        get() = activeNonce > 0L && !isReducedMotion

    companion object {
        val Idle = PostWizardRevealState()
    }
}

val LocalPostWizardRevealState = compositionLocalOf { PostWizardRevealState.Idle }

/**
 * Manages the one-shot reveal lifecycle across recompositions and survives screen rotation via
 * [rememberSaveable] so rotating the device never replays an already-consumed reveal.
 */
@Composable
fun rememberPostWizardRevealState(
    revealNonce: Long,
    isOnboardingOpen: Boolean,
    isReducedMotion: Boolean
): PostWizardRevealState {
    var lastConsumedNonce by rememberSaveable { mutableLongStateOf(0L) }
    var activeNonce by remember { mutableLongStateOf(0L) }

    LaunchedEffect(revealNonce, isOnboardingOpen, isReducedMotion) {
        if (PostWizardRevealPolicy.shouldTriggerReveal(revealNonce, lastConsumedNonce, isOnboardingOpen)) {
            lastConsumedNonce = revealNonce
            if (isReducedMotion) {
                activeNonce = 0L
            } else {
                activeNonce = revealNonce
                val totalMs = PostWizardRevealPolicy.totalDurationMs(isReducedMotion = false).toLong() + 40L
                delay(totalMs)
                if (activeNonce == revealNonce) {
                    activeNonce = 0L
                }
            }
        }
    }

    return PostWizardRevealState(
        activeNonce = activeNonce,
        isReducedMotion = isReducedMotion
    )
}

/**
 * Non-blocking GPU-only staggered reveal modifier (`graphicsLayer` never intercepts touch input).
 * Slot 0 = Message Strip / Top Chrome, Slot 1 = Pinned Core, Slots 2+ = visible fringe grid rows.
 */
fun Modifier.postWizardRevealSlot(slotIndex: Int): Modifier = composed {
    val revealState = LocalPostWizardRevealState.current
    if (!revealState.isActive) return@composed this

    val timing = remember(slotIndex, revealState.isReducedMotion) {
        PostWizardRevealPolicy.timingForSlot(slotIndex, revealState.isReducedMotion)
    }
    if (!timing.animateAlpha && timing.translationYDp == 0f) return@composed this

    val density = LocalDensity.current
    val initialTranslationPx = with(density) { timing.translationYDp.dp.toPx() }
    val alphaAnim = remember(revealState.activeNonce, slotIndex) { Animatable(0f) }
    val translationAnim = remember(revealState.activeNonce, slotIndex) { Animatable(initialTranslationPx) }

    LaunchedEffect(revealState.activeNonce, slotIndex) {
        val spec = tween<Float>(
            durationMillis = timing.durationMs,
            delayMillis = timing.delayMs,
            easing = FastOutSlowInEasing
        )
        launch { alphaAnim.animateTo(1f, animationSpec = spec) }
        launch { translationAnim.animateTo(0f, animationSpec = spec) }
    }

    this.graphicsLayer {
        alpha = alphaAnim.value
        translationY = translationAnim.value
    }
}
