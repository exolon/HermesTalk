package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.SettingCardId

/**
 * App & Guide Caregiver Settings screen:
 * - Language & Experience Card: Caregiver Settings Language, Caregiver Preset Tier
 *   (controls Advanced/Clinical accordion defaults), and Run Setup Wizard.
 * - Handbook & Info Card: What is an AAC? & Caregiver Guide, Changelog, and Credits & Licenses.
 * - Footer: HermesTalk v1.6.3 (Build 33).
 */
@Composable
fun GeneralSettingsTab(
    settings: CaregiverRuntimeSettings,
    onCaregiverPresetChange: (String) -> Unit,
    onRunSetupWizard: () -> Unit,
    onOpenHelpGuide: () -> Unit,
    onOpenChangelog: () -> Unit,
    onOpenCreditsLicenses: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_lang_experience),
            isFirstSection = true
        ) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.CAREGIVER_LANGUAGE)
            ) {
                CaregiverLanguageSettingsCard()
            }
            SettingsRowDivider()
            SettingsNavRow(
                title = stringResource(R.string.help_run_setup_wizard),
                hintSubtitle = stringResource(R.string.general_setup_wizard_desc),
                icon = Icons.Rounded.AutoFixHigh,
                onClick = onRunSetupWizard,
                modifier = Modifier.settingsFocusTarget(SettingCardId.SETUP_WIZARD)
            )
        }

        SettingsSectionCard(
            title = stringResource(R.string.settings_card_handbook_info)
        ) {
            SettingsNavRow(
                title = stringResource(R.string.general_open_handbook_title),
                hintSubtitle = stringResource(R.string.general_open_handbook_desc),
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                onClick = onOpenHelpGuide,
                modifier = Modifier.settingsFocusTarget(SettingCardId.HANDBOOK_GUIDE)
            )
            SettingsRowDivider()
            SettingsNavRow(
                title = stringResource(R.string.settings_tab_changelog),
                hintSubtitle = stringResource(R.string.changelog_subtitle),
                icon = Icons.Rounded.History,
                onClick = onOpenChangelog,
                modifier = Modifier.settingsFocusTarget(SettingCardId.VERSION_CHANGELOG)
            )
            SettingsRowDivider()
            SettingsNavRow(
                title = stringResource(R.string.settings_tab_credits),
                hintSubtitle = stringResource(R.string.settings_section_credits_licenses_sub),
                icon = Icons.Rounded.Gavel,
                onClick = onOpenCreditsLicenses,
                modifier = Modifier.settingsFocusTarget(SettingCardId.LICENSES_CREDITS)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        val buildTag = if (BuildConfig.DEBUG) " [debug]" else ""
        val versionStamp = "HermesTalk v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})$buildTag"
        Text(
            text = versionStamp,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenChangelog)
                .padding(vertical = 8.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CaregiverPresetSettingsCard(
    selectedPreset: String,
    onSelectPreset: (String) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    val activeTier = CaregiverExperienceTier.fromPersisted(selectedPreset)
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.general_caregiver_preset_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.tier_zero_side_effects_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val options = listOf(
            CaregiverExperienceTier.FIRST_TIME to R.string.tier_first_time_short,
            CaregiverExperienceTier.SOME_EXPERIENCE to R.string.tier_some_experience_short,
            CaregiverExperienceTier.EXPERIENCED to R.string.tier_experienced_short
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, (tier, labelRes) ->
                SegmentedButton(
                    selected = activeTier == tier,
                    onClick = { onSelectPreset(tier.persistedValue) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                    colors = settingsSegmentedButtonColors(),
                    icon = {}
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
