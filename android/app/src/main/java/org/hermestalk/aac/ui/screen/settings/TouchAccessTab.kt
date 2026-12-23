package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.SettingCardId

/**
 * Touch & Access Caregiver Settings screen (tier-filtered per Q23 / F84):
 * - Tier 2 (Some Experience): Speak on Tap.
 * - Tier 3 (Experienced / Pro): + Touch Activation Modes (On Tap / Release / First Touched / Hold time)
 *   and Eye-Tracker & Head-Mouse Hover / Dwell.
 */
@Composable
fun TouchAccessTab(
    settings: CaregiverRuntimeSettings,
    onTouchActivationModeChange: (TouchActivationMode) -> Unit,
    onTouchHoldDurationChange: (Int) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onSoftTapClickChange: (Boolean) -> Unit = {},
    onPointerHoverHighlightChange: (Boolean) -> Unit,
    onHoverDwellActivationChange: (Boolean) -> Unit,
    onHoverDwellDurationChange: (Int) -> Unit
) {
    val tier = settings.caregiverTier
    val showTouchActivation = CaregiverTierPolicy.isVisibleInTier(SettingCardId.TOUCH_ACTIVATION, tier)
    val showHoverGaze = CaregiverTierPolicy.isVisibleInTier(SettingCardId.HOVER_GAZE_POINTER, tier)
    val expandAdvancedByDefault = CaregiverLockPolicy.isAdvancedExpandedByDefault(settings.caregiverPreset)

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_touch_tap),
            isFirstSection = true
        ) {
            if (showTouchActivation) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.settingsFocusTarget(SettingCardId.TOUCH_ACTIVATION)
                ) {
                    TouchActivationSettingsCard(
                        mode = settings.touchActivationMode,
                        holdDurationMs = settings.touchHoldDurationMs,
                        onModeChange = onTouchActivationModeChange,
                        onHoldDurationChange = onTouchHoldDurationChange
                    )
                }
                SettingsRowDivider()
            }
            SettingsSwitchRow(
                title = stringResource(R.string.board_speak_on_tap_title),
                subtitle = stringResource(R.string.board_speak_on_tap_desc),
                checked = settings.speakOnTap,
                onCheckedChange = onSpeakOnTapChange,
                modifier = Modifier.settingsFocusTarget(SettingCardId.SPEAK_ON_TAP)
            )
            SettingsRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.board_soft_tap_click_title),
                subtitle = stringResource(R.string.board_soft_tap_click_desc),
                checked = settings.softTapClickEnabled,
                onCheckedChange = onSoftTapClickChange,
                modifier = Modifier.settingsFocusTarget(SettingCardId.SOFT_TAP_CLICK)
            )
        }

        if (showHoverGaze) {
            AdvancedSectionAccordion(
                title = stringResource(R.string.settings_adv_gaze_title),
                initiallyExpanded = expandAdvancedByDefault,
                associatedCardIds = setOf(SettingCardId.HOVER_GAZE_POINTER)
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.settingsFocusTarget(SettingCardId.HOVER_GAZE_POINTER)
                ) {
                    HoverGazeSettingsCard(
                        hoverHighlightEnabled = settings.pointerHoverHighlightEnabled,
                        hoverDwellEnabled = settings.hoverDwellActivationEnabled,
                        hoverDwellDurationMs = settings.hoverDwellDurationMs,
                        onHoverHighlightChange = onPointerHoverHighlightChange,
                        onHoverDwellChange = onHoverDwellActivationChange,
                        onHoverDwellDurationChange = onHoverDwellDurationChange
                    )
                }
            }
        }
    }
}
