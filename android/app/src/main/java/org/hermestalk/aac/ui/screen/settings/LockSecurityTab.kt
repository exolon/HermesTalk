package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.LockdownStatus
import org.hermestalk.aac.ui.state.SettingCardId

/**
 * Lock & Kiosk Caregiver Settings screen (tier-filtered per Q23 / F84 / U17):
 * - Tier 1 & 2: Require 2-second Caregiver Lock ON/OFF.
 * - Tier 3 (Experienced / Pro): + Caregiver Idle Auto-Relock Timer, Screen Pinning,
 *   Full Screen Mode, and Dedicated AAC Home / Launcher Mode.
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
    val tier = settings.caregiverTier
    val showAutoRelock = CaregiverTierPolicy.isVisibleInTier(SettingCardId.CAREGIVER_AUTO_RELOCK, tier)
    val showKioskAndFullscreen = CaregiverTierPolicy.isVisibleInTier(SettingCardId.SCREEN_PINNING, tier)
    val showDedicatedLauncher = CaregiverTierPolicy.isVisibleInTier(SettingCardId.DEDICATED_HOME, tier)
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
                onCheckedChange = onRequireCaregiverLockChange,
                modifier = Modifier.settingsFocusTarget(SettingCardId.REQUIRE_CAREGIVER_LOCK)
            )
            if (settings.requireCaregiverLock && showAutoRelock) {
                SettingsRowDivider()
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.settingsFocusTarget(SettingCardId.CAREGIVER_AUTO_RELOCK)
                ) {
                    CaregiverAutoRelockSettingsCard(
                        autoRelockMinutes = settings.caregiverAutoRelockMinutes,
                        onAutoRelockMinutesChange = onCaregiverAutoRelockMinutesChange
                    )
                }
            }
        }

        if (showKioskAndFullscreen) {
            SettingsSectionCard(
                title = stringResource(R.string.settings_card_kiosk_focus)
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.settingsFocusTarget(SettingCardId.SCREEN_PINNING)
                ) {
                    ScreenPinningSettingsCard(
                        status = lockdownStatus,
                        onToggleScreenPinning = onToggleScreenPinning
                    )
                }
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.board_fullscreen_title),
                    subtitle = stringResource(R.string.board_fullscreen_desc),
                    checked = settings.fullScreenHideStatusBar,
                    onCheckedChange = onFullScreenChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.FULLSCREEN_STATUS_BAR)
                )
            }
        }

        if (showDedicatedLauncher) {
            AdvancedSectionAccordion(
                title = stringResource(R.string.settings_adv_launcher_title),
                initiallyExpanded = expandAdvancedByDefault,
                associatedCardIds = setOf(SettingCardId.DEDICATED_HOME)
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.settingsFocusTarget(SettingCardId.DEDICATED_HOME)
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
    }
}
