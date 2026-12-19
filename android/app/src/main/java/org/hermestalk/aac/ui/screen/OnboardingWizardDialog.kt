package org.hermestalk.aac.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.repository.OnboardingPersonalDraft
import org.hermestalk.aac.ui.screen.onboarding.OnboardingStep1LanguageTier
import org.hermestalk.aac.ui.screen.onboarding.OnboardingStep2VoiceCheck
import org.hermestalk.aac.ui.screen.onboarding.OnboardingStep3BoardAndTheme
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverLanguage
import org.hermestalk.aac.ui.state.CaregiverLocaleHelper
import org.hermestalk.aac.ui.state.OnboardingCommunicatorRole
import org.hermestalk.aac.ui.state.OnboardingPolicy
import org.hermestalk.aac.ui.state.OnboardingViewportLayoutPolicy
import org.hermestalk.aac.ui.state.OnboardingVoiceGender
import org.hermestalk.aac.ui.state.OnboardingVoicePreviewAction
import org.hermestalk.aac.ui.state.OnboardingVoiceUpgradeChoice
import org.hermestalk.aac.ui.theme.ThemeMode
import java.io.File

/**
 * Refreshed 4-step bilingual First-Run Setup Wizard (F38 / U01 / U08 / T111):
 * Rendered directly as a full-screen modal overlay inside MainActivity's edge-to-edge window
 * (eliminating OEM Android Dialog window-sizing & bottom-inset clipping on phones) with
 * `safeDrawingPadding()` and a strict 3-slot bounded Column:
 * 1. Pinned Top Header (`Step X of 4`, `Skip`, progress bar) — never scrolls.
 * 2. Scrollable Middle Body (`weight(1f).verticalScroll(...)`) — only this region scrolls.
 * 3. Pinned Bottom Action Bar (`>= 48.dp` targets: `Previous` on Steps 2–4, `Next` on 1–3, `Finish` on 4).
 *
 * Every user selection is preserved across Previous/Next navigation and mirrored 1:1 in Settings.
 */
