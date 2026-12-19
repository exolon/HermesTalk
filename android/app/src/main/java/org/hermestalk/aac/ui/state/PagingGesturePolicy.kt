package org.hermestalk.aac.ui.state

/**
 * Three-mode fringe grid paging setting (Q04 / T07 / D02):
 * - [VERTICAL_SNAP]: Default discrete page-by-page snapping.
 * - [VERTICAL_SCROLL]: Opt-in smooth continuous vertical scrolling.
 * - [OFF_LOCKED_PAGE_1]: Completely disables user swipe/scroll paging on the communicator board
 *   so accidental swipes stay anchored on Page 1 without deleting any tiles on Page 2+
 *   (caregivers in Edit Mode still access all pages normally).
 */
enum class PagingMode(val persistedValue: String) {
    VERTICAL_SNAP("vertical_snap"),
    VERTICAL_SCROLL("vertical_scroll"),
    OFF_LOCKED_PAGE_1("off");

    companion object {
        fun fromPersisted(raw: String?, boardFallbackRaw: String? = null): PagingMode {
            val effective = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
                ?: boardFallbackRaw?.trim()?.lowercase()
            return when (effective) {
                "vertical_scroll" -> VERTICAL_SCROLL
                "off", "locked_page_1", "disabled" -> OFF_LOCKED_PAGE_1
                else -> VERTICAL_SNAP
            }
        }
    }
}

/**
 * Three-step swipe/scroll sensitivity setting for the fringe grid (D02):
 * - [LOW]: Deliberate swipe — higher drag & fling thresholds prevent accidental/unsteady page flips.
 * - [STANDARD]: Balanced default sensitivity.
 * - [HIGH]: Light swipe — lower drag & fling thresholds help light-touch communicators flip pages easily.
 */
enum class ScrollSensitivity(val persistedValue: String) {
    LOW("low"),
    STANDARD("standard"),
    HIGH("high");

    companion object {
        fun fromPersisted(raw: String?): ScrollSensitivity = when (raw?.trim()?.lowercase()) {
            "low", "deliberate" -> LOW
            "high", "light" -> HIGH
            else -> STANDARD
        }
    }
}

/**
 * Pure JVM gesture threshold configuration derived from [ScrollSensitivity] (D02).
 */
data class PagingGestureConfig(
    val snapPositionalThreshold: Float,
    val snapVelocityThresholdDp: Float,
    val touchSlopMultiplier: Float,
    val continuousScrollScale: Float
)

/**
 * Pure JVM policy resolving effective paging behavior, Edit Mode override, and gesture thresholds (D02).
 */
object PagingGesturePolicy {

    fun configFor(sensitivity: ScrollSensitivity): PagingGestureConfig = when (sensitivity) {
        ScrollSensitivity.LOW -> PagingGestureConfig(
            snapPositionalThreshold = 0.48f,
            snapVelocityThresholdDp = 950f,
            touchSlopMultiplier = 2.0f,
            continuousScrollScale = 0.65f
        )
        ScrollSensitivity.STANDARD -> PagingGestureConfig(
            snapPositionalThreshold = 0.32f,
            snapVelocityThresholdDp = 450f,
            touchSlopMultiplier = 1.0f,
            continuousScrollScale = 1.0f
        )
        ScrollSensitivity.HIGH -> PagingGestureConfig(
            snapPositionalThreshold = 0.16f,
            snapVelocityThresholdDp = 200f,
            touchSlopMultiplier = 0.65f,
            continuousScrollScale = 1.35f
        )
    }

    /**
     * Resolves whether user swipe/scroll paging gestures are enabled on the fringe grid.
     * In [PagingMode.OFF_LOCKED_PAGE_1], swiping is disabled on the live communicator board,
     * while caregivers in Edit Mode can still access and edit all pages normally.
     */
    fun isUserPagingAllowed(pagingMode: PagingMode, isEditMode: Boolean): Boolean =
        pagingMode != PagingMode.OFF_LOCKED_PAGE_1 || isEditMode

    /**
     * Resolves whether the multi-page indicator rail (dots + `1 / N` counter + prev/next arrows)
     * should be rendered for the current board.
     */
    fun shouldShowSnapPageIndicator(
        pagingMode: PagingMode,
        pageCount: Int,
        isEditMode: Boolean
    ): Boolean {
        if (pageCount <= 1) return false
        return when (pagingMode) {
            PagingMode.VERTICAL_SNAP -> true
            PagingMode.OFF_LOCKED_PAGE_1 -> isEditMode
            PagingMode.VERTICAL_SCROLL -> false
        }
    }

    /**
     * Clamps the active page index when [PagingMode.OFF_LOCKED_PAGE_1] is active outside Edit Mode.
     */
    fun resolveTargetPageIndex(
        requestedPageIndex: Int,
        pageCount: Int,
        pagingMode: PagingMode,
        isEditMode: Boolean
    ): Int {
        if (pageCount <= 0) return 0
        if (pagingMode == PagingMode.OFF_LOCKED_PAGE_1 && !isEditMode) return 0
        return requestedPageIndex.coerceIn(0, pageCount - 1)
    }

    fun formatPageCounter(currentPageIndex: Int, pageCount: Int): String {
        val safeCount = pageCount.coerceAtLeast(1)
        val safePage = (currentPageIndex + 1).coerceIn(1, safeCount)
        return "$safePage / $safeCount"
    }
}
