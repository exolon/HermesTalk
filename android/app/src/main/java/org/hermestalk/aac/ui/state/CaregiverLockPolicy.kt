package org.hermestalk.aac.ui.state

/**
 * Visual control mode rendered on the top communicator bar for Caregiver access (F72 / Q30).
 */
enum class TopBarLockUiState {
    /** Child-safe default: 2-second continuous hold lock button. */
    HOLD_TO_UNLOCK,

    /** Caregiver unlocked session active: distinct amber controls with 1-tap Settings + 1-tap Re-Lock. */
    UNLOCKED_CONTROLS,

    /** Adult / Independent AAC user mode (`requireCaregiverLock == false`): clean 1-tap Settings icon. */
    DIRECT_SETTINGS_NO_LOCK
}

/**
 * Pure JVM state representing Caregiver Lock persistence (`requireCaregiverLock`) and
 * in-memory session unlock state (`isSessionUnlocked`).
 */
data class CaregiverLockState(
    val requireCaregiverLock: Boolean = true,
    val isSessionUnlocked: Boolean = false
) {
    val topBarUiState: TopBarLockUiState
        get() = when {
            !requireCaregiverLock -> TopBarLockUiState.DIRECT_SETTINGS_NO_LOCK
            isSessionUnlocked -> TopBarLockUiState.UNLOCKED_CONTROLS
            else -> TopBarLockUiState.HOLD_TO_UNLOCK
        }

    val canOpenSettingsDirectly: Boolean
        get() = !requireCaregiverLock || isSessionUnlocked

    /**
     * When Adult Lock-Off mode is enabled (`requireCaregiverLock == false`), outbound external URLs
     * (e.g., `quokka.io`, Privacy Policy) still require an explicit gate before launching a browser
     * so external links remain Play Families Policy compliant.
     */
    val requiresExternalLinkGate: Boolean
        get() = !requireCaregiverLock
}

object CaregiverLockPolicy {
    /**
     * On app cold start, session unlock ALWAYS begins `false`.
     * When `requireCaregiverLock == true`, the 2-second hold lock is enforced until unlocked;
     * when `requireCaregiverLock == false`, direct 1-tap Settings access is immediately available.
     */
    fun onColdStart(requireCaregiverLock: Boolean): CaregiverLockState =
        CaregiverLockState(
            requireCaregiverLock = requireCaregiverLock,
            isSessionUnlocked = false
        )

    fun onHoldUnlockCompleted(state: CaregiverLockState): CaregiverLockState =
        state.copy(isSessionUnlocked = true)

    fun onExplicitRelock(state: CaregiverLockState): CaregiverLockState =
        state.copy(isSessionUnlocked = false)

    fun onRequireLockChanged(state: CaregiverLockState, requireLock: Boolean): CaregiverLockState =
        state.copy(
            requireCaregiverLock = requireLock,
            isSessionUnlocked = if (requireLock) true else false
        )

    val AUTO_RELOCK_OPTIONS_MINUTES: List<Int> = listOf(0, 2, 5, 10)

    fun sanitizeAutoRelockMinutes(raw: Int): Int =
        if (raw in AUTO_RELOCK_OPTIONS_MINUTES) raw else 0

    /**
     * Pure JVM inactivity auto-relock policy (Q30 follow-up):
     * Triggers ONLY when Caregiver Lock is required, session is currently unlocked,
     * a non-zero timeout is configured, neither Caregiver Settings nor Edit Mode is open,
     * and the board has been idle for at least `autoRelockMinutes * 60_000` ms.
     */
    fun shouldAutoRelock(
        lockState: CaregiverLockState,
        autoRelockMinutes: Int,
        isSettingsOpen: Boolean,
        isEditMode: Boolean,
        elapsedIdleMs: Long
    ): Boolean {
        val safeMinutes = sanitizeAutoRelockMinutes(autoRelockMinutes)
        if (safeMinutes <= 0) return false
        if (!lockState.requireCaregiverLock || !lockState.isSessionUnlocked) return false
        if (isSettingsOpen || isEditMode) return false
        return elapsedIdleMs >= safeMinutes * 60_000L
    }

    /**
     * Pure JVM policy determining whether the first-run anchored coachmark should be shown
     * on the Caregiver Lock padlock (active after onboarding completes or is skipped, before
     * the first actual Caregiver unlock, unless temporarily dismissed for the current session,
     * and while the 2-second lock is active and locked).
     */
    fun shouldShowFirstRunLockPointer(
        isOnboardingOpen: Boolean,
        hasUnlockedSettingsOnce: Boolean,
        lockState: CaregiverLockState,
        isDismissedForSession: Boolean = false
    ): Boolean = !isOnboardingOpen &&
        !hasUnlockedSettingsOnce &&
        !isDismissedForSession &&
        lockState.topBarUiState == TopBarLockUiState.HOLD_TO_UNLOCK

    /**
     * Pure JVM policy mapping Caregiver Experience Tier (or legacy preset key)
     * to whether Advanced / Clinical accordions start expanded by default.
     */
    fun isAdvancedExpandedByDefault(caregiverPreset: String): Boolean =
        CaregiverExperienceTier.fromPersisted(caregiverPreset) == CaregiverExperienceTier.EXPERIENCED
}
