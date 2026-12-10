package org.hermestalk.aac.keyboard

/**
 * Pure ergonomic layout metrics for the custom Greek keyboard (F54).
 * Keeps portrait keyboards comfortably bottom-docked (<= 46% of viewport height)
 * and ensures landscape Typing Mode spans 100% screen width without a sidebar.
 */
data class PortraitKeyboardMetrics(
    val rowHeightDp: Float,
    val rowSpacingDp: Float,
    val headerHeightDp: Float,
    val totalKeyboardHeightDp: Float,
    val maxAllowedHeightDp: Float
)

object KeyboardLayoutMetrics {
    const val PORTRAIT_MAX_HEIGHT_FRACTION: Float = 0.46f
    const val KEYBOARD_ROW_COUNT: Int = 4
    const val ROW_SPACING_DP: Float = 6f
    const val HEADER_HEIGHT_DP: Float = 42f
    const val VERTICAL_CHROME_GAP_DP: Float = 8f

    const val PHONE_MIN_ROW_DP: Float = 54f
    const val PHONE_MAX_ROW_DP: Float = 62f
    const val TABLET_MIN_ROW_DP: Float = 64f
    const val TABLET_MAX_ROW_DP: Float = 74f

    const val PHONE_UPPERCASE_KEYCAP_SP: Float = 24f
    const val TABLET_UPPERCASE_KEYCAP_SP: Float = 34f
    const val PHONE_LOWERCASE_KEYCAP_SP: Float = 22f
    const val TABLET_LOWERCASE_KEYCAP_SP: Float = 28f

    /**
     * Computes bounded portrait keyboard row and total panel heights so 4 key rows
     * never stretch across the entire portrait screen and never exceed 46% of [viewportHeightDp].
     */
    fun calculatePortraitKeyboardMetrics(
        viewportHeightDp: Float,
        isTablet: Boolean
    ): PortraitKeyboardMetrics {
        val safeViewport = viewportHeightDp.coerceAtLeast(240f)
        val maxAllowed = safeViewport * PORTRAIT_MAX_HEIGHT_FRACTION
        val fixedOverhead = HEADER_HEIGHT_DP + VERTICAL_CHROME_GAP_DP + (ROW_SPACING_DP * (KEYBOARD_ROW_COUNT - 1))

        val desiredMin = if (isTablet) TABLET_MIN_ROW_DP else PHONE_MIN_ROW_DP
        val desiredMax = if (isTablet) TABLET_MAX_ROW_DP else PHONE_MAX_ROW_DP
        val preferredRow = (desiredMin + desiredMax) * 0.5f

        val maxFittingRow = ((maxAllowed - fixedOverhead) / KEYBOARD_ROW_COUNT).coerceAtLeast(36f)
        val effectiveRow = if (maxFittingRow < desiredMin) {
            maxFittingRow
        } else {
            preferredRow.coerceIn(desiredMin, minOf(desiredMax, maxFittingRow))
        }

        val totalHeight = (fixedOverhead + effectiveRow * KEYBOARD_ROW_COUNT).coerceAtMost(maxAllowed)
        return PortraitKeyboardMetrics(
            rowHeightDp = effectiveRow,
            rowSpacingDp = ROW_SPACING_DP,
            headerHeightDp = HEADER_HEIGHT_DP,
            totalKeyboardHeightDp = totalHeight,
            maxAllowedHeightDp = maxAllowed
        )
    }

    /**
     * When the custom Greek keyboard is open, Pinned Core is replaced by either:
     * - Full-width Typing keyboard + 6 emergency Quick Phrases (Landscape Typing),
     * - Giant Letter Spotlight panel (Landscape Learning), or
     * - Upper Composing/Spotlight zone above the bottom-docked keyboard (Portrait).
     */
    fun shouldShowPinnedCoreWithKeyboard(
        isPortrait: Boolean,
        mode: GreekKeyboardMode
    ): Boolean = false

    fun keycapFontSizeSp(
        isTablet: Boolean,
        uppercaseKeycaps: Boolean
    ): Float = when {
        isTablet && uppercaseKeycaps -> TABLET_UPPERCASE_KEYCAP_SP
        isTablet -> TABLET_LOWERCASE_KEYCAP_SP
        uppercaseKeycaps -> PHONE_UPPERCASE_KEYCAP_SP
        else -> PHONE_LOWERCASE_KEYCAP_SP
    }
}
