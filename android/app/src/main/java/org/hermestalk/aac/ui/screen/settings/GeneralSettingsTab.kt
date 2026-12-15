package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.theme.ThemeMode

/**
 * General Caregiver Settings tab (F84): Language, Theme & OLED contrast,
 * Caregiver Preset tier, Setup Wizard, Help & AAC Guide, and Version Changelog.
 */
@Composable
fun GeneralSettingsTab(
    settings: CaregiverRuntimeSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit,
    onCaregiverPresetChange: (String) -> Unit,
    onRunSetupWizard: () -> Unit,
    onOpenHelpGuide: () -> Unit,
    onOpenChangelog: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val appearanceItems = buildList<@Composable () -> Unit> {
            add { CaregiverLanguageSettingsCard() }
            add {
                AppearanceThemeSettingsCard(
                    themeMode = settings.themeMode,
                    onThemeModeChange = onThemeModeChange
                )
            }
            if (settings.themeMode != ThemeMode.LIGHT) {
                add {
                    SwitchSettingsCard(
                        title = stringResource(R.string.board_theme_oled_title),
                        subtitle = stringResource(R.string.board_theme_oled_desc),
                        checked = settings.oledTrueBlack,
                        onCheckedChange = onOledTrueBlackChange
                    )
                }
            }
        }
        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_general_appearance_title),
            subtitle = stringResource(R.string.settings_section_general_appearance_sub),
            sectionIcon = Icons.Rounded.Palette,
            items = appearanceItems
        )

        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_general_setup_title),
            subtitle = stringResource(R.string.settings_section_general_setup_sub),
            sectionIcon = Icons.Rounded.AutoFixHigh,
            items = listOf(
                {
                    CaregiverPresetSettingsCard(
                        selectedPreset = settings.caregiverPreset,
                        onSelectPreset = onCaregiverPresetChange
                    )
                },
                {
                    ActionSettingsCard(
                        title = stringResource(R.string.help_run_setup_wizard),
                        subtitle = stringResource(R.string.general_setup_wizard_desc)
                    ) { buttonModifier ->
                        FilledTonalButton(
                            onClick = onRunSetupWizard,
                            modifier = buttonModifier
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.help_run_setup_wizard))
                        }
                    }
                }
            )
        )

        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_general_help_title),
            subtitle = stringResource(R.string.settings_section_general_help_sub),
            sectionIcon = Icons.AutoMirrored.Rounded.HelpOutline,
            items = listOf(
                {
                    ActionSettingsCard(
                        title = stringResource(R.string.general_open_handbook_title),
                        subtitle = stringResource(R.string.general_open_handbook_desc)
                    ) { buttonModifier ->
                        FilledTonalButton(
                            onClick = onOpenHelpGuide,
                            modifier = buttonModifier
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.general_open_handbook_cta))
                        }
                    }
                },
                {
                    ActionSettingsCard(
                        title = stringResource(R.string.settings_tab_changelog),
                        subtitle = stringResource(R.string.changelog_subtitle)
                    ) { buttonModifier ->
                        FilledTonalButton(
                            onClick = onOpenChangelog,
                            modifier = buttonModifier
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.general_open_changelog_cta))
                        }
                    }
                }
            )
        )

        val buildTag = if (BuildConfig.DEBUG) " [debug]" else ""
        val versionStamp = "HermesTalk v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE} · ${BuildConfig.GIT_SHA})$buildTag"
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
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.general_caregiver_preset_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.general_caregiver_preset_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val options = listOf(
            "beginner" to R.string.general_preset_beginner,
            "growing" to R.string.general_preset_growing,
            "therapist" to R.string.general_preset_therapist
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, (presetKey, labelRes) ->
                SegmentedButton(
                    selected = selectedPreset.equals(presetKey, ignoreCase = true),
                    onClick = { onSelectPreset(presetKey) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size)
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
