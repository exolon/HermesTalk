package org.hermestalk.aac.ui.state

/**
 * Three Caregiver Experience Tiers (Q23 / F84 / U17), completely decoupled from board grid size.
 * Switching tiers ONLY controls which Caregiver Settings cards are displayed and NEVER resets
 * or disables features the user already enabled.
 */
enum class CaregiverExperienceTier(
    val persistedValue: String,
    val level: Int
) {
    FIRST_TIME("first_time", 1),
    SOME_EXPERIENCE("some_experience", 2),
    EXPERIENCED("experienced", 3);

    fun isAtLeast(required: CaregiverExperienceTier): Boolean = level >= required.level

    companion object {
        /**
         * Migrates legacy Caregiver Preset keys (`beginner` / `growing` / `therapist`) cleanly
         * to the 3 Experience Tiers while defaulting fresh installs and unknown values to [FIRST_TIME].
         */
        fun fromPersisted(raw: String?): CaregiverExperienceTier = when (raw?.trim()?.lowercase()) {
            "some_experience", "growing" -> SOME_EXPERIENCE
            "experienced", "therapist", "pro" -> EXPERIENCED
            "first_time", "beginner" -> FIRST_TIME
            else -> FIRST_TIME
        }
    }
}

/**
 * Pure JVM policy mapping every Caregiver Settings card, tab, and quick action to its minimum
 * [CaregiverExperienceTier]. Cross-tab Settings Search (`F68`) always indexes all cards regardless
 * of tier and uses [isLockedInSearch] to offer a 1-tap tier upgrade pill.
 */
object CaregiverTierPolicy {

    private val requiredTierByCardId: Map<String, CaregiverExperienceTier> = mapOf(
        // --- Tier 1: First-Time User ---
        SettingCardId.CAREGIVER_LANGUAGE to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.APPEARANCE_THEME to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.OLED_TRUE_BLACK to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.FITZGERALD_COLOR_MODE to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.MESSAGE_STRIP_HEIGHT to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.FOLDER_BACK_NAVIGATION to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.CAREGIVER_PRESET to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.SPEECH_ENGINE to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.SPEECH_RATE_PITCH to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.STARTER_BOARDSET to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.SAVE_CUSTOM_ROUTINE to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.EDIT_MODE to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.QUICK_ADD_WORD to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.FIND_WORD to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.REQUIRE_CAREGIVER_LOCK to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.SENTENCE_HISTORY to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.SETUP_WIZARD to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.HANDBOOK_GUIDE to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.VERSION_CHANGELOG to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.LICENSES_CREDITS to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.APP_UPDATES to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.CONTRIBUTORS_TEAM to CaregiverExperienceTier.FIRST_TIME,
        SettingCardId.QUOKKA_AUDIT to CaregiverExperienceTier.FIRST_TIME,

        // --- Tier 2: Some AAC Experience ---
        SettingCardId.GRID_NAVIGATION to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SCROLL_SENSITIVITY to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.AUTO_RETURN to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.EXPLORE_MODE to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.ROUTINE_SWITCHER to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SHOW_STRIP_SHARE to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.BACKUP_EXPORT_IMPORT to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.ROLLBACK_HISTORY to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.DRIVE_SYNC to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.RESET_BOARD to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.PRINTABLE_PDF to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SYMBOL_LIBRARIES to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.BROWSE_SYMBOLS to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SYMBOL_PACK_ARASAAC to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SYMBOL_PACK_MULBERRY to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SYMBOL_PACK_PICOM_REALISTIC to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SYMBOL_PACK_PICOM_CARTOON to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SYMBOL_PACK_PICOM_CUTE to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SPEAK_ON_TAP to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SOFT_TAP_CLICK to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.LABEL_POSITION to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.MODELING_HALO to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.FOLDER_NAV_SOUND to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.AUDIO_CACHE to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.SMART_GREEK_GRAMMAR to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.PRONUNCIATION_CUSTOM_SPEECH to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.KEYBOARD_LAYOUT to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.KEYBOARD_MODE to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.KEYBOARD_SPEAK_SPACE to CaregiverExperienceTier.SOME_EXPERIENCE,
        SettingCardId.KEYBOARD_UPPERCASE to CaregiverExperienceTier.SOME_EXPERIENCE,

        // --- Tier 3: Experienced / Professional ---
        SettingCardId.TOUCH_ACTIVATION to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.HOVER_GAZE_POINTER to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.KEYGUARD_FIXED_GEOMETRY to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.LONG_PRESS_WORD_FORMS to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.DEDICATED_HOME to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.SCREEN_PINNING to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.CAREGIVER_AUTO_RELOCK to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.PRIVATE_MODE to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.FULLSCREEN_STATUS_BAR to CaregiverExperienceTier.EXPERIENCED,
        SettingCardId.DEVICE_ALERTS to CaregiverExperienceTier.EXPERIENCED
    )

