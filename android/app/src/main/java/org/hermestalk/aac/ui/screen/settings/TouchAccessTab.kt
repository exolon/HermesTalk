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

/**
 * Touch & Access Caregiver Settings screen:
 * - Touch & Tap Card: Touch Activation Mode and Speak on Tap.
 * - Advanced / Clinical Accordion: Eye-Tracker & Head-Mouse Hover / Dwell.
 */
@Composable
fun TouchAccessTab(
    settings: CaregiverRuntimeSettings,
    onTouchActivationModeChange: (TouchActivationMode) -> Unit,
    onTouchHoldDurationChange: (Int) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onPointerHoverHighlightChange: (Boolean) -> Unit,
    onHoverDwellActivationChange: (Boolean) -> Unit,
    onHoverDwellDurationChange: (Int) -> Unit
) {
    val expandAdvancedByDefault = CaregiverLockPolicy.isAdvancedExpandedByDefault(settings.caregiverPreset)

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_touch_tap),
            isFirstSection = true
        ) {
            TouchActivationSettingsCard(
                mode = settings.touchActivationMode,
                holdDurationMs = settings.touchHoldDurationMs,
                onModeChange = onTouchActivationModeChange,
                onHoldDurationChange = onTouchHoldDurationChange
            )
            SettingsRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.board_speak_on_tap_title),
                subtitle = stringResource(R.string.board_speak_on_tap_desc),
                checked = settings.speakOnTap,
                onCheckedChange = onSpeakOnTapChange
            )
        }

        AdvancedSectionAccordion(
            title = stringResource(R.string.settings_adv_gaze_title),
            initiallyExpanded = expandAdvancedByDefault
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
