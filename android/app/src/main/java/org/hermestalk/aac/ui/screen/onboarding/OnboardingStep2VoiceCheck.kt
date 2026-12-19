package org.hermestalk.aac.ui.screen.onboarding

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.ui.state.OnboardingNeuralPlan
import org.hermestalk.aac.ui.state.OnboardingVoiceGender
import org.hermestalk.aac.ui.state.OnboardingVoicePreviewAction
import org.hermestalk.aac.ui.state.OnboardingVoiceUpgradeChoice

/**
 * Step 2 of the 4-Step Setup Wizard (F38 / T02 / F82):
 * - Live "Tap to Hear" offline voice check + conditional 1-tap Android TTS Greek voice installer.
 * - Non-blocking voice upgrade option: Keep instant system voice (default) vs. Download natural
 *   neural voice in background (Wi-Fi) with Female/Male choice, exact pack size notice, and F82
 *   soft RAM warning when applicable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnboardingStep2VoiceCheck(
    voiceStatus: GreekVoiceStatus,
    voiceUpgradeChoice: OnboardingVoiceUpgradeChoice,
    voiceGender: OnboardingVoiceGender,
    neuralPlan: OnboardingNeuralPlan,
    isNeuralPackAlreadyInstalled: Boolean,
    previewAction: OnboardingVoicePreviewAction,
    onTestVoice: () -> Unit,
    onSelectVoiceUpgradeChoice: (OnboardingVoiceUpgradeChoice) -> Unit,
    onSelectVoiceGender: (OnboardingVoiceGender) -> Unit
) {
    val context = LocalContext.current
    val needsOfflineVoiceInstall = voiceStatus == GreekVoiceStatus.MISSING_DATA ||
        voiceStatus == GreekVoiceStatus.ONLINE_ONLY
    val previewButtonLabelRes = when (previewAction) {
        is OnboardingVoicePreviewAction.PreviewSystem,
        is OnboardingVoicePreviewAction.PreviewSystemOnlyWithPendingNeuralNote ->
            R.string.onboarding_tap_to_hear_system
        is OnboardingVoicePreviewAction.PreviewInstalledNeural ->
            if (previewAction.gender == OnboardingVoiceGender.FEMALE) {
                R.string.onboarding_tap_to_hear_female
            } else {
                R.string.onboarding_tap_to_hear_male
            }
        is OnboardingVoicePreviewAction.PreviewBundledClip ->
            if (previewAction.gender == OnboardingVoiceGender.FEMALE) {
                R.string.onboarding_tap_to_hear_female
            } else {
                R.string.onboarding_tap_to_hear_male
            }
    }

    Text(
        text = stringResource(R.string.onboarding_step2_voice_title),
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
    )
    Text(
        text = stringResource(R.string.onboarding_step2_voice_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    // 1. Live Tap-to-Hear test + conditional 1-tap offline voice installer (T02)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            FilledTonalButton(
                onClick = onTestVoice,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(previewButtonLabelRes))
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

    // 2. Non-blocking voice upgrade choice
    val keepSystemSelected = voiceUpgradeChoice == OnboardingVoiceUpgradeChoice.KEEP_SYSTEM
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (keepSystemSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            if (keepSystemSelected) 2.dp else 1.dp,
            if (keepSystemSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectVoiceUpgradeChoice(OnboardingVoiceUpgradeChoice.KEEP_SYSTEM) }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(14.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_voice_keep_system_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.onboarding_voice_keep_system_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (keepSystemSelected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }

    val neuralSelected = voiceUpgradeChoice == OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (neuralSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            if (neuralSelected) 2.dp else 1.dp,
            if (neuralSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectVoiceUpgradeChoice(OnboardingVoiceUpgradeChoice.BACKGROUND_NEURAL) }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isNeuralPackAlreadyInstalled) {
                            stringResource(R.string.onboarding_voice_neural_installed_title)
                        } else {
                            stringResource(R.string.onboarding_voice_neural_bg_title)
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isNeuralPackAlreadyInstalled) {
                            stringResource(R.string.onboarding_voice_neural_already_installed)
                        } else {
                            stringResource(R.string.onboarding_voice_neural_bg_desc, neuralPlan.approxSizeMb)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (neuralSelected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }

            if (neuralSelected) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val genders = listOf(
                        OnboardingVoiceGender.FEMALE to R.string.onboarding_voice_gender_female,
                        OnboardingVoiceGender.MALE to R.string.onboarding_voice_gender_male
                    )
                    genders.forEachIndexed { idx, (gender, labelRes) ->
                        SegmentedButton(
                            selected = voiceGender == gender,
                            onClick = { onSelectVoiceGender(gender) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = genders.size)
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                        }
                    }
                }

                when (previewAction) {
                    is OnboardingVoicePreviewAction.PreviewBundledClip -> {
                        Text(
                            text = stringResource(R.string.onboarding_voice_ai_sample_attribution),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is OnboardingVoicePreviewAction.PreviewSystemOnlyWithPendingNeuralNote -> {
                        Text(
                            text = stringResource(R.string.onboarding_voice_preview_after_download),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> Unit
                }

                if (neuralPlan.showSoftRamWarning && !isNeuralPackAlreadyInstalled) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.voice_pack_ram_gate),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}
