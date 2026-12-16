package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.hermestalk.aac.R
import org.hermestalk.aac.board.BoardDragRegion
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.GridCellCoord
import org.hermestalk.aac.board.GridGeometryPolicy
import org.hermestalk.aac.board.GuidedPathwayState
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileDragReorderMode
import org.hermestalk.aac.board.WordSearchResult
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.hermestalk.aac.data.repository.HistoryPhraseEntry
import org.hermestalk.aac.data.repository.SpokenToken
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.keyboard.KeyboardLayoutMetrics
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.components.CaregiverHoldLockOverlayButton
import org.hermestalk.aac.ui.components.DeviceStatusAlertPills
import org.hermestalk.aac.ui.components.FlippedBannerOverlay
import org.hermestalk.aac.ui.components.FringeGridPane
import org.hermestalk.aac.ui.components.GreekKeyboardPane
import org.hermestalk.aac.ui.components.HistoryFavoritesSheet
import org.hermestalk.aac.ui.components.HoverDwellConfig
import org.hermestalk.aac.ui.components.MessageStrip
import org.hermestalk.aac.ui.components.PageScrollRequest
import org.hermestalk.aac.ui.components.PinnedCorePane
import org.hermestalk.aac.ui.components.ProvideEditModeDragController
import org.hermestalk.aac.ui.components.ProvideGridTouchCoordinator
import org.hermestalk.aac.ui.components.ProvideHoverDwellHost
import org.hermestalk.aac.ui.components.ShareMessageSheet
import org.hermestalk.aac.ui.components.TouchActivationConfig
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.components.rememberDeviceAlertStatus
import org.hermestalk.aac.ui.screen.settings.CaregiverSettingsScreen
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverLockState
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.CommunicatorUiState
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.LockdownStatus
import org.hermestalk.aac.ui.state.MessageStripHoldPolicy
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.state.StripItem
import org.hermestalk.aac.ui.state.TopBarLockUiState
import org.hermestalk.aac.ui.state.rememberSystemReducedMotion
import org.hermestalk.aac.ui.theme.ThemeMode

