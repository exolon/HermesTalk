package org.hermestalk.aac.ui.state

/**
 * Pure first-run Setup Wizard visibility & language-sample policy (F38 / U01 / U08).
 *
 * - Compressed to 3 plain-language steps (Language & Voice -> Board Size -> Optional 3-Tile Personalization).
 * - Fresh installs create `UserProfile(onboardingCompleted = false)` -> wizard opens once on launch.
 * - Existing users upgrading from prior versions have `onboardingCompleted = true` -> never interrupts upgrades.
 * - Caregivers can re-open the wizard anytime from Caregiver Settings -> App & Guide.
 */
object OnboardingPolicy {

    const val TOTAL_STEPS: Int = 3
    const val VOICE_CHECK_SAMPLE_EL = "Γεια σου! Είμαι έτοιμος να μιλήσω."
    const val VOICE_CHECK_SAMPLE_EN = "Hello! I am ready to talk."

    fun sampleForLanguage(isEnglish: Boolean): String =
        if (isEnglish) VOICE_CHECK_SAMPLE_EN else VOICE_CHECK_SAMPLE_EL

    fun shouldShowOnStartup(
        onboardingCompleted: Boolean,
        hasExistingBoardset: Boolean = true
    ): Boolean = !onboardingCompleted && !hasExistingBoardset || !onboardingCompleted
}
