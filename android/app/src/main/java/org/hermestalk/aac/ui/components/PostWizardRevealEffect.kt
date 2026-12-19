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
 * - Starts after a brief [START_DELAY_MS] (150 ms) once the Onboarding overlay is removed so the
 *   entrance does not play underneath the wizard exit.
 * - Calm, clearly visible staggered entrance (~920–1,080 ms total across 3x3 / 4x5 / 5x6 boards):
 *   - Per-band duration: 450 ms with `FastOutSlowInEasing`
 *   - Stagger step: 80 ms between bands (Message Strip -> Pinned Core -> visible fringe rows)
 *   - Motion: `alpha: 0f -> 1f`, `translationY: 24.dp -> 0.dp`, `scale: 0.96f -> 1f`
 * - Respects Reduced Motion (app toggle F59 + OS animator scale): skips translation, scale, and
 *   stagger immediately with zero motion.
 */
data class PostWizardRevealSlotTiming(
    val delayMs: Int,
    val durationMs: Int,
    val translationYDp: Float,
    val initialScale: Float,
    val animateAlpha: Boolean
)

object PostWizardRevealPolicy {
    const val START_DELAY_MS: Int = 150
    const val STAGGER_MS: Int = 80
    const val SLOT_DURATION_MS: Int = 450
    const val INITIAL_TRANSLATION_Y_DP: Float = 24f
    const val INITIAL_SCALE: Float = 0.96f
    const val MAX_STAGGER_SLOTS: Int = 7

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
                initialScale = 1f,
                animateAlpha = false
            )
        }
        val clampedSlot = slotIndex.coerceIn(0, MAX_STAGGER_SLOTS - 1)
        return PostWizardRevealSlotTiming(
            delayMs = START_DELAY_MS + (clampedSlot * STAGGER_MS),
            durationMs = SLOT_DURATION_MS,
            translationYDp = INITIAL_TRANSLATION_Y_DP,
            initialScale = INITIAL_SCALE,
            animateAlpha = true
        )
    }

    fun totalDurationMs(
        slotCount: Int = MAX_STAGGER_SLOTS,
        isReducedMotion: Boolean
    ): Int {
        if (isReducedMotion) return 0
        val clampedCount = slotCount.coerceIn(1, MAX_STAGGER_SLOTS)
        return START_DELAY_MS + ((clampedCount - 1) * STAGGER_MS) + SLOT_DURATION_MS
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
 *
 * Arms immediately on the first composition frame after `!isOnboardingOpen` via
 * `effectiveActiveNonce` so bands start hidden during the 150 ms start delay without any 1-frame flash.
 */
@Composable
fun rememberPostWizardRevealState(
    revealNonce: Long,
    isOnboardingOpen: Boolean,
    isReducedMotion: Boolean
): PostWizardRevealState {
    var lastConsumedNonce by rememberSaveable { mutableLongStateOf(0L) }
    var activeNonce by remember { mutableLongStateOf(0L) }
    val isPendingTrigger = PostWizardRevealPolicy.shouldTriggerReveal(
        revealNonce = revealNonce,
        lastConsumedNonce = lastConsumedNonce,
        isOnboardingOpen = isOnboardingOpen
    )

    LaunchedEffect(revealNonce, isOnboardingOpen, isReducedMotion) {
        if (PostWizardRevealPolicy.shouldTriggerReveal(revealNonce, lastConsumedNonce, isOnboardingOpen)) {
            lastConsumedNonce = revealNonce
            if (isReducedMotion) {
                activeNonce = 0L
            } else {
                activeNonce = revealNonce
                val totalMs = PostWizardRevealPolicy.totalDurationMs(isReducedMotion = false).toLong() + 60L
                delay(totalMs)
                if (activeNonce == revealNonce) {
                    activeNonce = 0L
                }
            }
        }
    }

    val effectiveActiveNonce = if (isPendingTrigger && !isReducedMotion) revealNonce else activeNonce
    return PostWizardRevealState(
        activeNonce = effectiveActiveNonce,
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
    if (!timing.animateAlpha && timing.translationYDp == 0f && timing.initialScale == 1f) {
        return@composed this
    }

    val density = LocalDensity.current
    val initialTranslationPx = with(density) { timing.translationYDp.dp.toPx() }
    val alphaAnim = remember(revealState.activeNonce, slotIndex) { Animatable(0f) }
    val translationAnim = remember(revealState.activeNonce, slotIndex) { Animatable(initialTranslationPx) }
    val scaleAnim = remember(revealState.activeNonce, slotIndex) { Animatable(timing.initialScale) }

    LaunchedEffect(revealState.activeNonce, slotIndex) {
        val spec = tween<Float>(
            durationMillis = timing.durationMs,
            delayMillis = timing.delayMs,
            easing = FastOutSlowInEasing
        )
        launch { alphaAnim.animateTo(1f, animationSpec = spec) }
        launch { translationAnim.animateTo(0f, animationSpec = spec) }
        launch { scaleAnim.animateTo(1f, animationSpec = spec) }
    }

    this.graphicsLayer {
        alpha = alphaAnim.value
        translationY = translationAnim.value
        scaleX = scaleAnim.value
        scaleY = scaleAnim.value
    }
}
