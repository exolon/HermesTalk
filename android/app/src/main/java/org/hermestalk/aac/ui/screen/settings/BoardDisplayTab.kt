package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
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
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.CaregiverLanguage
import org.hermestalk.aac.ui.state.CaregiverLocaleHelper
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.theme.ThemeMode

/**
 * Boards & Display Caregiver Settings screen:
 * - Boards & Symbols Card: Boards drill-down + Symbol Libraries drill-down.
 * - Layout & Theme Card: Label Position, Grid Navigation, Auto-Return, Modeling Halo,
 *   Appearance (+ OLED True Black), and On-Screen Keyboard.
 * - Advanced / Clinical Accordion: Keyguard-Ready Fixed Geometry.
 */
@Composable
fun BoardsVocabularyTab(
    settings: CaregiverRuntimeSettings,
    activeBoardName: String,
    symbolPacks: SymbolPacksSnapshot,
    onOpenBoardsManager: () -> Unit,
    onOpenSymbolLibraries: () -> Unit,
    onKeyguardFixedGeometryChange: (Boolean) -> Unit,
    onLabelPositionChange: (LabelPosition) -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onAutoReturnChange: (Boolean) -> Unit,
    onModelingHaloChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit,
    onKeyboardLayoutChange: (GreekKeyboardLayout) -> Unit,
    onKeyboardModeChange: (GreekKeyboardMode) -> Unit,
    onKeyboardSpeakOnSpaceChange: (Boolean) -> Unit,
    onKeyboardUppercaseKeycapsChange: (Boolean) -> Unit
) {
    val installedPackCount = remember(symbolPacks) {
        SymbolPackCatalog.ALL_PACKS.count { symbolPacks.isInstalled(it.packId) }
    }
    val expandAdvancedByDefault = CaregiverLockPolicy.isAdvancedExpandedByDefault(settings.caregiverPreset)

    Column(modifier = Modifier.fillMaxWidth()) {
        // 1. Boards & Symbols Card
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_boards_symbols),
            isFirstSection = true
        ) {
            SettingsNavRow(
                title = stringResource(R.string.boards_nav_title),
                valueSubtitle = stringResource(R.string.boards_nav_active, activeBoardName),
                hintSubtitle = stringResource(R.string.boards_nav_hint),
                icon = Icons.Rounded.Dashboard,
                onClick = onOpenBoardsManager
            )
            SettingsRowDivider()
            SettingsNavRow(
                title = stringResource(R.string.symbols_nav_title),
                valueSubtitle = stringResource(R.string.symbols_nav_installed_count, installedPackCount),
                hintSubtitle = stringResource(R.string.symbols_nav_hint),
                icon = Icons.Rounded.Collections,
                onClick = onOpenSymbolLibraries
            )
        }

        // 2. Layout & Theme Card
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_layout_theme)
        ) {
            SettingsSegmentedRow(
                title = stringResource(R.string.board_label_position_title),
                options = listOf(
                    stringResource(R.string.board_label_below) to (settings.labelPosition == LabelPosition.BELOW),
                    stringResource(R.string.board_label_above) to (settings.labelPosition == LabelPosition.ABOVE)
                ),
                onOptionSelected = { idx ->
                    onLabelPositionChange(if (idx == 0) LabelPosition.BELOW else LabelPosition.ABOVE)
                }
            )
            SettingsRowDivider()
            SettingsSegmentedRow(
                title = stringResource(R.string.board_paging_title),
                options = listOf(
                    stringResource(R.string.board_paging_snap) to (settings.pagingMode == PagingMode.VERTICAL_SNAP),
                    stringResource(R.string.board_paging_scroll) to (settings.pagingMode == PagingMode.VERTICAL_SCROLL)
                ),
                onOptionSelected = { idx ->
                    onPagingModeChange(if (idx == 0) PagingMode.VERTICAL_SNAP else PagingMode.VERTICAL_SCROLL)
                }
            )
            SettingsRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.board_auto_return_title),
                subtitle = stringResource(R.string.board_auto_return_desc),
                checked = settings.autoReturnEnabled,
                onCheckedChange = onAutoReturnChange
            )
            SettingsRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.board_modeling_halo_title),
                subtitle = stringResource(R.string.board_modeling_halo_desc),
                checked = settings.modelingHaloEnabled,
                onCheckedChange = onModelingHaloChange
            )
            SettingsRowDivider()
            AppearanceThemeSettingsCard(
                themeMode = settings.themeMode,
                onThemeModeChange = onThemeModeChange
            )
            if (settings.themeMode != ThemeMode.LIGHT) {
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.board_theme_oled_title),
                    subtitle = stringResource(R.string.board_theme_oled_desc),
                    checked = settings.oledTrueBlack,
                    onCheckedChange = onOledTrueBlackChange
                )
            }
            SettingsRowDivider()
            SettingsSegmentedRow(
                title = stringResource(R.string.board_keyboard_layout_title),
                options = listOf(
                    "QWERTY" to (settings.keyboardLayout == GreekKeyboardLayout.QWERTY),
                    "ΑΒΓ (ABC)" to (settings.keyboardLayout == GreekKeyboardLayout.ABC)
                ),
                onOptionSelected = { idx ->
                    onKeyboardLayoutChange(if (idx == 0) GreekKeyboardLayout.QWERTY else GreekKeyboardLayout.ABC)
                }
            )
            SettingsRowDivider()
            SettingsSegmentedRow(
                title = stringResource(R.string.board_keyboard_mode_title),
                options = listOf(
                    stringResource(R.string.keyboard_mode_typing_short) to (settings.keyboardMode == GreekKeyboardMode.TYPING),
                    stringResource(R.string.keyboard_mode_learning_short) to (settings.keyboardMode == GreekKeyboardMode.LEARNING)
                ),
                onOptionSelected = { idx ->
                    onKeyboardModeChange(if (idx == 0) GreekKeyboardMode.TYPING else GreekKeyboardMode.LEARNING)
                }
            )
            SettingsRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.board_keyboard_speak_space_title),
                subtitle = stringResource(R.string.board_keyboard_speak_space_desc),
                checked = settings.keyboardSpeakWordOnSpace,
                onCheckedChange = onKeyboardSpeakOnSpaceChange
            )
            SettingsRowDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.board_keyboard_uppercase_title),
                subtitle = stringResource(R.string.board_keyboard_uppercase_desc),
                checked = settings.keyboardUppercaseKeycaps,
                onCheckedChange = onKeyboardUppercaseKeycapsChange
            )
        }

        // 3. Advanced / Clinical Accordion: Keyguard-Ready Fixed Geometry (duplicate tip removed)
        AdvancedSectionAccordion(
            title = stringResource(R.string.settings_adv_keyguard_title),
            initiallyExpanded = expandAdvancedByDefault
        ) {
            SettingsSwitchRow(
                title = stringResource(R.string.board_keyguard_fixed_title),
                subtitle = stringResource(R.string.board_keyguard_fixed_desc),
                checked = settings.keyguardFixedGeometry,
                onCheckedChange = onKeyguardFixedGeometryChange
            )
        }
    }
}