@Composable
fun CommunicatorScreen(
    uiState: CommunicatorUiState,
    lockdownStatus: LockdownStatus,
    onTileTapped: (ObfButton, ObfBoard, Boolean) -> Unit,
    onNavigateBack: () -> Unit,
    onBoardPageChanged: (String, Int) -> Unit,
    onSpeakStrip: () -> Unit,
    onStopSpeaking: () -> Unit,
    onBackspace: () -> Unit,
    onClearStrip: () -> Unit,
    onUndoClear: () -> Unit,
    onToggleSelectStripToken: (Int) -> Unit = {},
    onRemoveStripTokenAt: (Int) -> Unit = {},
    onClearStripTokenSelection: () -> Unit = {},
    onToggleFlipBanner: () -> Unit,
    onDismissFlipBanner: () -> Unit,
    onPlayAttentionChime: () -> Unit,
    onOpenHistorySheet: () -> Unit,
    onCloseHistorySheet: () -> Unit,
    onSpeakHistoryEntry: (HistoryPhraseEntry) -> Unit,
    onToggleFavoritePhrase: (phraseText: String, tokens: List<SpokenToken>) -> Unit,
    onClearSentenceHistory: () -> Unit,
    onShareHistoryPlainText: (includeRecent: Boolean) -> Unit,
    onCopyHistoryPhrase: (String) -> Unit = {},
    onOpenCaregiverSheet: () -> Unit,
    onUnlockCaregiverAndOpenSettings: () -> Unit = onOpenCaregiverSheet,
    onRelockCaregiverSession: () -> Unit = {},
    onRequireCaregiverLockChange: (Boolean) -> Unit = {},
    onCaregiverAutoRelockMinutesChange: (Int) -> Unit = {},
    onSelectCaregiverTab: (CaregiverSettingsTab) -> Unit,
    onCloseCaregiverSheet: () -> Unit,
    onEnterEditMode: () -> Unit,
    onExitEditMode: () -> Unit,
    onExploreModeChange: (Boolean) -> Unit,
    onSwitchStarterBoardset: (starterId: String, autoApplyPackId: String?) -> Unit,
    onEmptySlotTapped: (boardId: String, row: Int, col: Int) -> Unit,
    onOpenFolderFromEditSheet: () -> Unit,
    onSaveEditingTileDetails: (displayLabel: String, spokenTextOverride: String?, styleId: String?, launchPackageName: String?, customColorHex: String?, stayInFolder: Boolean?, tileActionType: TileActionType?, actionPayload: String?, countdownSeconds: Int?) -> Unit,
    onEditReorderModeChange: (TileDragReorderMode) -> Unit = {},
    onReorderTile: (boardId: String, region: BoardDragRegion, from: GridCellCoord, to: GridCellCoord) -> Unit = { _, _, _, _ -> },
    onUndoEditReorder: () -> Unit = {},
    onResetTileCountdown: (boardId: String, buttonId: String) -> Unit = { _, _ -> },
    onPreviewSoundEffect: (ExpressiveSoundEffect) -> Unit = {},
    onPreviewSystemMacro: (SystemMacroType) -> Unit = {},
    isRecordingTileAudio: Boolean,
    micPermissionDenied: Boolean,
    onStartTileVoiceRecording: () -> Unit,
    onStopTileVoiceRecording: () -> Unit,
    onPlayTileVoicePreview: () -> Unit,
    onDeleteTileVoiceRecording: () -> Unit,
    onDeleteEditingTile: () -> Unit,
    onOpenPicturePickerForEditingTile: () -> Unit,
    onTileEditLabelChangedForSymbols: (String) -> Unit = {},
    onTileEditQuickSelectInlineSymbol: (SymbolSearchHit) -> Unit = {},
    onTakePhotoForEditingTile: () -> Unit,
    onPickGalleryPhotoForEditingTile: () -> Unit,
    onToggleEditingTileVisibility: () -> Unit,
    onDismissTileEditSheet: () -> Unit,
    onPickPictureForAddDialog: (initialQuery: String) -> Unit,
    onTakePhotoForAddDialog: () -> Unit,
    onPickGalleryPhotoForAddDialog: () -> Unit,
    onClearPictureForAddDialog: () -> Unit,
    onCreateTileAtOpenSlot: (displayLabel: String, spokenTextOverride: String?, styleId: String?, isFolder: Boolean, openCreatedFolder: Boolean, launchPackageName: String?, customColorHex: String?) -> Unit,
    onDismissAddTileDialog: () -> Unit,
    onToggleScreenPinning: () -> Unit,
    onEnableDedicatedHome: () -> Unit,
    onSwitchDefaultHomeApp: () -> Unit,
    onDisableHomeMode: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    isPdfExportBusy: Boolean,
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    onConfirmImportBackup: () -> Unit,
    onDismissImportPreview: () -> Unit,
    onResetToDefaultBoard: () -> Unit,
    onApplySymbolPackToBoard: (BatchApplyOptions) -> Unit,
    onUndoBatchSymbolApply: () -> Unit,
    onDismissBatchApplySummary: () -> Unit,
    onBrowseSymbols: () -> Unit,
    onSymbolSearchQueryChange: (String) -> Unit,
    onSymbolPackFilterChange: (String?) -> Unit,
    onAssignSymbolToTile: (SymbolSearchHit) -> Unit,
    onResetTileSymbol: () -> Unit,
    onJumpToSymbolPacks: () -> Unit,
    onDismissSymbolPicker: () -> Unit,
    onStartSymbolPackDownload: (String) -> Unit,
    onCancelSymbolPackDownload: (String) -> Unit,
    onDeleteSymbolPack: (String) -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onLabelPositionChange: (LabelPosition) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onAutoReturnChange: (Boolean) -> Unit,
    onModelingHaloChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit,
    onCaregiverPresetChange: (String) -> Unit = {},
    onFullScreenChange: (Boolean) -> Unit,
    onKeyboardLayoutChange: (GreekKeyboardLayout) -> Unit,
    onKeyboardModeChange: (GreekKeyboardMode) -> Unit,
    onKeyboardSpeakOnSpaceChange: (Boolean) -> Unit,
    onKeyboardUppercaseKeycapsChange: (Boolean) -> Unit,
    onToggleKeyboard: () -> Unit,
    onKeyboardKeyPressed: (KeyboardKey) -> Unit,
    onKeyboardSpacePressed: () -> Unit,
    onAutocompleteSuggestionTapped: (String) -> Unit,
    onQuickPhraseTapped: (String) -> Unit,
    onReplayLearningLetter: () -> Unit,
    onToggleKeyboardLayout: () -> Unit,
    onToggleKeyboardMode: () -> Unit,
    onToggleKeyboardLanguage: () -> Unit = {},
    onAssignSharedPhotoToExistingTile: (boardId: String, buttonId: String, relativePhotoPath: String) -> Unit,
    onCreateTileFromSharedPhoto: (boardId: String, displayLabel: String, styleId: String?, relativePhotoPath: String) -> Unit,
    onDismissSharedPhotoDialog: () -> Unit,
    onRunSetupWizard: () -> Unit,
    onSelectOnboardingStarterLevel: (String) -> Unit,
    onTestOnboardingVoice: (isEnglish: Boolean) -> Unit,
    onRestoreBackupFromOnboarding: () -> Unit = {},
    onOnboardingPersonalWordChanged: (slotIndex: Int, word: String) -> Unit = { _, _ -> },
    onOnboardingPersonalPickPhoto: (slotIndex: Int) -> Unit = {},
    onOnboardingPersonalClearPhoto: (slotIndex: Int) -> Unit = {},
    onCompleteOnboarding: () -> Unit,
    onSkipOnboarding: () -> Unit,
    onFolderNavSoundChange: (Boolean) -> Unit,
    onSelectGreekVoice: (String) -> Unit,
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
    onTestGreekVoice: () -> Unit,
    onTestEnglishVoice: () -> Unit = {},
    onDismissWhatsNewBanner: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onStartUpdateDownload: () -> Unit = {},
    onCompleteAppUpdate: () -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {},
    onOpenFindWord: () -> Unit = {},
    onDismissFindWord: () -> Unit = {},
    onOpenRoutineSwitcher: () -> Unit = {},
    onDismissRoutineSwitcher: () -> Unit = {},
    onOpenBoardsManagerFromSwitcher: () -> Unit = {},
    onOpenBoardsManagerInSettings: () -> Unit = {},
    onCloseBoardsManagerInSettings: () -> Unit = {},
    onOpenSymbolLibrariesInSettings: () -> Unit = {},
    onCloseSymbolLibrariesInSettings: () -> Unit = {},
    onDismissFirstRunLockTip: () -> Unit = {},
    onActivateUserBoard: (boardId: String) -> Unit = {},
    onAddBoardFromTemplate: (templateId: String, localizedTitle: String) -> Unit = { _, _ -> },
    onCreateEmptyBoard: (name: String, rows: Int, columns: Int, language: String) -> Unit = { _, _, _, _ -> },
    onRenameUserBoard: (boardId: String, newName: String) -> Unit = { _, _ -> },
    onDuplicateUserBoard: (boardId: String) -> Unit = {},
    onExportUserBoard: (UserBoardRecord) -> Unit = {},
    onDeleteUserBoard: (boardId: String) -> Unit = {},
    onConsumeBoardsManagerNotice: () -> Unit = {},
    onUnlockAndEnterEditMode: () -> Unit = {},
    onSwitchBuiltInRoutine: (starterId: String) -> Unit = {},
    onSwitchSavedRoutine: (routineId: String) -> Unit = {},
    onSaveCurrentBoardAsRoutine: (name: String) -> Unit = {},
    onDeleteSavedRoutine: (routineId: String) -> Unit = {},
    onStartGuidedPathway: (WordSearchResult) -> Unit = {},
    onDismissGuidedPathway: () -> Unit = {},
    onOpenQuickAddWord: (initialFolderBoardId: String?) -> Unit = {},
    onQuickAddMissingWord: (wordText: String) -> Unit = {},
    onDismissQuickAddWord: () -> Unit = {},
    onQuickAddWordTextChange: (String) -> Unit = {},
    onQuickAddSelectFolder: (boardId: String, suggestedStyleId: String?) -> Unit = { _, _ -> },
    onQuickAddSelectSymbol: (SymbolSearchHit?) -> Unit = {},
    onQuickAddTakePhoto: () -> Unit = {},
    onQuickAddPickGallery: () -> Unit = {},
    onQuickAddClearPhoto: () -> Unit = {},
    onQuickAddSelectStyle: (styleId: String?, customHex: String?) -> Unit = { _, _ -> },
    onQuickAddConfirm: () -> Unit = {},
    onTouchActivationModeChange: (TouchActivationMode) -> Unit = {},
    onTouchHoldDurationChange: (Int) -> Unit = {},
    onPointerHoverHighlightChange: (Boolean) -> Unit = {},
    onHoverDwellActivationChange: (Boolean) -> Unit = {},
    onHoverDwellDurationChange: (Int) -> Unit = {},
    onShowStripShareButtonChange: (Boolean) -> Unit = {},
    onDeviceAlertsEnabledChange: (Boolean) -> Unit = {},
    onKeyguardFixedGeometryChange: (Boolean) -> Unit = {},
    onPrivateModeChange: (Boolean) -> Unit = {},
    isShareCardBusy: Boolean = false,
    onShareStripAsText: (String) -> Unit = {},
    onShareStripAsCardPng: (items: List<StripItem>, composingWord: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val boardset = uiState.boardset
    val currentBoard = uiState.currentBoard
    val pinnedCore = uiState.pinnedCoreBoard
    val currentFolderTile = uiState.currentFolderTile
    val isReducedMotion = rememberSystemReducedMotion()
    val holdDurationMs = boardset?.profile?.lock?.holdMs ?: 2000
    val clearHoldDurationMs = MessageStripHoldPolicy.resolveClearHoldDurationMs(
        activationMode = uiState.settings.touchActivationMode,
        touchHoldDurationMs = uiState.settings.touchHoldDurationMs
    )
    var scrollToPageRequest by remember { mutableStateOf<PageScrollRequest?>(null) }
    var scrollRequestNonce by remember { mutableLongStateOf(0L) }
    var speakAlertRefreshNonce by remember { mutableLongStateOf(0L) }
    var lastBoardInteractionNonce by remember { mutableLongStateOf(0L) }
    var lastBoardDownNonce by remember { mutableLongStateOf(0L) }
    var showShareMessageSheet by remember { mutableStateOf(false) }

    // Q30 follow-up: Optional Caregiver Inactivity Auto-Relock Timer.
    // Resets on any board touch and pauses while Caregiver Settings or Edit Mode is open.
    LaunchedEffect(
        uiState.isCaregiverSessionUnlocked,
        uiState.settings.requireCaregiverLock,
        uiState.settings.caregiverAutoRelockMinutes,
        uiState.isCaregiverSheetOpen,
        uiState.isEditMode,
        lastBoardInteractionNonce
    ) {
        val autoRelockMinutes = CaregiverLockPolicy.sanitizeAutoRelockMinutes(uiState.settings.caregiverAutoRelockMinutes)
        if (autoRelockMinutes > 0 &&
            uiState.settings.requireCaregiverLock &&
            uiState.isCaregiverSessionUnlocked &&
            !uiState.isCaregiverSheetOpen &&
            !uiState.isEditMode
        ) {
            delay(autoRelockMinutes * 60_000L)
            onRelockCaregiverSession()
        }
    }
    val (deviceAlertStatus, onUnmuteMediaTapped) = rememberDeviceAlertStatus(
        enabled = uiState.settings.deviceAlertsEnabled,
        refreshNonce = speakAlertRefreshNonce
    )
    val effectiveSpeakStrip: () -> Unit = {
        speakAlertRefreshNonce += 1L
        onSpeakStrip()
    }
    val effectiveScrollRequest = uiState.pathwayScrollRequest ?: scrollToPageRequest
    val activeTouchConfig = TouchActivationConfig(
        mode = uiState.settings.touchActivationMode,
        holdDurationMs = uiState.settings.touchHoldDurationMs
    )
    val activeHoverConfig = HoverDwellConfig(
        hoverHighlightEnabled = uiState.settings.pointerHoverHighlightEnabled,
        dwellActivationEnabled = uiState.settings.hoverDwellActivationEnabled,
        dwellDurationMs = uiState.settings.hoverDwellDurationMs,
        saccadeGraceMs = uiState.settings.hoverSaccadeGraceMs
    )
    val pathwayCoreTileId = uiState.guidedPathway?.highlightedCoreButtonId()
    val pathwayFringeTileId = uiState.guidedPathway?.highlightedFringeButtonId(currentBoard?.id)
    val isAnySpotlightActive = uiState.guidedPathway != null && !uiState.isEditMode
    val lockState = uiState.caregiverLockState
    val resolvedGeometry = GridGeometryPolicy.resolve(
        keyguardFixedGeometry = uiState.settings.keyguardFixedGeometry,
        boardLayoutGeometry = currentBoard?.extHermesLayoutGeometry
    )

    ProvideGridTouchCoordinator {
    ProvideHoverDwellHost(
        config = activeHoverConfig,
        enabled = !uiState.isEditMode && !uiState.isCaregiverSheetOpen && !uiState.isBannerFlipped
    ) {
    ProvideEditModeDragController(isEditMode = uiState.isEditMode) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .systemGestureExclusion()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        lastBoardInteractionNonce += 1L
                        if (event.type == PointerEventType.Press) {
                            lastBoardDownNonce += 1L
                        }
                    }
                }
            }
    ) {
        when {
            uiState.isLoading -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    CircularProgressIndicator()
                }
            }

            uiState.errorMessage != null || boardset == null || currentBoard == null -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Text(
                        text = uiState.errorMessage ?: "Unable to load boardset.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            else -> {
                val outerPadding = resolvedGeometry.outerPaddingDp.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(outerPadding)
                ) {
                    if (uiState.settings.deviceAlertsEnabled && deviceAlertStatus.hasAnyAlert) {
                        DeviceStatusAlertPills(
                            status = deviceAlertStatus,
                            onUnmuteTapped = onUnmuteMediaTapped,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (uiState.guidedPathway != null && !uiState.isEditMode) {
                        GuidedPathwayBanner(
                            pathway = uiState.guidedPathway,
                            onDismiss = onDismissGuidedPathway
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    if (uiState.isEditMode) {
                        val editPages = remember(currentBoard) {
                            GridPagerSlicer.sliceGridIntoPages(
                                grid = currentBoard.grid,
                                pageRows = currentBoard.extHermesPageRows,
                                appendVirtualTrailingPageIfFull = true
                            )
                        }
                        val currentPageHasOpenSlot = GridPagerSlicer.pageHasOpenSlot(
                            pages = editPages,
                            pageIndex = uiState.currentBoardPageIndex
                        )
                        val firstOpenSlotPage = GridPagerSlicer.findFirstPageWithOpenSlot(editPages)
                        EditModeBannerBar(
                            reorderMode = uiState.editReorderMode,
                            canUndoReorder = uiState.canUndoEditReorder,
                            showAddTileJump = !currentPageHasOpenSlot && firstOpenSlotPage != null,
                            onReorderModeChange = onEditReorderModeChange,
                            onUndoReorder = onUndoEditReorder,
                            onJumpToAddTilePage = {
                                if (firstOpenSlotPage != null) {
                                    scrollRequestNonce += 1L
                                    scrollToPageRequest = PageScrollRequest(
                                        boardId = currentBoard.id,
                                        pageIndex = firstOpenSlotPage,
                                        nonce = scrollRequestNonce
                                    )
                                }
                            },
                            onDone = onExitEditMode
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Responsive Top Bar:
                    // - Stage 1 Keyboard Learning Mode (F63): hide Message Strip completely and show a minimal
                    //   utility bar (Back to Board, Switch to Typing Mode, Caregiver Lock).
                    // - Compact phones (<600dp): clean two-tier bar (Row 1 = wide Message Strip + Speak/Backspace;
                    //   Row 2 = slim 40dp utility strip with Clear/Undo, History, Chime, Flip, Keyboard, Explore, Lock)
                    // - Tablets & wide screens (>=600dp): single-row bar preserving existing tablet ergonomics.
                    val isLearningModeActive = uiState.isKeyboardOpen &&
                        !uiState.isEditMode &&
                        uiState.settings.keyboardMode == GreekKeyboardMode.LEARNING

                    if (isLearningModeActive) {
                        LearningModeTopBar(
                            lockState = lockState,
                            holdDurationMs = holdDurationMs,
                            showFirstRunLockPointer = uiState.shouldShowFirstRunLockPointer,
                            dismissLockHintNonce = lastBoardDownNonce,
                            onDismissFirstRunLockPointer = onDismissFirstRunLockTip,
                            onBackToBoard = onToggleKeyboard,
                            onSwitchToTypingMode = onToggleKeyboardMode,
                            onHoldUnlocked = onUnlockCaregiverAndOpenSettings,
                            onOpenCaregiverSheet = onOpenCaregiverSheet,
                            onOpenRoutineSwitcher = onOpenRoutineSwitcher,
                            onRelockCaregiverSession = onRelockCaregiverSession
                        )
                    } else BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isCompactPhone = maxWidth < 600.dp
                        val activeComposingWord = if (uiState.isKeyboardOpen && !uiState.isEditMode) {
                            uiState.keyboardDraft.draftWord
                        } else {
                            ""
                        }

                        if (isCompactPhone) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                MessageStrip(
                                    stripState = uiState.stripState,
                                    isSpeaking = uiState.isSpeaking,
                                    activeSpokenWordIndex = uiState.activeSpokenWordIndex,
                                    boardsetDir = boardset.boardsetDir,
                                    onSpeak = effectiveSpeakStrip,
                                    onStopSpeaking = onStopSpeaking,
                                    onBackspace = onBackspace,
                                    onClear = onClearStrip,
                                    onUndoClear = onUndoClear,
                                    onToggleFlipBanner = onToggleFlipBanner,
                                    onPlayAttentionChime = onPlayAttentionChime,
                                    onOpenHistorySheet = onOpenHistorySheet,
                                    onToggleSelectToken = onToggleSelectStripToken,
                                    onRemoveTokenAt = onRemoveStripTokenAt,
                                    onClearTokenSelection = onClearStripTokenSelection,
                                    holdToClearDurationMs = clearHoldDurationMs,
                                    isReducedMotion = isReducedMotion,
                                    isPrivateMode = uiState.isPrivateMode,
                                    showShareButton = uiState.settings.showStripShareButton,
                                    onShareMessage = { showShareMessageSheet = true },
                                    isCompactPhone = true,
                                    composingWord = activeComposingWord,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                CompactPhoneUtilityStrip(
                                    stripHasContent = uiState.stripState.items.isNotEmpty() || activeComposingWord.isNotEmpty(),
                                    stripHasItems = uiState.stripState.items.isNotEmpty(),
                                    canUndoClear = uiState.stripState.canUndoClear,
                                    isEditMode = uiState.isEditMode,
                                    isKeyboardOpen = uiState.isKeyboardOpen,
                                    isExploreMode = uiState.isExploreMode,
                                    isPrivateMode = uiState.isPrivateMode,
                                    showShareButton = uiState.settings.showStripShareButton,
                                    lockState = lockState,
                                    holdDurationMs = holdDurationMs,
                                    showFirstRunLockPointer = uiState.shouldShowFirstRunLockPointer,
                                    dismissLockHintNonce = lastBoardDownNonce,
                                    onDismissFirstRunLockPointer = onDismissFirstRunLockTip,
                                    onClear = onClearStrip,
                                    onUndoClear = onUndoClear,
                                    onOpenHistory = onOpenHistorySheet,
                                    onPlayChime = onPlayAttentionChime,
                                    onToggleFlip = onToggleFlipBanner,
                                    onShareMessage = { showShareMessageSheet = true },
                                    onToggleKeyboard = onToggleKeyboard,
                                    onTurnOffExploreMode = { onExploreModeChange(false) },
                                    onHoldUnlocked = onUnlockCaregiverAndOpenSettings,
                                    onOpenCaregiverSheet = onOpenCaregiverSheet,
                                    onOpenRoutineSwitcher = onOpenRoutineSwitcher,
                                    onRelockCaregiverSession = onRelockCaregiverSession
                                )
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    MessageStrip(
                                        stripState = uiState.stripState,
                                        isSpeaking = uiState.isSpeaking,
                                        activeSpokenWordIndex = uiState.activeSpokenWordIndex,
                                        boardsetDir = boardset.boardsetDir,
                                        onSpeak = effectiveSpeakStrip,
                                        onStopSpeaking = onStopSpeaking,
                                        onBackspace = onBackspace,
                                        onClear = onClearStrip,
                                        onUndoClear = onUndoClear,
                                        onToggleFlipBanner = onToggleFlipBanner,
                                        onPlayAttentionChime = onPlayAttentionChime,
                                        onOpenHistorySheet = onOpenHistorySheet,
                                        onToggleSelectToken = onToggleSelectStripToken,
                                        onRemoveTokenAt = onRemoveStripTokenAt,
                                        onClearTokenSelection = onClearStripTokenSelection,
                                        holdToClearDurationMs = clearHoldDurationMs,
                                        isReducedMotion = isReducedMotion,
                                        isPrivateMode = uiState.isPrivateMode,
                                        showShareButton = uiState.settings.showStripShareButton,
                                        onShareMessage = { showShareMessageSheet = true },
                                        isCompactPhone = false,
                                        composingWord = activeComposingWord,
                                        modifier = Modifier.weight(1f)
                                    )

                                    if (uiState.isExploreMode && !uiState.isEditMode) {
                                        ExploreModeIndicatorChip(onTurnOff = { onExploreModeChange(false) })
                                    }

                                    if (!uiState.isEditMode) {
                                        FilledTonalIconButton(
                                            onClick = onToggleKeyboard,
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                            colors = if (uiState.isKeyboardOpen) {
                                                IconButtonDefaults.filledTonalIconButtonColors(
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            } else {
                                                IconButtonDefaults.filledTonalIconButtonColors()
                                            },
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (uiState.isKeyboardOpen) Icons.Rounded.GridView else Icons.Rounded.Keyboard,
                                                contentDescription = stringResource(R.string.keyboard_toggle_cd),
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }

                                    CaregiverTopBarAccessControl(
                                        lockState = lockState,
                                        holdDurationMs = holdDurationMs,
                                        compact = false,
                                        showFirstRunLockPointer = uiState.shouldShowFirstRunLockPointer,
                                        dismissLockHintNonce = lastBoardDownNonce,
                                        onDismissFirstRunLockPointer = onDismissFirstRunLockTip,
                                        onHoldUnlocked = onUnlockCaregiverAndOpenSettings,
                                        onOpenSettingsDirect = onOpenCaregiverSheet,
                                        onOpenRoutineSwitcher = onOpenRoutineSwitcher,
                                        onRelock = onRelockCaregiverSession
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        val isPortrait = maxHeight > maxWidth
                        val isKeyboardActive = uiState.isKeyboardOpen && !uiState.isEditMode
                        val showPinnedCore = pinnedCore != null && (
                            !isKeyboardActive || KeyboardLayoutMetrics.shouldShowPinnedCoreWithKeyboard(
                                isPortrait = isPortrait,
                                mode = uiState.settings.keyboardMode
                            )
                        )

                        if (isKeyboardActive && !showPinnedCore) {
                            // Full-area ergonomic Greek keyboard:
                            // - Portrait: upper Composing/Suggestions or Spotlight + bottom-docked <=46% keyboard
                            // - Landscape Typing: 100% full width + Quick Phrases / Suggestions bar
                            // - Landscape Learning: left 30% Giant Letter Spotlight + right 70% keyboard
                            GreekKeyboardPane(
                                draftState = uiState.keyboardDraft,
                                suggestions = uiState.keyboardSuggestions,
                                lastLearningLetter = uiState.lastLearningLetter,
                                learningSpotlightPulseNonce = uiState.learningSpotlightPulseNonce,
                                layout = uiState.settings.keyboardLayout,
                                mode = uiState.settings.keyboardMode,
                                uppercaseKeycaps = uiState.settings.keyboardUppercaseKeycaps,
                                isPortrait = isPortrait,
                                keyboardLanguage = uiState.keyboardLanguage,
                                isReducedMotion = isReducedMotion,
                                onKeyPressed = onKeyboardKeyPressed,
                                onSpacePressed = onKeyboardSpacePressed,
                                onSpeakAll = onSpeakStrip,
                                onSuggestionTapped = onAutocompleteSuggestionTapped,
                                onQuickPhraseTapped = onQuickPhraseTapped,
                                onReplayLearningLetter = onReplayLearningLetter,
                                onToggleLayout = onToggleKeyboardLayout,
                                onToggleMode = onToggleKeyboardMode,
                                onToggleLanguage = onToggleKeyboardLanguage,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (isPortrait) {
                            // Portrait ergonomics: compact horizontal Pinned Core strip above full-width Fringe Grid
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (pinnedCore != null) {
                                    PinnedCorePane(
                                        coreBoard = pinnedCore,
                                        manifest = boardset.manifest,
                                        styleCatalog = boardset.styles,
                                        boardsetDir = boardset.boardsetDir,
                                        globalLabelPosition = uiState.settings.labelPosition,
                                        onTileTapped = { btn -> onTileTapped(btn, pinnedCore, true) },
                                        isHorizontalStrip = true,
                                        tileSymbolOverrides = uiState.tileSymbolOverrides,
                                        tileVisibilityOverrides = uiState.tileVisibilityOverrides,
                                        isEditMode = uiState.isEditMode,
                                        isExploreMode = uiState.isExploreMode,
                                        modelingHaloTileId = uiState.modelingHaloTileId,
                                        pathwaySpotlightTileId = pathwayCoreTileId,
                                        isAnySpotlightActive = isAnySpotlightActive,
                                        isReducedMotion = isReducedMotion,
                                        touchConfig = activeTouchConfig,
                                        fixedCellGapDp = resolvedGeometry.cellGapDp,
                                        fixedPanePaddingDp = resolvedGeometry.corePanePaddingDp,
                                        activeTileCountdowns = uiState.activeTileCountdowns,
                                        onResetTileCountdown = onResetTileCountdown,
                                        onReorderTile = onReorderTile,
                                        onEmptySlotTapped = { r, c -> onEmptySlotTapped(pinnedCore.id, r, c) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(resolvedGeometry.paneSpacingDp.dp))
                                }

                                FringeGridPane(
                                    board = currentBoard,
                                    isAtHome = uiState.isAtHome,
                                    savedPageIndex = uiState.currentBoardPageIndex,
                                    manifest = boardset.manifest,
                                    styleCatalog = boardset.styles,
                                    boardsetDir = boardset.boardsetDir,
                                    pagingMode = uiState.settings.pagingMode,
                                    globalLabelPosition = uiState.settings.labelPosition,
                                    onTileTapped = { btn -> onTileTapped(btn, currentBoard, false) },
                                    onNavigateBack = onNavigateBack,
                                    onPageChanged = { pageIdx ->
                                        onBoardPageChanged(currentBoard.id, pageIdx)
                                    },
                                    isPortrait = true,
                                    tileSymbolOverrides = uiState.tileSymbolOverrides,
                                    tileVisibilityOverrides = uiState.tileVisibilityOverrides,
                                    isEditMode = uiState.isEditMode,
                                    isExploreMode = uiState.isExploreMode,
                                    onEmptySlotTapped = { r, c -> onEmptySlotTapped(currentBoard.id, r, c) },
                                    folderAccentStyleId = currentFolderTile?.extHermesStyleId,
                                    folderBorderColorHex = currentFolderTile?.borderColor,
                                    folderTransitionDirection = uiState.folderTransitionDirection,
                                    autoReturnHighlightedTileId = uiState.autoReturnHighlightedTileId,
                                    modelingHaloTileId = uiState.modelingHaloTileId,
                                    pathwaySpotlightTileId = pathwayFringeTileId,
                                    isAnySpotlightActive = isAnySpotlightActive,
                                    showQuickAddInFolderHeader = uiState.isCaregiverSessionUnlocked,
                                    touchConfig = activeTouchConfig,
                                    isReducedMotion = isReducedMotion,
                                    scrollToPageRequest = effectiveScrollRequest,
                                    fixedCellGapDp = resolvedGeometry.cellGapDp,
                                    activeTileCountdowns = uiState.activeTileCountdowns,
                                    onResetTileCountdown = onResetTileCountdown,
                                    onReorderTile = onReorderTile,
                                    onQuickAddInFolder = { folderId -> onOpenQuickAddWord(folderId) },
                                    canEnterEditDirectly = uiState.caregiverLockState.canOpenSettingsDirectly,
                                    caregiverHoldDurationMs = holdDurationMs,
                                    onEnterEditModeDirectly = onEnterEditMode,
                                    onHoldUnlockAndEnterEditMode = onUnlockAndEnterEditMode,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        } else {
                            // Wide/horizontal layout unchanged: Pinned Core (left) + Fringe Grid (right)
                            Row(modifier = Modifier.fillMaxSize()) {
                                if (pinnedCore != null) {
                                    PinnedCorePane(
                                        coreBoard = pinnedCore,
                                        manifest = boardset.manifest,
                                        styleCatalog = boardset.styles,
                                        boardsetDir = boardset.boardsetDir,
                                        globalLabelPosition = uiState.settings.labelPosition,
                                        onTileTapped = { btn -> onTileTapped(btn, pinnedCore, true) },
                                        isHorizontalStrip = false,
                                        tileSymbolOverrides = uiState.tileSymbolOverrides,
                                        tileVisibilityOverrides = uiState.tileVisibilityOverrides,
                                        isEditMode = uiState.isEditMode,
                                        isExploreMode = uiState.isExploreMode,
                                        modelingHaloTileId = uiState.modelingHaloTileId,
                                        pathwaySpotlightTileId = pathwayCoreTileId,
                                        isAnySpotlightActive = isAnySpotlightActive,
                                        isReducedMotion = isReducedMotion,
                                        touchConfig = activeTouchConfig,
                                        fixedCellGapDp = resolvedGeometry.cellGapDp,
                                        fixedPanePaddingDp = resolvedGeometry.corePanePaddingDp,
                                        activeTileCountdowns = uiState.activeTileCountdowns,
                                        onResetTileCountdown = onResetTileCountdown,
                                        onReorderTile = onReorderTile,
                                        onEmptySlotTapped = { r, c -> onEmptySlotTapped(pinnedCore.id, r, c) },
                                        modifier = Modifier
                                            .weight(0.32f)
                                            .fillMaxHeight()
                                    )
                                    Spacer(modifier = Modifier.width(resolvedGeometry.paneSpacingDp.dp))
                                }

                                FringeGridPane(
                                    board = currentBoard,
                                    isAtHome = uiState.isAtHome,
                                    savedPageIndex = uiState.currentBoardPageIndex,
                                    manifest = boardset.manifest,
                                    styleCatalog = boardset.styles,
                                    boardsetDir = boardset.boardsetDir,
                                    pagingMode = uiState.settings.pagingMode,
                                    globalLabelPosition = uiState.settings.labelPosition,
                                    onTileTapped = { btn -> onTileTapped(btn, currentBoard, false) },
                                    onNavigateBack = onNavigateBack,
                                    onPageChanged = { pageIdx ->
                                        onBoardPageChanged(currentBoard.id, pageIdx)
                                    },
                                    isPortrait = false,
                                    tileSymbolOverrides = uiState.tileSymbolOverrides,
                                    tileVisibilityOverrides = uiState.tileVisibilityOverrides,
                                    isEditMode = uiState.isEditMode,
                                    isExploreMode = uiState.isExploreMode,
                                    onEmptySlotTapped = { r, c -> onEmptySlotTapped(currentBoard.id, r, c) },
                                    folderAccentStyleId = currentFolderTile?.extHermesStyleId,
                                    folderBorderColorHex = currentFolderTile?.borderColor,
                                    folderTransitionDirection = uiState.folderTransitionDirection,
                                    autoReturnHighlightedTileId = uiState.autoReturnHighlightedTileId,
                                    modelingHaloTileId = uiState.modelingHaloTileId,
                                    pathwaySpotlightTileId = pathwayFringeTileId,
                                    isAnySpotlightActive = isAnySpotlightActive,
                                    showQuickAddInFolderHeader = uiState.isCaregiverSessionUnlocked,
                                    touchConfig = activeTouchConfig,
                                    isReducedMotion = isReducedMotion,
                                    scrollToPageRequest = effectiveScrollRequest,
                                    fixedCellGapDp = resolvedGeometry.cellGapDp,
                                    activeTileCountdowns = uiState.activeTileCountdowns,
                                    onResetTileCountdown = onResetTileCountdown,
                                    onReorderTile = onReorderTile,
                                    onQuickAddInFolder = { folderId -> onOpenQuickAddWord(folderId) },
                                    canEnterEditDirectly = uiState.caregiverLockState.canOpenSettingsDirectly,
                                    caregiverHoldDurationMs = holdDurationMs,
                                    onEnterEditModeDirectly = onEnterEditMode,
                                    onHoldUnlockAndEnterEditMode = onUnlockAndEnterEditMode,
                                    modifier = Modifier
                                        .weight(if (pinnedCore != null) 0.68f else 1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }
        }

        if (uiState.isBannerFlipped && uiState.stripState.items.isNotEmpty()) {
            FlippedBannerOverlay(
                items = uiState.stripState.items,
                isSpeaking = uiState.isSpeaking,
                onReplay = effectiveSpeakStrip,
                onStopSpeaking = onStopSpeaking,
                onDismiss = onDismissFlipBanner
            )
        }

        if (uiState.isCaregiverSheetOpen) {
            CaregiverSettingsScreen(
                selectedTab = uiState.caregiverSettingsTab,
                settings = uiState.settings,
                isExploreMode = uiState.isExploreMode,
                isPrivateMode = uiState.isPrivateMode,
                activeStarterId = uiState.boardset?.profile?.activeStarterId ?: "starter_el_l2_4x5",
                activeBoardName = uiState.activeUserBoard?.name
                    ?: uiState.currentBoard?.name
                    ?: "",
                myBoards = uiState.myBoards,
                activeUserBoardId = uiState.activeUserBoardId,
                isBoardsManagerOpen = uiState.isBoardsManagerOpen,
                isSymbolLibrariesOpen = uiState.isSymbolLibrariesOpen,
                boardsManagerNotice = uiState.boardsManagerNotice,
                lastAppliedSymbolPackId = uiState.boardset?.profile?.lastAppliedSymbolPackId,
                voiceStatus = uiState.voiceStatus,
                availableVoices = uiState.availableGreekVoices,
                selectedVoiceName = uiState.selectedVoiceName,
                availableEnglishVoices = uiState.availableEnglishVoices,
                selectedEnglishVoiceName = uiState.selectedEnglishVoiceName,
                supertonicPackState = uiState.supertonicPackState,
                pocketPackState = uiState.pocketPackState,
                pocketEnglishPackState = uiState.pocketEnglishPackState,
                isPocketRamEligible = uiState.isPocketRamEligible,
                pocketFallbackNotice = uiState.pocketFallbackNotice,
                symbolPacks = uiState.symbolPacks,
                batchApplyProgress = uiState.batchApplyProgress,
                batchApplySummary = uiState.batchApplySummary,
                lockdownStatus = lockdownStatus,
                prewarmProgress = uiState.prewarmProgress,
                cacheSizeBytes = uiState.cacheSizeBytes,
                lastLatency = uiState.lastSynthesisLatency,
                isBackupBusy = uiState.isBackupBusy,
                isPdfExportBusy = isPdfExportBusy,
                backupFeedback = uiState.backupFeedback,
                pendingImportPreview = uiState.pendingImportPreview,
                onSelectTab = onSelectCaregiverTab,
                onDismiss = onCloseCaregiverSheet,
                onOpenFindWord = onOpenFindWord,
                onOpenQuickAddWord = { onOpenQuickAddWord(null) },
                onOpenRoutineSwitcher = onOpenRoutineSwitcher,
                onOpenBoardsManager = onOpenBoardsManagerInSettings,
                onCloseBoardsManager = onCloseBoardsManagerInSettings,
                onOpenSymbolLibraries = onOpenSymbolLibrariesInSettings,
                onCloseSymbolLibraries = onCloseSymbolLibrariesInSettings,
                onActivateUserBoard = onActivateUserBoard,
                onAddBoardFromTemplate = onAddBoardFromTemplate,
                onCreateEmptyBoard = onCreateEmptyBoard,
                onRenameUserBoard = onRenameUserBoard,
                onDuplicateUserBoard = onDuplicateUserBoard,
                onExportUserBoard = onExportUserBoard,
                onDeleteUserBoard = onDeleteUserBoard,
                onConsumeBoardsManagerNotice = onConsumeBoardsManagerNotice,
                onEnterEditMode = onEnterEditMode,
                onExploreModeChange = onExploreModeChange,
                onSwitchStarterBoardset = onSwitchStarterBoardset,
                onTouchActivationModeChange = onTouchActivationModeChange,
                onTouchHoldDurationChange = onTouchHoldDurationChange,
                onPointerHoverHighlightChange = onPointerHoverHighlightChange,
                onHoverDwellActivationChange = onHoverDwellActivationChange,
                onHoverDwellDurationChange = onHoverDwellDurationChange,
                onRequireCaregiverLockChange = onRequireCaregiverLockChange,
                onCaregiverAutoRelockMinutesChange = onCaregiverAutoRelockMinutesChange,
                onToggleScreenPinning = onToggleScreenPinning,
                onEnableDedicatedHome = onEnableDedicatedHome,
                onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
                onDisableHomeMode = onDisableHomeMode,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onExportPdf = onExportPdf,
                onConfirmImportBackup = onConfirmImportBackup,
                onDismissImportPreview = onDismissImportPreview,
                onResetToDefaultBoard = onResetToDefaultBoard,
                onBrowseSymbols = onBrowseSymbols,
                onStartSymbolPackDownload = onStartSymbolPackDownload,
                onCancelSymbolPackDownload = onCancelSymbolPackDownload,
                onDeleteSymbolPack = onDeleteSymbolPack,
                onApplySymbolPackToBoard = onApplySymbolPackToBoard,
                onUndoBatchSymbolApply = onUndoBatchSymbolApply,
                onDismissBatchApplySummary = onDismissBatchApplySummary,
                onPagingModeChange = onPagingModeChange,
                onLabelPositionChange = onLabelPositionChange,
                onSpeakOnTapChange = onSpeakOnTapChange,
                onAutoReturnChange = onAutoReturnChange,
                onModelingHaloChange = onModelingHaloChange,
                onShowStripShareButtonChange = onShowStripShareButtonChange,
                onDeviceAlertsEnabledChange = onDeviceAlertsEnabledChange,
                onKeyguardFixedGeometryChange = onKeyguardFixedGeometryChange,
                onPrivateModeChange = onPrivateModeChange,
                onThemeModeChange = onThemeModeChange,
                onOledTrueBlackChange = onOledTrueBlackChange,
                onCaregiverPresetChange = onCaregiverPresetChange,
                onFullScreenChange = onFullScreenChange,
                onKeyboardLayoutChange = onKeyboardLayoutChange,
                onKeyboardModeChange = onKeyboardModeChange,
                onKeyboardSpeakOnSpaceChange = onKeyboardSpeakOnSpaceChange,
                onKeyboardUppercaseKeycapsChange = onKeyboardUppercaseKeycapsChange,
                onRunSetupWizard = onRunSetupWizard,
                onFolderNavSoundChange = onFolderNavSoundChange,
                onSelectVoice = onSelectGreekVoice,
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
                onTestGreekVoice = onTestGreekVoice,
                onTestEnglishVoice = onTestEnglishVoice,
                showWhatsNewBanner = uiState.showWhatsNewBanner,
                appUpdateState = uiState.appUpdateState,
                onDismissWhatsNewBanner = onDismissWhatsNewBanner,
                onCheckForUpdates = onCheckForUpdates,
                onStartUpdateDownload = onStartUpdateDownload,
                onCompleteAppUpdate = onCompleteAppUpdate,
                onOpenExternalUrl = onOpenExternalUrl
            )
        }

        if (uiState.isHistorySheetOpen) {
            val stripTokens = uiState.stripState.items.map { item ->
                SpokenToken(
                    label = item.label,
                    spokenText = item.vocalization,
                    customAudioPath = item.soundPath
                )
            }
            val draft = uiState.keyboardDraft.draftWord.trim()
            val allTokens = if (draft.isNotEmpty()) {
                stripTokens + SpokenToken(label = draft, spokenText = draft, customAudioPath = null)
            } else {
                stripTokens
            }
            val currentPhrase = allTokens.joinToString(" ") { it.spokenText }
            HistoryFavoritesSheet(
                history = uiState.sentenceHistory,
                currentStripPhrase = currentPhrase,
                currentStripTokens = allTokens,
                onSpeakEntry = onSpeakHistoryEntry,
                onToggleFavorite = onToggleFavoritePhrase,
                onClearHistory = onClearSentenceHistory,
                onSharePlainText = onShareHistoryPlainText,
                onCopyPhrase = onCopyHistoryPhrase,
                isPrivateMode = uiState.isPrivateMode,
                onPrivateModeChange = onPrivateModeChange,
                showRowShareButton = uiState.settings.showStripShareButton,
                onShareSinglePhrase = onShareStripAsText,
                onDismiss = onCloseHistorySheet
            )
        }

        if (showShareMessageSheet) {
            val activeComposing = if (uiState.isKeyboardOpen && !uiState.isEditMode) {
                uiState.keyboardDraft.draftWord.trim()
            } else {
                ""
            }
            val fullPhrase = buildList {
                addAll(uiState.stripState.items.map { it.label })
                if (activeComposing.isNotEmpty()) add(activeComposing)
            }.joinToString(" ")
            ShareMessageSheet(
                phrasePreview = fullPhrase,
                isBusy = isShareCardBusy,
                onShareAsText = { onShareStripAsText(fullPhrase) },
                onShareAsPictureCard = { onShareStripAsCardPng(uiState.stripState.items, activeComposing) },
                onDismiss = { showShareMessageSheet = false }
            )
        }

        val editingTarget = uiState.tileEditSheetTarget
        if (editingTarget != null) {
            val editOverride = uiState.tileSymbolOverrides[
                TileSymbolOverrideStore.keyFor(editingTarget.boardId, editingTarget.buttonId)
            ]
            TileEditSheet(
                target = editingTarget,
                boardsetDir = boardset?.boardsetDir,
                symbolOverride = editOverride,
                inlineSymbolSuggestions = uiState.tileEditInlineSymbols,
                isRecordingAudio = isRecordingTileAudio,
                micPermissionDenied = micPermissionDenied,
                onStartVoiceRecording = onStartTileVoiceRecording,
                onStopVoiceRecording = onStopTileVoiceRecording,
                onPlayVoicePreview = onPlayTileVoicePreview,
                onDeleteVoiceRecording = onDeleteTileVoiceRecording,
                onPreviewSoundEffect = onPreviewSoundEffect,
                onPreviewSystemMacro = onPreviewSystemMacro,
                onOpenFolder = onOpenFolderFromEditSheet,
                onSaveDetails = onSaveEditingTileDetails,
                onLabelChangedForSymbols = onTileEditLabelChangedForSymbols,
                onQuickSelectInlineSymbol = onTileEditQuickSelectInlineSymbol,
                onChangePicture = onOpenPicturePickerForEditingTile,
                onTakePhoto = onTakePhotoForEditingTile,
                onPickGalleryPhoto = onPickGalleryPhotoForEditingTile,
                onToggleVisibility = onToggleEditingTileVisibility,
                onResetToDefaultIcon = onResetTileSymbol,
                onDeleteTile = onDeleteEditingTile,
                onDismiss = onDismissTileEditSheet
            )
        }

        val addSlotTarget = uiState.addTileSlotTarget
        if (addSlotTarget != null) {
            AddTileDialog(
                slot = addSlotTarget,
                onPickPicture = onPickPictureForAddDialog,
                onTakePhoto = onTakePhotoForAddDialog,
                onPickGalleryPhoto = onPickGalleryPhotoForAddDialog,
                onClearPicture = onClearPictureForAddDialog,
                onCreate = onCreateTileAtOpenSlot,
                onDismiss = onDismissAddTileDialog
            )
        }

        val sharedPhotoPath = uiState.pendingCroppedSharedPhotoPath
        if (sharedPhotoPath != null && boardset != null) {
            SaveSharedPhotoDialog(
                relativePhotoPath = sharedPhotoPath,
                boardset = boardset,
                onAssignToExistingTile = onAssignSharedPhotoToExistingTile,
                onCreateNewTileWithPhoto = onCreateTileFromSharedPhoto,
                onDismiss = onDismissSharedPhotoDialog
            )
        }

        if (uiState.isOnboardingOpen && boardset != null) {
            OnboardingWizardDialog(
                currentStarterId = boardset.profile.activeStarterId,
                voiceStatus = uiState.voiceStatus,
                personalDrafts = uiState.onboardingPersonalDrafts,
                boardsetDir = boardset.boardsetDir,
                onSelectStarterLevel = onSelectOnboardingStarterLevel,
                onTestOnboardingVoice = onTestOnboardingVoice,
                onRestoreBackupFromOnboarding = onRestoreBackupFromOnboarding,
                onPersonalWordChanged = onOnboardingPersonalWordChanged,
                onPersonalPickPhoto = onOnboardingPersonalPickPhoto,
                onPersonalClearPhoto = onOnboardingPersonalClearPhoto,
                onCompleteWithPersonalizations = onCompleteOnboarding,
                onSkip = onSkipOnboarding
            )
        }

        if (uiState.symbolPicker.isOpen) {
            val target = uiState.symbolPicker.editingTarget
            val hasCustomOverride = target != null && uiState.tileSymbolOverrides.containsKey(
                TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
            )
            TileSymbolPickerDialog(
                pickerState = uiState.symbolPicker,
                symbolPacks = uiState.symbolPacks,
                hasCustomOverride = hasCustomOverride,
                onQueryChange = onSymbolSearchQueryChange,
                onPackFilterChange = onSymbolPackFilterChange,
                onSelectSymbol = onAssignSymbolToTile,
                onResetToDefault = onResetTileSymbol,
                onJumpToSymbolPacks = onJumpToSymbolPacks,
                onDismiss = onDismissSymbolPicker
            )
        }

        if (uiState.isFindWordOpen && boardset != null) {
            FindWordDialog(
                boardset = boardset,
                tileSymbolOverrides = uiState.tileSymbolOverrides,
                tileVisibilityOverrides = uiState.tileVisibilityOverrides,
                onShowPathway = onStartGuidedPathway,
                onQuickAddMissingWord = onQuickAddMissingWord,
                onDismiss = onDismissFindWord
            )
        }

        if (uiState.isRoutineSwitcherOpen && boardset != null) {
            BoardQuickSwitcherDialog(
                myBoards = uiState.myBoards,
                activeBoardId = uiState.activeUserBoardId,
                isBusy = uiState.isBackupBusy,
                onSelectBoard = onActivateUserBoard,
                onManageBoardsAndTemplates = onOpenBoardsManagerFromSwitcher,
                onDismiss = onDismissRoutineSwitcher
            )
        }

        if (uiState.quickAddWord.isOpen && boardset != null) {
            QuickAddWordSheet(
                boardset = boardset,
                quickAddState = uiState.quickAddWord,
                onQueryWordChanged = onQuickAddWordTextChange,
                onSelectTargetFolder = onQuickAddSelectFolder,
                onSelectSymbolHit = onQuickAddSelectSymbol,
                onTakePhoto = onQuickAddTakePhoto,
                onPickGalleryPhoto = onQuickAddPickGallery,
                onClearPhoto = onQuickAddClearPhoto,
                onSelectStyle = onQuickAddSelectStyle,
                onConfirmAdd = onQuickAddConfirm,
                onDismiss = onDismissQuickAddWord
            )
        }
    }
    }
    }
    }
}

@Composable
private fun GuidedPathwayBanner(
    pathway: GuidedPathwayState,
    onDismiss: () -> Unit
) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        color = Color(0xFFFEF3C7),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFF59E0B)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NearMe,
                contentDescription = null,
                tint = Color(0xFF92400E),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(R.string.find_word_pathway_banner, pathway.targetLabel, pathway.breadcrumbLabel),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color(0xFF78350F),
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = Color(0xFF78350F),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ExploreModeIndicatorChip(onTurnOff: () -> Unit) {
    Surface(
        onClick = onTurnOff,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.explore_mode_active_chip),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompactPhoneUtilityStrip(
    stripHasContent: Boolean,
    stripHasItems: Boolean,
    canUndoClear: Boolean,
    isEditMode: Boolean,
    isKeyboardOpen: Boolean,
    isExploreMode: Boolean,
    isPrivateMode: Boolean,
    showShareButton: Boolean,
    lockState: CaregiverLockState,
    holdDurationMs: Int,
    showFirstRunLockPointer: Boolean = false,
    dismissLockHintNonce: Long = 0L,
    onDismissFirstRunLockPointer: () -> Unit = {},
    onClear: () -> Unit,
    onUndoClear: () -> Unit,
    onOpenHistory: () -> Unit,
    onPlayChime: () -> Unit,
    onToggleFlip: () -> Unit,
    onShareMessage: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onTurnOffExploreMode: () -> Unit,
    onHoldUnlocked: () -> Unit,
    onOpenCaregiverSheet: () -> Unit,
    onOpenRoutineSwitcher: () -> Unit = {},
    onRelockCaregiverSession: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
    ) {
        if (canUndoClear) {
            FilledTonalIconButton(
                onClick = onUndoClear,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Αναίρεση", modifier = Modifier.size(19.dp))
            }
        } else {
            FilledTonalIconButton(
                onClick = onClear,
                enabled = stripHasContent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Καθαρισμός", modifier = Modifier.size(19.dp))
            }
        }

        Box(modifier = Modifier.size(38.dp)) {
            FilledTonalIconButton(
                onClick = onOpenHistory,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = stringResource(
                        if (isPrivateMode) R.string.strip_history_private_cd else R.string.strip_history_cd
                    ),
                    modifier = Modifier.size(19.dp)
                )
            }
            if (isPrivateMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary)
                )
            }
        }

        FilledTonalIconButton(
            onClick = onPlayChime,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            modifier = Modifier.size(38.dp)
        ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = stringResource(R.string.strip_attention_chime_cd), modifier = Modifier.size(19.dp))
        }

        FilledTonalIconButton(
            onClick = onToggleFlip,
            enabled = stripHasItems,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            modifier = Modifier.size(38.dp)
        ) {
            Icon(Icons.Rounded.ScreenRotation, contentDescription = "Περιστροφή 180°", modifier = Modifier.size(19.dp))
        }

        if (showShareButton) {
            FilledTonalIconButton(
                onClick = onShareMessage,
                enabled = stripHasContent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.strip_share_cd),
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        if (!isEditMode) {
            FilledTonalIconButton(
                onClick = onToggleKeyboard,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                colors = if (isKeyboardOpen) {
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors()
                },
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = if (isKeyboardOpen) Icons.Rounded.GridView else Icons.Rounded.Keyboard,
                    contentDescription = stringResource(R.string.keyboard_toggle_cd),
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        if (isExploreMode && !isEditMode) {
            ExploreModeIndicatorChip(onTurnOff = onTurnOffExploreMode)
        }

        CaregiverTopBarAccessControl(
            lockState = lockState,
            holdDurationMs = holdDurationMs,
            compact = true,
            showFirstRunLockPointer = showFirstRunLockPointer,
            dismissLockHintNonce = dismissLockHintNonce,
            onDismissFirstRunLockPointer = onDismissFirstRunLockPointer,
            onHoldUnlocked = onHoldUnlocked,
            onOpenSettingsDirect = onOpenCaregiverSheet,
            onOpenRoutineSwitcher = onOpenRoutineSwitcher,
            onRelock = onRelockCaregiverSession
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditModeBannerBar(
    reorderMode: TileDragReorderMode,
    canUndoReorder: Boolean,
    showAddTileJump: Boolean,
    onReorderModeChange: (TileDragReorderMode) -> Unit,
    onUndoReorder: () -> Unit,
    onJumpToAddTilePage: () -> Unit,
    onDone: () -> Unit
) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        color = Color(0xFFFEF3C7),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFD97706)),
        modifier = Modifier.fillMaxWidth()
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.align(Alignment.CenterVertically)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = Color(0xFF92400E),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.edit_mode_banner),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFF78350F)
                )
            }

            // F81: Compact Swap vs. Shift segmented toggle inside Edit Mode toolbar
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
                color = Color(0xFFFDE68A),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD97706))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(2.dp)
                ) {
                    val swapSelected = reorderMode == TileDragReorderMode.SWAP
                    Surface(
                        onClick = { onReorderModeChange(TileDragReorderMode.SWAP) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
                        color = if (swapSelected) Color(0xFFD97706) else Color.Transparent
                    ) {
                        Text(
                            text = stringResource(R.string.edit_reorder_mode_swap),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (swapSelected) Color.White else Color(0xFF78350F),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        onClick = { onReorderModeChange(TileDragReorderMode.SHIFT) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
                        color = if (!swapSelected) Color(0xFFD97706) else Color.Transparent
                    ) {
                        Text(
                            text = stringResource(R.string.edit_reorder_mode_shift),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (!swapSelected) Color.White else Color(0xFF78350F),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onUndoReorder,
                enabled = canUndoReorder,
                border = androidx.compose.foundation.BorderStroke(
                    1.25.dp,
                    if (canUndoReorder) Color(0xFFD97706) else Color(0xFFD97706).copy(alpha = 0.35f)
                ),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF92400E)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.edit_reorder_undo))
            }

            if (showAddTileJump) {
                OutlinedButton(
                    onClick = onJumpToAddTilePage,
                    border = androidx.compose.foundation.BorderStroke(1.25.dp, Color(0xFFD97706)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF92400E)),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.edit_mode_add_tile_shortcut))
                }
            }

            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD97706),
                    contentColor = Color.White
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.action_done))
            }
        }
    }
}

