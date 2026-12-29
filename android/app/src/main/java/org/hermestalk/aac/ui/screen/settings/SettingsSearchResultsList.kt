package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import org.hermestalk.aac.data.repository.IncomingBoardFileClassifier
import org.hermestalk.aac.data.repository.RollbackSnapshotEntry
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.drive.DriveSyncCallbacks
import org.hermestalk.aac.drive.DriveSyncUiState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.symbols.BatchApplyProgress
import org.hermestalk.aac.symbols.SymbolPackId
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.language.el.GreekWordFormsProvider
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.LockdownStatus
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.state.ScrollSensitivity
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchEntry
import org.hermestalk.aac.ui.state.VoiceEngineTabPolicy
import org.hermestalk.aac.ui.theme.FitzgeraldColorMode
import org.hermestalk.aac.ui.theme.ThemeMode
import org.hermestalk.aac.update.AppUpdateState

/**
 * Renders live, interactive matching Caregiver Settings cards for cross-tab bilingual search (F68).
 */
@Composable
internal fun SettingsSearchResultsList(
    matches: List<SettingsSearchEntry>,
    settings: CaregiverRuntimeSettings,
    isExploreMode: Boolean,
    isPrivateMode: Boolean = false,
    activeBoardName: String = "",
    savedRoutinesCount: Int = 0,
    activeStarterId: String,
    lastAppliedSymbolPackId: String?,
    supertonicPackState: VoicePackUiState,
    pocketPackState: VoicePackUiState,
    pocketEnglishPackState: VoicePackUiState = VoicePackUiState(),
    isPocketRamEligible: Boolean,
    pocketRuntimeFallbackActive: Boolean = false,
    cacheSizeBytes: Long,
    symbolPacks: SymbolPacksSnapshot,
    batchApplyProgress: BatchApplyProgress,
    lockdownStatus: LockdownStatus,
    isBackupBusy: Boolean,
    isPdfExportBusy: Boolean,
    backupFeedback: BackupFeedbackKind?,
    rollbackSnapshots: List<RollbackSnapshotEntry> = emptyList(),
    existingBoardIds: Set<String> = emptySet(),
    myBoards: List<UserBoardRecord> = emptyList(),
    activeUserBoardId: String = "",
    driveSync: DriveSyncUiState = DriveSyncUiState(),
    driveCallbacks: DriveSyncCallbacks = DriveSyncCallbacks(),
    appUpdateState: AppUpdateState,
    onJumpToTab: (CaregiverSettingsTab, String) -> Unit,
    onUpgradeTierAndNavigate: (CaregiverExperienceTier, SettingsSearchEntry) -> Unit = { _, entry -> onJumpToTab(entry.tab, entry.id) },
    onOpenHelpGuide: (String?) -> Unit = {},
    onOpenChangelog: (String?) -> Unit = {},
    onOpenCreditsLicenses: (String?) -> Unit = {},
    onOpenSymbolLibraries: (String?) -> Unit = {},
    onOpenFindWord: () -> Unit,
    onOpenQuickAddWord: () -> Unit,
    onOpenBoardsManager: (String?) -> Unit = {},
    onSaveCurrentBoardAsRoutine: (String) -> Unit = {},
    onEnterEditMode: () -> Unit,
    onExploreModeChange: (Boolean) -> Unit,
    onSwitchStarterBoardset: (starterId: String, autoApplyPackId: String?) -> Unit,
    onTouchActivationModeChange: (TouchActivationMode) -> Unit,
    onTouchHoldDurationChange: (Int) -> Unit,
    onPointerHoverHighlightChange: (Boolean) -> Unit = {},
    onHoverDwellActivationChange: (Boolean) -> Unit = {},
    onHoverDwellDurationChange: (Int) -> Unit = {},
    onToggleScreenPinning: () -> Unit,
    onEnableDedicatedHome: () -> Unit,
    onSwitchDefaultHomeApp: () -> Unit,
    onDisableHomeMode: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onRefreshRollbackSnapshots: () -> Unit = {},
    onRestoreRollbackSnapshot: (String) -> Unit = {},
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    onResetToDefaultBoard: () -> Unit,
    onBrowseSymbols: () -> Unit,
    onStartSymbolPackDownload: (String) -> Unit,
    onCancelSymbolPackDownload: (String) -> Unit,
    onDeleteSymbolPack: (String) -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onScrollSensitivityChange: (ScrollSensitivity) -> Unit = {},
    onLabelPositionChange: (LabelPosition) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onSoftTapClickChange: (Boolean) -> Unit = {},
    onAutoReturnChange: (Boolean) -> Unit,
    onModelingHaloChange: (Boolean) -> Unit,
    onMessageStripHeightPresetChange: (MessageStripHeightPreset) -> Unit = {},
    onBigFolderBackTileChange: (Boolean) -> Unit = {},
    onShowFolderHeaderBackPillWithBigTileChange: (Boolean) -> Unit = {},
    onShowStripShareButtonChange: (Boolean) -> Unit = {},
    onDeviceAlertsEnabledChange: (Boolean) -> Unit = {},
    onKeyguardFixedGeometryChange: (Boolean) -> Unit = {},
    onSentenceHistoryEnabledChange: (Boolean) -> Unit = {},
    onPrivateModeChange: (Boolean) -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit,
    onApplyScreenFeel: (ThemeMode, Boolean) -> Unit = { mode, oled ->
        onThemeModeChange(mode)
        onOledTrueBlackChange(oled)
    },
    onFitzgeraldColorModeChange: (FitzgeraldColorMode) -> Unit = {},
    onCaregiverPresetChange: (String) -> Unit = {},
    onFullScreenChange: (Boolean) -> Unit,
    onKeyboardLayoutChange: (GreekKeyboardLayout) -> Unit,
    onKeyboardModeChange: (GreekKeyboardMode) -> Unit,
    onKeyboardSpeakOnSpaceChange: (Boolean) -> Unit,
    onKeyboardUppercaseKeycapsChange: (Boolean) -> Unit,
    onRequireCaregiverLockChange: (Boolean) -> Unit = {},
    onCaregiverAutoRelockMinutesChange: (Int) -> Unit = {},
    onRunSetupWizard: () -> Unit,
    onFolderNavSoundChange: (Boolean) -> Unit,
    onSelectSpeechEngine: (String) -> Unit,
    onClearAudioCache: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onResetSpeechTuning: () -> Unit,
    onDualChannelAudioPreviewChange: (Boolean) -> Unit = {},
    onSmartGreekGrammarChange: (Boolean) -> Unit = {},
    onLongPressWordFormsChange: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit,
    onStartUpdateDownload: () -> Unit,
    onCompleteAppUpdate: () -> Unit,
    onOpenExternalUrl: (String) -> Unit
) {
    if (matches.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 36.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SearchOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = stringResource(R.string.settings_search_empty),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    var viewedEngineId by remember { mutableStateOf<String?>(null) }
    val visibleEngineId = VoiceEngineTabPolicy.resolveVisiblePanel(viewedEngineId, settings.speechEngineId)
    val activeTier = settings.caregiverTier
    val isGreekLocale = LocalConfiguration.current.locales[0]?.language.equals("el", ignoreCase = true)

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        matches.forEach { entry ->
            val badgeRes = tabLabelResFor(entry.tab)
            val jump: () -> Unit = { onJumpToTab(entry.tab, entry.id) }

            if (CaregiverTierPolicy.isLockedInSearch(entry.id, activeTier)) {
                val requiredTier = CaregiverTierPolicy.requiredTierFor(entry.id)
                TierLockedSearchResultCard(
                    entry = entry,
                    isGreekLocale = isGreekLocale,
                    requiredTier = requiredTier,
                    tabBadgeRes = badgeRes,
                    onUpgradeAndNavigate = { onUpgradeTierAndNavigate(requiredTier, entry) }
                )
                return@forEach
            }

            when (entry.id) {
                SettingCardId.ROUTINE_SWITCHER,
                SettingCardId.STARTER_BOARDSET -> BoardsManagerNavigationCard(
                    activeBoardName = activeBoardName,
                    onOpenBoardsManager = { onOpenBoardsManager(entry.id) },
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SAVE_CUSTOM_ROUTINE -> SaveCustomRoutineSettingsCard(
                    savedRoutinesCount = savedRoutinesCount,
                    isBusy = isBackupBusy,
                    onSaveCurrentBoardAsRoutine = onSaveCurrentBoardAsRoutine,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SYMBOL_LIBRARIES -> ActionSettingsCard(
                    title = stringResource(R.string.symbols_nav_title),
                    subtitle = stringResource(R.string.symbols_nav_hint),
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                ) { buttonModifier ->
                    FilledTonalButton(onClick = { onOpenSymbolLibraries(entry.id) }, modifier = buttonModifier) {
                        Text(stringResource(R.string.settings_search_open_section))
                    }
                }
                SettingCardId.FIND_WORD -> FindWordSettingsCard(onOpenFindWord, badgeRes, jump)
                SettingCardId.QUICK_ADD_WORD -> QuickAddWordSettingsCard(onOpenQuickAddWord, badgeRes, jump)
                SettingCardId.EDIT_MODE -> EditModeSettingsCard(onEnterEditMode, badgeRes, jump)
                SettingCardId.EXPLORE_MODE -> SwitchSettingsCard(
                    title = stringResource(R.string.board_explore_mode_title),
                    subtitle = stringResource(R.string.board_explore_mode_desc),
                    checked = isExploreMode,
                    onCheckedChange = onExploreModeChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.TOUCH_ACTIVATION -> TouchActivationSettingsCard(
                    mode = settings.touchActivationMode,
                    holdDurationMs = settings.touchHoldDurationMs,
                    onModeChange = onTouchActivationModeChange,
                    onHoldDurationChange = onTouchHoldDurationChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.HOVER_GAZE_POINTER -> HoverGazeSettingsCard(
                    hoverHighlightEnabled = settings.pointerHoverHighlightEnabled,
                    hoverDwellEnabled = settings.hoverDwellActivationEnabled,
                    hoverDwellDurationMs = settings.hoverDwellDurationMs,
                    onHoverHighlightChange = onPointerHoverHighlightChange,
                    onHoverDwellChange = onHoverDwellActivationChange,
                    onHoverDwellDurationChange = onHoverDwellDurationChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.CAREGIVER_LANGUAGE -> CaregiverLanguageSettingsCard(badgeRes, jump)
                SettingCardId.APPEARANCE_THEME -> AppearanceThemeSettingsCard(
                    themeMode = settings.themeMode,
                    oledTrueBlack = settings.oledTrueBlack,
                    onThemeModeChange = onThemeModeChange,
                    onOledTrueBlackChange = onOledTrueBlackChange,
                    onApplyScreenFeel = onApplyScreenFeel,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.OLED_TRUE_BLACK -> SwitchSettingsCard(
                    title = stringResource(R.string.board_theme_oled_title),
                    subtitle = stringResource(R.string.board_theme_oled_desc),
                    checked = settings.oledTrueBlack,
                    onCheckedChange = onOledTrueBlackChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.FITZGERALD_COLOR_MODE -> FitzgeraldColorModeSettingsRow(
                    mode = settings.fitzgeraldColorMode,
                    onModeChange = onFitzgeraldColorModeChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.CAREGIVER_PRESET -> CaregiverPresetSettingsCard(
                    selectedPreset = settings.caregiverPreset,
                    onSelectPreset = onCaregiverPresetChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.FULLSCREEN_STATUS_BAR -> SwitchSettingsCard(
                    title = stringResource(R.string.board_fullscreen_title),
                    subtitle = stringResource(R.string.board_fullscreen_desc),
                    checked = settings.fullScreenHideStatusBar,
                    onCheckedChange = onFullScreenChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.LABEL_POSITION -> SegmentedSettingsCard(
                    title = stringResource(R.string.board_label_position_title),
                    leftLabel = stringResource(R.string.board_label_below),
                    rightLabel = stringResource(R.string.board_label_above),
                    isLeftSelected = settings.labelPosition == LabelPosition.BELOW,
                    onLeftSelected = { onLabelPositionChange(LabelPosition.BELOW) },
                    onRightSelected = { onLabelPositionChange(LabelPosition.ABOVE) },
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.MESSAGE_STRIP_HEIGHT -> MessageStripHeightSettingsRow(
                    preset = settings.messageStripHeightPreset,
                    keyguardFixedGeometry = settings.keyguardFixedGeometry,
                    onPresetChange = onMessageStripHeightPresetChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.FOLDER_BACK_NAVIGATION -> FolderBackNavigationSettingsRow(
                    bigFolderBackTileEnabled = settings.bigFolderBackTileEnabled,
                    showHeaderBackPillWithBigTile = settings.showFolderHeaderBackPillWithBigTile,
                    keyguardFixedGeometry = settings.keyguardFixedGeometry,
                    onBigFolderBackTileChange = onBigFolderBackTileChange,
                    onShowHeaderBackPillWithBigTileChange = onShowFolderHeaderBackPillWithBigTileChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.GRID_NAVIGATION -> GridPagingModeSettingsRow(
                    pagingMode = settings.pagingMode,
                    onPagingModeChange = onPagingModeChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SCROLL_SENSITIVITY -> ScrollSensitivitySettingsRow(
                    sensitivity = settings.scrollSensitivity,
                    onSensitivityChange = onScrollSensitivityChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SPEAK_ON_TAP -> SwitchSettingsCard(
                    title = stringResource(R.string.board_speak_on_tap_title),
                    subtitle = stringResource(R.string.board_speak_on_tap_desc),
                    checked = settings.speakOnTap,
                    onCheckedChange = onSpeakOnTapChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SOFT_TAP_CLICK -> SwitchSettingsCard(
                    title = stringResource(R.string.board_soft_tap_click_title),
                    subtitle = stringResource(R.string.board_soft_tap_click_desc),
                    checked = settings.softTapClickEnabled,
                    onCheckedChange = onSoftTapClickChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.AUTO_RETURN -> SwitchSettingsCard(
                    title = stringResource(R.string.board_auto_return_title),
                    subtitle = stringResource(R.string.board_auto_return_desc),
                    checked = settings.autoReturnEnabled,
                    onCheckedChange = onAutoReturnChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.MODELING_HALO -> SwitchSettingsCard(
                    title = stringResource(R.string.board_modeling_halo_title),
                    subtitle = stringResource(R.string.board_modeling_halo_desc),
                    checked = settings.modelingHaloEnabled,
                    onCheckedChange = onModelingHaloChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SHOW_STRIP_SHARE -> SwitchSettingsCard(
                    title = stringResource(R.string.board_strip_share_title),
                    subtitle = stringResource(R.string.board_strip_share_desc),
                    checked = settings.showStripShareButton,
                    onCheckedChange = onShowStripShareButtonChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.DEVICE_ALERTS -> SwitchSettingsCard(
                    title = stringResource(R.string.board_device_alerts_title),
                    subtitle = stringResource(R.string.board_device_alerts_desc),
                    checked = settings.deviceAlertsEnabled,
                    onCheckedChange = onDeviceAlertsEnabledChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SENTENCE_HISTORY -> SwitchSettingsCard(
                    title = stringResource(R.string.sentence_history_enabled_title),
                    subtitle = stringResource(R.string.sentence_history_enabled_desc),
                    checked = settings.sentenceHistoryEnabled,
                    onCheckedChange = onSentenceHistoryEnabledChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.PRIVATE_MODE -> SwitchSettingsCard(
                    title = stringResource(R.string.private_mode_title),
                    subtitle = stringResource(
                        if (settings.sentenceHistoryEnabled) R.string.private_mode_settings_desc
                        else R.string.private_mode_disabled_hint
                    ),
                    checked = settings.sentenceHistoryEnabled && isPrivateMode,
                    onCheckedChange = onPrivateModeChange,
                    enabled = settings.sentenceHistoryEnabled,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.KEYGUARD_FIXED_GEOMETRY -> SwitchSettingsCard(
                    title = stringResource(R.string.board_keyguard_fixed_title),
                    subtitle = stringResource(R.string.board_keyguard_fixed_desc),
                    checked = settings.keyguardFixedGeometry,
                    onCheckedChange = onKeyguardFixedGeometryChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.KEYBOARD_LAYOUT -> SegmentedSettingsCard(
                    title = stringResource(R.string.board_keyboard_layout_title),
                    leftLabel = "QWERTY",
                    rightLabel = "ΑΒΓ (ABC)",
                    isLeftSelected = settings.keyboardLayout == GreekKeyboardLayout.QWERTY,
                    onLeftSelected = { onKeyboardLayoutChange(GreekKeyboardLayout.QWERTY) },
                    onRightSelected = { onKeyboardLayoutChange(GreekKeyboardLayout.ABC) },
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.KEYBOARD_MODE -> SegmentedSettingsCard(
                    title = stringResource(R.string.board_keyboard_mode_title),
                    leftLabel = stringResource(R.string.keyboard_mode_typing_short),
                    rightLabel = stringResource(R.string.keyboard_mode_learning_short),
                    isLeftSelected = settings.keyboardMode == GreekKeyboardMode.TYPING,
                    onLeftSelected = { onKeyboardModeChange(GreekKeyboardMode.TYPING) },
                    onRightSelected = { onKeyboardModeChange(GreekKeyboardMode.LEARNING) },
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.KEYBOARD_SPEAK_SPACE -> SwitchSettingsCard(
                    title = stringResource(R.string.board_keyboard_speak_space_title),
                    subtitle = stringResource(R.string.board_keyboard_speak_space_desc),
                    checked = settings.keyboardSpeakWordOnSpace,
                    onCheckedChange = onKeyboardSpeakOnSpaceChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.KEYBOARD_UPPERCASE -> SwitchSettingsCard(
                    title = stringResource(R.string.board_keyboard_uppercase_title),
                    subtitle = stringResource(R.string.board_keyboard_uppercase_desc),
                    checked = settings.keyboardUppercaseKeycaps,
                    onCheckedChange = onKeyboardUppercaseKeycapsChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.REQUIRE_CAREGIVER_LOCK -> SwitchSettingsCard(
                    title = stringResource(R.string.lock_require_title),
                    subtitle = stringResource(R.string.lock_require_desc),
                    checked = settings.requireCaregiverLock,
                    onCheckedChange = onRequireCaregiverLockChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.CAREGIVER_AUTO_RELOCK -> CaregiverAutoRelockSettingsCard(
                    autoRelockMinutes = settings.caregiverAutoRelockMinutes,
                    onAutoRelockMinutesChange = onCaregiverAutoRelockMinutesChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SCREEN_PINNING -> ScreenPinningSettingsCard(
                    status = lockdownStatus,
                    onToggleScreenPinning = onToggleScreenPinning,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.DEDICATED_HOME -> DedicatedHomeSettingsCard(
                    status = lockdownStatus,
                    onEnableDedicatedHome = onEnableDedicatedHome,
                    onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
                    onDisableHomeMode = onDisableHomeMode,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.BACKUP_EXPORT_IMPORT -> BackupExportImportSettingsCard(
                    isBusy = isBackupBusy || isPdfExportBusy,
                    backupFeedback = backupFeedback,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onOpenWebEditor = { onOpenExternalUrl(IncomingBoardFileClassifier.WEB_EDITOR_URL) },
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.ROLLBACK_HISTORY -> RollbackHistorySettingsCard(
                    snapshots = rollbackSnapshots,
                    existingBoardIds = existingBoardIds,
                    isBusy = isBackupBusy || isPdfExportBusy,
                    onRefreshSnapshots = onRefreshRollbackSnapshots,
                    onRestoreSnapshot = onRestoreRollbackSnapshot,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.DRIVE_SYNC -> if (driveSync.isAvailable) {
                    DriveSyncSettingsCard(
                        driveSync = driveSync,
                        myBoards = myBoards,
                        activeBoardId = activeUserBoardId,
                        isOtherBackupBusy = isBackupBusy || isPdfExportBusy,
                        driveAutoCheckWifiOnly = settings.driveAutoCheckWifiOnly,
                        callbacks = driveCallbacks,
                        tabBadgeRes = badgeRes,
                        onJumpToTab = jump
                    )
                }
                SettingCardId.PRINTABLE_PDF -> PrintablePdfSettingsCard(
                    isBusy = isBackupBusy || isPdfExportBusy,
                    onExportPdf = onExportPdf,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.RESET_BOARD -> ResetBoardSettingsCard(
                    isBusy = isBackupBusy,
                    onResetToDefaultBoard = onResetToDefaultBoard,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SPEECH_ENGINE -> SpeechEngineSelectorCard(
                    activeEngineId = settings.speechEngineId,
                    visibleEngineId = visibleEngineId,
                    supertonicInstalled = supertonicPackState.isInstalled,
                    pocketInstalled = pocketPackState.isInstalled,
                    pocketEnglishInstalled = pocketEnglishPackState.isInstalled,
                    isPocketRamEligible = isPocketRamEligible,
                    pocketRuntimeFallbackActive = pocketRuntimeFallbackActive,
                    onViewEngine = {
                        viewedEngineId = it
                        onJumpToTab(CaregiverSettingsTab.VOICE_AUDIO, entry.id)
                    },
                    onSelectSpeechEngine = onSelectSpeechEngine,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.PRONUNCIATION_CUSTOM_SPEECH -> PronunciationCustomSpeechCard(
                    onEnterEditMode = onEnterEditMode,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW -> SwitchSettingsCard(
                    title = stringResource(R.string.voice_dual_channel_title),
                    subtitle = stringResource(R.string.voice_dual_channel_desc),
                    checked = settings.dualChannelAudioPreviewEnabled,
                    onCheckedChange = onDualChannelAudioPreviewChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SMART_GREEK_GRAMMAR -> SwitchSettingsCard(
                    title = stringResource(R.string.voice_smart_greek_grammar_title),
                    subtitle = "${stringResource(R.string.voice_smart_greek_grammar_desc)} ${stringResource(R.string.voice_smart_greek_grammar_tip)}",
                    checked = settings.smartGreekGrammarEnabled,
                    onCheckedChange = onSmartGreekGrammarChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.LONG_PRESS_WORD_FORMS -> SwitchSettingsCard(
                    title = stringResource(R.string.voice_long_press_word_forms_title),
                    subtitle = if (GreekWordFormsProvider.isSuppressedByTouchMode(settings.touchActivationMode)) {
                        "${stringResource(R.string.voice_long_press_word_forms_desc)} ${stringResource(R.string.voice_long_press_word_forms_dwell_paused)}"
                    } else {
                        stringResource(R.string.voice_long_press_word_forms_desc)
                    },
                    checked = settings.longPressWordFormsEnabled,
                    onCheckedChange = onLongPressWordFormsChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.SPEECH_RATE_PITCH -> SpeechRatePitchSettingsCard(
                    speechRate = settings.speechRate,
                    speechPitch = settings.speechPitch,
                    onSpeechRateChange = onSpeechRateChange,
                    onSpeechPitchChange = onSpeechPitchChange,
                    onResetSpeechTuning = onResetSpeechTuning,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.FOLDER_NAV_SOUND -> SwitchSettingsCard(
                    title = stringResource(R.string.voice_folder_nav_sound_title),
                    subtitle = stringResource(R.string.voice_folder_nav_sound_desc),
                    checked = settings.folderNavSoundEnabled,
                    onCheckedChange = onFolderNavSoundChange,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.AUDIO_CACHE -> AudioCacheSettingsCard(
                    cacheSizeBytes = cacheSizeBytes,
                    onClearAudioCache = onClearAudioCache,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                )
                SettingCardId.BROWSE_SYMBOLS -> ActionSettingsCard(
                    title = stringResource(R.string.symbols_browse_button),
                    subtitle = stringResource(R.string.symbols_intro),
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                ) { buttonModifier ->
                    FilledTonalButton(onClick = onBrowseSymbols, modifier = buttonModifier) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.symbols_browse_button))
                    }
                }
                SettingCardId.SYMBOL_PACK_ARASAAC -> SingleSymbolPackSearchCard(
                    SymbolPackId.ARASAAC_EL, symbolPacks, batchApplyProgress.isRunning,
                    onStartSymbolPackDownload, onCancelSymbolPackDownload, onDeleteSymbolPack, jump, badgeRes
                )
                SettingCardId.SYMBOL_PACK_MULBERRY -> SingleSymbolPackSearchCard(
                    SymbolPackId.MULBERRY, symbolPacks, batchApplyProgress.isRunning,
                    onStartSymbolPackDownload, onCancelSymbolPackDownload, onDeleteSymbolPack, jump, badgeRes
                )
                SettingCardId.SYMBOL_PACK_PICOM_REALISTIC -> SingleSymbolPackSearchCard(
                    SymbolPackId.PICOM_REALISTIC, symbolPacks, batchApplyProgress.isRunning,
                    onStartSymbolPackDownload, onCancelSymbolPackDownload, onDeleteSymbolPack, jump, badgeRes
                )
                SettingCardId.SYMBOL_PACK_PICOM_CARTOON -> SingleSymbolPackSearchCard(
                    SymbolPackId.PICOM_CARTOON, symbolPacks, batchApplyProgress.isRunning,
                    onStartSymbolPackDownload, onCancelSymbolPackDownload, onDeleteSymbolPack, jump, badgeRes
                )
                SettingCardId.SYMBOL_PACK_PICOM_CUTE -> SingleSymbolPackSearchCard(
                    SymbolPackId.PICOM_CUTE, symbolPacks, batchApplyProgress.isRunning,
                    onStartSymbolPackDownload, onCancelSymbolPackDownload, onDeleteSymbolPack, jump, badgeRes
                )
                SettingCardId.SETUP_WIZARD -> ActionSettingsCard(
                    title = stringResource(R.string.help_run_setup_wizard),
                    subtitle = stringResource(R.string.help_intro),
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                ) { buttonModifier ->
                    FilledTonalButton(onClick = onRunSetupWizard, modifier = buttonModifier) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.help_run_setup_wizard))
                    }
                }
                SettingCardId.HANDBOOK_GUIDE -> ActionSettingsCard(
                    title = stringResource(R.string.general_open_handbook_title),
                    subtitle = stringResource(R.string.general_open_handbook_desc),
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                ) { buttonModifier ->
                    FilledTonalButton(onClick = { onOpenHelpGuide(entry.id) }, modifier = buttonModifier) {
                        Text(stringResource(R.string.settings_search_open_section))
                    }
                }
                SettingCardId.VERSION_CHANGELOG -> ActionSettingsCard(
                    title = stringResource(R.string.settings_tab_changelog),
                    subtitle = stringResource(R.string.changelog_subtitle),
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                ) { buttonModifier ->
                    FilledTonalButton(onClick = { onOpenChangelog(entry.id) }, modifier = buttonModifier) {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_search_open_section))
                    }
                }
                SettingCardId.APP_UPDATES -> AppUpdatesCard(
                    appUpdateState = appUpdateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onStartUpdateDownload = onStartUpdateDownload,
                    onCompleteAppUpdate = onCompleteAppUpdate,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = { onOpenCreditsLicenses(entry.id) }
                )
                SettingCardId.CONTRIBUTORS_TEAM -> ContributorsCreditCard(
                    tabBadgeRes = badgeRes,
                    onJumpToTab = { onOpenCreditsLicenses(entry.id) }
                )
                SettingCardId.QUOKKA_AUDIT -> QuokkaAuditCreditCard(
                    onOpenExternalUrl = onOpenExternalUrl,
                    tabBadgeRes = badgeRes,
                    onJumpToTab = { onOpenCreditsLicenses(entry.id) }
                )
                SettingCardId.LICENSES_CREDITS -> ActionSettingsCard(
                    title = stringResource(R.string.settings_tab_credits),
                    subtitle = stringResource(R.string.credits_intro),
                    tabBadgeRes = badgeRes,
                    onJumpToTab = jump
                ) { buttonModifier ->
                    FilledTonalButton(onClick = { onOpenCreditsLicenses(entry.id) }, modifier = buttonModifier) {
                        Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_search_open_section))
                    }
                }
            }
        }
    }
}

@StringRes
private fun tabLabelResFor(tab: CaregiverSettingsTab): Int = settingsTabLabelRes(tab)
