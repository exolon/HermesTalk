package org.hermestalk.aac.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.repository.OnboardingPersonalDraft
import org.hermestalk.aac.ui.screen.onboarding.OnboardingStep1LanguageTier
import org.hermestalk.aac.ui.screen.onboarding.OnboardingStep2VoiceCheck
import org.hermestalk.aac.ui.screen.onboarding.OnboardingStep3BoardAndTheme
import org.hermestalk.aac.ui.state.ApplySystemBarsEffect
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverLanguage
import org.hermestalk.aac.ui.state.CaregiverLocaleHelper
import org.hermestalk.aac.ui.state.EdgeToEdgeDialogWindowEffect
import org.hermestalk.aac.ui.state.OnboardingCommunicatorRole
import org.hermestalk.aac.ui.state.OnboardingPolicy
import org.hermestalk.aac.ui.state.OnboardingVoiceGender
import org.hermestalk.aac.ui.state.OnboardingVoiceUpgradeChoice
import org.hermestalk.aac.ui.state.rememberDialogBottomInsetsDp
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.ThemeMode
import java.io.File

/**
 * Refreshed 4-step bilingual First-Run Setup Wizard (F38 / U01 / U08 / T111):
 * 1. Language, Caregiver Experience Tier & Who is Communicating (Child / Independent Adult)
 * 2. Live Voice Check & Optional Non-Blocking Background Neural Voice Download
 * 3. Board Size (3x3 / 4x5 / 5x6) + Restore .obz + Screen Feel (Crisp White / Soft Off-White / Dark / OLED)
 * 4. Optional 3-Tile Personalization (Name, Food, Toy) -> Live Board
 *
 * Uses a Material 3 [Scaffold] with a persistently pinned top header and bottom Back / Next / Finish
 * bar padded safely above navigation bars and IME (via [rememberDialogBottomInsetsDp]) so navigation
 * buttons never clip or push off-screen on compact phones in portrait or landscape.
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
    onTestOnboardingVoice: (isEnglish: Boolean) -> Unit,
    onRestoreBackupFromOnboarding: () -> Unit,
    onPersonalWordChanged: (slotIndex: Int, word: String) -> Unit,
    onPersonalPickPhoto: (slotIndex: Int) -> Unit,
    onPersonalClearPhoto: (slotIndex: Int) -> Unit,
    onCompleteWithPersonalizations: () -> Unit,
    onSkip: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedLanguage by remember { mutableStateOf(CaregiverLocaleHelper.currentSelection()) }
    var chosenStarterId by remember(currentStarterId) {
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

    Dialog(
        onDismissRequest = {
            if (navState.showBackButton) goBackStep() else onSkip()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        EdgeToEdgeDialogWindowEffect()
        ApplySystemBarsEffect(
            hideStatusBar = false,
            isDarkTheme = LocalIsDarkTheme.current
        )
        BackHandler(enabled = navState.showBackButton) {
            goBackStep()
        }

        val (safeNavBottomDp, safeImeBottomDp) = rememberDialogBottomInsetsDp()
        val pinnedBottomInset = maxOf(safeNavBottomDp, safeImeBottomDp)
        val scrollState = rememberScrollState()

        LaunchedEffect(navState.clampedStepIndex) {
            scrollState.scrollTo(0)
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
            ),
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 10.dp)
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
                        TextButton(onClick = onSkip) {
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
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                            )
                            .padding(bottom = pinnedBottomInset)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            if (navState.showBackButton) {
                                OutlinedButton(
                                    onClick = goBackStep,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.onboarding_back))
                                }
                            } else {
                                Spacer(modifier = Modifier.width(8.dp))
                            }

                            if (navState.showNextButton) {
                                Button(
                                    onClick = advanceStep,
                                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)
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
                                    onClick = if (hasAnyPersonalWord) onCompleteWithPersonalizations else onSkip,
                                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        stringResource(
                                            if (hasAnyPersonalWord) {
                                                R.string.onboarding_save_and_start
                                            } else {
                                                R.string.onboarding_finish_start
                                            }
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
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

                    1 -> OnboardingStep2VoiceCheck(
                        voiceStatus = voiceStatus,
                        voiceUpgradeChoice = voiceUpgradeChoice,
                        voiceGender = voiceGender,
                        neuralPlan = neuralPlan,
                        isNeuralPackAlreadyInstalled = isNeuralPackInstalled,
                        onTestVoice = { onTestOnboardingVoice(isEnglishSelected) },
                        onSelectVoiceUpgradeChoice = { voiceUpgradeChoice = it },
                        onSelectVoiceGender = { voiceGender = it }
                    )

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
        }
    }
}