/**
 * Minimal top utility bar for Stage 1 Learning Mode (F63):
 * hides the Message Strip completely and exposes only Back to Board, Switch to Typing Mode,
 * and the Caregiver Hold Lock.
 */
@Composable
private fun LearningModeTopBar(
    lockState: CaregiverLockState,
    holdDurationMs: Int,
    showFirstRunLockPointer: Boolean = false,
    dismissLockHintNonce: Long = 0L,
    onDismissFirstRunLockPointer: () -> Unit = {},
    onBackToBoard: () -> Unit,
    onSwitchToTypingMode: () -> Unit,
    onHoldUnlocked: () -> Unit,
    onOpenCaregiverSheet: () -> Unit,
    onOpenRoutineSwitcher: () -> Unit = {},
    onRelockCaregiverSession: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        FilledTonalButton(
            onClick = onBackToBoard,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.height(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GridView,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.learning_top_back_to_board),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }

        OutlinedButton(
            onClick = onSwitchToTypingMode,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.height(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Keyboard,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.learning_top_switch_to_typing),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        CaregiverTopBarAccessControl(
            lockState = lockState,
            holdDurationMs = holdDurationMs,
            compact = true,
            showFirstRunLockPointer = showFirstRunLockPointer,
            dismissLockHintNonce = dismissLockHintNonce,
            onDismissFirstRunLockPointer = onDismissFirstRunLockPointer,
            onHoldUnlocked = onHoldUnlocked,
            onOpenSettingsDirect = onOpenCaregiverSheet,
            onOpenRoutineSwitcher = onOpenRoutineSwitcher,
            onRelock = onRelockCaregiverSession
        )
    }
}

