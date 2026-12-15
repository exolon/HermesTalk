package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings

/**
 * Backups, Export & Sharing Caregiver Settings tab (F84): .obz/.obf Backup & Restore (Q11),
 * Printable PDF export (F08), Reset Board to Default, Message Strip Sharing (F27),
 * and ephemeral Session Private Mode (F70a).
 */
@Composable
fun BackupsExportTab(
    settings: CaregiverRuntimeSettings,
    isPrivateMode: Boolean,
    isBackupBusy: Boolean,
    isPdfExportBusy: Boolean,
    backupFeedback: BackupFeedbackKind?,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    onResetToDefaultBoard: () -> Unit,
    onShowStripShareButtonChange: (Boolean) -> Unit,
    onPrivateModeChange: (Boolean) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_backups_board_title),
            subtitle = stringResource(R.string.settings_section_backups_board_sub),
            sectionIcon = Icons.Rounded.Backup,
            items = listOf(
                {
                    BackupExportImportSettingsCard(
                        isBusy = isBackupBusy || isPdfExportBusy,
                        backupFeedback = backupFeedback,
                        onExportBackup = onExportBackup,
                        onImportBackup = onImportBackup
                    )
                },
                {
                    PrintablePdfSettingsCard(
                        isBusy = isBackupBusy || isPdfExportBusy,
                        onExportPdf = onExportPdf
                    )
                },
                {
                    ResetBoardSettingsCard(
                        isBusy = isBackupBusy,
                        onResetToDefaultBoard = onResetToDefaultBoard
                    )
                }
            )
        )

        SettingsSegmentedGroup(
            title = stringResource(R.string.settings_section_backups_privacy_title),
            subtitle = stringResource(R.string.settings_section_backups_privacy_sub),
            sectionIcon = Icons.Rounded.Share,
            items = listOf(
                {
                    SwitchSettingsCard(
                        title = stringResource(R.string.board_strip_share_title),
                        subtitle = stringResource(R.string.board_strip_share_desc),
                        checked = settings.showStripShareButton,
                        onCheckedChange = onShowStripShareButtonChange
                    )
                },
                {
                    SwitchSettingsCard(
                        title = stringResource(R.string.private_mode_title),
                        subtitle = stringResource(R.string.private_mode_settings_desc),
                        checked = isPrivateMode,
                        onCheckedChange = onPrivateModeChange
                    )
                }
            )
        )
    }
}