@Composable
fun OnboardingWizardDialog(
    currentStarterId: String,
    activeTier: CaregiverExperienceTier,
    requireCaregiverLock: Boolean,
    themeMode: ThemeMode,
    oledTrueBlack: Boolean,
    voiceStatus: GreekVoiceStatus,
    pocketGreekPackState: VoicePackUiState,
    pocketEnglishPackState: VoicePackUiState,
    isPocketRamEligible: Boolean,
    personalDrafts: List<OnboardingPersonalDraft>,
    boardsetDir: File?,
    onSelectCaregiverTier: (CaregiverExperienceTier) -> Unit,
    onRequireCaregiverLockChange: (Boolean) -> Unit,
    onApplyScreenFeel: (ThemeMode, Boolean) -> Unit,
    onStartBackgroundNeuralVoice: (packId: String, voiceId: String) -> Unit,
    onSelectStarterLevel: (String) -> Unit,
    onPreviewOnboardingVoice: (OnboardingVoicePreviewAction) -> Unit,
    onRestoreBackupFromOnboarding: () -> Unit,
    onPersonalWordChanged: (slotIndex: Int, word: String) -> Unit,
    onPersonalPickPhoto: (slotIndex: Int) -> Unit,
    onPersonalClearPhoto: (slotIndex: Int) -> Unit,
    onCompleteWithPersonalizations: () -> Unit,
    onSkip: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedLanguage by rememberSaveable { mutableStateOf(CaregiverLocaleHelper.currentSelection()) }
    var chosenStarterId by rememberSaveable(currentStarterId) {
        mutableStateOf(GreekStarterCatalog.normalizeId(currentStarterId))
    }
    var voiceUpgradeChoice by rememberSaveable { mutableStateOf(OnboardingVoiceUpgradeChoice.KEEP_SYSTEM) }
    var voiceGender by rememberSaveable { mutableStateOf(OnboardingVoiceGender.FEMALE) }

    val navState = OnboardingPolicy.navStateFor(step)
    val isEnglishSelected = selectedLanguage == CaregiverLanguage.ENGLISH
    val selectedRole = OnboardingCommunicatorRole.fromRequireLock(requireCaregiverLock)
    val neuralPlan = remember(isEnglishSelected, voiceGender, isPocketRamEligible) {
        OnboardingPolicy.resolveBackgroundNeuralPlan(
            isEnglish = isEnglishSelected,
            gender = voiceGender,
            isPocketRamEligible = isPocketRamEligible
        )
    }
    val isNeuralPackInstalled = if (neuralPlan.packId == SpeechEngineId.POCKET_ENGLISH) {
        pocketEnglishPackState.isInstalled
    } else {
        pocketGreekPackState.isInstalled
    }
    val hasAnyPersonalWord = personalDrafts.any { it.word.isNotBlank() }

    val advanceStep: () -> Unit = {
        if (OnboardingPolicy.shouldTriggerBackgroundNeuralOnNext(navState.clampedStepIndex, voiceUpgradeChoice)) {
            onStartBackgroundNeuralVoice(neuralPlan.packId, neuralPlan.voiceId)
        }
        step = navState.next().clampedStepIndex
    }
    val goBackStep: () -> Unit = {
        step = navState.back().clampedStepIndex
    }
    val finishWizard: () -> Unit = {
        if (hasAnyPersonalWord) onCompleteWithPersonalizations() else onSkip()
    }

    BackHandler(enabled = true) {
        if (navState.showBackButton) goBackStep() else onSkip()
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(navState.clampedStepIndex) {
        scrollState.scrollTo(0)
    }

    // Full-screen modal surface inside MainActivity's edge-to-edge window with guaranteed safeDrawingPadding
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                // Consume all background pointer events so underlying board tiles cannot be tapped
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                    }
                }
            }
            .safeDrawingPadding()
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            val isCompactHeight = maxHeight.value < OnboardingViewportLayoutPolicy.COMPACT_HEIGHT_THRESHOLD_DP
            val headerVerticalPad = if (isCompactHeight) 6.dp else 10.dp
            val bottomBarVerticalPad = if (isCompactHeight) 8.dp else 12.dp
            val horizontalPad = if (maxWidth >= 600.dp) 28.dp else 18.dp

            // Strict 3-slot bounded Column: Pinned Top Header + Scrollable Middle Body + Pinned Bottom Action Bar
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .heightIn(max = maxHeight)
            ) {
                // Slot 1: Pinned Top Header (never scrolls)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = headerVerticalPad)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(
                                R.string.onboarding_step_counter,
                                navState.stepNumber,
                                navState.totalSteps
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            onClick = onSkip,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(stringResource(R.string.onboarding_skip))
                        }
                    }

                    LinearProgressIndicator(
                        progress = { navState.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    )
                }

                // Slot 2: Scrollable Middle Body (ONLY this region scrolls)
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 10.dp else 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = horizontalPad, vertical = if (isCompactHeight) 8.dp else 12.dp)
                ) {
                    when (navState.clampedStepIndex) {
                        0 -> OnboardingStep1LanguageTier(
                            selectedLanguage = selectedLanguage,
                            selectedTier = activeTier,
                            selectedRole = selectedRole,
                            onSelectLanguage = { lang ->
                                selectedLanguage = lang
                                CaregiverLocaleHelper.applySelection(lang)
                            },
                            onSelectTier = onSelectCaregiverTier,
                            onSelectRole = { role ->
                                onRequireCaregiverLockChange(role.requireCaregiverLock)
                            }
                        )

                        1 -> {
                            val previewAction = remember(
                                isEnglishSelected,
                                voiceUpgradeChoice,
                                voiceGender,
                                isNeuralPackInstalled,
                                isPocketRamEligible
                            ) {
                                OnboardingPolicy.resolveVoicePreviewAction(
                                    isEnglish = isEnglishSelected,
                                    voiceUpgradeChoice = voiceUpgradeChoice,
                                    voiceGender = voiceGender,
                                    isNeuralPackInstalled = isNeuralPackInstalled,
                                    isPocketRamEligible = isPocketRamEligible
                                )
                            }
                            OnboardingStep2VoiceCheck(
                                voiceStatus = voiceStatus,
                                voiceUpgradeChoice = voiceUpgradeChoice,
                                voiceGender = voiceGender,
                                neuralPlan = neuralPlan,
                                isNeuralPackAlreadyInstalled = isNeuralPackInstalled,
                                previewAction = previewAction,
                                onTestVoice = { onPreviewOnboardingVoice(previewAction) },
                                onSelectVoiceUpgradeChoice = { voiceUpgradeChoice = it },
                                onSelectVoiceGender = { voiceGender = it }
                            )
                        }

                        2 -> OnboardingStep3BoardAndTheme(
                            selectedStarterId = chosenStarterId,
                            themeMode = themeMode,
                            oledTrueBlack = oledTrueBlack,
                            onSelectStarterId = { id ->
                                chosenStarterId = id
                                onSelectStarterLevel(id)
                            },
                            onSelectScreenFeel = { preset ->
                                onApplyScreenFeel(preset.themeMode, preset.oledTrueBlack)
                            },
                            onRestoreBackup = onRestoreBackupFromOnboarding
                        )

                        else -> OnboardingPersonalizeStep(
                            drafts = personalDrafts,
                            boardsetDir = boardsetDir,
                            onWordChanged = onPersonalWordChanged,
                            onPickPhoto = onPersonalPickPhoto,
                            onClearPhoto = onPersonalClearPhoto
                        )
                    }
                }

                // Slot 3: Pinned Bottom Action Bar (never scrolls; >= 48dp touch targets; safe above system bars)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad, vertical = bottomBarVerticalPad)
                        ) {
                            if (navState.showBackButton) {
                                OutlinedButton(
                                    onClick = goBackStep,
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.onboarding_previous))
                                }
                            } else {
                                Spacer(modifier = Modifier.width(8.dp))
                            }

                            if (navState.showNextButton) {
                                Button(
                                    onClick = advanceStep,
                                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(stringResource(R.string.onboarding_next))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Button(
                                    onClick = finishWizard,
                                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.onboarding_finish_action))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