/**
 * Caregiver access control supporting all three F72 states:
 * - [TopBarLockUiState.HOLD_TO_UNLOCK]: 2-second hold lock button (child-safe default)
 * - [TopBarLockUiState.UNLOCKED_CONTROLS]: unmistakable amber pill with 1-tap Routine Switcher, Settings + Re-Lock
 * - [TopBarLockUiState.DIRECT_SETTINGS_NO_LOCK]: clean 1-tap Settings icon for adult AAC users
 */
@Composable
private fun CaregiverTopBarAccessControl(
    lockState: CaregiverLockState,
    holdDurationMs: Int,
    compact: Boolean,
    showFirstRunLockPointer: Boolean = false,
    dismissLockHintNonce: Long = 0L,
    onDismissFirstRunLockPointer: () -> Unit = {},
    onHoldUnlocked: () -> Unit,
    onOpenSettingsDirect: () -> Unit,
    onOpenRoutineSwitcher: () -> Unit = {},
    onRelock: () -> Unit
) {
    when (lockState.topBarUiState) {
        TopBarLockUiState.HOLD_TO_UNLOCK -> {
            CaregiverHoldLockOverlayButton(
                holdDurationMs = holdDurationMs,
                showFirstRunPointer = showFirstRunLockPointer,
                dismissHintNonce = dismissLockHintNonce,
                onUnlocked = onHoldUnlocked,
                onDismissFirstRunPointer = onDismissFirstRunLockPointer,
                modifier = if (compact) Modifier.size(38.dp) else Modifier
            )
        }

        TopBarLockUiState.UNLOCKED_CONTROLS -> {
            val pillHeight = if (compact) 38.dp else 44.dp
            val iconSize = if (compact) 18.dp else 20.dp
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
                color = Color(0xFFFEF3C7),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFD97706)),
                modifier = Modifier.height(pillHeight)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    IconButton(
                        onClick = onOpenRoutineSwitcher,
                        modifier = Modifier.size(if (compact) 32.dp else 38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = stringResource(R.string.board_switcher_title),
                            tint = Color(0xFF92400E),
                            modifier = Modifier.size(iconSize)
                        )
                    }
                    IconButton(
                        onClick = onOpenSettingsDirect,
                        modifier = Modifier.size(if (compact) 32.dp else 38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.settings_title),
                            tint = Color(0xFF92400E),
                            modifier = Modifier.size(iconSize)
                        )
                    }
                    Surface(
                        onClick = onRelock,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
                        color = Color(0xFFD97706)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(
                                horizontal = if (compact) 8.dp else 10.dp,
                                vertical = if (compact) 4.dp else 6.dp
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.caregiver_relock_cd),
                                tint = Color.White,
                                modifier = Modifier.size(if (compact) 15.dp else 16.dp)
                            )
                            if (!compact) {
                                Text(
                                    text = stringResource(R.string.caregiver_relock_button),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        TopBarLockUiState.DIRECT_SETTINGS_NO_LOCK -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onOpenRoutineSwitcher,
                    shape = CircleShape,
                    modifier = Modifier.size(if (compact) 38.dp else 44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = stringResource(R.string.board_switcher_title),
                        modifier = Modifier.size(if (compact) 19.dp else 22.dp)
                    )
                }
                FilledTonalIconButton(
                    onClick = onOpenSettingsDirect,
                    shape = CircleShape,
                    modifier = Modifier.size(if (compact) 38.dp else 44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        modifier = Modifier.size(if (compact) 19.dp else 22.dp)
                    )
                }
            }
        }
    }
}
