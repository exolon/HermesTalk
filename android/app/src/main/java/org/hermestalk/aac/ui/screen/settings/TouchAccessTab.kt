package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings

/**
 * Touch & Access Caregiver Settings tab (F84): Motor-friendly touch activation modes (F65),
 * immediate speech feedback on tap, external eye-tracker / head-mouse hover & dwell (F79),
 * and full-screen status-bar hiding (F59).
 */
@Composable
fun TouchAccessTab(
    settings: CaregiverRuntimeSettings,
    onTouchActivationModeChange: (TouchActivationMode) -> Unit,
    onTouchHoldDurationChange: (Int) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onPointerHoverHighlightChange: (Boolean) -> Unit,
    onHoverDwellActivationChange: (Boolean) -> Unit,
    onHoverDwellDurationChange: (Int) -> Unit,
    onFullScreenChange: (Boolean) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_touch_activation_title),
            subtitle = stringResource(R.string.settings_section_touch_activation_sub),
            sectionIcon = Icons.Rounded.TouchApp,
            items = listOf(
                {
                    TouchActivationSettingsCard(
                        mode = settings.touchActivationMode,
                        holdDurationMs = settings.touchHoldDurationMs,
                        onModeChange = onTouchActivationModeChange,
                        onHoldDurationChange = onTouchHoldDurationChange
                    )
                },
                {
                    SwitchSettingsCard(
                        title = stringResource(R.string.board_speak_on_tap_title),
                        subtitle = stringResource(R.string.board_speak_on_tap_desc),
                        checked = settings.speakOnTap,
                        onCheckedChange = onSpeakOnTapChange
                    )
                }
            )
        )

        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_touch_gaze_title),
            subtitle = stringResource(R.string.settings_section_touch_gaze_sub),
            sectionIcon = Icons.Rounded.Visibility,
            items = listOf(
                {
                    HoverGazeSettingsCard(
                        hoverHighlightEnabled = settings.pointerHoverHighlightEnabled,
                        hoverDwellEnabled = settings.hoverDwellActivationEnabled,
                        hoverDwellDurationMs = settings.hoverDwellDurationMs,
                        onHoverHighlightChange = onPointerHoverHighlightChange,
                        onHoverDwellChange = onHoverDwellActivationChange,
                        onHoverDwellDurationChange = onHoverDwellDurationChange
                    )
                }
            )
        )

        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_touch_focus_title),
            subtitle = stringResource(R.string.settings_section_touch_focus_sub),
            sectionIcon = Icons.Rounded.Fullscreen,
            items = listOf(
                {
                    SwitchSettingsCard(
                        title = stringResource(R.string.board_fullscreen_title),
                        subtitle = stringResource(R.string.board_fullscreen_desc),
                        checked = settings.fullScreenHideStatusBar,
                        onCheckedChange = onFullScreenChange
                    )
                }
            )
        )
    }
}
