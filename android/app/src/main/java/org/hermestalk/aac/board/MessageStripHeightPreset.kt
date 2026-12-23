package org.hermestalk.aac.board

/**
 * Three fixed Message Strip height presets (F91) — deterministic discrete steps rather than a
 * free slider so physical keyguards (F20) stay predictable.
 *
 * - `COMPACT`: slim horizontal inline chips (`[icon] label`) to maximize grid rows.
 * - `STANDARD`: balanced inline chips matching classic communicator strip proportions.
 * - `TALL`: visibly taller strip switching chips to stacked vertical mini-AAC-tile cards
 *   (symbol above label, respecting F07 Tile Label Position), capped on phone landscape so the
 *   grid stays usable.
 */
enum class MessageStripHeightPreset(val persistedValue: String) {
    COMPACT("compact"),
    STANDARD("standard"),
    TALL("tall");

    companion object {
        const val TABLET_COMPACT_DP: Int = 66
        const val TABLET_STANDARD_DP: Int = 90
        const val TABLET_TALL_DP: Int = 152

        const val PHONE_PORTRAIT_COMPACT_DP: Int = 52
        const val PHONE_PORTRAIT_STANDARD_DP: Int = 70
        const val PHONE_PORTRAIT_TALL_DP: Int = 108

        const val PHONE_LANDSCAPE_COMPACT_DP: Int = 48
        const val PHONE_LANDSCAPE_STANDARD_DP: Int = 54
        const val PHONE_LANDSCAPE_TALL_DP: Int = 78

        const val STACKED_CHIP_MIN_STRIP_HEIGHT_DP: Int = 70

        fun fromPersisted(raw: String?): MessageStripHeightPreset = when (raw?.trim()?.lowercase()) {
            "compact" -> COMPACT
            "tall" -> TALL
            else -> STANDARD
        }

        fun resolveHeightDp(
            formFactor: CommunicatorFormFactor,
            preset: MessageStripHeightPreset
        ): Int = when (formFactor) {
            CommunicatorFormFactor.TABLET -> when (preset) {
                COMPACT -> TABLET_COMPACT_DP
                STANDARD -> TABLET_STANDARD_DP
                TALL -> TABLET_TALL_DP
            }
            CommunicatorFormFactor.PHONE_PORTRAIT -> when (preset) {
                COMPACT -> PHONE_PORTRAIT_COMPACT_DP
                STANDARD -> PHONE_PORTRAIT_STANDARD_DP
                TALL -> PHONE_PORTRAIT_TALL_DP
            }
            CommunicatorFormFactor.PHONE_LANDSCAPE -> when (preset) {
                COMPACT -> PHONE_LANDSCAPE_COMPACT_DP
                STANDARD -> PHONE_LANDSCAPE_STANDARD_DP
                TALL -> PHONE_LANDSCAPE_TALL_DP
            }
        }

        /**
         * Returns true when Message Strip chips should switch from horizontal inline (`[icon] label`)
         * to stacked vertical mini-tile cards (symbol above label, respecting F07).
         */
        fun isStackedChipLayout(
            preset: MessageStripHeightPreset,
            stripHeightDp: Int
        ): Boolean = preset == TALL && stripHeightDp >= STACKED_CHIP_MIN_STRIP_HEIGHT_DP

        /**
         * Tall mode uses a 2-row chrome (slim top utility bar + full-width Tall Message Strip with
         * only Speak + Backspace on the right rail) so chips span ~80-90% of screen width and Trash
         * sits safely away from Backspace. Compact and Standard stay single-row.
         */
        fun usesTwoRowTallChrome(preset: MessageStripHeightPreset): Boolean = preset == TALL

        fun shouldWarnKeyguardShift(keyguardFixedGeometry: Boolean): Boolean = keyguardFixedGeometry
    }
}
