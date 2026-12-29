package org.hermestalk.aac.ui.state

/**
 * Pure JVM responsive viewport policy for Caregiver Settings and modal dialogs (T65 / F77).
 * Resolves tablet two-pane (`>= 600dp`) vs. phone single-pane drill-down (`< 600dp`),
 * left-pane category icon badge visibility (`>= 260dp` left pane width), and bounded dialog heights.
 */
data class SettingsViewportMetrics(
    val isCompactViewport: Boolean,
    val isShortLandscapePhone: Boolean,
    val useNavigationRail: Boolean,
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val dialogMaxHeightFraction: Float,
    val dialogMaxWidthFraction: Float,
    val useTwoPane: Boolean = false,
    val leftPaneFraction: Float = SettingsLayoutPolicy.TWO_PANE_LEFT_PANE_FRACTION,
    val leftPaneWidthDp: Float = 0f,
    val showCategoryIconBadges: Boolean = true
)

/**
 * Responsive density for Caregiver Settings top bar actions (`Edit Board` + `Close`)
 * so Greek/English titles and action buttons never clip or collide on phones.
 */
enum class SettingsTopBarActionLayout {
    /** Wide tablets & landscape phones (`>= 600dp`): full `Edit Board` + `Close` labels. */
    FULL_LABELS,
    /** Mid-width phones (`420..599dp`): compact `Edit` label + icon-only `Close`. */
    COMPACT_EDIT_LABEL,
    /** Narrow phones (`< 420dp`): icon-only `Edit Board` + icon-only `Close` with full TalkBack labels. */
    ICONS_ONLY
}

object SettingsLayoutPolicy {
    const val COMPACT_WIDTH_THRESHOLD_DP: Float = 600f
    const val TWO_PANE_WIDTH_THRESHOLD_DP: Float = 600f
    const val TOP_BAR_FULL_ACTIONS_MIN_WIDTH_DP: Float = 600f
    const val TOP_BAR_COMPACT_EDIT_MIN_WIDTH_DP: Float = 420f
    const val TWO_PANE_LEFT_PANE_FRACTION: Float = 0.35f
    const val CATEGORY_BADGE_MIN_LEFT_PANE_DP: Float = 260f
    // Flagship phones in landscape at small display scaling can measure ~496–520dp tall,
    // while landscape tablets remain >= 600dp tall (~552–752dp after system bars).
    const val SHORT_LANDSCAPE_HEIGHT_THRESHOLD_DP: Float = 540f
    const val PORTRAIT_DIALOG_MAX_HEIGHT_FRACTION: Float = 0.85f
    const val LANDSCAPE_DIALOG_MAX_HEIGHT_FRACTION: Float = 0.92f
    const val MIN_BOTTOM_SCROLL_BREATHING_DP: Float = 32f
    const val WIDE_MODAL_MAX_WIDTH_DP: Int = 680

    /**
     * What's New banner starts collapsed as a single-line expandable strip so it never pushes
     * primary Settings sections (such as Google Drive Sync) below the fold.
     */
    const val DEFAULT_WHATS_NEW_BANNER_EXPANDED: Boolean = false

    fun resolveTopBarActionLayout(widthDp: Float): SettingsTopBarActionLayout = when {
        widthDp >= TOP_BAR_FULL_ACTIONS_MIN_WIDTH_DP -> SettingsTopBarActionLayout.FULL_LABELS
        widthDp >= TOP_BAR_COMPACT_EDIT_MIN_WIDTH_DP -> SettingsTopBarActionLayout.COMPACT_EDIT_LABEL
        else -> SettingsTopBarActionLayout.ICONS_ONLY
    }

    fun shouldShowCategoryIconBadges(leftPaneWidthDp: Float): Boolean =
        leftPaneWidthDp >= CATEGORY_BADGE_MIN_LEFT_PANE_DP

    /**
     * In two-pane tablet layouts, sub-detail pages (`Changelog`, `Credits & Licenses`,
     * `Help & Guide`, `Boards`, `Symbol Libraries`) already render a right-pane breadcrumb
     * (`← App & Guide` / `← Boards & Display`). Hide the outer TopAppBar back arrow in two-pane
     * mode so only one back control appears while keeping single-pane phone back navigation intact.
     */
    fun shouldShowOuterTopBarBackArrow(
        useTwoPane: Boolean,
        isCompactDetailOpen: Boolean,
        isInSubView: Boolean
    ): Boolean = !useTwoPane && (isCompactDetailOpen || isInSubView)

    fun shouldShowSubViewTitleInOuterTopBar(useTwoPane: Boolean): Boolean = !useTwoPane

    /**
     * Pure JVM bottom scroll clearance policy (U16): guarantees at least [extraBreathingDp]
     * (`32dp >= 24dp`) below the final card/line above whichever bottom system inset is taller
     * (navigation/gesture bar or active IME keyboard).
     */
    fun computeBottomScrollClearanceDp(
        navBarInsetDp: Float,
        imeInsetDp: Float,
        extraBreathingDp: Float = MIN_BOTTOM_SCROLL_BREATHING_DP
    ): Float {
        val safeSystemBottom = maxOf(navBarInsetDp.coerceAtLeast(0f), imeInsetDp.coerceAtLeast(0f))
        return safeSystemBottom + extraBreathingDp.coerceAtLeast(24f)
    }

    fun resolve(widthDp: Float, heightDp: Float): SettingsViewportMetrics {
        val safeW = widthDp.coerceAtLeast(1f)
        val safeH = heightDp.coerceAtLeast(1f)
        val isCompact = safeW < COMPACT_WIDTH_THRESHOLD_DP || safeH < SHORT_LANDSCAPE_HEIGHT_THRESHOLD_DP
        val isShortLandscape = safeH < SHORT_LANDSCAPE_HEIGHT_THRESHOLD_DP
        val useRail = !isCompact && safeW >= COMPACT_WIDTH_THRESHOLD_DP && safeW > safeH
        val useTwoPane = safeW >= TWO_PANE_WIDTH_THRESHOLD_DP && !isShortLandscape
        val leftPaneWidthDp = if (useTwoPane) safeW * TWO_PANE_LEFT_PANE_FRACTION else safeW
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
            dialogMaxWidthFraction = if (safeW < COMPACT_WIDTH_THRESHOLD_DP) 0.94f else 0.86f,
            useTwoPane = useTwoPane,
            leftPaneFraction = TWO_PANE_LEFT_PANE_FRACTION,
            leftPaneWidthDp = leftPaneWidthDp,
            showCategoryIconBadges = shouldShowCategoryIconBadges(leftPaneWidthDp)
        )
    }
}
