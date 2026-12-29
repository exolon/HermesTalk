package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.hermestalk.aac.R
import org.hermestalk.aac.board.BoardDragRegion
import org.hermestalk.aac.board.CommunicatorFormFactor
import org.hermestalk.aac.board.CommunicatorLayoutPolicy
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.FolderNavigationPolicy
import org.hermestalk.aac.board.GridCellCoord
import org.hermestalk.aac.board.GuidedPathwayState
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.board.PinnedCorePlacement
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileDragReorderMode
import org.hermestalk.aac.board.WordSearchResult
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.hermestalk.aac.data.repository.HistoryPhraseEntry
import org.hermestalk.aac.data.repository.IncomingBoardFileClassifier
import org.hermestalk.aac.data.repository.SpokenToken
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.drive.DriveSyncCallbacks
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.keyboard.KeyboardLayoutMetrics
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.components.CaregiverHoldLockOverlayButton
import org.hermestalk.aac.ui.components.IncomingBoardFileOverlayHost
import org.hermestalk.aac.ui.components.DeviceStatusAlertPills
import org.hermestalk.aac.ui.components.FlippedBannerOverlay
import org.hermestalk.aac.ui.components.FringeGridPane
import org.hermestalk.aac.ui.components.GreekKeyboardPane
import org.hermestalk.aac.ui.components.HistoryFavoritesSheet
import org.hermestalk.aac.ui.components.HoverDwellConfig
import org.hermestalk.aac.ui.components.LocalPostWizardRevealState
import org.hermestalk.aac.ui.components.MessageStrip
import org.hermestalk.aac.ui.components.PageScrollRequest
import org.hermestalk.aac.ui.components.PhoneLandscapeTopChrome
import org.hermestalk.aac.ui.components.PhonePortraitTopChrome
import org.hermestalk.aac.ui.components.PinnedCorePane
import org.hermestalk.aac.ui.components.ProvideEditModeDragController
import org.hermestalk.aac.ui.components.ProvideGridTouchCoordinator
import org.hermestalk.aac.ui.components.ProvideHoverDwellHost
import org.hermestalk.aac.ui.components.ShareMessageSheet
import org.hermestalk.aac.ui.components.TallMessageStripTopChrome
import org.hermestalk.aac.ui.components.TouchActivationConfig
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.language.el.GreekWordFormsProvider
import org.hermestalk.aac.ui.components.WordFormsPopover
import org.hermestalk.aac.ui.components.postWizardRevealSlot
import org.hermestalk.aac.ui.components.rememberDeviceAlertStatus
import org.hermestalk.aac.ui.components.rememberPostWizardRevealState
import org.hermestalk.aac.ui.screen.settings.CaregiverSettingsScreen
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.OnboardingVoicePreviewAction
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverLockState
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.CommunicatorUiState
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.LockdownStatus
import org.hermestalk.aac.ui.state.MessageStripHoldPolicy
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.state.ScrollSensitivity
import org.hermestalk.aac.ui.state.StripItem
import org.hermestalk.aac.ui.state.TileAnchorBounds
import org.hermestalk.aac.ui.state.TopBarLockUiState
import org.hermestalk.aac.ui.state.rememberSystemReducedMotion
import org.hermestalk.aac.ui.theme.EditBannerActivePill
import org.hermestalk.aac.ui.theme.EditBannerBorder
import org.hermestalk.aac.ui.theme.EditBannerChipTrack
import org.hermestalk.aac.ui.theme.EditBannerContainerDark
import org.hermestalk.aac.ui.theme.EditBannerContainerLight
import org.hermestalk.aac.ui.theme.EditBannerOnActivePill
import org.hermestalk.aac.ui.theme.EditBannerOnContainer
import org.hermestalk.aac.ui.theme.FitzgeraldColorMode
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.ThemeMode
import kotlin.math.roundToInt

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
    onReplayFlipBanner: () -> Unit = onSpeakStrip,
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
    onSaveEditingTileDetails: (displayLabel: String, spokenTextOverride: String?, styleId: String?, launchPackageName: String?, customColorHex: String?, stayInFolder: Boolean?, tileActionType: TileActionType?, actionPayload: String?, countdownSeconds: Int?, visibility: String) -> Unit,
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
    onClearEditingTileImage: () -> Unit = {},
    onDismissTileEditSheet: () -> Unit,
    onPickPictureForAddDialog: (initialQuery: String) -> Unit,
    onTakePhotoForAddDialog: () -> Unit,
    onPickGalleryPhotoForAddDialog: () -> Unit,
    onClearPictureForAddDialog: () -> Unit,
    onCreateTileAtOpenSlot: (displayLabel: String, spokenTextOverride: String?, styleId: String?, isFolder: Boolean, openCreatedFolder: Boolean, launchPackageName: String?, customColorHex: String?, tileActionType: TileActionType?, actionPayload: String?, countdownSeconds: Int?, visibility: String) -> Unit,
    onDismissAddTileDialog: () -> Unit,
    onToggleScreenPinning: () -> Unit,
    onEnableDedicatedHome: () -> Unit,
    onSwitchDefaultHomeApp: () -> Unit,
    onDisableHomeMode: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onRefreshRollbackSnapshots: () -> Unit = {},
    onRestoreRollbackSnapshot: (String) -> Unit = {},
    driveCallbacks: DriveSyncCallbacks = DriveSyncCallbacks(),
    isPdfExportBusy: Boolean,
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    onConfirmImportBackup: () -> Unit,
    onDismissImportPreview: () -> Unit,
    onUnlockCaregiverSession: () -> Unit = {},
    onDismissIncomingExternalFile: () -> Unit = onDismissImportPreview,
    onCopyWebEditorUrl: () -> Unit = {},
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
    onScrollSensitivityChange: (ScrollSensitivity) -> Unit = {},
    onLabelPositionChange: (LabelPosition) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onSoftTapClickChange: (Boolean) -> Unit = {},
    onAutoReturnChange: (Boolean) -> Unit,
    onModelingHaloChange: (Boolean) -> Unit,
    onMessageStripHeightPresetChange: (MessageStripHeightPreset) -> Unit = {},
    onBigFolderBackTileChange: (Boolean) -> Unit = {},
    onShowFolderHeaderBackPillWithBigTileChange: (Boolean) -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit,
    onApplyScreenFeel: (ThemeMode, Boolean) -> Unit = { mode, oled ->
        onThemeModeChange(mode)
        onOledTrueBlackChange(oled)
    },
    onFitzgeraldColorModeChange: (FitzgeraldColorMode) -> Unit = {},
    onCaregiverPresetChange: (String) -> Unit = {},
    onCaregiverExperienceTierChange: (CaregiverExperienceTier) -> Unit = { onCaregiverPresetChange(it.persistedValue) },
    onStartBackgroundNeuralVoiceFromOnboarding: (packId: String, voiceId: String) -> Unit = { _, _ -> },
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
    onPreviewOnboardingVoice: (OnboardingVoicePreviewAction) -> Unit = {},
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
    onSmartGreekGrammarChange: (Boolean) -> Unit = {},
    onLongPressWordFormsChange: (Boolean) -> Unit = {},
    onTileLongPressed: (ObfButton, ObfBoard, Boolean, TileAnchorBounds?) -> Unit = { _, _, _, _ -> },
    onSelectWordForm: (String) -> Unit = {},
    onDismissWordFormsPopover: () -> Unit = {},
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
    onSentenceHistoryEnabledChange: (Boolean) -> Unit = {},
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
    val isReducedMotion = rememberSystemReducedMotion() ||
        (boardset?.profile?.accessFlags?.reducedMotion == true)
    val postWizardRevealState = rememberPostWizardRevealState(
        revealNonce = uiState.postWizardRevealNonce,
        isOnboardingOpen = uiState.isOnboardingOpen,
        isReducedMotion = isReducedMotion
    )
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
    var boardViewportBounds by remember { mutableStateOf<TileAnchorBounds?>(null) }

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
    val configuration = LocalConfiguration.current
    val layoutSpec = CommunicatorLayoutPolicy.resolve(
        smallestScreenWidthDp = configuration.smallestScreenWidthDp,
        screenWidthDp = configuration.screenWidthDp,
        screenHeightDp = configuration.screenHeightDp,
        keyguardFixedGeometry = uiState.settings.keyguardFixedGeometry,
        boardLayoutGeometry = currentBoard?.extHermesLayoutGeometry,
        messageStripHeightPreset = uiState.settings.messageStripHeightPreset
    )
    val activeComposingWord = if (uiState.isKeyboardOpen && !uiState.isEditMode) {
        uiState.keyboardDraft.draftWord
    } else {
        ""
    }
    val canFlipPartnerBanner = CommunicatorLayoutPolicy.canFlipPartnerBanner(
        stripLabels = uiState.stripState.items.map { it.label },
        composingWord = activeComposingWord
    )
    val effectiveReplayFlipBanner: () -> Unit = {
        speakAlertRefreshNonce += 1L
        onReplayFlipBanner()
    }

    val autoRelockTrackingActive by rememberUpdatedState(
        CaregiverLockPolicy.sanitizeAutoRelockMinutes(uiState.settings.caregiverAutoRelockMinutes) > 0 &&
            uiState.settings.requireCaregiverLock &&
            uiState.isCaregiverSessionUnlocked &&
            !uiState.isCaregiverSheetOpen &&
            !uiState.isEditMode
    )
    val trackFirstRunLockHint by rememberUpdatedState(uiState.shouldShowFirstRunLockPointer)

    ProvideGridTouchCoordinator {
    ProvideHoverDwellHost(
        config = activeHoverConfig,
        enabled = !uiState.isEditMode && !uiState.isCaregiverSheetOpen && !uiState.isBannerFlipped && !uiState.isOnboardingOpen
    ) {
    ProvideEditModeDragController(isEditMode = uiState.isEditMode) {
    CompositionLocalProvider(LocalPostWizardRevealState provides postWizardRevealState) {
    Box(modifier = modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .systemGestureExclusion()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            if (autoRelockTrackingActive) {
                                lastBoardInteractionNonce += 1L
                            }
                            if (trackFirstRunLockHint) {
                                lastBoardDownNonce += 1L
                            }
                        }
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (uiState.isCaregiverSheetOpen) {
                        Modifier.clearAndSetSemantics {}
                    } else {
                        Modifier
                    }
                )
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
                val outerPadding = layoutSpec.outerPaddingDp.dp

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
                        val pinBackInCurrent = !uiState.isAtHome && uiState.settings.bigFolderBackTileEnabled
                        val editPages = remember(currentBoard, pinBackInCurrent) {
                            FolderNavigationPolicy.sliceRenderPages(
                                grid = currentBoard.grid,
                                pageRows = currentBoard.extHermesPageRows,
                                pinFolderBackTile = pinBackInCurrent,
                                appendVirtualTrailingPageIfFull = true
                            )
                        }
                        val currentPageHasOpenSlot = FolderNavigationPolicy.pageHasOpenSlot(
                            pages = editPages,
                            pageIndex = uiState.currentBoardPageIndex
                        )
                        val firstOpenSlotPage = FolderNavigationPolicy.findFirstPageWithOpenSlot(editPages)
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

                    // Responsive Top Bar (F85):
                    // - Stage 1 Keyboard Learning Mode (F63): minimal LearningModeTopBar (hides Message Strip).
                    // - PHONE_PORTRAIT (sw < 600dp, portrait): 60dp Message Strip + 48dp accessible utility row.
                    // - PHONE_LANDSCAPE (sw < 600dp, landscape): ultra-compact single-row 54dp top chrome.
                    // - TABLET (sw >= 600dp): unchanged single-row 88dp tablet ergonomics.
                    val isLearningModeActive = uiState.isKeyboardOpen &&
                        !uiState.isEditMode &&
                        uiState.settings.keyboardMode == GreekKeyboardMode.LEARNING
                    val showSymbolMessageStrip = CommunicatorLayoutPolicy.shouldShowSymbolMessageStrip(
                        isKeyboardOpen = uiState.isKeyboardOpen,
                        isEditMode = uiState.isEditMode,
                        keyboardMode = uiState.settings.keyboardMode,
                        hasStripTokens = uiState.stripState.items.isNotEmpty()
                    )

                    if (isLearningModeActive) {
                        LearningModeTopBar(
                            lockState = lockState,
                            holdDurationMs = holdDurationMs,
                            showFirstRunLockPointer = uiState.shouldShowFirstRunLockPointer,
                            showDriveUpdateDot = uiState.driveSync.hasDriveUpdatesAvailable,
                            dismissLockHintNonce = lastBoardDownNonce,
                            onDismissFirstRunLockPointer = onDismissFirstRunLockTip,
                            onBackToBoard = onToggleKeyboard,
                            onSwitchToTypingMode = onToggleKeyboardMode,
                            onHoldUnlocked = onUnlockCaregiverAndOpenSettings,
                            onOpenCaregiverSheet = onOpenCaregiverSheet,
                            onOpenRoutineSwitcher = onOpenRoutineSwitcher,
                            onRelockCaregiverSession = onRelockCaregiverSession
                        )
                    } else if (!showSymbolMessageStrip || MessageStripHeightPreset.usesTwoRowTallChrome(uiState.settings.messageStripHeightPreset)) {
                        TallMessageStripTopChrome(
                            stripState = uiState.stripState,
                            isSpeaking = uiState.isSpeaking,
                            activeSpokenWordIndex = uiState.activeSpokenWordIndex,
                            boardsetDir = boardset.boardsetDir,
                            composingWord = activeComposingWord,
                            stripHeightDp = layoutSpec.messageStripHeightDp,
                            labelPosition = uiState.settings.labelPosition,
                            isCompactPhone = layoutSpec.formFactor == CommunicatorFormFactor.PHONE_PORTRAIT,
                            isUltraCompactLandscape = layoutSpec.formFactor == CommunicatorFormFactor.PHONE_LANDSCAPE,
                            holdToClearDurationMs = clearHoldDurationMs,
                            isReducedMotion = isReducedMotion,
                            isPrivateMode = uiState.settings.sentenceHistoryEnabled && uiState.isPrivateMode,
                            showShareButton = uiState.settings.showStripShareButton,
                            isEditMode = uiState.isEditMode,
                            isKeyboardOpen = uiState.isKeyboardOpen,
                            isExploreMode = uiState.isExploreMode,
                            showMessageStripRow = showSymbolMessageStrip,
                            onSpeak = effectiveSpeakStrip,
                            onStopSpeaking = onStopSpeaking,
                            onBackspace = onBackspace,
                            onClear = onClearStrip,
                            onUndoClear = onUndoClear,
                            onToggleSelectToken = onToggleSelectStripToken,
                            onRemoveTokenAt = onRemoveStripTokenAt,
                            onClearTokenSelection = onClearStripTokenSelection,
                            onToggleFlip = onToggleFlipBanner,
                            onOpenHistory = onOpenHistorySheet,
                            onPlayChime = onPlayAttentionChime,
                            onShareMessage = { showShareMessageSheet = true },
                            onToggleKeyboard = onToggleKeyboard,
                            exploreChipContent = {
                                ExploreModeIndicatorChip(onTurnOff = { onExploreModeChange(false) })
                            },
                            caregiverLockContent = {
                                CaregiverTopBarAccessControl(
                                    lockState = lockState,
                                    holdDurationMs = holdDurationMs,
                                    compact = layoutSpec.formFactor == CommunicatorFormFactor.PHONE_LANDSCAPE,
                                    phoneAccessibleTarget = layoutSpec.isPhone,
                                    showFirstRunLockPointer = uiState.shouldShowFirstRunLockPointer,
                                    showDriveUpdateDot = uiState.driveSync.hasDriveUpdatesAvailable,
                                    dismissLockHintNonce = lastBoardDownNonce,
                                    onDismissFirstRunLockPointer = onDismissFirstRunLockTip,
                                    onHoldUnlocked = onUnlockCaregiverAndOpenSettings,
                                    onOpenSettingsDirect = onOpenCaregiverSheet,
                                    onOpenRoutineSwitcher = onOpenRoutineSwitcher,
                                    onRelock = onRelockCaregiverSession
                                )
                            },
                            modifier = Modifier.postWizardRevealSlot(0)
                        )
                    } else when (layoutSpec.formFactor) {
                        CommunicatorFormFactor.PHONE_PORTRAIT -> {
                            PhonePortraitTopChrome(
                                stripState = uiState.stripState,
                                isSpeaking = uiState.isSpeaking,
                                activeSpokenWordIndex = uiState.activeSpokenWordIndex,
                                boardsetDir = boardset.boardsetDir,
                                composingWord = activeComposingWord,
                                stripHeightDp = layoutSpec.messageStripHeightDp,
                                heightPreset = uiState.settings.messageStripHeightPreset,
                                labelPosition = uiState.settings.labelPosition,
                                holdToClearDurationMs = clearHoldDurationMs,
                                isReducedMotion = isReducedMotion,
                                isPrivateMode = uiState.settings.sentenceHistoryEnabled && uiState.isPrivateMode,
                                showShareButton = uiState.settings.showStripShareButton,
                                isEditMode = uiState.isEditMode,
                                isKeyboardOpen = uiState.isKeyboardOpen,
                                isExploreMode = uiState.isExploreMode,
                                onSpeak = effectiveSpeakStrip,
                                onStopSpeaking = onStopSpeaking,
                                onBackspace = onBackspace,
                                onClear = onClearStrip,
                                onUndoClear = onUndoClear,
                                onToggleSelectToken = onToggleSelectStripToken,
                                onRemoveTokenAt = onRemoveStripTokenAt,
                                onClearTokenSelection = onClearStripTokenSelection,
                                onToggleFlip = onToggleFlipBanner,
                                onOpenHistory = onOpenHistorySheet,
                                onPlayChime = onPlayAttentionChime,
                                onShareMessage = { showShareMessageSheet = true },
                                onToggleKeyboard = onToggleKeyboard,
                                exploreChipContent = {
                                    ExploreModeIndicatorChip(onTurnOff = { onExploreModeChange(false) })
                                },
                                caregiverLockContent = {
                                    CaregiverTopBarAccessControl(
                                        lockState = lockState,
                                        holdDurationMs = holdDurationMs,
                                        compact = true,
                                        phoneAccessibleTarget = true,
                                        showFirstRunLockPointer = uiState.shouldShowFirstRunLockPointer,
                                        showDriveUpdateDot = uiState.driveSync.hasDriveUpdatesAvailable,
                                        dismissLockHintNonce = lastBoardDownNonce,
                                        onDismissFirstRunLockPointer = onDismissFirstRunLockTip,
                                        onHoldUnlocked = onUnlockCaregiverAndOpenSettings,
                                        onOpenSettingsDirect = onOpenCaregiverSheet,
                                        onOpenRoutineSwitcher = onOpenRoutineSwitcher,
                                        onRelock = onRelockCaregiverSession
                                    )
                                },
                                modifier = Modifier.postWizardRevealSlot(0)
                            )
                        }

                        CommunicatorFormFactor.PHONE_LANDSCAPE -> {
                            PhoneLandscapeTopChrome(
                                stripState = uiState.stripState,
                                isSpeaking = uiState.isSpeaking,
                                activeSpokenWordIndex = uiState.activeSpokenWordIndex,
                                boardsetDir = boardset.boardsetDir,
                                composingWord = activeComposingWord,
                                stripHeightDp = layoutSpec.messageStripHeightDp,
                                heightPreset = uiState.settings.messageStripHeightPreset,
                                labelPosition = uiState.settings.labelPosition,
                                holdToClearDurationMs = clearHoldDurationMs,
                                isReducedMotion = isReducedMotion,
                                isPrivateMode = uiState.settings.sentenceHistoryEnabled && uiState.isPrivateMode,
                                showShareButton = uiState.settings.showStripShareButton,
                                isEditMode = uiState.isEditMode,
                                isKeyboardOpen = uiState.isKeyboardOpen,
                                isExploreMode = uiState.isExploreMode,
                                onSpeak = effectiveSpeakStrip,
                                onStopSpeaking = onStopSpeaking,
                                onBackspace = onBackspace,
                                onClear = onClearStrip,
                                onUndoClear = onUndoClear,
                                onToggleSelectToken = onToggleSelectStripToken,
                                onRemoveTokenAt = onRemoveStripTokenAt,
                                onClearTokenSelection = onClearStripTokenSelection,
                                onToggleFlip = onToggleFlipBanner,
                                onOpenHistory = onOpenHistorySheet,
                                onPlayChime = onPlayAttentionChime,
                                onShareMessage = { showShareMessageSheet = true },
                                onToggleKeyboard = onToggleKeyboard,
                                exploreChipContent = {
                                    ExploreModeIndicatorChip(onTurnOff = { onExploreModeChange(false) })
                                },
                                caregiverLockContent = {
                                    CaregiverTopBarAccessControl(
                                        lockState = lockState,
                                        holdDurationMs = holdDurationMs,
                                        compact = true,
                                        phoneAccessibleTarget = true,
                                        showFirstRunLockPointer = uiState.shouldShowFirstRunLockPointer,
                                        showDriveUpdateDot = uiState.driveSync.hasDriveUpdatesAvailable,
                                        dismissLockHintNonce = lastBoardDownNonce,
                                        onDismissFirstRunLockPointer = onDismissFirstRunLockTip,
                                        onHoldUnlocked = onUnlockCaregiverAndOpenSettings,
                                        onOpenSettingsDirect = onOpenCaregiverSheet,
                                        onOpenRoutineSwitcher = onOpenRoutineSwitcher,
                                        onRelock = onRelockCaregiverSession
                                    )
                                },
                                modifier = Modifier.postWizardRevealSlot(0)
                            )
                        }

                        CommunicatorFormFactor.TABLET -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .postWizardRevealSlot(0)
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
                                        isPrivateMode = uiState.settings.sentenceHistoryEnabled && uiState.isPrivateMode,
                                        showShareButton = uiState.settings.showStripShareButton,
                                        onShareMessage = { showShareMessageSheet = true },
                                        isCompactPhone = false,
                                        stripHeightDp = layoutSpec.messageStripHeightDp,
                                        heightPreset = uiState.settings.messageStripHeightPreset,
                                        labelPosition = uiState.settings.labelPosition,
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
                                        showDriveUpdateDot = uiState.driveSync.hasDriveUpdatesAvailable,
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

                    Spacer(modifier = Modifier.height(layoutSpec.topChromeBottomSpacingDp.dp))

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val rect = coords.boundsInWindow()
                                boardViewportBounds = TileAnchorBounds(
                                    left = rect.left.roundToInt(),
                                    top = rect.top.roundToInt(),
                                    right = rect.right.roundToInt(),
                                    bottom = rect.bottom.roundToInt()
                                )
                            }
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
                                canFlipBanner = canFlipPartnerBanner,
                                onToggleFlipBanner = onToggleFlipBanner,
                                onKeyPressed = onKeyboardKeyPressed,
                                onSpacePressed = onKeyboardSpacePressed,
                                onSpeakAll = effectiveSpeakStrip,
                                onSuggestionTapped = onAutocompleteSuggestionTapped,
                                onQuickPhraseTapped = onQuickPhraseTapped,
                                onReplayLearningLetter = onReplayLearningLetter,
                                onToggleLayout = onToggleKeyboardLayout,
                                onToggleMode = onToggleKeyboardMode,
                                onToggleLanguage = onToggleKeyboardLanguage,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else when (layoutSpec.pinnedCorePlacement) {
                            PinnedCorePlacement.BOTTOM_DOCK -> {
                                // Phone portrait (F85): 100%-width Fringe Grid above fixed thumb-zone Pinned Core dock
                                Column(modifier = Modifier.fillMaxSize()) {
                                    FringeGridPane(
                                        board = currentBoard,
                                        isAtHome = uiState.isAtHome,
                                        savedPageIndex = uiState.currentBoardPageIndex,
                                        manifest = boardset.manifest,
                                        styleCatalog = boardset.styles,
                                        boardsetDir = boardset.boardsetDir,
                                        pagingMode = uiState.settings.pagingMode,
                                        scrollSensitivity = uiState.settings.scrollSensitivity,
                                        globalLabelPosition = uiState.settings.labelPosition,
                                        onTileTapped = { btn -> onTileTapped(btn, currentBoard, false) },
                                        onTileLongPressed = if (GreekWordFormsProvider.isLongPressPopoverAllowed(
                                                uiState.settings.longPressWordFormsEnabled,
                                                uiState.settings.touchActivationMode,
                                                uiState.isEditMode
                                            )
                                        ) {
                                            { btn, bounds -> onTileLongPressed(btn, currentBoard, false, bounds) }
                                        } else {
                                            null
                                        },
                                        onNavigateBack = onNavigateBack,
                                        onPageChanged = { pageIdx ->
                                            onBoardPageChanged(currentBoard.id, pageIdx)
                                        },
                                        isPortrait = true,
                                        isPhone = layoutSpec.isPhone,
                                        keyguardFixedGeometry = uiState.settings.keyguardFixedGeometry,
                                        bigFolderBackTileEnabled = uiState.settings.bigFolderBackTileEnabled,
                                        showFolderHeaderBackPillWithBigTile = uiState.settings.showFolderHeaderBackPillWithBigTile,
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
                                        fixedCellGapDp = layoutSpec.cellGapDp,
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

                                    if (pinnedCore != null) {
                                        Spacer(modifier = Modifier.height(layoutSpec.paneSpacingDp.dp))
                                        PinnedCorePane(
                                            coreBoard = pinnedCore,
                                            manifest = boardset.manifest,
                                            styleCatalog = boardset.styles,
                                            boardsetDir = boardset.boardsetDir,
                                            globalLabelPosition = uiState.settings.labelPosition,
                                            onTileTapped = { btn -> onTileTapped(btn, pinnedCore, true) },
                                            onTileLongPressed = if (GreekWordFormsProvider.isLongPressPopoverAllowed(
                                                    uiState.settings.longPressWordFormsEnabled,
                                                    uiState.settings.touchActivationMode,
                                                    uiState.isEditMode
                                                )
                                            ) {
                                                { btn, bounds -> onTileLongPressed(btn, pinnedCore, true, bounds) }
                                            } else {
                                                null
                                            },
                                            isHorizontalStrip = true,
                                            isPhoneBottomDock = true,
                                            phoneDockSingleRow = layoutSpec.pinnedCoreDockSingleRow,
                                            phoneDockRowHeightDp = layoutSpec.pinnedCoreDockRowHeightDp,
                                            tileSymbolOverrides = uiState.tileSymbolOverrides,
                                            tileVisibilityOverrides = uiState.tileVisibilityOverrides,
                                            isEditMode = uiState.isEditMode,
                                            isExploreMode = uiState.isExploreMode,
                                            modelingHaloTileId = uiState.modelingHaloTileId,
                                            pathwaySpotlightTileId = pathwayCoreTileId,
                                            isAnySpotlightActive = isAnySpotlightActive,
                                            isReducedMotion = isReducedMotion,
                                            touchConfig = activeTouchConfig,
                                            fixedCellGapDp = layoutSpec.cellGapDp,
                                            fixedPanePaddingDp = layoutSpec.corePanePaddingDp,
                                            activeTileCountdowns = uiState.activeTileCountdowns,
                                            onResetTileCountdown = onResetTileCountdown,
                                            onReorderTile = onReorderTile,
                                            onEmptySlotTapped = { r, c -> onEmptySlotTapped(pinnedCore.id, r, c) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .postWizardRevealSlot(1)
                                        )
                                    }
                                }
                            }

                            PinnedCorePlacement.TOP_STRIP -> {
                                // Tablet portrait: unchanged horizontal Pinned Core strip above full-width Fringe Grid
                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (pinnedCore != null) {
                                        PinnedCorePane(
                                            coreBoard = pinnedCore,
                                            manifest = boardset.manifest,
                                            styleCatalog = boardset.styles,
                                            boardsetDir = boardset.boardsetDir,
                                            globalLabelPosition = uiState.settings.labelPosition,
                                            onTileTapped = { btn -> onTileTapped(btn, pinnedCore, true) },
                                            onTileLongPressed = if (GreekWordFormsProvider.isLongPressPopoverAllowed(
                                                    uiState.settings.longPressWordFormsEnabled,
                                                    uiState.settings.touchActivationMode,
                                                    uiState.isEditMode
                                                )
                                            ) {
                                                { btn, bounds -> onTileLongPressed(btn, pinnedCore, true, bounds) }
                                            } else {
                                                null
                                            },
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
                                            fixedCellGapDp = layoutSpec.cellGapDp,
                                            fixedPanePaddingDp = layoutSpec.corePanePaddingDp,
                                            activeTileCountdowns = uiState.activeTileCountdowns,
                                            onResetTileCountdown = onResetTileCountdown,
                                            onReorderTile = onReorderTile,
                                            onEmptySlotTapped = { r, c -> onEmptySlotTapped(pinnedCore.id, r, c) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .postWizardRevealSlot(1)
                                        )
                                        Spacer(modifier = Modifier.height(layoutSpec.paneSpacingDp.dp))
                                    }

                                    FringeGridPane(
                                        board = currentBoard,
                                        isAtHome = uiState.isAtHome,
                                        savedPageIndex = uiState.currentBoardPageIndex,
                                        manifest = boardset.manifest,
                                        styleCatalog = boardset.styles,
                                        boardsetDir = boardset.boardsetDir,
                                        pagingMode = uiState.settings.pagingMode,
                                        scrollSensitivity = uiState.settings.scrollSensitivity,
                                        globalLabelPosition = uiState.settings.labelPosition,
                                        onTileTapped = { btn -> onTileTapped(btn, currentBoard, false) },
                                        onTileLongPressed = if (GreekWordFormsProvider.isLongPressPopoverAllowed(
                                                uiState.settings.longPressWordFormsEnabled,
                                                uiState.settings.touchActivationMode,
                                                uiState.isEditMode
                                            )
                                        ) {
                                            { btn, bounds -> onTileLongPressed(btn, currentBoard, false, bounds) }
                                        } else {
                                            null
                                        },
                                        onNavigateBack = onNavigateBack,
                                        onPageChanged = { pageIdx ->
                                            onBoardPageChanged(currentBoard.id, pageIdx)
                                        },
                                        isPortrait = true,
                                        isPhone = layoutSpec.isPhone,
                                        keyguardFixedGeometry = uiState.settings.keyguardFixedGeometry,
                                        bigFolderBackTileEnabled = uiState.settings.bigFolderBackTileEnabled,
                                        showFolderHeaderBackPillWithBigTile = uiState.settings.showFolderHeaderBackPillWithBigTile,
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
                                        fixedCellGapDp = layoutSpec.cellGapDp,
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
                            }

                            PinnedCorePlacement.LEFT_RAIL -> {
                                // Tablet landscape (0.32f rail) & Phone landscape (0.26f rail): Pinned Core (left) + Fringe Grid (right)
                                val coreRailWeight = layoutSpec.pinnedCoreRailWeight
                                Row(modifier = Modifier.fillMaxSize()) {
                                    if (pinnedCore != null) {
                                        PinnedCorePane(
                                            coreBoard = pinnedCore,
                                            manifest = boardset.manifest,
                                            styleCatalog = boardset.styles,
                                            boardsetDir = boardset.boardsetDir,
                                            globalLabelPosition = uiState.settings.labelPosition,
                                            onTileTapped = { btn -> onTileTapped(btn, pinnedCore, true) },
                                            onTileLongPressed = if (GreekWordFormsProvider.isLongPressPopoverAllowed(
                                                    uiState.settings.longPressWordFormsEnabled,
                                                    uiState.settings.touchActivationMode,
                                                    uiState.isEditMode
                                                )
                                            ) {
                                                { btn, bounds -> onTileLongPressed(btn, pinnedCore, true, bounds) }
                                            } else {
                                                null
                                            },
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
                                            fixedCellGapDp = layoutSpec.cellGapDp,
                                            fixedPanePaddingDp = layoutSpec.corePanePaddingDp,
                                            activeTileCountdowns = uiState.activeTileCountdowns,
                                            onResetTileCountdown = onResetTileCountdown,
                                            onReorderTile = onReorderTile,
                                            onEmptySlotTapped = { r, c -> onEmptySlotTapped(pinnedCore.id, r, c) },
                                            modifier = Modifier
                                                .weight(coreRailWeight)
                                                .fillMaxHeight()
                                                .postWizardRevealSlot(1)
                                        )
                                        Spacer(modifier = Modifier.width(layoutSpec.paneSpacingDp.dp))
                                    }

                                    FringeGridPane(
                                        board = currentBoard,
                                        isAtHome = uiState.isAtHome,
                                        savedPageIndex = uiState.currentBoardPageIndex,
                                        manifest = boardset.manifest,
                                        styleCatalog = boardset.styles,
                                        boardsetDir = boardset.boardsetDir,
                                        pagingMode = uiState.settings.pagingMode,
                                        scrollSensitivity = uiState.settings.scrollSensitivity,
                                        globalLabelPosition = uiState.settings.labelPosition,
                                        onTileTapped = { btn -> onTileTapped(btn, currentBoard, false) },
                                        onTileLongPressed = if (GreekWordFormsProvider.isLongPressPopoverAllowed(
                                                uiState.settings.longPressWordFormsEnabled,
                                                uiState.settings.touchActivationMode,
                                                uiState.isEditMode
                                            )
                                        ) {
                                            { btn, bounds -> onTileLongPressed(btn, currentBoard, false, bounds) }
                                        } else {
                                            null
                                        },
                                        onNavigateBack = onNavigateBack,
                                        onPageChanged = { pageIdx ->
                                            onBoardPageChanged(currentBoard.id, pageIdx)
                                        },
                                        isPortrait = false,
                                        isPhone = layoutSpec.isPhone,
                                        keyguardFixedGeometry = uiState.settings.keyguardFixedGeometry,
                                        bigFolderBackTileEnabled = uiState.settings.bigFolderBackTileEnabled,
                                        showFolderHeaderBackPillWithBigTile = uiState.settings.showFolderHeaderBackPillWithBigTile,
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
                                        fixedCellGapDp = layoutSpec.cellGapDp,
                                        activeTileCountdowns = uiState.activeTileCountdowns,
                                        onResetTileCountdown = onResetTileCountdown,
                                        onReorderTile = onReorderTile,
                                        onQuickAddInFolder = { folderId -> onOpenQuickAddWord(folderId) },
                                        canEnterEditDirectly = uiState.caregiverLockState.canOpenSettingsDirectly,
                                        caregiverHoldDurationMs = holdDurationMs,
                                        onEnterEditModeDirectly = onEnterEditMode,
                                        onHoldUnlockAndEnterEditMode = onUnlockAndEnterEditMode,
                                        modifier = Modifier
                                            .weight(if (pinnedCore != null) 1f - coreRailWeight else 1f)
                                            .fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        if (uiState.isBannerFlipped && canFlipPartnerBanner) {
            FlippedBannerOverlay(
                items = uiState.stripState.items,
                composingWord = activeComposingWord,
                isSpeaking = uiState.isSpeaking,
                activeSpokenWordIndex = uiState.activeSpokenWordIndex,
                onReplay = effectiveReplayFlipBanner,
                onStopSpeaking = onStopSpeaking,
                onDismiss = onDismissFlipBanner
            )
        }

        val incomingBoardFileOverlay: @Composable () -> Unit = {
            IncomingBoardFileOverlayHost(
                isCaregiverSheetOpen = uiState.isCaregiverSheetOpen,
                caregiverLockState = uiState.caregiverLockState,
                holdDurationMs = holdDurationMs,
                pendingImportPreview = uiState.pendingImportPreview,
                pendingCommercialRedirect = uiState.pendingCommercialFormatRedirect,
                onUnlockCaregiverSession = onUnlockCaregiverSession,
                onConfirmImportBackup = onConfirmImportBackup,
                onDismissImportPreview = onDismissImportPreview,
                onOpenWebEditorUrl = { onOpenExternalUrl(IncomingBoardFileClassifier.WEB_EDITOR_URL) },
                onCopyWebEditorUrl = onCopyWebEditorUrl,
                onDismissIncomingExternalFile = onDismissIncomingExternalFile
            )
        }

        if (uiState.isCaregiverSheetOpen) {
            CaregiverSettingsScreen(
                selectedTab = uiState.caregiverSettingsTab,
                settings = uiState.settings,
                isExploreMode = uiState.isExploreMode,
                isPrivateMode = uiState.settings.sentenceHistoryEnabled && uiState.isPrivateMode,
                isReducedMotion = isReducedMotion,
                activeStarterId = uiState.boardset?.profile?.activeStarterId ?: "starter_el_l2_4x5",
                activeBoardName = uiState.activeUserBoard?.name
                    ?: uiState.currentBoard?.name
                    ?: "",
                myBoards = uiState.myBoards,
                activeUserBoardId = uiState.activeUserBoardId,
                savedRoutines = uiState.savedRoutines,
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
                rollbackSnapshots = uiState.rollbackSnapshots,
                driveSync = uiState.driveSync,
                driveCallbacks = driveCallbacks,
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
                onSaveCurrentBoardAsRoutine = onSaveCurrentBoardAsRoutine,
                onSwitchSavedRoutine = onSwitchSavedRoutine,
                onDeleteSavedRoutine = onDeleteSavedRoutine,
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
                onRefreshRollbackSnapshots = onRefreshRollbackSnapshots,
                onRestoreRollbackSnapshot = onRestoreRollbackSnapshot,
                onExportPdf = onExportPdf,
                onResetToDefaultBoard = onResetToDefaultBoard,
                onBrowseSymbols = onBrowseSymbols,
                onStartSymbolPackDownload = onStartSymbolPackDownload,
                onCancelSymbolPackDownload = onCancelSymbolPackDownload,
                onDeleteSymbolPack = onDeleteSymbolPack,
                onApplySymbolPackToBoard = onApplySymbolPackToBoard,
                onUndoBatchSymbolApply = onUndoBatchSymbolApply,
                onDismissBatchApplySummary = onDismissBatchApplySummary,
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
                onSmartGreekGrammarChange = onSmartGreekGrammarChange,
                onLongPressWordFormsChange = onLongPressWordFormsChange,
                onTestGreekVoice = onTestGreekVoice,
                onTestEnglishVoice = onTestEnglishVoice,
                showWhatsNewBanner = uiState.showWhatsNewBanner,
                appUpdateState = uiState.appUpdateState,
                onDismissWhatsNewBanner = onDismissWhatsNewBanner,
                onCheckForUpdates = onCheckForUpdates,
                onStartUpdateDownload = onStartUpdateDownload,
                onCompleteAppUpdate = onCompleteAppUpdate,
                onOpenExternalUrl = onOpenExternalUrl,
                overlayContent = incomingBoardFileOverlay
            )
        } else {
            incomingBoardFileOverlay()
        }

        uiState.wordFormsPopoverTarget?.let { popover ->
            WordFormsPopover(
                baseLabel = popover.button.label,
                options = popover.options,
                tileAnchorBounds = popover.anchorBounds,
                safeViewportBounds = boardViewportBounds,
                onSelectForm = onSelectWordForm,
                onDismiss = onDismissWordFormsPopover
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
                sentenceHistoryEnabled = uiState.settings.sentenceHistoryEnabled,
                requireCaregiverUnlockToEnableHistory = !uiState.caregiverLockState.canOpenSettingsDirectly,
                caregiverHoldDurationMs = uiState.boardset?.profile?.lock?.holdMs ?: 2000,
                onEnableSentenceHistory = { onSentenceHistoryEnabledChange(true) },
                isPrivateMode = uiState.settings.sentenceHistoryEnabled && uiState.isPrivateMode,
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
                caregiverTier = uiState.settings.caregiverTier,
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
                onClearTileImage = onClearEditingTileImage,
                onResetToDefaultIcon = onResetTileSymbol,
                onDeleteTile = onDeleteEditingTile,
                onDismiss = onDismissTileEditSheet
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
                savedRoutines = uiState.savedRoutines,
                isBusy = uiState.isBackupBusy,
                onSelectBoard = onActivateUserBoard,
                onSwitchSavedRoutine = onSwitchSavedRoutine,
                onSaveCurrentAsRoutine = onSaveCurrentBoardAsRoutine,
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

    val addSlotTarget = uiState.addTileSlotTarget
    if (addSlotTarget != null) {
        AddTileDialog(
            slot = addSlotTarget,
            onPickPicture = onPickPictureForAddDialog,
            onTakePhoto = onTakePhotoForAddDialog,
            onPickGalleryPhoto = onPickGalleryPhotoForAddDialog,
            onClearPicture = onClearPictureForAddDialog,
            onPreviewSoundEffect = onPreviewSoundEffect,
            onPreviewSystemMacro = onPreviewSystemMacro,
            onCreate = onCreateTileAtOpenSlot,
            onDismiss = onDismissAddTileDialog
        )
    }

    if (uiState.isOnboardingOpen && boardset != null) {
        OnboardingWizardDialog(
            currentStarterId = boardset.profile.activeStarterId,
            activeTier = uiState.settings.caregiverTier,
            requireCaregiverLock = uiState.settings.requireCaregiverLock,
            themeMode = uiState.settings.themeMode,
            oledTrueBlack = uiState.settings.oledTrueBlack,
            voiceStatus = uiState.voiceStatus,
            pocketGreekPackState = uiState.pocketPackState,
            pocketEnglishPackState = uiState.pocketEnglishPackState,
            isPocketRamEligible = uiState.isPocketRamEligible,
            personalDrafts = uiState.onboardingPersonalDrafts,
            boardsetDir = boardset.boardsetDir,
            onSelectCaregiverTier = onCaregiverExperienceTierChange,
            onRequireCaregiverLockChange = onRequireCaregiverLockChange,
            onApplyScreenFeel = onApplyScreenFeel,
            onStartBackgroundNeuralVoice = onStartBackgroundNeuralVoiceFromOnboarding,
            onSelectStarterLevel = onSelectOnboardingStarterLevel,
            onPreviewOnboardingVoice = onPreviewOnboardingVoice,
            onRestoreBackupFromOnboarding = onRestoreBackupFromOnboarding,
            onPersonalWordChanged = onOnboardingPersonalWordChanged,
            onPersonalPickPhoto = onOnboardingPersonalPickPhoto,
            onPersonalClearPhoto = onOnboardingPersonalClearPhoto,
            onCompleteWithPersonalizations = onCompleteOnboarding,
            onSkip = onSkipOnboarding
        )
    }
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
    val isDark = LocalIsDarkTheme.current
    val bannerBg = if (isDark) EditBannerContainerDark else EditBannerContainerLight
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = bannerBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, EditBannerBorder),
        tonalElevation = 0.dp,
        shadowElevation = if (isDark) 0.dp else 2.dp,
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
                    tint = EditBannerActivePill,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.edit_mode_banner),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = EditBannerOnContainer
                )
            }

            // F81: Symmetrical Swap vs. Shift segmented pill aligned in height with Undo & Done
            val pillShape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp)
            Surface(
                shape = pillShape,
                color = EditBannerChipTrack,
                border = androidx.compose.foundation.BorderStroke(1.dp, EditBannerBorder),
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .height(40.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(3.dp)
                ) {
                    val swapSelected = reorderMode == TileDragReorderMode.SWAP
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(pillShape)
                            .background(if (swapSelected) EditBannerActivePill else Color.Transparent)
                            .clickable(role = Role.RadioButton) {
                                onReorderModeChange(TileDragReorderMode.SWAP)
                            }
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.edit_reorder_mode_swap),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (swapSelected) EditBannerOnActivePill else EditBannerOnContainer
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxHeight()
                            .clip(pillShape)
                            .background(if (!swapSelected) EditBannerActivePill else Color.Transparent)
                            .clickable(role = Role.RadioButton) {
                                onReorderModeChange(TileDragReorderMode.SHIFT)
                            }
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.edit_reorder_mode_shift),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (!swapSelected) EditBannerOnActivePill else EditBannerOnContainer
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onUndoReorder,
                enabled = canUndoReorder,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (canUndoReorder) EditBannerActivePill.copy(alpha = 0.7f) else EditBannerBorder
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = EditBannerChipTrack,
                    contentColor = EditBannerOnContainer,
                    disabledContainerColor = EditBannerChipTrack.copy(alpha = 0.45f),
                    disabledContentColor = EditBannerOnContainer.copy(alpha = 0.48f)
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .height(40.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.edit_reorder_undo))
            }

            if (showAddTileJump) {
                OutlinedButton(
                    onClick = onJumpToAddTilePage,
                    border = androidx.compose.foundation.BorderStroke(1.dp, EditBannerActivePill.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = EditBannerChipTrack,
                        contentColor = EditBannerOnContainer
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .height(40.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.edit_mode_add_tile_shortcut))
                }
            }

            Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EditBannerActivePill,
                    contentColor = EditBannerOnActivePill
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .height(40.dp)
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
    showDriveUpdateDot: Boolean = false,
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
            showDriveUpdateDot = showDriveUpdateDot,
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
    phoneAccessibleTarget: Boolean = false,
    showFirstRunLockPointer: Boolean = false,
    showDriveUpdateDot: Boolean = false,
    dismissLockHintNonce: Long = 0L,
    onDismissFirstRunLockPointer: () -> Unit = {},
    onHoldUnlocked: () -> Unit,
    onOpenSettingsDirect: () -> Unit,
    onOpenRoutineSwitcher: () -> Unit = {},
    onRelock: () -> Unit
) {
    val accessibleButtonSize = if (phoneAccessibleTarget) 48.dp else if (compact) 38.dp else 44.dp
    when (lockState.topBarUiState) {
        TopBarLockUiState.HOLD_TO_UNLOCK -> {
            CaregiverHoldLockOverlayButton(
                holdDurationMs = holdDurationMs,
                showFirstRunPointer = showFirstRunLockPointer,
                dismissHintNonce = dismissLockHintNonce,
                onUnlocked = onHoldUnlocked,
                onDismissFirstRunPointer = onDismissFirstRunLockPointer,
                showDriveUpdateDot = showDriveUpdateDot,
                modifier = if (phoneAccessibleTarget) {
                    Modifier.size(48.dp)
                } else if (compact) {
                    Modifier.size(38.dp)
                } else {
                    Modifier
                }
            )
        }

        TopBarLockUiState.UNLOCKED_CONTROLS -> {
            val pillHeight = if (phoneAccessibleTarget) 44.dp else if (compact) 38.dp else 44.dp
            val iconSize = if (compact && !phoneAccessibleTarget) 18.dp else 20.dp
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
                        modifier = Modifier.size(if (compact && !phoneAccessibleTarget) 32.dp else 38.dp)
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
                        modifier = Modifier.size(if (compact && !phoneAccessibleTarget) 32.dp else 38.dp)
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
                                vertical = if (compact) 6.dp else 6.dp
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.caregiver_relock_cd),
                                tint = Color.White,
                                modifier = Modifier.size(if (compact && !phoneAccessibleTarget) 15.dp else 16.dp)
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
                    modifier = Modifier.size(accessibleButtonSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = stringResource(R.string.board_switcher_title),
                        modifier = Modifier.size(if (compact && !phoneAccessibleTarget) 19.dp else 22.dp)
                    )
                }
                Box {
                    FilledTonalIconButton(
                        onClick = onOpenSettingsDirect,
                        shape = CircleShape,
                        modifier = Modifier.size(accessibleButtonSize)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.settings_title),
                            modifier = Modifier.size(if (compact && !phoneAccessibleTarget) 19.dp else 22.dp)
                        )
                    }
                    if (showDriveUpdateDot) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp)
                                .size(8.dp)
                        ) {}
                    }
                }
            }
        }
    }
}
