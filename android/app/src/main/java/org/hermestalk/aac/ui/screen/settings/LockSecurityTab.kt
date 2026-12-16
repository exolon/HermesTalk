package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.LockdownStatus

/**
 * Lock & Kiosk Caregiver Settings screen:
 * - Caregiver Lock Card: Require 2-second Caregiver Lock (+ Auto-Relock timeout when enabled).
 * - Kiosk & Display Focus Card: Screen Pinning and Full Screen (Hide Status Bar).
 * - Advanced Accordion (U17): Dedicated AAC Home / Launcher Mode (collapsed in Beginner preset).
 */
@Composable
fun LockSecurityTab(
    settings: CaregiverRuntimeSettings,
    lockdownStatus: LockdownStatus,
    onRequireCaregiverLockChange: (Boolean) -> Unit,
    onCaregiverAutoRelockMinutesChange: (Int) -> Unit,
    onToggleScreenPinning: () -> Unit,
    onEnableDedicatedHome: () -> Unit,
    onSwitchDefaultHomeApp: () -> Unit,
    onDisableHomeMode: () -> Unit,
    onFullScreenChange: (Boolean) -> Unit
) {
    val expandAdvancedByDefault = CaregiverLockPolicy.isAdvancedExpandedByDefault(settings.caregiverPreset)

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_caregiver_lock),
            isFirstSection = true
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.lock_require_title),
                subtitle = stringResource(R.string.lock_require_desc),
                checked = settings.requireCaregiverLock,
                onCheckedChange = onRequireCaregiverLockChange
            )
            if (settings.requireCaregiverLock) {
                SettingsRowDivider()
                CaregiverAutoRelockSettingsCard(
                    autoRelockMinutes = settings.caregiverAutoRelockMinutes,
                    onAutoRelockMinutesChange = onCaregiverAutoRelockMinutesChange
                )
            }
        }

        SettingsSectionCard(
            title = stringResource(R.string.settings_card_kiosk_focus)
        ) {
            ScreenPinningSettingsCard(
                status = lockdownStatus,
                onToggleScreenPinning = onToggleScreenPinning
            )
            SettingsRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.board_fullscreen_title),
                subtitle = stringResource(R.string.board_fullscreen_desc),
                checked = settings.fullScreenHideStatusBar,
                onCheckedChange = onFullScreenChange
            )
        }

        AdvancedSectionAccordion(
            title = stringResource(R.string.settings_adv_launcher_title),
            initiallyExpanded = expandAdvancedByDefault
        ) {
            DedicatedHomeSettingsCard(
                status = lockdownStatus,
                onEnableDedicatedHome = onEnableDedicatedHome,
                onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
                onDisableHomeMode = onDisableHomeMode
            )
        }
    }
}
