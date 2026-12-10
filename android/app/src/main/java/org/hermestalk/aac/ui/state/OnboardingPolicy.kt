package org.hermestalk.aac.ui.state

/**
 * Pure first-run Setup Wizard visibility policy (F38).
 *
 * - Fresh installs create `UserProfile(onboardingCompleted = false)` -> wizard opens once on launch.
 * - Existing users upgrading from Builds 1-13 have legacy `default.json` without `onboarding_completed`,
 *   which deserializes with default `onboardingCompleted = true` -> NEVER interrupts upgrades!
 * - Caregivers can re-open the wizard anytime via Caregiver Settings -> Help & Guide.
 */
object OnboardingPolicy {

    const val VOICE_CHECK_SAMPLE_EL = "Γεια σου! Είμαι έτοιμος να μιλήσω."

    fun shouldShowOnStartup(
        onboardingCompleted: Boolean,
        hasExistingBoardset: Boolean = true
    ): Boolean = !onboardingCompleted && !hasExistingBoardset || !onboardingCompleted
}
