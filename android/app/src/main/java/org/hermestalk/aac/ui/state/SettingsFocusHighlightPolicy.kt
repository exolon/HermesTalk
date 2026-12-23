package org.hermestalk.aac.ui.state

/**
 * One-shot focus target emitted when tapping a Caregiver Settings search result (QoL).
 * Each tap increments [nonce] so re-tapping the same search result reliably retriggers
 * smooth scrolling and the brief highlight pulse, while clearing after playback prevents
 * screen rotation from replaying it.
 */
data class SettingsFocusTarget(
    val cardId: String,
    val nonce: Long
)

data class FocusPulseStep(
    val targetAlpha: Float,
    val durationMs: Int
)

/**
 * Pure JVM policy for Caregiver Settings search jump focus targets and pulse timing.
 */
object SettingsFocusHighlightPolicy {

    const val TOP_CLEARANCE_DP: Float = 20f
    const val SCROLL_ANIMATION_MS: Int = 340

    fun createTarget(cardId: String, previousNonce: Long): SettingsFocusTarget =
        SettingsFocusTarget(cardId = cardId, nonce = previousNonce + 1L)

    fun clearIfMatches(
        current: SettingsFocusTarget?,
        completedNonce: Long
    ): SettingsFocusTarget? = if (current?.nonce == completedNonce) null else current

    /**
     * Returns the highlight alpha timeline:
     * - Normal motion: at most 2 gentle pulses totaling ~1.36 s.
     * - Reduced Motion: single steady fade totaling ~1.30 s with zero pulsing.
     */
    fun pulseSteps(isReducedMotion: Boolean): List<FocusPulseStep> = if (isReducedMotion) {
        listOf(
            FocusPulseStep(targetAlpha = 0.78f, durationMs = 120),
            FocusPulseStep(targetAlpha = 0.78f, durationMs = 800),
            FocusPulseStep(targetAlpha = 0f, durationMs = 380)
        )
    } else {
        listOf(
            FocusPulseStep(targetAlpha = 1.0f, durationMs = 220),
            FocusPulseStep(targetAlpha = 0.22f, durationMs = 220),
            FocusPulseStep(targetAlpha = 0.88f, durationMs = 220),
            FocusPulseStep(targetAlpha = 0f, durationMs = 700)
        )
    }

    fun totalDurationMs(isReducedMotion: Boolean): Int =
        pulseSteps(isReducedMotion).sumOf { it.durationMs }
}
