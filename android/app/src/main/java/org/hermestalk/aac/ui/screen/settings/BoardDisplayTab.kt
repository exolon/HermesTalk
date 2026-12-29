package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInBrowser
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.R
import org.hermestalk.aac.board.FolderNavigationPolicy
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.board.RoutineSwitcherPolicy
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.symbols.SymbolPackCatalog
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverLanguage
import org.hermestalk.aac.ui.state.CaregiverLocaleHelper
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.state.ScrollSensitivity
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.theme.FitzgeraldColorMode
import org.hermestalk.aac.ui.theme.ScreenFeelPreset
import org.hermestalk.aac.ui.theme.ThemeMode

/**
 * Boards & Display Caregiver Settings screen (tier-filtered per Q23 / F84 / D02 / D09):
 * - Tier 1 (First-Time): Starter Boards Manager + Screen Feel (Auto / Crisp White / Soft Off-White / Dark / OLED).
 * - Tier 2 (Some Experience): + Symbol Libraries, Label Position, 3-Mode Paging + Scroll Sensitivity,
 *   Auto-Return, Modeling Halo, and Keyboard settings.
 * - Tier 3 (Experienced / Pro): + Keyguard Fixed Geometry.
 */
@Composable
fun BoardsVocabularyTab(
    settings: CaregiverRuntimeSettings,
    activeBoardName: String,
    symbolPacks: SymbolPacksSnapshot,
    savedRoutinesCount: Int = 0,
    isBackupBusy: Boolean = false,
    onOpenBoardsManager: () -> Unit,
    onOpenSymbolLibraries: () -> Unit,
    onSaveCurrentBoardAsRoutine: (String) -> Unit = {},
    onKeyguardFixedGeometryChange: (Boolean) -> Unit,
    onLabelPositionChange: (LabelPosition) -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onScrollSensitivityChange: (ScrollSensitivity) -> Unit,
    onAutoReturnChange: (Boolean) -> Unit,
    onModelingHaloChange: (Boolean) -> Unit,
    onMessageStripHeightPresetChange: (MessageStripHeightPreset) -> Unit = {},
    onBigFolderBackTileChange: (Boolean) -> Unit = {},
    onShowFolderHeaderBackPillWithBigTileChange: (Boolean) -> Unit = {},
    onShowStripShareButtonChange: (Boolean) -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit,
    onApplyScreenFeel: (ThemeMode, Boolean) -> Unit,
    onFitzgeraldColorModeChange: (FitzgeraldColorMode) -> Unit = {},
    onKeyboardLayoutChange: (GreekKeyboardLayout) -> Unit,
    onKeyboardModeChange: (GreekKeyboardMode) -> Unit,
    onKeyboardSpeakOnSpaceChange: (Boolean) -> Unit,
    onKeyboardUppercaseKeycapsChange: (Boolean) -> Unit
) {
    val tier = settings.caregiverTier
    val showSymbolLibraries = CaregiverTierPolicy.isVisibleInTier(SettingCardId.SYMBOL_LIBRARIES, tier)
    val showTier2Layout = CaregiverTierPolicy.isVisibleInTier(SettingCardId.GRID_NAVIGATION, tier)
    val showKeyguard = CaregiverTierPolicy.isVisibleInTier(SettingCardId.KEYGUARD_FIXED_GEOMETRY, tier)
    val installedPackCount = remember(symbolPacks) {
        SymbolPackCatalog.ALL_PACKS.count { symbolPacks.isInstalled(it.packId) }
    }
    val expandAdvancedByDefault = CaregiverLockPolicy.isAdvancedExpandedByDefault(settings.caregiverPreset)
    var showSaveRoutineDialog by remember { mutableStateOf(false) }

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
                onClick = onOpenBoardsManager,
                modifier = Modifier.settingsFocusTarget(SettingCardId.ROUTINE_SWITCHER, SettingCardId.STARTER_BOARDSET)
            )
            SettingsRowDivider()
            SettingsNavRow(
                title = stringResource(R.string.routine_save_current_title),
                valueSubtitle = if (savedRoutinesCount > 0) {
                    pluralStringResource(R.plurals.routine_saved_count, savedRoutinesCount, savedRoutinesCount)
                } else {
                    null
                },
                hintSubtitle = stringResource(R.string.routine_save_card_desc),
                icon = Icons.Rounded.BookmarkAdd,
                onClick = { if (!isBackupBusy) showSaveRoutineDialog = true },
                modifier = Modifier.settingsFocusTarget(SettingCardId.SAVE_CUSTOM_ROUTINE)
            )
            if (showSymbolLibraries) {
                SettingsRowDivider()
                SettingsNavRow(
                    title = stringResource(R.string.symbols_nav_title),
                    valueSubtitle = stringResource(R.string.symbols_nav_installed_count, installedPackCount),
                    hintSubtitle = stringResource(R.string.symbols_nav_hint),
                    icon = Icons.Rounded.Collections,
                    onClick = onOpenSymbolLibraries,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.SYMBOL_LIBRARIES)
                )
            }
        }

        // 2. Appearance & Grid Card (F91, F92, Appearance, Tile Label Position, Modeling Halo, Strip Share)
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_appearance_grid)
        ) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.APPEARANCE_THEME, SettingCardId.OLED_TRUE_BLACK)
            ) {
                AppearanceThemeSettingsCard(
                    themeMode = settings.themeMode,
                    oledTrueBlack = settings.oledTrueBlack,
                    onThemeModeChange = onThemeModeChange,
                    onOledTrueBlackChange = onOledTrueBlackChange,
                    onApplyScreenFeel = onApplyScreenFeel
                )
            }
            SettingsRowDivider()
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.FITZGERALD_COLOR_MODE)
            ) {
                FitzgeraldColorModeSettingsRow(
                    mode = settings.fitzgeraldColorMode,
                    onModeChange = onFitzgeraldColorModeChange
                )
            }
            if (showTier2Layout) {
                SettingsRowDivider()
                SettingsSegmentedRow(
                    title = stringResource(R.string.board_label_position_title),
                    options = listOf(
                        stringResource(R.string.board_label_below) to (settings.labelPosition == LabelPosition.BELOW),
                        stringResource(R.string.board_label_above) to (settings.labelPosition == LabelPosition.ABOVE)
                    ),
                    onOptionSelected = { idx ->
                        onLabelPositionChange(if (idx == 0) LabelPosition.BELOW else LabelPosition.ABOVE)
                    },
                    modifier = Modifier.settingsFocusTarget(SettingCardId.LABEL_POSITION)
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.board_modeling_halo_title),
                    subtitle = stringResource(R.string.board_modeling_halo_desc),
                    checked = settings.modelingHaloEnabled,
                    onCheckedChange = onModelingHaloChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.MODELING_HALO)
                )
            }
            SettingsRowDivider()
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.MESSAGE_STRIP_HEIGHT)
            ) {
                MessageStripHeightSettingsRow(
                    preset = settings.messageStripHeightPreset,
                    keyguardFixedGeometry = settings.keyguardFixedGeometry,
                    onPresetChange = onMessageStripHeightPresetChange
                )
            }
            SettingsRowDivider()
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.FOLDER_BACK_NAVIGATION)
            ) {
                FolderBackNavigationSettingsRow(
                    bigFolderBackTileEnabled = settings.bigFolderBackTileEnabled,
                    showHeaderBackPillWithBigTile = settings.showFolderHeaderBackPillWithBigTile,
                    keyguardFixedGeometry = settings.keyguardFixedGeometry,
                    onBigFolderBackTileChange = onBigFolderBackTileChange,
                    onShowHeaderBackPillWithBigTileChange = onShowFolderHeaderBackPillWithBigTileChange
                )
            }
            if (showTier2Layout) {
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.board_strip_share_title),
                    subtitle = stringResource(R.string.board_strip_share_desc),
                    checked = settings.showStripShareButton,
                    onCheckedChange = onShowStripShareButtonChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.SHOW_STRIP_SHARE)
                )
            }
        }

        // 3. Navigation Card (Tier 2+)
        if (showTier2Layout) {
            SettingsSectionCard(
                title = stringResource(R.string.settings_card_navigation)
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.settingsFocusTarget(SettingCardId.GRID_NAVIGATION)
                ) {
                    GridPagingModeSettingsRow(
                        pagingMode = settings.pagingMode,
                        onPagingModeChange = onPagingModeChange
                    )
                }
                if (settings.pagingMode != PagingMode.OFF_LOCKED_PAGE_1) {
                    SettingsRowDivider()
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.settingsFocusTarget(SettingCardId.SCROLL_SENSITIVITY)
                    ) {
                        ScrollSensitivitySettingsRow(
                            sensitivity = settings.scrollSensitivity,
                            onSensitivityChange = onScrollSensitivityChange
                        )
                    }
                }
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.board_auto_return_title),
                    subtitle = stringResource(R.string.board_auto_return_desc),
                    checked = settings.autoReturnEnabled,
                    onCheckedChange = onAutoReturnChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.AUTO_RETURN)
                )
            }

            // 4. Keyboard Card (Tier 2+)
            SettingsSectionCard(
                title = stringResource(R.string.settings_card_keyboard)
            ) {
                SettingsSegmentedRow(
                    title = stringResource(R.string.board_keyboard_layout_title),
                    options = listOf(
                        "QWERTY" to (settings.keyboardLayout == GreekKeyboardLayout.QWERTY),
                        "ΑΒΓ (ABC)" to (settings.keyboardLayout == GreekKeyboardLayout.ABC)
                    ),
                    onOptionSelected = { idx ->
                        onKeyboardLayoutChange(if (idx == 0) GreekKeyboardLayout.QWERTY else GreekKeyboardLayout.ABC)
                    },
                    modifier = Modifier.settingsFocusTarget(SettingCardId.KEYBOARD_LAYOUT)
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
                    },
                    modifier = Modifier.settingsFocusTarget(SettingCardId.KEYBOARD_MODE)
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.board_keyboard_uppercase_title),
                    subtitle = stringResource(R.string.board_keyboard_uppercase_desc),
                    checked = settings.keyboardUppercaseKeycaps,
                    onCheckedChange = onKeyboardUppercaseKeycapsChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.KEYBOARD_UPPERCASE)
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.board_keyboard_speak_space_title),
                    subtitle = stringResource(R.string.board_keyboard_speak_space_desc),
                    checked = settings.keyboardSpeakWordOnSpace,
                    onCheckedChange = onKeyboardSpeakOnSpaceChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.KEYBOARD_SPEAK_SPACE)
                )
            }
        }

        // 5. Tier 3 (Experienced / Pro): Keyguard-Ready Fixed Geometry (no echoed header title)
        if (showKeyguard) {
            AdvancedSectionAccordion(
                title = stringResource(R.string.settings_adv_keyguard_title),
                initiallyExpanded = expandAdvancedByDefault,
                associatedCardIds = setOf(SettingCardId.KEYGUARD_FIXED_GEOMETRY)
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.board_keyguard_enable_toggle),
                    subtitle = stringResource(R.string.board_keyguard_fixed_desc),
                    checked = settings.keyguardFixedGeometry,
                    onCheckedChange = onKeyguardFixedGeometryChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.KEYGUARD_FIXED_GEOMETRY)
                )
            }
        }
    }

    if (showSaveRoutineDialog) {
        SaveCurrentBoardAsRoutineDialog(
            isBusy = isBackupBusy,
            onSave = { name ->
                showSaveRoutineDialog = false
                onSaveCurrentBoardAsRoutine(name)
            },
            onDismiss = { showSaveRoutineDialog = false }
        )
    }
}

