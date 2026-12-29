package org.hermestalk.aac.ui.screen.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.GreekVoiceInfo
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.PocketFallbackNotice
import org.hermestalk.aac.audio.PrewarmProgress
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.board.SavedRoutineSnapshot
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.data.repository.RollbackSnapshotEntry
import org.hermestalk.aac.drive.DriveSyncCallbacks
import org.hermestalk.aac.drive.DriveSyncUiState
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.BatchApplyProgress
import org.hermestalk.aac.symbols.BatchApplySummary
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.ApplySystemBarsEffect
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.BoardsManagerEventKind
import org.hermestalk.aac.ui.state.BoardsManagerNotice
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.LockdownStatus
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.state.ScrollSensitivity
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsFocusHighlightPolicy
import org.hermestalk.aac.ui.state.SettingsFocusTarget
import org.hermestalk.aac.ui.state.SettingsLayoutPolicy
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.hermestalk.aac.ui.state.SettingsSearchEntry
import org.hermestalk.aac.ui.state.SettingsTopBarActionLayout
import org.hermestalk.aac.ui.state.rememberSystemReducedMotion
import org.hermestalk.aac.ui.theme.FitzgeraldColorMode
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.LocalOledTrueBlack
import org.hermestalk.aac.ui.theme.ThemeMode
import org.hermestalk.aac.update.AppUpdateState
import org.hermestalk.aac.update.AppUpdateUiStatus

