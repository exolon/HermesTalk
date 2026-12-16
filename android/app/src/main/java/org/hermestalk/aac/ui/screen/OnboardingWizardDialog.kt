package org.hermestalk.aac.ui.screen

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.repository.OnboardingPersonalDraft
import org.hermestalk.aac.ui.state.ApplySystemBarsEffect
import org.hermestalk.aac.ui.state.CaregiverLanguage
import org.hermestalk.aac.ui.state.CaregiverLocaleHelper
import org.hermestalk.aac.ui.state.EdgeToEdgeDialogWindowEffect
import org.hermestalk.aac.ui.state.OnboardingPolicy
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import java.io.File

/**
 * Streamlined 3-step bilingual First-Run Setup Wizard (U01 / U08 / F38):
 * 1. Language & Live Voice (with conditional 1-tap offline voice installer)
 * 2. Starter Board Size (3 plain-language cards + Restore .obz backup link)
 * 3. Optional 30-second "Personalize 3 Tiles" step (Name, Food, Toy) with Skip & Start Talking
 */
@Composable
fun OnboardingWizardDialog(
    currentStarterId: String,
    voiceStatus: GreekVoiceStatus,
    personalDrafts: List<OnboardingPersonalDraft>,
    boardsetDir: File?,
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
    val isEnglishSelected = selectedLanguage == CaregiverLanguage.ENGLISH
    val hasAnyPersonalWord = personalDrafts.any { it.word.isNotBlank() }

    Dialog(
        onDismissRequest = onSkip,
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
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.onboarding_step_counter,
                            step + 1,
                            OnboardingPolicy.TOTAL_STEPS
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(onClick = onSkip) {
                        Text(stringResource(R.string.onboarding_skip))
                    }
                }

                LinearProgressIndicator(
                    progress = { (step + 1).toFloat() / OnboardingPolicy.TOTAL_STEPS.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp)
                ) {
                    when (step) {
                        0 -> LanguageAndVoiceStep(
                            selectedLanguage = selectedLanguage,
                            voiceStatus = voiceStatus,
                            onSelectLanguage = { lang ->
                                selectedLanguage = lang
                                CaregiverLocaleHelper.applySelection(lang)
                            },
                            onTestVoice = { onTestOnboardingVoice(isEnglishSelected) }
                        )

                        1 -> StarterBoardSizeStep(
                            selectedStarterId = chosenStarterId,
                            onSelectStarterId = { id ->
                                chosenStarterId = id
                                onSelectStarterLevel(id)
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

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    if (step > 0) {
                        OutlinedButton(onClick = { step -= 1 }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.onboarding_back))
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    if (step < OnboardingPolicy.TOTAL_STEPS - 1) {
                        Button(onClick = { step += 1 }) {
                            Text(stringResource(R.string.onboarding_next))
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    } else if (hasAnyPersonalWord) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = onSkip) {
                                Text(stringResource(R.string.onboarding_skip_and_start))
                            }
                            Button(onClick = onCompleteWithPersonalizations) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.onboarding_save_and_start))
                            }
                        }
                    } else {
                        Button(onClick = onSkip) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.onboarding_skip_and_start))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageAndVoiceStep(
    selectedLanguage: CaregiverLanguage,
    voiceStatus: GreekVoiceStatus,
    onSelectLanguage: (CaregiverLanguage) -> Unit,
    onTestVoice: () -> Unit
) {
    val context = LocalContext.current
    val needsOfflineVoiceInstall = voiceStatus == GreekVoiceStatus.MISSING_DATA ||
        voiceStatus == GreekVoiceStatus.ONLINE_ONLY

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.hermestalk_app_emblem),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
        )
        Column {
            Text(
                text = stringResource(R.string.onboarding_step1_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.onboarding_step1_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Spacer(modifier = Modifier.height(4.dp))

    val options = listOf(
        Triple(CaregiverLanguage.GREEK, "Ελληνικά", stringResource(R.string.onboarding_lang_greek_hint)),
        Triple(CaregiverLanguage.ENGLISH, "English", stringResource(R.string.onboarding_lang_english_hint))
    )
    options.forEach { (lang, title, hint) ->
        val selected = selectedLanguage == lang
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectLanguage(lang) }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (selected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    // Live Voice Preview + Conditional Offline Voice Installer
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            FilledTonalButton(
                onClick = onTestVoice,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.onboarding_hear_sample_button))
            }

            if (needsOfflineVoiceInstall) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.onboarding_install_offline_voice))
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.StarterBoardSizeStep(
    selectedStarterId: String,
    onSelectStarterId: (String) -> Unit,
    onRestoreBackup: () -> Unit
) {
    Text(
        text = stringResource(R.string.onboarding_step2_title),
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = stringResource(R.string.onboarding_step2_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val plainTitles = mapOf(
        GreekStarterCatalog.LEVEL_1_ID to R.string.onboarding_size_l1_title,
        GreekStarterCatalog.LEVEL_2_ID to R.string.onboarding_size_l2_title,
        GreekStarterCatalog.LEVEL_3_ID to R.string.onboarding_size_l3_title
    )

    GreekStarterCatalog.PROGRESSION_LEVELS.forEach { spec ->
        val isSelected = spec.id == selectedStarterId
        val titleRes = plainTitles[spec.id] ?: spec.titleRes
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectStarterId(spec.id) }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    if (isSelected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    text = stringResource(spec.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

    TextButton(
        onClick = onRestoreBackup,
        modifier = Modifier.align(Alignment.CenterHorizontally)
    ) {
        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.onboarding_restore_backup_link))
    }
}
