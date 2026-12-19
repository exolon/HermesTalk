package org.hermestalk.aac.ui.state

import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.VoicePackCatalog

/**
 * Who is communicating (Step 1 of Setup Wizard, mirrored 1:1 to `requireCaregiverLock`, F72 / Q30):
 * - [CHILD]: Default. Keeps the 2-second Caregiver Lock ON.
 * - [INDEPENDENT_ADULT]: Turns Caregiver Lock OFF while keeping outbound web links confirmation-gated.
 */
enum class OnboardingCommunicatorRole(val requireCaregiverLock: Boolean) {
    CHILD(requireCaregiverLock = true),
    INDEPENDENT_ADULT(requireCaregiverLock = false);

    companion object {
        fun fromRequireLock(requireCaregiverLock: Boolean): OnboardingCommunicatorRole =
            if (requireCaregiverLock) CHILD else INDEPENDENT_ADULT
    }
}

/**
 * Non-blocking Step 2 voice upgrade choice (F38 / F82).
 */
enum class OnboardingVoiceUpgradeChoice {
    KEEP_SYSTEM,
    BACKGROUND_NEURAL
}

enum class OnboardingVoiceGender {
    FEMALE,
    MALE
}

data class OnboardingNeuralPlan(
    val packId: String,
    val voiceId: String,
    val approxSizeMb: Int,
    val showSoftRamWarning: Boolean
)

/**
 * Pure JVM navigation bar contract for the 4-step Onboarding Wizard (T111 / U08).
 * Guarantees a persistent bottom bar with Back hidden on Step 1, visible on Steps 2–4,
 * Next on Steps 1–3, and Finish/Start on Step 4.
 */
data class OnboardingStepNavState(
    val stepIndex: Int,
    val totalSteps: Int = OnboardingPolicy.TOTAL_STEPS
) {
    val clampedStepIndex: Int = stepIndex.coerceIn(0, (totalSteps - 1).coerceAtLeast(0))
    val stepNumber: Int = clampedStepIndex + 1
    val showBackButton: Boolean = clampedStepIndex > 0
    val isFinalStep: Boolean = clampedStepIndex >= totalSteps - 1
    val showNextButton: Boolean = !isFinalStep
    val showFinishButton: Boolean = isFinalStep
    val progressFraction: Float = stepNumber.toFloat() / totalSteps.coerceAtLeast(1).toFloat()

    fun next(): OnboardingStepNavState = copy(stepIndex = (clampedStepIndex + 1).coerceAtMost(totalSteps - 1))

    fun back(): OnboardingStepNavState = copy(stepIndex = (clampedStepIndex - 1).coerceAtLeast(0))
}

/**
 * Pure first-run Setup Wizard visibility, step-count, role-lock, and neural voice download policy (F38 / U01 / U08).
 *
 * - 4 fast, skippable steps mirrored 1:1 in Caregiver Settings (zero wizard-only state):
 *   1. Language, Caregiver Experience Tier & Who is Communicating (Child / Independent Adult)
 *   2. Live Voice Check & optional non-blocking background neural voice download (Wi-Fi)
 *   3. Board Size (3x3 / 4x5 / 5x6) + Restore .obz + Screen Feel (Crisp White / Soft Off-White / Dark / OLED)
 *   4. Optional 3-Tile Personalization (Name, Food, Toy) -> live board
 * - Fresh installs create `UserProfile(onboardingCompleted = false)` -> wizard opens once on launch.
 * - Existing users upgrading from prior versions have `onboardingCompleted = true` -> never interrupts upgrades (T53).
 */
object OnboardingPolicy {

    const val TOTAL_STEPS: Int = 4
    const val VOICE_CHECK_SAMPLE_EL = "Γεια σου! Είμαι έτοιμος να μιλήσω."
    const val VOICE_CHECK_SAMPLE_EN = "Hello! I am ready to talk."

    const val GREEK_NEURAL_FEMALE_VOICE_ID = "athina"
    const val GREEK_NEURAL_MALE_VOICE_ID = "kostas"
    const val ENGLISH_NEURAL_FEMALE_VOICE_ID = "fantine"
    const val ENGLISH_NEURAL_MALE_VOICE_ID = "alba"

    fun sampleForLanguage(isEnglish: Boolean): String =
        if (isEnglish) VOICE_CHECK_SAMPLE_EN else VOICE_CHECK_SAMPLE_EL

    fun shouldShowOnStartup(
        onboardingCompleted: Boolean,
        hasExistingBoardset: Boolean = true
    ): Boolean = !onboardingCompleted && !hasExistingBoardset || !onboardingCompleted

    fun shouldTriggerBackgroundNeuralOnNext(
        currentStepIndex: Int,
        voiceUpgradeChoice: OnboardingVoiceUpgradeChoice
    ): Boolean = currentStepIndex == 1 && voiceUpgradeChoice == OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL

    fun navStateFor(stepIndex: Int): OnboardingStepNavState =
        OnboardingStepNavState(stepIndex = stepIndex, totalSteps = TOTAL_STEPS)

    fun resolveBackgroundNeuralPlan(
        isEnglish: Boolean,
        gender: OnboardingVoiceGender,
        isPocketRamEligible: Boolean
    ): OnboardingNeuralPlan = if (isEnglish) {
        OnboardingNeuralPlan(
            packId = SpeechEngineId.POCKET_ENGLISH,
            voiceId = if (gender == OnboardingVoiceGender.FEMALE) {
                ENGLISH_NEURAL_FEMALE_VOICE_ID
            } else {
                ENGLISH_NEURAL_MALE_VOICE_ID
            },
            approxSizeMb = VoicePackCatalog.POCKET_ENGLISH_PACK.approxSizeMb,
            showSoftRamWarning = !isPocketRamEligible
        )
    } else {
        OnboardingNeuralPlan(
            packId = SpeechEngineId.POCKET_GREEK,
            voiceId = if (gender == OnboardingVoiceGender.FEMALE) {
                GREEK_NEURAL_FEMALE_VOICE_ID
            } else {
                GREEK_NEURAL_MALE_VOICE_ID
            },
            approxSizeMb = VoicePackCatalog.POCKET_GREEK_PACK.approxSizeMb,
            showSoftRamWarning = !isPocketRamEligible
        )
    }
}