private enum class AppGuideSubView {
    NONE,
    HELP_GUIDE,
    CHANGELOG,
    CREDITS_LICENSES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverSettingsScreen(
    selectedTab: CaregiverSettingsTab,
    settings: CaregiverRuntimeSettings,
    isExploreMode: Boolean,
    isPrivateMode: Boolean = false,
    isReducedMotion: Boolean = false,
    activeStarterId: String,
    activeBoardName: String = "",
    myBoards: List<UserBoardRecord> = emptyList(),
    activeUserBoardId: String = "",
    savedRoutines: List<SavedRoutineSnapshot> = emptyList(),
    isBoardsManagerOpen: Boolean = false,
    isSymbolLibrariesOpen: Boolean = false,
    boardsManagerNotice: BoardsManagerNotice? = null,
    lastAppliedSymbolPackId: String?,
    voiceStatus: GreekVoiceStatus,
    availableVoices: List<GreekVoiceInfo>,
    selectedVoiceName: String?,
    availableEnglishVoices: List<GreekVoiceInfo> = emptyList(),
    selectedEnglishVoiceName: String? = null,
    supertonicPackState: VoicePackUiState,
    pocketPackState: VoicePackUiState,
    pocketEnglishPackState: VoicePackUiState = VoicePackUiState(),
    isPocketRamEligible: Boolean,
    pocketFallbackNotice: PocketFallbackNotice? = null,
    symbolPacks: SymbolPacksSnapshot,
    batchApplyProgress: BatchApplyProgress,
    batchApplySummary: BatchApplySummary?,
    lockdownStatus: LockdownStatus,
    prewarmProgress: PrewarmProgress,
    cacheSizeBytes: Long,
    lastLatency: SynthesisLatencyInfo?,
    isBackupBusy: Boolean,
    isPdfExportBusy: Boolean,
    backupFeedback: BackupFeedbackKind?,
    rollbackSnapshots: List<RollbackSnapshotEntry> = emptyList(),
    driveSync: DriveSyncUiState = DriveSyncUiState(),
    driveCallbacks: DriveSyncCallbacks = DriveSyncCallbacks(),
    onSelectTab: (CaregiverSettingsTab) -> Unit,
    onDismiss: () -> Unit,
    onOpenFindWord: () -> Unit = {},
    onOpenQuickAddWord: () -> Unit = {},
    onOpenRoutineSwitcher: () -> Unit = {},
    onOpenBoardsManager: () -> Unit = {},
    onCloseBoardsManager: () -> Unit = {},
    onOpenSymbolLibraries: () -> Unit = {},
    onCloseSymbolLibraries: () -> Unit = {},
    onActivateUserBoard: (String) -> Unit = {},
    onAddBoardFromTemplate: (templateId: String, localizedTitle: String) -> Unit = { _, _ -> },
    onCreateEmptyBoard: (name: String, rows: Int, columns: Int, language: String) -> Unit = { _, _, _, _ -> },
    onRenameUserBoard: (boardId: String, newName: String) -> Unit = { _, _ -> },
    onDuplicateUserBoard: (boardId: String) -> Unit = {},
    onExportUserBoard: (UserBoardRecord) -> Unit = {},
    onDeleteUserBoard: (boardId: String) -> Unit = {},
    onSaveCurrentBoardAsRoutine: (name: String) -> Unit = {},
    onSwitchSavedRoutine: (routineId: String) -> Unit = {},
    onDeleteSavedRoutine: (routineId: String) -> Unit = {},
    onConsumeBoardsManagerNotice: () -> Unit = {},
    onEnterEditMode: () -> Unit,
    onExploreModeChange: (Boolean) -> Unit,
    onSwitchStarterBoardset: (starterId: String, autoApplyPackId: String?) -> Unit,
    onTouchActivationModeChange: (TouchActivationMode) -> Unit = {},
    onTouchHoldDurationChange: (Int) -> Unit = {},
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
    onApplySymbolPackToBoard: (BatchApplyOptions) -> Unit,
    onUndoBatchSymbolApply: () -> Unit,
    onDismissBatchApplySummary: () -> Unit,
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
    onSelectVoice: (String) -> Unit,
    onSelectEnglishVoice: (String) -> Unit = {},
    onSelectSpeechEngine: (String) -> Unit,
    onSelectNeuralSpeaker: (Int) -> Unit,
    onSelectPocketVoice: (String) -> Unit,
    onSelectPocketEnglishVoice: (String) -> Unit = {},
    onStartVoicePackDownload: (String) -> Unit,
    onCancelVoicePackDownload: (String) -> Unit,
    onDeleteVoicePack: (String) -> Unit,
    onDismissPocketFallbackNotice: () -> Unit = {},
    onClearAudioCache: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onResetSpeechTuning: () -> Unit,
    onDualChannelAudioPreviewChange: (Boolean) -> Unit = {},
    onSmartGreekGrammarChange: (Boolean) -> Unit = {},
    onLongPressWordFormsChange: (Boolean) -> Unit = {},
    onTestGreekVoice: () -> Unit,
    onTestEnglishVoice: () -> Unit = {},
    showWhatsNewBanner: Boolean = false,
    appUpdateState: AppUpdateState = AppUpdateState(),
    onDismissWhatsNewBanner: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onStartUpdateDownload: () -> Unit = {},
    onCompleteAppUpdate: () -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {},
    overlayContent: @Composable () -> Unit = {}
) {
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isCompactDetailOpen by rememberSaveable { mutableStateOf(isBoardsManagerOpen || isSymbolLibrariesOpen) }
    var appGuideSubView by rememberSaveable { mutableStateOf(AppGuideSubView.NONE) }
    var currentUseTwoPane by remember { mutableStateOf(false) }
    // Non-saveable one-shot focus target so screen rotation never replays a completed highlight
    var focusTarget by remember { mutableStateOf<SettingsFocusTarget?>(null) }
    var focusNonce by remember { mutableLongStateOf(0L) }
    val effectiveReducedMotion = isReducedMotion || rememberSystemReducedMotion()
    val snackbarHostState = remember { SnackbarHostState() }

    val triggerFocusHighlight: (String?) -> Unit = { cardId ->
        if (cardId != null) {
            val next = SettingsFocusHighlightPolicy.createTarget(cardId, focusNonce)
            focusNonce = next.nonce
            focusTarget = next
        } else {
            focusTarget = null
        }
    }

    LaunchedEffect(isBoardsManagerOpen, isSymbolLibrariesOpen) {
        if (isBoardsManagerOpen || isSymbolLibrariesOpen) {
            isCompactDetailOpen = true
        }
    }

    val noticeText = boardsManagerNotice?.let { notice ->
        stringResource(
            when (notice.kind) {
                BoardsManagerEventKind.TEMPLATE_ADDED_AND_ACTIVATED -> R.string.boards_notice_template_added
                BoardsManagerEventKind.EMPTY_BOARD_CREATED -> R.string.boards_notice_empty_created
                BoardsManagerEventKind.BOARD_RENAMED -> R.string.boards_notice_renamed
                BoardsManagerEventKind.BOARD_DUPLICATED -> R.string.boards_notice_duplicated
                BoardsManagerEventKind.BOARD_DELETED -> R.string.boards_notice_deleted
                BoardsManagerEventKind.BOARD_DELETE_BLOCKED_LAST -> R.string.boards_notice_delete_blocked
                BoardsManagerEventKind.BOARD_EXPORT_SUCCESS -> R.string.boards_notice_export_ok
                BoardsManagerEventKind.ERROR_IO -> R.string.backup_feedback_error_io
            }
        )
    }

    LaunchedEffect(boardsManagerNotice?.nonce) {
        if (noticeText != null) {
            snackbarHostState.showSnackbar(noticeText)
            onConsumeBoardsManagerNotice()
        }
    }

    val routineFeedbackText = when (backupFeedback) {
        BackupFeedbackKind.ROUTINE_SAVED_SUCCESS -> stringResource(R.string.routine_feedback_saved_ok)
        BackupFeedbackKind.ROUTINE_SWITCH_SUCCESS -> stringResource(R.string.routine_feedback_switch_ok)
        else -> null
    }
    LaunchedEffect(backupFeedback) {
        if (routineFeedbackText != null) {
            snackbarHostState.showSnackbar(routineFeedbackText)
        }
    }

    val handleBackNavigation: () -> Unit = {
        when {
            selectedTab == CaregiverSettingsTab.BOARDS_DISPLAY && isBoardsManagerOpen -> {
                onCloseBoardsManager()
            }
            selectedTab == CaregiverSettingsTab.BOARDS_DISPLAY && isSymbolLibrariesOpen -> {
                onCloseSymbolLibraries()
            }
            selectedTab == CaregiverSettingsTab.APP_GUIDE && appGuideSubView != AppGuideSubView.NONE -> {
                appGuideSubView = AppGuideSubView.NONE
            }
            !currentUseTwoPane && isCompactDetailOpen -> {
                isCompactDetailOpen = false
            }
            searchQuery.isNotBlank() -> {
                searchQuery = ""
            }
            else -> onDismiss()
        }
    }

    val guardedOpenExternalUrl: (String) -> Unit = { url ->
        if (!settings.requireCaregiverLock) {
            pendingExternalUrl = url
        } else {
            onOpenExternalUrl(url)
        }
    }

    // Restore top status bar inside Caregiver Settings so Wi-Fi & battery stay visible during downloads
    ApplySystemBarsEffect(
        hideStatusBar = false,
        isDarkTheme = LocalIsDarkTheme.current
    )
    // Intercept hardware/gesture Back at every level inside the in-Activity Settings overlay (F77 / F84)
    BackHandler(
        enabled = true,
        onBack = handleBackNavigation
    )

    val isOled = LocalOledTrueBlack.current
    val canvasColor = settingsGroupedPageCanvasColor()
    val dividerColor = if (isOled) {
        SettingsOledPalette.Divider
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }
    val categorySubtitles = rememberSettingsCategorySubtitles(
        activeBoardName = activeBoardName,
        symbolPacks = symbolPacks,
        settings = settings,
        lockdownStatus = lockdownStatus
    )

    // Reactive Activity-window insets: Scaffold consumes full WindowInsets.safeDrawing on all 4 sides
    // (status bar, cutout, nav bar, and IME), so scroll panes only need base bottom breathing room
    // and layout-breakpoint height ignores transient IME shrinkage.
    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottomDp = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val extraImeHeightDp = (imeBottomDp - navBottomDp).coerceAtLeast(0.dp)
    val bottomScrollClearance = SettingsLayoutPolicy.computeBottomScrollClearanceDp(
        navBarInsetDp = 0f,
        imeInsetDp = 0f
    ).dp

    Surface(
        color = canvasColor,
        modifier = Modifier
            .fillMaxSize()
            // Register a non-consuming hit-test barrier so touches never fall through to the
            // AAC grid behind Settings without consuming Main-pass events from child scrollables.
            .pointerInput(Unit) {}
            .semantics { isTraversalGroup = true }
    ) {
        Scaffold(
            containerColor = canvasColor,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            },
            modifier = Modifier.fillMaxSize()
        ) { scaffoldInnerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(scaffoldInnerPadding)
            ) {
                val layoutMetrics = SettingsLayoutPolicy.resolve(
                    widthDp = maxWidth.value,
                    heightDp = (maxHeight + extraImeHeightDp).value
                )
                val useTwoPane = layoutMetrics.useTwoPane
                val showCategoryIconBadges = layoutMetrics.showCategoryIconBadges
                val isShortLandscapePhone = layoutMetrics.isShortLandscapePhone
                val isNarrowPhone = maxWidth < 420.dp
                val topBarActionLayout = SettingsLayoutPolicy.resolveTopBarActionLayout(maxWidth.value)
                val horizontalContentPad = layoutMetrics.horizontalPaddingDp.dp
                val verticalContentPad = layoutMetrics.verticalPaddingDp.dp
                val searchMatches = remember(searchQuery) { SettingsSearchCatalog.search(searchQuery) }
                val isSearchActive = searchQuery.isNotBlank()

                SideEffect {
                    currentUseTwoPane = useTwoPane
                }

                val inAppGuideSubView = selectedTab == CaregiverSettingsTab.APP_GUIDE && appGuideSubView != AppGuideSubView.NONE
                val inBoardsSubView = selectedTab == CaregiverSettingsTab.BOARDS_DISPLAY && isBoardsManagerOpen
                val inSymbolsSubView = selectedTab == CaregiverSettingsTab.BOARDS_DISPLAY && isSymbolLibrariesOpen

                val inAnySubView = inAppGuideSubView || inBoardsSubView || inSymbolsSubView
                val showCompactBackArrow = SettingsLayoutPolicy.shouldShowOuterTopBarBackArrow(
                    useTwoPane = useTwoPane,
                    isCompactDetailOpen = isCompactDetailOpen,
                    isInSubView = inAnySubView
                )
                val showSubViewTitleInOuterBar = SettingsLayoutPolicy.shouldShowSubViewTitleInOuterTopBar(useTwoPane)
                val headerTitle = when {
                    showSubViewTitleInOuterBar && inBoardsSubView -> stringResource(R.string.boards_nav_title)
                    showSubViewTitleInOuterBar && inSymbolsSubView -> stringResource(R.string.symbols_nav_title)
                    showSubViewTitleInOuterBar && inAppGuideSubView && appGuideSubView == AppGuideSubView.HELP_GUIDE ->
                        stringResource(R.string.settings_tab_help)
                    showSubViewTitleInOuterBar && inAppGuideSubView && appGuideSubView == AppGuideSubView.CHANGELOG ->
                        stringResource(R.string.settings_tab_changelog)
                    showSubViewTitleInOuterBar && inAppGuideSubView && appGuideSubView == AppGuideSubView.CREDITS_LICENSES ->
                        stringResource(R.string.settings_tab_credits)
                    !useTwoPane && isCompactDetailOpen ->
                        stringResource(settingsTabLabelRes(selectedTab))
                    else ->
                        stringResource(R.string.settings_title)
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    if (isShortLandscapePhone) {
                        // Slim top bar for phone landscape so maximum vertical scroll viewport remains visible
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(horizontal = 12.dp)
                        ) {
                            if (showCompactBackArrow) {
                                IconButton(onClick = handleBackNavigation) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.action_back)
                                    )
                                }
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.hermestalk_app_emblem),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                            }
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            SettingsTopBarActions(
                                layout = topBarActionLayout,
                                compactHeight = true,
                                onEnterEditMode = onEnterEditMode,
                                onDismiss = onDismiss
                            )
                        }
                    } else {
                        TopAppBar(
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = canvasColor,
                                titleContentColor = MaterialTheme.colorScheme.onBackground,
                                navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                            ),
                            navigationIcon = {
                                if (showCompactBackArrow) {
                                    IconButton(onClick = handleBackNavigation) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = stringResource(R.string.action_back)
                                        )
                                    }
                                }
                            },
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!showCompactBackArrow) {
                                        Image(
                                            painter = painterResource(id = R.drawable.hermestalk_app_emblem),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(if (isNarrowPhone) 28.dp else 32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(modifier = Modifier.width(if (isNarrowPhone) 8.dp else 10.dp))
                                    }
                                    Text(
                                        text = headerTitle,
                                        style = (if (isNarrowPhone) {
                                            MaterialTheme.typography.titleMedium
                                        } else {
                                            MaterialTheme.typography.titleLarge
                                        }).copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = if (isNarrowPhone) 2 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                SettingsTopBarActions(
                                    layout = topBarActionLayout,
                                    compactHeight = false,
                                    onEnterEditMode = onEnterEditMode,
                                    onDismiss = onDismiss,
                                    modifier = Modifier.padding(end = if (isNarrowPhone) 8.dp else 12.dp)
                                )
                            }
                        )
                    }
                    HorizontalDivider(color = dividerColor)

                    val activeTier = settings.caregiverTier
                    val onSelectExperienceTier: (CaregiverExperienceTier) -> Unit = { targetTier ->
                        onCaregiverPresetChange(targetTier.persistedValue)
                        if (!CaregiverTierPolicy.isTabVisibleInTier(selectedTab, targetTier)) {
                            onSelectTab(CaregiverSettingsTab.BOARDS_DISPLAY)
                            if (!useTwoPane) {
                                isCompactDetailOpen = false
                            }
                        }
                    }
                    val isInDetailSubView = inBoardsSubView || inSymbolsSubView || inAppGuideSubView

                    val settingsBanners: @Composable () -> Unit = {
                        if (showWhatsNewBanner) {
                            CaregiverWhatsNewBanner(onDismiss = onDismissWhatsNewBanner)
                        }
                        if (appUpdateState.status == AppUpdateUiStatus.DOWNLOADED) {
                            CaregiverRestartToUpdateBanner(onRestart = onCompleteAppUpdate)
                        } else if (
                            appUpdateState.showPassiveBanner &&
                            appUpdateState.status == AppUpdateUiStatus.UPDATE_AVAILABLE
                        ) {
                            CaregiverPassiveUpdateBanner(onUpdate = onStartUpdateDownload)
                        }
                    }

                    val onJumpToTabFromSearch: (CaregiverSettingsTab, String) -> Unit = { tab, cardId ->
                        searchQuery = ""
                        appGuideSubView = AppGuideSubView.NONE
                        onCloseBoardsManager()
                        onCloseSymbolLibraries()
                        onSelectTab(tab)
                        triggerFocusHighlight(cardId)
                        if (!useTwoPane) {
                            isCompactDetailOpen = true
                        }
                    }

                    val openAppGuideSubView: (AppGuideSubView, String?) -> Unit = { subView, cardId ->
                        searchQuery = ""
                        onCloseBoardsManager()
                        onCloseSymbolLibraries()
                        onSelectTab(CaregiverSettingsTab.APP_GUIDE)
                        appGuideSubView = subView
                        triggerFocusHighlight(cardId)
                        if (!useTwoPane) {
                            isCompactDetailOpen = true
                        }
                    }

                    val openBoardsManagerSubView: (String?) -> Unit = { cardId ->
                        searchQuery = ""
                        appGuideSubView = AppGuideSubView.NONE
                        onOpenBoardsManager()
                        triggerFocusHighlight(cardId)
                        if (!useTwoPane) {
                            isCompactDetailOpen = true
                        }
                    }

                    val openSymbolLibrariesSubView: (String?) -> Unit = { cardId ->
                        searchQuery = ""
                        appGuideSubView = AppGuideSubView.NONE
                        onOpenSymbolLibraries()
                        triggerFocusHighlight(cardId)
                        if (!useTwoPane) {
                            isCompactDetailOpen = true
                        }
                    }

                    val onUpgradeTierAndNavigate: (CaregiverExperienceTier, SettingsSearchEntry) -> Unit = { targetTier, entry ->
                        onCaregiverPresetChange(targetTier.persistedValue)
                        when (entry.id) {
                            SettingCardId.ROUTINE_SWITCHER, SettingCardId.STARTER_BOARDSET -> openBoardsManagerSubView(entry.id)
                            SettingCardId.SAVE_CUSTOM_ROUTINE -> onJumpToTabFromSearch(CaregiverSettingsTab.BOARDS_DISPLAY, entry.id)
                            SettingCardId.SYMBOL_LIBRARIES, SettingCardId.BROWSE_SYMBOLS,
                            SettingCardId.SYMBOL_PACK_ARASAAC, SettingCardId.SYMBOL_PACK_MULBERRY,
                            SettingCardId.SYMBOL_PACK_PICOM_REALISTIC, SettingCardId.SYMBOL_PACK_PICOM_CARTOON,
                            SettingCardId.SYMBOL_PACK_PICOM_CUTE -> openSymbolLibrariesSubView(entry.id)
                            SettingCardId.HANDBOOK_GUIDE -> openAppGuideSubView(AppGuideSubView.HELP_GUIDE, entry.id)
                            SettingCardId.VERSION_CHANGELOG -> openAppGuideSubView(AppGuideSubView.CHANGELOG, entry.id)
                            SettingCardId.LICENSES_CREDITS, SettingCardId.APP_UPDATES,
                            SettingCardId.CONTRIBUTORS_TEAM, SettingCardId.QUOKKA_AUDIT -> openAppGuideSubView(AppGuideSubView.CREDITS_LICENSES, entry.id)
                            else -> onJumpToTabFromSearch(entry.tab, entry.id)
                        }
                    }

                    val searchResultsView: @Composable () -> Unit = {
                        SettingsSearchResultsList(
                            matches = searchMatches,
                            settings = settings,
                            isExploreMode = isExploreMode,
                            isPrivateMode = isPrivateMode,
                            activeBoardName = activeBoardName.ifBlank { stringResource(R.string.boards_nav_title) },
                            savedRoutinesCount = savedRoutines.size,
                            activeStarterId = activeStarterId,
                            lastAppliedSymbolPackId = lastAppliedSymbolPackId,
                            supertonicPackState = supertonicPackState,
                            pocketPackState = pocketPackState,
                            pocketEnglishPackState = pocketEnglishPackState,
                            isPocketRamEligible = isPocketRamEligible,
                            pocketRuntimeFallbackActive = pocketFallbackNotice != null,
                            cacheSizeBytes = cacheSizeBytes,
                            symbolPacks = symbolPacks,
                            batchApplyProgress = batchApplyProgress,
                            lockdownStatus = lockdownStatus,
                            isBackupBusy = isBackupBusy,
                            isPdfExportBusy = isPdfExportBusy,
                            backupFeedback = backupFeedback,
                            rollbackSnapshots = rollbackSnapshots,
                            existingBoardIds = myBoards.mapTo(linkedSetOf()) { it.id },
                            myBoards = myBoards,
                            activeUserBoardId = activeUserBoardId,
                            driveSync = driveSync,
                            driveCallbacks = driveCallbacks,
                            appUpdateState = appUpdateState,
                            onJumpToTab = onJumpToTabFromSearch,
                            onUpgradeTierAndNavigate = onUpgradeTierAndNavigate,
                            onOpenHelpGuide = { cardId -> openAppGuideSubView(AppGuideSubView.HELP_GUIDE, cardId) },
                            onOpenChangelog = { cardId -> openAppGuideSubView(AppGuideSubView.CHANGELOG, cardId) },
                            onOpenCreditsLicenses = { cardId -> openAppGuideSubView(AppGuideSubView.CREDITS_LICENSES, cardId) },
                            onOpenSymbolLibraries = openSymbolLibrariesSubView,
                            onOpenFindWord = onOpenFindWord,
                            onOpenQuickAddWord = onOpenQuickAddWord,
                            onOpenBoardsManager = openBoardsManagerSubView,
                            onSaveCurrentBoardAsRoutine = onSaveCurrentBoardAsRoutine,
                            onEnterEditMode = onEnterEditMode,
                            onExploreModeChange = onExploreModeChange,
                            onSwitchStarterBoardset = onSwitchStarterBoardset,
                            onTouchActivationModeChange = onTouchActivationModeChange,
                            onTouchHoldDurationChange = onTouchHoldDurationChange,
                            onPointerHoverHighlightChange = onPointerHoverHighlightChange,
                            onHoverDwellActivationChange = onHoverDwellActivationChange,
                            onHoverDwellDurationChange = onHoverDwellDurationChange,
                            onToggleScreenPinning = onToggleScreenPinning,
                            onEnableDedicatedHome = onEnableDedicatedHome,
                            onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
                            onDisableHomeMode = onDisableHomeMode,
                            onExportBackup = onExportBackup,
                            onImportBackup = onImportBackup,
                            onRefreshRollbackSnapshots = onRefreshRollbackSnapshots,
                            onRestoreRollbackSnapshot = onRestoreRollbackSnapshot,
                            onExportPdf = onExportPdf,
                            onResetToDefaultBoard = onResetToDefaultBoard,
                            onBrowseSymbols = onBrowseSymbols,
                            onStartSymbolPackDownload = onStartSymbolPackDownload,
                            onCancelSymbolPackDownload = onCancelSymbolPackDownload,
                            onDeleteSymbolPack = onDeleteSymbolPack,
                            onPagingModeChange = onPagingModeChange,
                            onScrollSensitivityChange = onScrollSensitivityChange,
                            onLabelPositionChange = onLabelPositionChange,
                            onSpeakOnTapChange = onSpeakOnTapChange,
                            onSoftTapClickChange = onSoftTapClickChange,
                            onAutoReturnChange = onAutoReturnChange,
                            onModelingHaloChange = onModelingHaloChange,
                            onMessageStripHeightPresetChange = onMessageStripHeightPresetChange,
                            onBigFolderBackTileChange = onBigFolderBackTileChange,
                            onShowFolderHeaderBackPillWithBigTileChange = onShowFolderHeaderBackPillWithBigTileChange,
                            onShowStripShareButtonChange = onShowStripShareButtonChange,
                            onDeviceAlertsEnabledChange = onDeviceAlertsEnabledChange,
                            onKeyguardFixedGeometryChange = onKeyguardFixedGeometryChange,
                            onSentenceHistoryEnabledChange = onSentenceHistoryEnabledChange,
                            onPrivateModeChange = onPrivateModeChange,
                            onThemeModeChange = onThemeModeChange,
                            onOledTrueBlackChange = onOledTrueBlackChange,
                            onApplyScreenFeel = onApplyScreenFeel,
                            onFitzgeraldColorModeChange = onFitzgeraldColorModeChange,
                            onCaregiverPresetChange = onCaregiverPresetChange,
                            onFullScreenChange = onFullScreenChange,
                            onKeyboardLayoutChange = onKeyboardLayoutChange,
                            onKeyboardModeChange = onKeyboardModeChange,
                            onKeyboardSpeakOnSpaceChange = onKeyboardSpeakOnSpaceChange,
                            onKeyboardUppercaseKeycapsChange = onKeyboardUppercaseKeycapsChange,
                            onRequireCaregiverLockChange = onRequireCaregiverLockChange,
                            onCaregiverAutoRelockMinutesChange = onCaregiverAutoRelockMinutesChange,
                            onRunSetupWizard = onRunSetupWizard,
                            onFolderNavSoundChange = onFolderNavSoundChange,
                            onSelectSpeechEngine = onSelectSpeechEngine,
                            onClearAudioCache = onClearAudioCache,
                            onSpeechRateChange = onSpeechRateChange,
                            onSpeechPitchChange = onSpeechPitchChange,
                            onResetSpeechTuning = onResetSpeechTuning,
                            onDualChannelAudioPreviewChange = onDualChannelAudioPreviewChange,
                            onSmartGreekGrammarChange = onSmartGreekGrammarChange,
                            onLongPressWordFormsChange = onLongPressWordFormsChange,
                            onCheckForUpdates = onCheckForUpdates,
                            onStartUpdateDownload = onStartUpdateDownload,
                            onCompleteAppUpdate = onCompleteAppUpdate,
                            onOpenExternalUrl = guardedOpenExternalUrl
                        )
                    }

                    val categoryDetailPane: @Composable (Modifier, Boolean) -> Unit = { paneModifier, showCategoryHeader ->
                        if (selectedTab == CaregiverSettingsTab.APP_GUIDE && appGuideSubView == AppGuideSubView.CHANGELOG) {
                            // Dedicated bounded-height Changelog viewport with pinned header,
                            // LazyColumn scroll body, and pinned Close button (T65).
                            ChangelogTab(
                                horizontalPadding = horizontalContentPad,
                                verticalPadding = verticalContentPad,
                                bottomInsetPadding = 0.dp,
                                headerContent = {
                                    if (showCategoryHeader) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            TextButton(onClick = { appGuideSubView = AppGuideSubView.NONE }) {
                                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(stringResource(R.string.settings_cat_app_guide))
                                            }
                                            Text(
                                                text = stringResource(R.string.settings_tab_changelog),
                                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onBackground,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    settingsBanners()
                                },
                                onClose = { appGuideSubView = AppGuideSubView.NONE },
                                modifier = paneModifier
                            )
                        } else {
                            val detailBottomPadding = verticalContentPad + bottomScrollClearance
                            key(selectedTab, appGuideSubView, isBoardsManagerOpen, isSymbolLibrariesOpen) {
                                val detailScrollState = rememberScrollState()
                                val detailViewportTopRef = remember { FloatArray(1) { Float.NaN } }
                                val focusController = remember(
                                    focusTarget,
                                    effectiveReducedMotion,
                                    detailScrollState
                                ) {
                                    SettingsFocusController(
                                        target = focusTarget,
                                        isReducedMotion = effectiveReducedMotion,
                                        scrollState = detailScrollState,
                                        viewportTopInRootProvider = { detailViewportTopRef[0] },
                                        onHighlightCompleted = { completedNonce ->
                                            focusTarget = SettingsFocusHighlightPolicy.clearIfMatches(
                                                current = focusTarget,
                                                completedNonce = completedNonce
                                            )
                                        }
                                    )
                                }
                                CompositionLocalProvider(LocalSettingsFocusController provides focusController) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = paneModifier
                                        .onGloballyPositioned { coords ->
                                            detailViewportTopRef[0] = coords.boundsInRoot().top
                                        }
                                        .verticalScroll(detailScrollState)
                                        .padding(
                                            start = horizontalContentPad,
                                            end = horizontalContentPad,
                                            top = verticalContentPad,
                                            bottom = detailBottomPadding
                                        )
                                ) {
                                    if (showCategoryHeader) {
                                        if (selectedTab == CaregiverSettingsTab.BOARDS_DISPLAY && isBoardsManagerOpen) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextButton(onClick = onCloseBoardsManager) {
                                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(stringResource(R.string.settings_cat_boards_display))
                                                }
                                                Text(
                                                    text = stringResource(R.string.boards_nav_title),
                                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        } else if (selectedTab == CaregiverSettingsTab.BOARDS_DISPLAY && isSymbolLibrariesOpen) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextButton(onClick = onCloseSymbolLibraries) {
                                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(stringResource(R.string.settings_cat_boards_display))
                                                }
                                                Text(
                                                    text = stringResource(R.string.symbols_nav_title),
                                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        } else if (selectedTab == CaregiverSettingsTab.APP_GUIDE && appGuideSubView != AppGuideSubView.NONE) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                TextButton(onClick = { appGuideSubView = AppGuideSubView.NONE }) {
                                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(stringResource(R.string.settings_cat_app_guide))
                                                }
                                                Text(
                                                    text = stringResource(
                                                        when (appGuideSubView) {
                                                            AppGuideSubView.HELP_GUIDE -> R.string.settings_tab_help
                                                            AppGuideSubView.CREDITS_LICENSES -> R.string.settings_tab_credits
                                                            else -> R.string.settings_tab_changelog
                                                        }
                                                    ),
                                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = stringResource(settingsTabLabelRes(selectedTab)),
                                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                        }
                                    }
                                    settingsBanners()
                                    if (CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                                            activeTier = activeTier,
                                            isInSubView = isInDetailSubView,
                                            useTwoPane = useTwoPane
                                        )
                                    ) {
                                        CaregiverTierSlimFilterPill(
                                            activeTier = activeTier,
                                            onShowAll = { onSelectExperienceTier(CaregiverExperienceTier.EXPERIENCED) },
                                            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                                        )
                                    }
                                    when (selectedTab) {
                                        CaregiverSettingsTab.BOARDS_DISPLAY -> when {
                                            isBoardsManagerOpen -> BoardsManagerScreen(
                                                myBoards = myBoards,
                                                activeBoardId = activeUserBoardId,
                                                savedRoutines = savedRoutines,
                                                isBusy = isBackupBusy,
                                                onActivateBoard = onActivateUserBoard,
                                                onCreateEmptyBoard = onCreateEmptyBoard,
                                                onRenameBoard = onRenameUserBoard,
                                                onDuplicateBoard = onDuplicateUserBoard,
                                                onExportBoard = onExportUserBoard,
                                                onDeleteBoard = onDeleteUserBoard,
                                                onOpenDriveVersions = driveCallbacks.onOpenBoardVersions,
                                                onAddFromTemplate = onAddBoardFromTemplate,
                                                onSaveCurrentAsRoutine = onSaveCurrentBoardAsRoutine,
                                                onSwitchSavedRoutine = onSwitchSavedRoutine,
                                                onDeleteSavedRoutine = onDeleteSavedRoutine
                                            )
                                            isSymbolLibrariesOpen -> SymbolLibrariesScreen(
                                                symbolPacks = symbolPacks,
                                                batchApplyProgress = batchApplyProgress,
                                                batchApplySummary = batchApplySummary,
                                                onBrowseSymbols = onBrowseSymbols,
                                                onStartDownload = onStartSymbolPackDownload,
                                                onCancelDownload = onCancelSymbolPackDownload,
                                                onDeletePack = onDeleteSymbolPack,
                                                onApplyPackToBoard = onApplySymbolPackToBoard,
                                                onUndoBatchApply = onUndoBatchSymbolApply,
                                                onDismissBatchSummary = onDismissBatchApplySummary,
                                                onOpenCreditsLicenses = { openAppGuideSubView(AppGuideSubView.CREDITS_LICENSES, null) }
                                            )
                                            else -> BoardsVocabularyTab(
                                                settings = settings,
                                                activeBoardName = activeBoardName.ifBlank { stringResource(R.string.boards_nav_title) },
                                                symbolPacks = symbolPacks,
                                                savedRoutinesCount = savedRoutines.size,
                                                isBackupBusy = isBackupBusy,
                                                onOpenBoardsManager = { openBoardsManagerSubView(null) },
                                                onOpenSymbolLibraries = { openSymbolLibrariesSubView(null) },
                                                onSaveCurrentBoardAsRoutine = onSaveCurrentBoardAsRoutine,
                                                onKeyguardFixedGeometryChange = onKeyguardFixedGeometryChange,
                                                onLabelPositionChange = onLabelPositionChange,
                                                onPagingModeChange = onPagingModeChange,
                                                onScrollSensitivityChange = onScrollSensitivityChange,
                                                onAutoReturnChange = onAutoReturnChange,
                                                onModelingHaloChange = onModelingHaloChange,
                                                onMessageStripHeightPresetChange = onMessageStripHeightPresetChange,
                                                onBigFolderBackTileChange = onBigFolderBackTileChange,
                                                onShowFolderHeaderBackPillWithBigTileChange = onShowFolderHeaderBackPillWithBigTileChange,
                                                onShowStripShareButtonChange = onShowStripShareButtonChange,
                                                onThemeModeChange = onThemeModeChange,
                                                onOledTrueBlackChange = onOledTrueBlackChange,
                                                onApplyScreenFeel = onApplyScreenFeel,
                                                onFitzgeraldColorModeChange = onFitzgeraldColorModeChange,
                                                onKeyboardLayoutChange = onKeyboardLayoutChange,
                                                onKeyboardModeChange = onKeyboardModeChange,
                                                onKeyboardSpeakOnSpaceChange = onKeyboardSpeakOnSpaceChange,
                                                onKeyboardUppercaseKeycapsChange = onKeyboardUppercaseKeycapsChange
                                            )
                                        }

                                        CaregiverSettingsTab.VOICE_AUDIO -> VoicesSpeechTab(
                                            caregiverPreset = settings.caregiverPreset,
                                            activeEngineId = settings.speechEngineId,
                                            neuralSpeakerId = settings.neuralSpeakerId,
                                            pocketVoiceId = settings.pocketVoiceId,
                                            pocketEnglishVoiceId = settings.pocketEnglishVoiceId,
                                            voiceStatus = voiceStatus,
                                            availableVoices = availableVoices,
                                            selectedVoiceName = selectedVoiceName,
                                            availableEnglishVoices = availableEnglishVoices,
                                            selectedEnglishVoiceName = selectedEnglishVoiceName,
                                            supertonicPackState = supertonicPackState,
                                            pocketPackState = pocketPackState,
                                            pocketEnglishPackState = pocketEnglishPackState,
                                            isPocketRamEligible = isPocketRamEligible,
                                            pocketFallbackNotice = pocketFallbackNotice,
                                            prewarmProgress = prewarmProgress,
                                            cacheSizeBytes = cacheSizeBytes,
                                            lastLatency = lastLatency,
                                            speechRate = settings.speechRate,
                                            speechPitch = settings.speechPitch,
                                            dualChannelAudioPreviewEnabled = settings.dualChannelAudioPreviewEnabled,
                                            smartGreekGrammarEnabled = settings.smartGreekGrammarEnabled,
                                            longPressWordFormsEnabled = settings.longPressWordFormsEnabled,
                                            touchActivationMode = settings.touchActivationMode,
                                            folderNavSoundEnabled = settings.folderNavSoundEnabled,
                                            deviceAlertsEnabled = settings.deviceAlertsEnabled,
                                            onSelectVoice = onSelectVoice,
                                            onSelectEnglishVoice = onSelectEnglishVoice,
                                            onSelectSpeechEngine = onSelectSpeechEngine,
                                            onSelectNeuralSpeaker = onSelectNeuralSpeaker,
                                            onSelectPocketVoice = onSelectPocketVoice,
                                            onSelectPocketEnglishVoice = onSelectPocketEnglishVoice,
                                            onStartVoicePackDownload = onStartVoicePackDownload,
                                            onCancelVoicePackDownload = onCancelVoicePackDownload,
                                            onDeleteVoicePack = onDeleteVoicePack,
                                            onDismissPocketFallbackNotice = onDismissPocketFallbackNotice,
                                            onClearAudioCache = onClearAudioCache,
                                            onSpeechRateChange = onSpeechRateChange,
                                            onSpeechPitchChange = onSpeechPitchChange,
                                            onResetSpeechTuning = onResetSpeechTuning,
                                            onDualChannelAudioPreviewChange = onDualChannelAudioPreviewChange,
                                            onSmartGreekGrammarChange = onSmartGreekGrammarChange,
                                            onLongPressWordFormsChange = onLongPressWordFormsChange,
                                            onFolderNavSoundChange = onFolderNavSoundChange,
                                            onDeviceAlertsEnabledChange = onDeviceAlertsEnabledChange,
                                            onEnterEditMode = onEnterEditMode,
                                            onTestGreekVoice = onTestGreekVoice,
                                            onTestEnglishVoice = onTestEnglishVoice
                                        )

                                        CaregiverSettingsTab.TOUCH_ACCESS -> TouchAccessTab(
                                            settings = settings,
                                            onTouchActivationModeChange = onTouchActivationModeChange,
                                            onTouchHoldDurationChange = onTouchHoldDurationChange,
                                            onSpeakOnTapChange = onSpeakOnTapChange,
                                            onSoftTapClickChange = onSoftTapClickChange,
                                            onPointerHoverHighlightChange = onPointerHoverHighlightChange,
                                            onHoverDwellActivationChange = onHoverDwellActivationChange,
                                            onHoverDwellDurationChange = onHoverDwellDurationChange
                                        )

                                        CaregiverSettingsTab.LOCK_KIOSK -> LockSecurityTab(
                                            settings = settings,
                                            lockdownStatus = lockdownStatus,
                                            onRequireCaregiverLockChange = onRequireCaregiverLockChange,
                                            onCaregiverAutoRelockMinutesChange = onCaregiverAutoRelockMinutesChange,
                                            onToggleScreenPinning = onToggleScreenPinning,
                                            onEnableDedicatedHome = onEnableDedicatedHome,
                                            onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
                                            onDisableHomeMode = onDisableHomeMode,
                                            onFullScreenChange = onFullScreenChange
                                        )

                                        CaregiverSettingsTab.BACKUP_PRINT -> BackupsExportTab(
                                            settings = settings,
                                            isPrivateMode = isPrivateMode,
                                            isBackupBusy = isBackupBusy,
                                            isPdfExportBusy = isPdfExportBusy,
                                            backupFeedback = backupFeedback,
                                            rollbackSnapshots = rollbackSnapshots,
                                            existingBoardIds = myBoards.mapTo(linkedSetOf()) { it.id },
                                            myBoards = myBoards,
                                            activeUserBoardId = activeUserBoardId,
                                            driveSync = driveSync,
                                            driveCallbacks = driveCallbacks,
                                            onExportBackup = onExportBackup,
                                            onImportBackup = onImportBackup,
                                            onRefreshRollbackSnapshots = onRefreshRollbackSnapshots,
                                            onRestoreRollbackSnapshot = onRestoreRollbackSnapshot,
                                            onExportPdf = onExportPdf,
                                            onResetToDefaultBoard = onResetToDefaultBoard,
                                            onSentenceHistoryEnabledChange = onSentenceHistoryEnabledChange,
                                            onPrivateModeChange = onPrivateModeChange,
                                            onOpenExternalUrl = guardedOpenExternalUrl
                                        )

                                        CaregiverSettingsTab.APP_GUIDE -> when (appGuideSubView) {
                                            AppGuideSubView.HELP_GUIDE -> HelpGuideTab(
                                                onRunSetupWizard = onRunSetupWizard
                                            )
                                            AppGuideSubView.CHANGELOG -> Unit
                                            AppGuideSubView.CREDITS_LICENSES -> CreditsLicensesTab(
                                                appUpdateState = appUpdateState,
                                                onCheckForUpdates = onCheckForUpdates,
                                                onStartUpdateDownload = onStartUpdateDownload,
                                                onCompleteAppUpdate = onCompleteAppUpdate,
                                                onOpenExternalUrl = guardedOpenExternalUrl
                                            )
                                            AppGuideSubView.NONE -> GeneralSettingsTab(
                                                settings = settings,
                                                onCaregiverPresetChange = onCaregiverPresetChange,
                                                onRunSetupWizard = onRunSetupWizard,
                                                onOpenHelpGuide = { appGuideSubView = AppGuideSubView.HELP_GUIDE },
                                                onOpenChangelog = { appGuideSubView = AppGuideSubView.CHANGELOG },
                                                onOpenCreditsLicenses = { appGuideSubView = AppGuideSubView.CREDITS_LICENSES }
                                            )
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }

                    if (useTwoPane) {
                        // Tablet / Expanded (>= 600dp): Quick Actions + Search + 6 Categories on left, Detail Pane on right
                        val leftPaneColor = if (isOled) {
                            SettingsOledPalette.Container
                        } else {
                            canvasColor
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            Surface(
                                color = leftPaneColor,
                                modifier = Modifier
                                    .weight(layoutMetrics.leftPaneFraction)
                                    .fillMaxHeight()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(
                                            start = 12.dp,
                                            end = 12.dp,
                                            top = 8.dp,
                                            bottom = bottomScrollClearance
                                        )
                                ) {
                                    SettingsQuickActionsCard(
                                        activeTier = activeTier,
                                        isExploreMode = isExploreMode,
                                        compactForLeftRail = true,
                                        onOpenBoardSwitcher = onOpenRoutineSwitcher,
                                        onOpenQuickAddWord = onOpenQuickAddWord,
                                        onOpenFindWord = onOpenFindWord,
                                        onExploreModeChange = onExploreModeChange
                                    )
                                    SettingsPillSearchBar(
                                        query = searchQuery,
                                        onQueryChange = { searchQuery = it }
                                    )
                                    CaregiverTierSwitcherBar(
                                        activeTier = activeTier,
                                        isShortLandscapePhone = isShortLandscapePhone,
                                        compactForLeftRail = true,
                                        onSelectTier = onSelectExperienceTier
                                    )
                                    TwoPaneCategoryList(
                                        selectedTab = selectedTab,
                                        activeTier = activeTier,
                                        isSearchActive = isSearchActive,
                                        showIconBadges = showCategoryIconBadges,
                                        subtitles = categorySubtitles,
                                        hasDriveUpdatesAvailable = driveSync.hasDriveUpdatesAvailable,
                                        onSelectTab = { tab ->
                                            searchQuery = ""
                                            appGuideSubView = AppGuideSubView.NONE
                                            onCloseBoardsManager()
                                            onCloseSymbolLibraries()
                                            onSelectTab(tab)
                                        }
                                    )
                                }
                            }

                            VerticalDivider(color = dividerColor)

                            if (isSearchActive) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .weight(1f - layoutMetrics.leftPaneFraction)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState())
                                        .padding(
                                            start = horizontalContentPad,
                                            end = horizontalContentPad,
                                            top = verticalContentPad,
                                            bottom = verticalContentPad + bottomScrollClearance
                                        )
                                ) {
                                    searchResultsView()
                                }
                            } else {
                                categoryDetailPane(
                                    Modifier
                                        .weight(1f - layoutMetrics.leftPaneFraction)
                                        .fillMaxHeight(),
                                    true
                                )
                            }
                        }
                    } else if (!isCompactDetailOpen) {
                        // Phone / Compact (< 600dp) Root View: Quick Actions -> Search -> 6 Category Rows
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    start = horizontalContentPad,
                                    end = horizontalContentPad,
                                    top = if (isShortLandscapePhone) 8.dp else 12.dp,
                                    bottom = verticalContentPad + bottomScrollClearance
                                )
                        ) {
                            settingsBanners()
                            SettingsQuickActionsCard(
                                activeTier = activeTier,
                                isExploreMode = isExploreMode,
                                onOpenBoardSwitcher = onOpenRoutineSwitcher,
                                onOpenQuickAddWord = onOpenQuickAddWord,
                                onOpenFindWord = onOpenFindWord,
                                onExploreModeChange = onExploreModeChange
                            )
                            SettingsPillSearchBar(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it }
                            )
                            if (isSearchActive) {
                                searchResultsView()
                            } else {
                                if (CaregiverTierPolicy.shouldShowTierSwitcherInCompactRootOptionsHeader(
                                        useTwoPane = useTwoPane,
                                        isCompactDetailOpen = isCompactDetailOpen,
                                        isSearchActive = isSearchActive
                                    )
                                ) {
                                    CaregiverTierSwitcherBar(
                                        activeTier = activeTier,
                                        isShortLandscapePhone = isShortLandscapePhone,
                                        onSelectTier = onSelectExperienceTier
                                    )
                                }
                                CompactCategoryDrillDownList(
                                    activeTier = activeTier,
                                    showIconBadges = showCategoryIconBadges,
                                    subtitles = categorySubtitles,
                                    hasDriveUpdatesAvailable = driveSync.hasDriveUpdatesAvailable,
                                    onSelectTab = { tab ->
                                        appGuideSubView = AppGuideSubView.NONE
                                        onCloseBoardsManager()
                                        onCloseSymbolLibraries()
                                        onSelectTab(tab)
                                        isCompactDetailOpen = true
                                    }
                                )
                            }
                        }
                    } else {
                        // Phone / Compact (< 600dp) Detail View: Top Back arrow returns to category list (F77)
                        categoryDetailPane(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            false
                        )
                    }
                }
            }
        }
    }

    overlayContent()

    driveSync.versionHistory?.let { historyState ->
        DriveVersionsDialog(
            state = historyState,
            onRetry = driveCallbacks.onRetryLoadVersions,
            onRestoreRevision = driveCallbacks.onRestoreDriveRevision,
            onDismiss = driveCallbacks.onDismissVersions
        )
    }

    val gatedUrl = pendingExternalUrl
    if (gatedUrl != null) {
        AlertDialog(
            onDismissRequest = { pendingExternalUrl = null },
            title = { Text(stringResource(R.string.external_link_gate_title)) },
            text = { Text(stringResource(R.string.external_link_gate_body, gatedUrl)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingExternalUrl = null
                        onOpenExternalUrl(gatedUrl)
                    }
                ) {
                    Text(stringResource(R.string.external_link_gate_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalUrl = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsTopBarActions(
    layout: SettingsTopBarActionLayout,
    compactHeight: Boolean,
    onEnterEditMode: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val buttonHeightModifier = if (compactHeight) Modifier.height(34.dp) else Modifier.height(40.dp)
    val iconSize = if (compactHeight) 16.dp else 18.dp
    val primaryElevation = ButtonDefaults.buttonElevation(
        defaultElevation = 2.dp,
        pressedElevation = 1.dp
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        when (layout) {
            SettingsTopBarActionLayout.FULL_LABELS -> {
                Button(
                    onClick = onEnterEditMode,
                    elevation = primaryElevation,
                    contentPadding = PaddingValues(
                        horizontal = if (compactHeight) 12.dp else 16.dp,
                        vertical = 0.dp
                    ),
                    modifier = buttonHeightModifier
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.quick_action_edit_board),
                        style = if (compactHeight) {
                            MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        } else {
                            MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        },
                        maxLines = 1
                    )
                }
                SettingsSecondaryButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(
                        horizontal = if (compactHeight) 12.dp else 14.dp,
                        vertical = 0.dp
                    ),
                    modifier = buttonHeightModifier
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.action_close),
                        style = if (compactHeight) {
                            MaterialTheme.typography.labelMedium
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                        maxLines = 1
                    )
                }
            }

            SettingsTopBarActionLayout.COMPACT_EDIT_LABEL -> {
                Button(
                    onClick = onEnterEditMode,
                    elevation = primaryElevation,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = buttonHeightModifier
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(iconSize)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.quick_action_edit_board_short),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
                SettingsSecondaryButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = buttonHeightModifier
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.size(iconSize)
                    )
                }
            }

            SettingsTopBarActionLayout.ICONS_ONLY -> {
                Button(
                    onClick = onEnterEditMode,
                    elevation = primaryElevation,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = buttonHeightModifier
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.quick_action_edit_board),
                        modifier = Modifier.size(iconSize)
                    )
                }
                SettingsSecondaryButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = buttonHeightModifier
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }
    }
}

@Composable
private fun CaregiverWhatsNewBanner(onDismiss: () -> Unit) {
    val latest = AppChangelog.entries.firstOrNull() ?: return
    var expanded by rememberSaveable { mutableStateOf(SettingsLayoutPolicy.DEFAULT_WHATS_NEW_BANNER_EXPANDED) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.whats_new_banner_title, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(if (expanded) R.string.whats_new_collapse else R.string.whats_new_expand),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.whats_new_dismiss),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    Text(
                        text = stringResource(latest.summaryRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CaregiverPassiveUpdateBanner(onUpdate: () -> Unit) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.update_passive_banner_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.update_passive_banner_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Button(
                onClick = onUpdate,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.compactActionButtonWidth()
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.update_download_button))
            }
        }
    }
}

@Composable
private fun CaregiverRestartToUpdateBanner(onRestart: () -> Unit) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.update_status_downloaded),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = onRestart,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.compactActionButtonWidth()
            ) {
                Text(stringResource(R.string.update_restart_button))
            }
        }
    }
}
