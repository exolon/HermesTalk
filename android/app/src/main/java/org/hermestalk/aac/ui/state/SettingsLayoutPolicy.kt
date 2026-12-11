package org.hermestalk.aac.ui.state

/**
 * Pure JVM responsive viewport policy for Caregiver Settings and modal dialogs (T65).
 * Keeps landscape phones, narrow portrait phones, and tablets free from horizontal clipping
 * and guarantees bounded vertical height for scrolling dialogs like Changelog.
 */
data class SettingsViewportMetrics(
    val isCompactViewport: Boolean,
    val isShortLandscapePhone: Boolean,
    val useNavigationRail: Boolean,
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val dialogMaxHeightFraction: Float,
    val dialogMaxWidthFraction: Float
)

object SettingsLayoutPolicy {
    const val COMPACT_WIDTH_THRESHOLD_DP: Float = 600f
    const val SHORT_LANDSCAPE_HEIGHT_THRESHOLD_DP: Float = 500f
    const val PORTRAIT_DIALOG_MAX_HEIGHT_FRACTION: Float = 0.85f
    const val LANDSCAPE_DIALOG_MAX_HEIGHT_FRACTION: Float = 0.92f

    fun resolve(widthDp: Float, heightDp: Float): SettingsViewportMetrics {
        val safeW = widthDp.coerceAtLeast(1f)
        val safeH = heightDp.coerceAtLeast(1f)
        val isCompact = safeW < COMPACT_WIDTH_THRESHOLD_DP || safeH < SHORT_LANDSCAPE_HEIGHT_THRESHOLD_DP
        val isShortLandscape = safeH < SHORT_LANDSCAPE_HEIGHT_THRESHOLD_DP
        val useRail = !isCompact && safeW >= COMPACT_WIDTH_THRESHOLD_DP && safeW > safeH
        return SettingsViewportMetrics(
            isCompactViewport = isCompact,
            isShortLandscapePhone = isShortLandscape,
            useNavigationRail = useRail,
            horizontalPaddingDp = if (isCompact) 14 else 24,
            verticalPaddingDp = if (isShortLandscape) 10 else 20,
            dialogMaxHeightFraction = if (isShortLandscape) {
                LANDSCAPE_DIALOG_MAX_HEIGHT_FRACTION
            } else {
                PORTRAIT_DIALOG_MAX_HEIGHT_FRACTION
            },
            dialogMaxWidthFraction = if (safeW < COMPACT_WIDTH_THRESHOLD_DP) 0.94f else 0.86f
        )
    }
}
