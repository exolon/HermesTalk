package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.LockdownStatus

/**
 * Lock & Kiosk Security Caregiver Settings tab (F84): 2-second caregiver hold lock (F72),
 * inactivity auto-relock timer (Q30), 1-tap Screen Pinning (F48), and Dedicated AAC Home mode (F48).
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
    onDisableHomeMode: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val lockItems = buildList<@Composable () -> Unit> {
            add {
                SwitchSettingsCard(
                    title = stringResource(R.string.lock_require_title),
                    subtitle = stringResource(R.string.lock_require_desc),
                    checked = settings.requireCaregiverLock,
                    onCheckedChange = onRequireCaregiverLockChange
                )
            }
            if (settings.requireCaregiverLock) {
                add {
                    CaregiverAutoRelockSettingsCard(
                        autoRelockMinutes = settings.caregiverAutoRelockMinutes,
                        onAutoRelockMinutesChange = onCaregiverAutoRelockMinutesChange
                    )
                }
            }
        }
        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_lock_caregiver_title),
            subtitle = stringResource(R.string.settings_section_lock_caregiver_sub),
            sectionIcon = Icons.Rounded.Lock,
            items = lockItems
        )

        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_lock_kiosk_title),
            subtitle = stringResource(R.string.settings_section_lock_kiosk_sub),
            sectionIcon = Icons.Rounded.PhonelinkLock,
            items = listOf(
                {
                    ScreenPinningSettingsCard(
                        status = lockdownStatus,
                        onToggleScreenPinning = onToggleScreenPinning
                    )
                },
                {
                    DedicatedHomeSettingsCard(
                        status = lockdownStatus,
                        onEnableDedicatedHome = onEnableDedicatedHome,
                        onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
                        onDisableHomeMode = onDisableHomeMode
                    )
                }
            )
        )
    }
}