    fun requiredTierFor(cardId: String): CaregiverExperienceTier =
        requiredTierByCardId[cardId] ?: CaregiverExperienceTier.EXPERIENCED

    fun isVisibleInTier(cardId: String, activeTier: CaregiverExperienceTier): Boolean =
        activeTier.isAtLeast(requiredTierFor(cardId))

    fun isLockedInSearch(cardId: String, activeTier: CaregiverExperienceTier): Boolean =
        !isVisibleInTier(cardId, activeTier)

    fun isTabVisibleInTier(tab: CaregiverSettingsTab, activeTier: CaregiverExperienceTier): Boolean = when (tab) {
        CaregiverSettingsTab.BOARDS_DISPLAY -> true
        CaregiverSettingsTab.VOICE_AUDIO -> true
        CaregiverSettingsTab.LOCK_KIOSK -> true
        CaregiverSettingsTab.APP_GUIDE -> true
        CaregiverSettingsTab.BACKUP_PRINT -> true
        CaregiverSettingsTab.TOUCH_ACCESS -> activeTier.isAtLeast(CaregiverExperienceTier.SOME_EXPERIENCE)
    }

    fun visibleTabsFor(activeTier: CaregiverExperienceTier): List<CaregiverSettingsTab> =
        CaregiverSettingsTab.entries.filter { isTabVisibleInTier(it, activeTier) }

    fun resolveVisibleTab(
        currentTab: CaregiverSettingsTab,
        activeTier: CaregiverExperienceTier
    ): CaregiverSettingsTab = if (isTabVisibleInTier(currentTab, activeTier)) {
        currentTab
    } else {
        CaregiverSettingsTab.BOARDS_DISPLAY
    }

    fun showSwitchBoardQuickAction(activeTier: CaregiverExperienceTier): Boolean =
        activeTier.isAtLeast(CaregiverExperienceTier.SOME_EXPERIENCE)

    fun showExploreModeQuickAction(activeTier: CaregiverExperienceTier): Boolean =
        activeTier.isAtLeast(CaregiverExperienceTier.SOME_EXPERIENCE)

    fun showAdvancedTileActionsInEditor(activeTier: CaregiverExperienceTier): Boolean =
        activeTier.isAtLeast(CaregiverExperienceTier.EXPERIENCED)

    /**
     * Placement contract for the 3-tier Caregiver Experience switcher (v1.9.1 IA cleanup):
     * - Full 3-button segmented control lives on the Hub ONLY (root options pane on `<600dp`
     *   phone and left Hub navigation pane on `>=600dp` tablet two-pane).
     * - On the 6 category sub-screens, never repeat the full 3-button bar; show only a slim
     *   1-line filter pill when filtered (`activeTier != EXPERIENCED`) so caregivers can
     *   expand to Show All in 1 tap without wasting vertical space.
     */
    const val SHOW_TIER_SWITCHER_IN_TOP_CHROME: Boolean = false

    fun shouldShowTierSwitcherInDetailOptionsHeader(isInSubView: Boolean): Boolean = false

    fun shouldShowSlimTierFilterPill(
        activeTier: CaregiverExperienceTier,
        isInSubView: Boolean,
        useTwoPane: Boolean = false
    ): Boolean = !useTwoPane && !isInSubView && activeTier != CaregiverExperienceTier.EXPERIENCED

    fun shouldShowTierSwitcherInCompactRootOptionsHeader(
        useTwoPane: Boolean,
        isCompactDetailOpen: Boolean,
        isSearchActive: Boolean
    ): Boolean = !useTwoPane && !isCompactDetailOpen && !isSearchActive
}
