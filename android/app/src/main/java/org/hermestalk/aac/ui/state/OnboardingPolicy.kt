package org.hermestalk.aac.ui.state

import org.hermestalk.aac.audio.BundledVoicePreviewClip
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
 * Pure JVM routing contract for Step 2 "Tap to Hear" previews so System, Installed Neural
 * Female/Male, and Pre-Download Neural choices each route honestly and distinctly without
 * ever silently falling back to Android System TTS under a Female or Male selection.
 */
sealed interface OnboardingVoicePreviewAction {
    data class PreviewSystem(
        val text: String,
        val isEnglish: Boolean
    ) : OnboardingVoicePreviewAction

    data class PreviewInstalledNeural(
        val packId: String,
        val voiceId: String,
        val gender: OnboardingVoiceGender,
        val text: String,
        val isEnglish: Boolean
    ) : OnboardingVoicePreviewAction

    data class PreviewBundledClip(
        val clip: BundledVoicePreviewClip,
        val voiceId: String,
        val gender: OnboardingVoiceGender
    ) : OnboardingVoicePreviewAction

    data class PreviewSystemOnlyWithPendingNeuralNote(
        val systemText: String,
        val isEnglish: Boolean
    ) : OnboardingVoicePreviewAction
}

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
 * Pure JVM bounded viewport layout contract for the 3-slot Onboarding screen (T111 / U08).
 * Guarantees that Pinned Top Header + Scrollable Middle Body + Pinned Bottom Action Bar (`>= 48dp`
 * touch targets) always fit strictly inside the visible safe drawing frame on compact phone portrait
 * (~360x740dp), phone horizontal (~890x411dp), and tablet viewports without bottom clipping.
 */
data class OnboardingViewportMetrics(
    val availableHeightDp: Float,
    val isCompactHeight: Boolean,
    val topHeaderHeightDp: Float,
    val bottomBarHeightDp: Float,
    val minButtonHeightDp: Float,
    val scrollableBodyHeightDp: Float,
    val bottomBarTopDp: Float,
    val bottomBarBottomDp: Float
) {
    val isBottomBarWithinVisibleBounds: Boolean
        get() = bottomBarTopDp >= topHeaderHeightDp &&
            bottomBarBottomDp <= availableHeightDp &&
            bottomBarHeightDp >= minButtonHeightDp
}

object OnboardingViewportLayoutPolicy {
    const val COMPACT_HEIGHT_THRESHOLD_DP: Float = 480f
    const val MIN_TOUCH_TARGET_DP: Float = 48f
    const val COMPACT_TOP_HEADER_HEIGHT_DP: Float = 56f
    const val REGULAR_TOP_HEADER_HEIGHT_DP: Float = 68f
    const val COMPACT_BOTTOM_BAR_HEIGHT_DP: Float = 64f
    const val REGULAR_BOTTOM_BAR_HEIGHT_DP: Float = 72f

    fun resolve(
        screenHeightDp: Float,
        topSafeInsetDp: Float,
        bottomSafeInsetDp: Float
    ): OnboardingViewportMetrics {
        val safeAvailableH = (screenHeightDp - topSafeInsetDp.coerceAtLeast(0f) - bottomSafeInsetDp.coerceAtLeast(0f))
            .coerceAtLeast(160f)
        val isCompactHeight = safeAvailableH < COMPACT_HEIGHT_THRESHOLD_DP
        val topH = if (isCompactHeight) COMPACT_TOP_HEADER_HEIGHT_DP else REGULAR_TOP_HEADER_HEIGHT_DP
        val bottomH = if (isCompactHeight) COMPACT_BOTTOM_BAR_HEIGHT_DP else REGULAR_BOTTOM_BAR_HEIGHT_DP
        val bodyH = (safeAvailableH - topH - bottomH).coerceAtLeast(0f)
        val bottomTop = topH + bodyH
        val bottomEdge = bottomTop + bottomH
        return OnboardingViewportMetrics(
            availableHeightDp = safeAvailableH,
            isCompactHeight = isCompactHeight,
            topHeaderHeightDp = topH,
            bottomBarHeightDp = bottomH,
            minButtonHeightDp = MIN_TOUCH_TARGET_DP,
            scrollableBodyHeightDp = bodyH,
            bottomBarTopDp = bottomTop,
            bottomBarBottomDp = bottomEdge
        )
    }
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
    const val ENGLISH_NEURAL_FEMALE_VOICE_ID = "eponine"
    const val ENGLISH_NEURAL_MALE_VOICE_ID = "marius"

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

    fun resolveVoicePreviewAction(
        isEnglish: Boolean,
        voiceUpgradeChoice: OnboardingVoiceUpgradeChoice,
        voiceGender: OnboardingVoiceGender,
        isNeuralPackInstalled: Boolean,
        isPocketRamEligible: Boolean = true
    ): OnboardingVoicePreviewAction {
        val sampleText = sampleForLanguage(isEnglish)
        if (voiceUpgradeChoice == OnboardingVoiceUpgradeChoice.KEEP_SYSTEM) {
            return OnboardingVoicePreviewAction.PreviewSystem(
                text = sampleText,
                isEnglish = isEnglish
            )
        }
        val plan = resolveBackgroundNeuralPlan(
            isEnglish = isEnglish,
            gender = voiceGender,
            isPocketRamEligible = isPocketRamEligible
        )
        if (isNeuralPackInstalled) {
            return OnboardingVoicePreviewAction.PreviewInstalledNeural(
                packId = plan.packId,
                voiceId = plan.voiceId,
                gender = voiceGender,
                text = sampleText,
                isEnglish = isEnglish
            )
        }
        if (!isEnglish) {
            val clip = if (voiceGender == OnboardingVoiceGender.FEMALE) {
                BundledVoicePreviewClip.POCKET_GREEK_FEMALE
            } else {
                BundledVoicePreviewClip.POCKET_GREEK_MALE
            }
            return OnboardingVoicePreviewAction.PreviewBundledClip(
                clip = clip,
                voiceId = plan.voiceId,
                gender = voiceGender
            )
        }
        return OnboardingVoicePreviewAction.PreviewSystemOnlyWithPendingNeuralNote(
            systemText = sampleText,
            isEnglish = true
        )
    }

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
