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
}
