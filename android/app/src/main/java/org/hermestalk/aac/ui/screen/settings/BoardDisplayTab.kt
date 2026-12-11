package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.R
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.CaregiverLanguage
import org.hermestalk.aac.ui.state.CaregiverLocaleHelper
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.LockdownStatus
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BoardDisplayTab(
    settings: CaregiverRuntimeSettings,
    isExploreMode: Boolean,
    activeStarterId: String,
    lastAppliedSymbolPackId: String?,
    symbolPacks: SymbolPacksSnapshot,
    lockdownStatus: LockdownStatus,
    isBackupBusy: Boolean,
    isPdfExportBusy: Boolean,
    backupFeedback: BackupFeedbackKind?,
    onEnterEditMode: () -> Unit,
    onExploreModeChange: (Boolean) -> Unit,
    onSwitchStarterBoardset: (starterId: String, autoApplyPackId: String?) -> Unit,
    onToggleScreenPinning: () -> Unit,
    onEnableDedicatedHome: () -> Unit,
    onSwitchDefaultHomeApp: () -> Unit,
    onDisableHomeMode: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    onResetToDefaultBoard: () -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onLabelPositionChange: (LabelPosition) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onAutoReturnChange: (Boolean) -> Unit,
    onModelingHaloChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit,
    onFullScreenChange: (Boolean) -> Unit,
    onKeyboardLayoutChange: (GreekKeyboardLayout) -> Unit,
    onKeyboardModeChange: (GreekKeyboardMode) -> Unit,
    onKeyboardSpeakOnSpaceChange: (Boolean) -> Unit,
    onKeyboardUppercaseKeycapsChange: (Boolean) -> Unit,
    onOpenChangelogTab: () -> Unit
) {
    var selectedLanguage by remember { mutableStateOf(CaregiverLocaleHelper.currentSelection()) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showPdfExportDialog by remember { mutableStateOf(false) }
    var pdfIncludeSubFolders by remember { mutableStateOf(true) }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Edit Mode card (F44)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.board_edit_mode_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.board_edit_mode_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onEnterEditMode,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.board_enter_edit_mode))
                }

                HorizontalDivider()

                SwitchSettingRow(
                    title = stringResource(R.string.board_explore_mode_title),
                    subtitle = stringResource(R.string.board_explore_mode_desc),
                    checked = isExploreMode,
                    onCheckedChange = onExploreModeChange
                )
            }
        }

        // Greek Starter Boardset switcher (Q13)
        StarterBoardsetCard(
            activeStarterId = activeStarterId,
            lastAppliedSymbolPackId = lastAppliedSymbolPackId,
            symbolPacks = symbolPacks,
            isBusy = isBackupBusy,
            showSwitchSuccessBanner = backupFeedback == BackupFeedbackKind.STARTER_SWITCH_SUCCESS,
            onSwitchStarterBoardset = onSwitchStarterBoardset
        )

        // Caregiver UI Language selector (F41 — strictly decoupled from Greek board vocabulary & TTS)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.board_caregiver_language_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.board_caregiver_language_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val options = listOf(
                    CaregiverLanguage.SYSTEM to R.string.lang_system,
                    CaregiverLanguage.GREEK to R.string.lang_greek,
                    CaregiverLanguage.ENGLISH to R.string.lang_english
                )
                options.forEachIndexed { idx, (lang, labelRes) ->
                    SegmentedButton(
                        selected = selectedLanguage == lang,
                        onClick = {
                            selectedLanguage = lang
                            CaregiverLocaleHelper.applySelection(lang)
                        },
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

        // Appearance (Auto / Light / Dark) + Optional True Black (OLED)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.board_theme_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val themeOptions = listOf(
                    ThemeMode.AUTO to R.string.board_theme_auto,
                    ThemeMode.LIGHT to R.string.board_theme_light,
                    ThemeMode.DARK to R.string.board_theme_dark
                )
                themeOptions.forEachIndexed { idx, (mode, labelRes) ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = themeOptions.size)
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
            if (settings.themeMode != ThemeMode.LIGHT) {
                SwitchSettingRow(
                    title = stringResource(R.string.board_theme_oled_title),
                    subtitle = stringResource(R.string.board_theme_oled_desc),
                    checked = settings.oledTrueBlack,
                    onCheckedChange = onOledTrueBlackChange
                )
            }
        }

        // Full Screen Mode (Hide Status Bar, keep Navigation Bar visible)
        SwitchSettingRow(
            title = stringResource(R.string.board_fullscreen_title),
            subtitle = stringResource(R.string.board_fullscreen_desc),
            checked = settings.fullScreenHideStatusBar,
            onCheckedChange = onFullScreenChange
        )

        // Label Position (Below / Above)
        SegmentedSettingRow(
            title = stringResource(R.string.board_label_position_title),
            leftLabel = stringResource(R.string.board_label_below),
            rightLabel = stringResource(R.string.board_label_above),
            isLeftSelected = settings.labelPosition == LabelPosition.BELOW,
            onLeftSelected = { onLabelPositionChange(LabelPosition.BELOW) },
            onRightSelected = { onLabelPositionChange(LabelPosition.ABOVE) }
        )

        // Grid Navigation (Snap Pages / Continuous Scroll)
        SegmentedSettingRow(
            title = stringResource(R.string.board_paging_title),
            leftLabel = stringResource(R.string.board_paging_snap),
            rightLabel = stringResource(R.string.board_paging_scroll),
            isLeftSelected = settings.pagingMode == PagingMode.VERTICAL_SNAP,
            onLeftSelected = { onPagingModeChange(PagingMode.VERTICAL_SNAP) },
            onRightSelected = { onPagingModeChange(PagingMode.VERTICAL_SCROLL) }
        )

        HorizontalDivider()

        SwitchSettingRow(
            title = stringResource(R.string.board_speak_on_tap_title),
            subtitle = stringResource(R.string.board_speak_on_tap_desc),
            checked = settings.speakOnTap,
            onCheckedChange = onSpeakOnTapChange
        )

        SwitchSettingRow(
            title = stringResource(R.string.board_auto_return_title),
            subtitle = stringResource(R.string.board_auto_return_desc),
            checked = settings.autoReturnEnabled,
            onCheckedChange = onAutoReturnChange
        )

        SwitchSettingRow(
            title = stringResource(R.string.board_modeling_halo_title),
            subtitle = stringResource(R.string.board_modeling_halo_desc),
            checked = settings.modelingHaloEnabled,
            onCheckedChange = onModelingHaloChange
        )

        HorizontalDivider()

        // In-App Greek Keyboard Settings (F54)
        SegmentedSettingRow(
            title = stringResource(R.string.board_keyboard_layout_title),
            leftLabel = "QWERTY",
            rightLabel = "ΑΒΓ (ABC)",
            isLeftSelected = settings.keyboardLayout == GreekKeyboardLayout.QWERTY,
            onLeftSelected = { onKeyboardLayoutChange(GreekKeyboardLayout.QWERTY) },
            onRightSelected = { onKeyboardLayoutChange(GreekKeyboardLayout.ABC) }
        )
        SegmentedSettingRow(
            title = stringResource(R.string.board_keyboard_mode_title),
            leftLabel = stringResource(R.string.keyboard_mode_typing_short),
            rightLabel = stringResource(R.string.keyboard_mode_learning_short),
            isLeftSelected = settings.keyboardMode == GreekKeyboardMode.TYPING,
            onLeftSelected = { onKeyboardModeChange(GreekKeyboardMode.TYPING) },
            onRightSelected = { onKeyboardModeChange(GreekKeyboardMode.LEARNING) }
        )
        SwitchSettingRow(
            title = stringResource(R.string.board_keyboard_speak_space_title),
            subtitle = stringResource(R.string.board_keyboard_speak_space_desc),
            checked = settings.keyboardSpeakWordOnSpace,
            onCheckedChange = onKeyboardSpeakOnSpaceChange
        )
        SwitchSettingRow(
            title = stringResource(R.string.board_keyboard_uppercase_title),
            subtitle = stringResource(R.string.board_keyboard_uppercase_desc),
            checked = settings.keyboardUppercaseKeycaps,
            onCheckedChange = onKeyboardUppercaseKeycapsChange
        )

        HorizontalDivider()

        LockdownHomeCard(
            status = lockdownStatus,
            onToggleScreenPinning = onToggleScreenPinning,
            onEnableDedicatedHome = onEnableDedicatedHome,
            onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
            onDisableHomeMode = onDisableHomeMode
        )

        // Backup & Restore card (.obz / .obf export, import, and starter-board reset) (Q11)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.backup_section_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.backup_section_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isBackupBusy || isPdfExportBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (backupFeedback != null) {
                    val isError = backupFeedback != BackupFeedbackKind.EXPORT_SUCCESS &&
                        backupFeedback != BackupFeedbackKind.IMPORT_SUCCESS &&
                        backupFeedback != BackupFeedbackKind.RESET_SUCCESS &&
                        backupFeedback != BackupFeedbackKind.STARTER_SWITCH_SUCCESS
                    val feedbackText = when (backupFeedback) {
                        BackupFeedbackKind.EXPORT_SUCCESS -> stringResource(R.string.backup_feedback_export_ok)
                        BackupFeedbackKind.IMPORT_SUCCESS -> stringResource(R.string.backup_feedback_import_ok)
                        BackupFeedbackKind.RESET_SUCCESS -> stringResource(R.string.backup_feedback_reset_ok)
                        BackupFeedbackKind.STARTER_SWITCH_SUCCESS -> stringResource(R.string.starter_switch_feedback_ok)
                        BackupFeedbackKind.ERROR_ZIP_SLIP -> stringResource(R.string.backup_feedback_error_zip_slip)
                        BackupFeedbackKind.ERROR_TOO_LARGE -> stringResource(R.string.backup_feedback_error_too_large)
                        BackupFeedbackKind.ERROR_INVALID_FORMAT -> stringResource(R.string.backup_feedback_error_invalid)
                        BackupFeedbackKind.ERROR_IO -> stringResource(R.string.backup_feedback_error_io)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isError) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = feedbackText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onExportBackup,
                        enabled = !isBackupBusy && !isPdfExportBusy
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.backup_export_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onImportBackup,
                        enabled = !isBackupBusy && !isPdfExportBusy
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.backup_import_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = { showPdfExportDialog = true },
                        enabled = !isBackupBusy && !isPdfExportBusy
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.pdf_export_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedButton(
                    onClick = { showResetConfirm = true },
                    enabled = !isBackupBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.backup_reset_button))
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.board_keyguard_tip),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }

        val buildTag = if (BuildConfig.DEBUG) " [debug]" else ""
        val versionStamp = "HermesTalk v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE} · ${BuildConfig.GIT_SHA})$buildTag"
        Text(
            text = versionStamp,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenChangelogTab)
                .padding(vertical = 8.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showPdfExportDialog) {
        AlertDialog(
            onDismissRequest = { showPdfExportDialog = false },
            title = { Text(stringResource(R.string.pdf_export_dialog_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.pdf_export_dialog_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = pdfIncludeSubFolders,
                            onCheckedChange = { pdfIncludeSubFolders = it }
                        )
                        Text(
                            text = stringResource(R.string.pdf_export_include_subfolders),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            showPdfExportDialog = false
                            onExportPdf(PdfExportLayout.FULL_BOARD_GRID, pdfIncludeSubFolders)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.pdf_export_option_full_board))
                    }
                    FilledTonalButton(
                        onClick = {
                            showPdfExportDialog = false
                            onExportPdf(PdfExportLayout.CUTOUT_24_CARDS, pdfIncludeSubFolders)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.pdf_export_option_cutout_24))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPdfExportDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.backup_reset_confirm_title)) },
            text = { Text(stringResource(R.string.backup_reset_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetToDefaultBoard()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.backup_reset_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SegmentedSettingRow(
    title: String,
    leftLabel: String,
    rightLabel: String,
    isLeftSelected: Boolean,
    onLeftSelected: () -> Unit,
    onRightSelected: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = isLeftSelected,
                onClick = onLeftSelected,
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
            ) {
                Text(
                    text = leftLabel,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SegmentedButton(
                selected = !isLeftSelected,
                onClick = onRightSelected,
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
            ) {
                Text(
                    text = rightLabel,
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

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