@Composable
internal fun RoutineSwitcherSettingsCard(
    onOpenRoutineSwitcher: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    ActionSettingsCard(
        title = stringResource(R.string.routine_switcher_title),
        subtitle = stringResource(R.string.routine_switcher_card_desc),
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        FilledTonalButton(onClick = onOpenRoutineSwitcher, modifier = buttonModifier) {
            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.routine_switcher_open_button))
        }
    }
}

@Composable
internal fun FindWordSettingsCard(
    onOpenFindWord: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    ActionSettingsCard(
        title = stringResource(R.string.find_word_title),
        subtitle = stringResource(R.string.find_word_card_desc),
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        FilledTonalButton(onClick = onOpenFindWord, modifier = buttonModifier) {
            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.find_word_open_button))
        }
    }
}

@Composable
internal fun QuickAddWordSettingsCard(
    onOpenQuickAddWord: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    ActionSettingsCard(
        title = stringResource(R.string.quick_add_title),
        subtitle = stringResource(R.string.quick_add_subtitle),
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        FilledTonalButton(onClick = onOpenQuickAddWord, modifier = buttonModifier) {
            Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.quick_add_open_button))
        }
    }
}

@Composable
internal fun EditModeSettingsCard(
    onEnterEditMode: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    ActionSettingsCard(
        title = stringResource(R.string.board_edit_mode_title),
        subtitle = stringResource(R.string.board_edit_mode_desc),
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        Button(onClick = onEnterEditMode, modifier = buttonModifier) {
            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.board_enter_edit_mode))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CaregiverLanguageSettingsCard(
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    var selectedLanguage by remember { mutableStateOf(CaregiverLocaleHelper.currentSelection()) }
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.board_caregiver_language_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CaregiverAutoRelockSettingsCard(
    autoRelockMinutes: Int,
    onAutoRelockMinutesChange: (Int) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.lock_auto_relock_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.lock_auto_relock_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val options = listOf(
                0 to R.string.lock_auto_relock_off,
                2 to R.string.lock_auto_relock_2m,
                5 to R.string.lock_auto_relock_5m,
                10 to R.string.lock_auto_relock_10m
            )
            options.forEachIndexed { idx, (minutes, labelRes) ->
                SegmentedButton(
                    selected = autoRelockMinutes == minutes,
                    onClick = { onAutoRelockMinutesChange(minutes) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size)
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppearanceThemeSettingsCard(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.board_theme_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
                    selected = themeMode == mode,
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupExportImportSettingsCard(
    isBusy: Boolean,
    backupFeedback: BackupFeedbackKind?,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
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
        if (isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (backupFeedback != null) {
            val isError = backupFeedback != BackupFeedbackKind.EXPORT_SUCCESS &&
                backupFeedback != BackupFeedbackKind.IMPORT_SUCCESS &&
                backupFeedback != BackupFeedbackKind.RESET_SUCCESS &&
                backupFeedback != BackupFeedbackKind.STARTER_SWITCH_SUCCESS &&
                backupFeedback != BackupFeedbackKind.ROUTINE_SWITCH_SUCCESS &&
                backupFeedback != BackupFeedbackKind.ROUTINE_SAVED_SUCCESS
            val feedbackText = when (backupFeedback) {
                BackupFeedbackKind.EXPORT_SUCCESS -> stringResource(R.string.backup_feedback_export_ok)
                BackupFeedbackKind.IMPORT_SUCCESS -> stringResource(R.string.backup_feedback_import_ok)
                BackupFeedbackKind.RESET_SUCCESS -> stringResource(R.string.backup_feedback_reset_ok)
                BackupFeedbackKind.STARTER_SWITCH_SUCCESS -> stringResource(R.string.starter_switch_feedback_ok)
                BackupFeedbackKind.ROUTINE_SWITCH_SUCCESS -> stringResource(R.string.routine_feedback_switch_ok)
                BackupFeedbackKind.ROUTINE_SAVED_SUCCESS -> stringResource(R.string.routine_feedback_saved_ok)
                BackupFeedbackKind.ERROR_ZIP_SLIP -> stringResource(R.string.backup_feedback_error_zip_slip)
                BackupFeedbackKind.ERROR_TOO_LARGE -> stringResource(R.string.backup_feedback_error_too_large)
                BackupFeedbackKind.ERROR_INVALID_FORMAT -> stringResource(R.string.backup_feedback_error_invalid)
                BackupFeedbackKind.ERROR_IO -> stringResource(R.string.backup_feedback_error_io)
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = feedbackText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(onClick = onExportBackup, enabled = !isBusy) {
                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.backup_export_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(onClick = onImportBackup, enabled = !isBusy) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.backup_import_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun PrintablePdfSettingsCard(
    isBusy: Boolean,
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    var showPdfExportDialog by remember { mutableStateOf(false) }
    var pdfIncludeSubFolders by remember { mutableStateOf(true) }

    ActionSettingsCard(
        title = stringResource(R.string.pdf_export_dialog_title),
        subtitle = stringResource(R.string.pdf_export_dialog_desc),
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        FilledTonalButton(
            onClick = { showPdfExportDialog = true },
            enabled = !isBusy,
            modifier = buttonModifier
        ) {
            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.pdf_export_button))
        }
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
                        Checkbox(checked = pdfIncludeSubFolders, onCheckedChange = { pdfIncludeSubFolders = it })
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
}

@Composable
internal fun ResetBoardSettingsCard(
    isBusy: Boolean,
    onResetToDefaultBoard: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    var showResetConfirm by remember { mutableStateOf(false) }

    ActionSettingsCard(
        title = stringResource(R.string.backup_reset_button),
        subtitle = stringResource(R.string.backup_reset_confirm_body),
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        OutlinedButton(
            onClick = { showResetConfirm = true },
            enabled = !isBusy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = buttonModifier
        ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.backup_reset_button))
        }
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
internal fun SegmentedSettingsCard(
    title: String,
    leftLabel: String,
    rightLabel: String,
    isLeftSelected: Boolean,
    onLeftSelected: () -> Unit,
    onRightSelected: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
internal fun SwitchSettingsCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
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
}