@Composable
internal fun GridPagingModeSettingsRow(
    pagingMode: PagingMode,
    onPagingModeChange: (PagingMode) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.board_paging_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(
                when (pagingMode) {
                    PagingMode.VERTICAL_SNAP -> R.string.board_paging_snap_desc
                    PagingMode.VERTICAL_SCROLL -> R.string.board_paging_scroll_desc
                    PagingMode.OFF_LOCKED_PAGE_1 -> R.string.board_paging_off_desc
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val options = listOf(
                PagingMode.VERTICAL_SNAP to R.string.board_paging_snap,
                PagingMode.VERTICAL_SCROLL to R.string.board_paging_scroll,
                PagingMode.OFF_LOCKED_PAGE_1 to R.string.board_paging_off
            )
            options.forEachIndexed { idx, (mode, labelRes) ->
                SegmentedButton(
                    selected = pagingMode == mode,
                    onClick = { onPagingModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                    colors = settingsSegmentedButtonColors(),
                    icon = {}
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

@Composable
internal fun ScrollSensitivitySettingsRow(
    sensitivity: ScrollSensitivity,
    onSensitivityChange: (ScrollSensitivity) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.board_scroll_sensitivity_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(
                when (sensitivity) {
                    ScrollSensitivity.LOW -> R.string.board_scroll_sensitivity_low_desc
                    ScrollSensitivity.STANDARD -> R.string.board_scroll_sensitivity_standard_desc
                    ScrollSensitivity.HIGH -> R.string.board_scroll_sensitivity_high_desc
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val options = listOf(
                ScrollSensitivity.LOW to R.string.board_scroll_sensitivity_low,
                ScrollSensitivity.STANDARD to R.string.board_scroll_sensitivity_standard,
                ScrollSensitivity.HIGH to R.string.board_scroll_sensitivity_high
            )
            options.forEachIndexed { idx, (value, labelRes) ->
                SegmentedButton(
                    selected = sensitivity == value,
                    onClick = { onSensitivityChange(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                    colors = settingsSegmentedButtonColors(),
                    icon = {}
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
internal fun SaveCustomRoutineSettingsCard(
    savedRoutinesCount: Int,
    isBusy: Boolean,
    onSaveCurrentBoardAsRoutine: (String) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    var showDialog by remember { mutableStateOf(false) }
    val desc = if (savedRoutinesCount > 0) {
        "${stringResource(R.string.routine_save_card_desc)} (${pluralStringResource(R.plurals.routine_saved_count, savedRoutinesCount, savedRoutinesCount)})"
    } else {
        stringResource(R.string.routine_save_card_desc)
    }
    ActionSettingsCard(
        title = stringResource(R.string.routine_save_current_title),
        subtitle = desc,
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        FilledTonalButton(
            onClick = { showDialog = true },
            enabled = !isBusy,
            modifier = buttonModifier
        ) {
            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.routine_save_current_button),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (showDialog) {
        SaveCurrentBoardAsRoutineDialog(
            isBusy = isBusy,
            onSave = { name ->
                showDialog = false
                onSaveCurrentBoardAsRoutine(name)
            },
            onDismiss = { showDialog = false }
        )
    }
}

@Composable
internal fun SaveCurrentBoardAsRoutineDialog(
    isBusy: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var routineName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.routine_save_current_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(R.string.routine_save_card_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = routineName,
                    onValueChange = { routineName = it },
                    placeholder = { Text(stringResource(R.string.routine_save_name_placeholder)) },
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = RoutineSwitcherPolicy.normalizeRoutineName(routineName)
                    if (trimmed.isNotEmpty()) {
                        onSave(trimmed)
                    }
                },
                enabled = !isBusy && routineName.isNotBlank()
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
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
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                    colors = settingsSegmentedButtonColors(),
                    icon = {}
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
        Text(
            text = stringResource(R.string.lock_auto_relock_screen_on_note),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.primary
        )
        val options = listOf(
            0 to R.string.lock_auto_relock_off,
            2 to R.string.lock_auto_relock_2m,
            5 to R.string.lock_auto_relock_5m,
            10 to R.string.lock_auto_relock_10m
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth < 400.dp) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    options.chunked(2).forEach { rowOptions ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowOptions.forEach { (minutes, labelRes) ->
                                FilterChip(
                                    selected = autoRelockMinutes == minutes,
                                    onClick = { onAutoRelockMinutesChange(minutes) },
                                    colors = settingsFilterChipColors(),
                                    border = settingsFilterChipBorder(selected = autoRelockMinutes == minutes),
                                    label = {
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.labelMedium,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            softWrap = true,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            } else {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    options.forEachIndexed { idx, (minutes, labelRes) ->
                        SegmentedButton(
                            selected = autoRelockMinutes == minutes,
                            onClick = { onAutoRelockMinutesChange(minutes) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                            colors = settingsSegmentedButtonColors(),
                            icon = {}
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceThemeSettingsCard(
    themeMode: ThemeMode,
    oledTrueBlack: Boolean = false,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit = {},
    onApplyScreenFeel: (ThemeMode, Boolean) -> Unit = { mode, oled ->
        onThemeModeChange(mode)
        onOledTrueBlackChange(oled)
    },
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.board_theme_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.board_theme_screen_feel_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Intentional 2-row grouping (Auto + Light options on Row 1, Dark options on Row 2) to avoid orphan chips
        val activeFeel = ScreenFeelPreset.fromSettings(themeMode, oledTrueBlack)
        val isAutoSelected = themeMode == ThemeMode.AUTO
        val isCrispWhiteSelected = activeFeel == ScreenFeelPreset.CRISP_WHITE
        val isSoftOffWhiteSelected = activeFeel == ScreenFeelPreset.SOFT_OFF_WHITE
        val isDarkSelected = activeFeel == ScreenFeelPreset.DARK
        val isOledSelected = activeFeel == ScreenFeelPreset.OLED_BLACK
        val checkLeadingIcon: @Composable () -> Unit = {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize)
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = isAutoSelected,
                    onClick = { onApplyScreenFeel(ThemeMode.AUTO, oledTrueBlack) },
                    colors = settingsFilterChipColors(),
                    border = settingsFilterChipBorder(selected = isAutoSelected),
                    leadingIcon = if (isAutoSelected) checkLeadingIcon else null,
                    label = { Text(stringResource(R.string.board_theme_auto)) }
                )
                FilterChip(
                    selected = isCrispWhiteSelected,
                    onClick = { onApplyScreenFeel(ThemeMode.LIGHT, false) },
                    colors = settingsFilterChipColors(),
                    border = settingsFilterChipBorder(selected = isCrispWhiteSelected),
                    leadingIcon = if (isCrispWhiteSelected) checkLeadingIcon else null,
                    label = { Text(stringResource(R.string.board_theme_crisp_white)) }
                )
                FilterChip(
                    selected = isSoftOffWhiteSelected,
                    onClick = { onApplyScreenFeel(ThemeMode.SOFT_LIGHT, false) },
                    colors = settingsFilterChipColors(),
                    border = settingsFilterChipBorder(selected = isSoftOffWhiteSelected),
                    leadingIcon = if (isSoftOffWhiteSelected) checkLeadingIcon else null,
                    label = { Text(stringResource(R.string.board_theme_soft_off_white)) }
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = isDarkSelected,
                    onClick = { onApplyScreenFeel(ThemeMode.DARK, false) },
                    colors = settingsFilterChipColors(),
                    border = settingsFilterChipBorder(selected = isDarkSelected),
                    leadingIcon = if (isDarkSelected) checkLeadingIcon else null,
                    label = { Text(stringResource(R.string.board_theme_dark)) }
                )
                FilterChip(
                    selected = isOledSelected,
                    onClick = { onApplyScreenFeel(ThemeMode.DARK, true) },
                    colors = settingsFilterChipColors(),
                    border = settingsFilterChipBorder(selected = isOledSelected),
                    leadingIcon = if (isOledSelected) checkLeadingIcon else null,
                    label = { Text(stringResource(R.string.board_theme_oled_short)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FitzgeraldColorModeSettingsRow(
    mode: FitzgeraldColorMode,
    onModeChange: (FitzgeraldColorMode) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.board_fitzgerald_mode_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(
                when (mode) {
                    FitzgeraldColorMode.ACCENT_BAND -> R.string.board_fitzgerald_mode_accent_band_desc
                    FitzgeraldColorMode.FULL_TINT -> R.string.board_fitzgerald_mode_full_tint_desc
                    FitzgeraldColorMode.OFF -> R.string.board_fitzgerald_mode_off_desc
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val options = listOf(
            FitzgeraldColorMode.ACCENT_BAND to R.string.board_fitzgerald_mode_accent_band,
            FitzgeraldColorMode.FULL_TINT to R.string.board_fitzgerald_mode_full_tint,
            FitzgeraldColorMode.OFF to R.string.board_fitzgerald_mode_off
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, (option, labelRes) ->
                SegmentedButton(
                    selected = mode == option,
                    onClick = { onModeChange(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                    colors = settingsSegmentedButtonColors(),
                    icon = {}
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
internal fun MessageStripHeightSettingsRow(
    preset: MessageStripHeightPreset,
    keyguardFixedGeometry: Boolean,
    onPresetChange: (MessageStripHeightPreset) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Text(
            text = stringResource(R.string.board_strip_height_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.board_strip_height_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val options = listOf(
            MessageStripHeightPreset.COMPACT to R.string.board_strip_height_compact,
            MessageStripHeightPreset.STANDARD to R.string.board_strip_height_standard,
            MessageStripHeightPreset.TALL to R.string.board_strip_height_tall
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, (option, labelRes) ->
                SegmentedButton(
                    selected = preset == option,
                    onClick = { onPresetChange(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                    colors = settingsSegmentedButtonColors(),
                    icon = {}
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
        if (MessageStripHeightPreset.shouldWarnKeyguardShift(keyguardFixedGeometry)) {
            Text(
                text = stringResource(R.string.board_strip_height_keyguard_warning),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
internal fun FolderBackNavigationSettingsRow(
    bigFolderBackTileEnabled: Boolean,
    showHeaderBackPillWithBigTile: Boolean,
    keyguardFixedGeometry: Boolean,
    onBigFolderBackTileChange: (Boolean) -> Unit,
    onShowHeaderBackPillWithBigTileChange: (Boolean) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.board_folder_back_tile_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.board_folder_back_tile_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = bigFolderBackTileEnabled,
                onCheckedChange = onBigFolderBackTileChange
            )
        }
        if (FolderNavigationPolicy.shouldWarnKeyguardShift(keyguardFixedGeometry)) {
            Text(
                text = stringResource(R.string.board_folder_back_tile_keyguard_warning),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.error
            )
        }
        if (bigFolderBackTileEnabled) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.board_folder_back_show_both_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.board_folder_back_show_both_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = showHeaderBackPillWithBigTile,
                    onCheckedChange = onShowHeaderBackPillWithBigTileChange
                )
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
    onOpenWebEditor: (() -> Unit)? = null,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    val insideSectionCard = LocalInsideSectionCard.current
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        if (!insideSectionCard) {
            Text(
                text = stringResource(R.string.backup_section_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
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
                backupFeedback != BackupFeedbackKind.ROUTINE_SAVED_SUCCESS &&
                backupFeedback != BackupFeedbackKind.ROLLBACK_RESTORE_SUCCESS
            val feedbackText = when (backupFeedback) {
                BackupFeedbackKind.EXPORT_SUCCESS -> stringResource(R.string.backup_feedback_export_ok)
                BackupFeedbackKind.IMPORT_SUCCESS -> stringResource(R.string.backup_feedback_import_ok)
                BackupFeedbackKind.RESET_SUCCESS -> stringResource(R.string.backup_feedback_reset_ok)
                BackupFeedbackKind.STARTER_SWITCH_SUCCESS -> stringResource(R.string.starter_switch_feedback_ok)
                BackupFeedbackKind.ROUTINE_SWITCH_SUCCESS -> stringResource(R.string.routine_feedback_switch_ok)
                BackupFeedbackKind.ROUTINE_SAVED_SUCCESS -> stringResource(R.string.routine_feedback_saved_ok)
                BackupFeedbackKind.ROLLBACK_RESTORE_SUCCESS -> stringResource(R.string.rollback_restore_success)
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
                Text(
                    stringResource(R.string.backup_export_button),
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(onClick = onImportBackup, enabled = !isBusy) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    stringResource(R.string.backup_import_button),
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onOpenWebEditor != null) {
                OutlinedButton(onClick = onOpenWebEditor, enabled = !isBusy) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.backup_open_web_editor_button),
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (onOpenWebEditor != null) {
            Text(
                text = stringResource(R.string.backup_web_editor_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                colors = settingsSegmentedButtonColors(),
                icon = {}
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
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                colors = settingsSegmentedButtonColors(),
                icon = {}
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
    enabled: Boolean = true,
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
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    }
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }
}
