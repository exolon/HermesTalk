package org.hermestalk.aac.ui.state

import org.hermestalk.aac.audio.GreekVoiceInfo
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.PocketEnglishVoicePresets
import org.hermestalk.aac.audio.PocketFallbackNotice
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.PrewarmProgress
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.board.GuidedPathwayState
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.board.SavedRoutineSnapshot
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileCountdownState
import org.hermestalk.aac.board.TileDragReorderMode
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.repository.CommercialAacFormat
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.ObzImportPreview
import org.hermestalk.aac.data.repository.OnboardingPersonalDraft
import org.hermestalk.aac.data.repository.OnboardingPersonalizer
import org.hermestalk.aac.data.repository.RollbackSnapshotEntry
import org.hermestalk.aac.data.repository.SentenceHistoryData
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.drive.DriveSyncUiState
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyboardDraftState
import org.hermestalk.aac.keyboard.KeyboardLanguage
import org.hermestalk.aac.language.el.GreekWordFormOption
import org.hermestalk.aac.symbols.BatchApplyProgress
import org.hermestalk.aac.symbols.BatchApplySummary
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.ui.components.HoverDwellConfig
import org.hermestalk.aac.ui.components.PageScrollRequest
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.theme.FitzgeraldColorMode
import org.hermestalk.aac.ui.theme.ThemeMode
import org.hermestalk.aac.update.AppUpdateState

enum class LabelPosition {
    ABOVE,
    BELOW
}

enum class FolderTransitionDirection {
    NONE,
    ENTER_FOLDER,
    RETURN_HOME
}

enum class CaregiverSettingsTab {
    BOARDS_DISPLAY,
    VOICE_AUDIO,
    TOUCH_ACCESS,
    LOCK_KIOSK,
    BACKUP_PRINT,
    APP_GUIDE
}

enum class SymbolPickerPurpose {
    BROWSE_ONLY,
    EDIT_EXISTING_TILE,
    ADD_NEW_TILE
}

enum class BackupFeedbackKind {
    EXPORT_SUCCESS,
    IMPORT_SUCCESS,
    RESET_SUCCESS,
    STARTER_SWITCH_SUCCESS,
    ROUTINE_SWITCH_SUCCESS,
    ROUTINE_SAVED_SUCCESS,
    ROLLBACK_RESTORE_SUCCESS,
    ERROR_ZIP_SLIP,
    ERROR_TOO_LARGE,
    ERROR_INVALID_FORMAT,
    ERROR_IO
}

data class PendingCommercialFormatRedirect(
    val format: CommercialAacFormat,
    val displayName: String? = null
)

enum class IncomingFileNoticeKind {
    UNSUPPORTED_FILE,
    IMPORT_SUCCESS,
    ERROR_ZIP_SLIP,
    ERROR_TOO_LARGE,
    ERROR_INVALID_FORMAT,
    ERROR_IO
}

/**
 * Pure helper ensuring the Voices & Speech tab renders ONLY the single selected engine's panel (T15).
 */
object VoiceEngineTabPolicy {
    val supportedEngines: List<String> = listOf(
        SpeechEngineId.SYSTEM,
        SpeechEngineId.SUPERTONIC,
        SpeechEngineId.POCKET_GREEK,
        SpeechEngineId.POCKET_ENGLISH
    )

    fun resolveVisiblePanel(selectedTabEngineId: String?, activeEngineId: String): String {
        if (selectedTabEngineId != null && selectedTabEngineId in supportedEngines) {
            return selectedTabEngineId
        }
        return if (activeEngineId in supportedEngines) activeEngineId else SpeechEngineId.SYSTEM
    }

    fun shouldActivateOnSelect(
        engineId: String,
        isSupertonicInstalled: Boolean,
        isPocketInstalled: Boolean,
        isPocketRamEligible: Boolean,
        isPocketEnglishInstalled: Boolean = false,
        pocketRuntimeFallbackActive: Boolean = false
    ): Boolean = when (engineId) {
        SpeechEngineId.SYSTEM -> true
        SpeechEngineId.SUPERTONIC -> isSupertonicInstalled
        SpeechEngineId.POCKET_GREEK -> isPocketInstalled && !pocketRuntimeFallbackActive
        SpeechEngineId.POCKET_ENGLISH -> isPocketEnglishInstalled && !pocketRuntimeFallbackActive
        else -> false
    }
}

data class EditingTileTarget(
    val boardId: String,
    val buttonId: String,
    val tileLabel: String,
    val vocalization: String? = null,
    val styleId: String? = null,
    val customBorderColorHex: String? = null,
    val isFolder: Boolean = false,
    val linkedFolderBoardId: String? = null,
    val launchPackageName: String? = null,
    val isCurrentlyHidden: Boolean = false,
    val visibility: String = if (isCurrentlyHidden) ObfButton.Visibility.HIDDEN_SLOT else ObfButton.Visibility.VISIBLE,
    val hasCustomSymbol: Boolean = false,
    val tileImagePath: String? = null,
    val iconKey: String? = null,
    val soundPath: String? = null,
    val stayInFolder: Boolean = false,
    val isInsideFolder: Boolean = false,
    val tileActionType: TileActionType = TileActionType.SPEAK_TEXT,
    val actionPayload: String? = null,
    val countdownSeconds: Int? = null
)

data class QuickAddWordState(
    val isOpen: Boolean = false,
    val wordText: String = "",
    val targetBoardId: String? = null,
    val symbolSuggestions: List<SymbolSearchHit> = emptyList(),
    val isSearchingSymbols: Boolean = false,
    val selectedSymbol: SymbolSearchHit? = null,
    val isSymbolManuallySelected: Boolean = false,
    val selectedLocalPhotoPath: String? = null,
    val styleId: String? = null,
    val customColorHex: String? = null
)

data class AddTileSlotTarget(
    val boardId: String,
    val row: Int,
    val col: Int,
    val selectedSymbol: SymbolSearchHit? = null,
    val selectedLocalPhotoPath: String? = null
)

data class SymbolPickerState(
    val isOpen: Boolean = false,
    val purpose: SymbolPickerPurpose = SymbolPickerPurpose.BROWSE_ONLY,
    val editingTarget: EditingTileTarget? = null,
    val query: String = "",
    val packFilter: String? = null,
    val results: List<SymbolSearchHit> = emptyList(),
    val isSearching: Boolean = false
) {
    val isBrowseOnly: Boolean
        get() = purpose == SymbolPickerPurpose.BROWSE_ONLY
}

data class WordFormsPopoverState(
    val sourceBoard: ObfBoard,
    val button: ObfButton,
    val isFromCorePane: Boolean,
    val options: List<GreekWordFormOption>,
    val anchorBounds: TileAnchorBounds? = null
)

data class CaregiverRuntimeSettings(
    val pagingMode: PagingMode = PagingMode.VERTICAL_SNAP,
    val scrollSensitivity: ScrollSensitivity = ScrollSensitivity.STANDARD,
    val labelPosition: LabelPosition = LabelPosition.BELOW,
    val speakOnTap: Boolean = true,
    val softTapClickEnabled: Boolean = false,
    val autoReturnEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val oledTrueBlack: Boolean = false,
    val fitzgeraldColorMode: FitzgeraldColorMode = FitzgeraldColorMode.ACCENT_BAND,
    val caregiverPreset: String = CaregiverExperienceTier.FIRST_TIME.persistedValue,
    val hasUnlockedSettingsOnce: Boolean = true,
    val fullScreenHideStatusBar: Boolean = true,
    val folderNavSoundEnabled: Boolean = true,
    val keyboardLayout: GreekKeyboardLayout = GreekKeyboardLayout.QWERTY,
    val keyboardMode: GreekKeyboardMode = GreekKeyboardMode.TYPING,
    val keyboardSpeakWordOnSpace: Boolean = true,
    val keyboardUppercaseKeycaps: Boolean = true,
    val modelingHaloEnabled: Boolean = false,
    val messageStripHeightPreset: MessageStripHeightPreset = MessageStripHeightPreset.STANDARD,
    val bigFolderBackTileEnabled: Boolean = false,
    val showFolderHeaderBackPillWithBigTile: Boolean = false,
    val sentenceHistoryEnabled: Boolean = false,
    val touchActivationMode: TouchActivationMode = TouchActivationMode.ON_TAP,
    val touchHoldDurationMs: Int = TouchActivationMode.DEFAULT_HOLD_DURATION_MS,
    val requireCaregiverLock: Boolean = true,
    val caregiverAutoRelockMinutes: Int = 0,
    val showStripShareButton: Boolean = false,
    val deviceAlertsEnabled: Boolean = true,
    val driveAutoCheckWifiOnly: Boolean = true,
    val keyguardFixedGeometry: Boolean = false,
    val speechRate: Float = TtsSpeaker.DEFAULT_SPEECH_RATE,
    val speechPitch: Float = TtsSpeaker.DEFAULT_SPEECH_PITCH,
    val speechEngineId: String = SpeechEngineId.SYSTEM,
    val neuralSpeakerId: Int = 0,
    val pocketVoiceId: String = PocketVoicePresets.DEFAULT_VOICE_ID,
    val pocketEnglishVoiceId: String = PocketEnglishVoicePresets.DEFAULT_VOICE_ID,
    val dualChannelAudioPreviewEnabled: Boolean = false,
    val smartGreekGrammarEnabled: Boolean = true,
    val longPressWordFormsEnabled: Boolean = false,
    val pointerHoverHighlightEnabled: Boolean = true,
    val hoverDwellActivationEnabled: Boolean = false,
    val hoverDwellDurationMs: Int = HoverDwellConfig.DEFAULT_DWELL_MS,
    val hoverSaccadeGraceMs: Int = HoverDwellConfig.DEFAULT_SACCADE_GRACE_MS
) {
    val caregiverTier: CaregiverExperienceTier
        get() = CaregiverExperienceTier.fromPersisted(caregiverPreset)
}

data class CommunicatorUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val boardset: LoadedBoardset? = null,
    val boardStack: List<String> = emptyList(),
    val folderTransitionDirection: FolderTransitionDirection = FolderTransitionDirection.NONE,
    val autoReturnHighlightedTileId: String? = null,
    val modelingHaloTileId: String? = null,
    val isExploreMode: Boolean = false,
    val pageIndexByBoardId: Map<String, Int> = emptyMap(),
    val stripState: MessageStripState = MessageStripState(),
    val sentenceHistory: SentenceHistoryData = SentenceHistoryData(),
    val isHistorySheetOpen: Boolean = false,
    // Ephemeral session toggle (F70a): always defaults OFF on cold launch and never persisted.
    val isPrivateMode: Boolean = false,
    val isSpeaking: Boolean = false,
    val activeSpokenWordIndex: Int? = null,
    val isBannerFlipped: Boolean = false,
    val isCaregiverSheetOpen: Boolean = false,
    val isCaregiverSessionUnlocked: Boolean = false,
    val isFirstRunLockCoachmarkDismissedInSession: Boolean = false,
    val isRoutineSwitcherOpen: Boolean = false,
    val isBoardsManagerOpen: Boolean = false,
    val isSymbolLibrariesOpen: Boolean = false,
    val savedRoutines: List<SavedRoutineSnapshot> = emptyList(),
    val myBoards: List<UserBoardRecord> = emptyList(),
    val activeUserBoardId: String = "",
    val boardsManagerNotice: BoardsManagerNotice? = null,
    val caregiverSettingsTab: CaregiverSettingsTab = CaregiverSettingsTab.BOARDS_DISPLAY,
    val isFindWordOpen: Boolean = false,
    val guidedPathway: GuidedPathwayState? = null,
    val pathwayScrollRequest: PageScrollRequest? = null,
    val quickAddWord: QuickAddWordState = QuickAddWordState(),
    val isKeyboardOpen: Boolean = false,
    val keyboardLanguage: KeyboardLanguage = KeyboardLanguage.GREEK,
    val keyboardDraft: KeyboardDraftState = KeyboardDraftState(),
    val keyboardSuggestions: List<String> = emptyList(),
    val lastLearningLetter: Char? = null,
    val learningSpotlightPulseNonce: Long = 0L,
    val activeTileCountdowns: Map<String, TileCountdownState> = emptyMap(),
    val wordFormsPopoverTarget: WordFormsPopoverState? = null,
    val isOnboardingOpen: Boolean = false,
    // In-memory one-shot reveal trigger incremented ONLY on wizard Finish/Skip (never persisted; 0 on cold start/upgrade).
    val postWizardRevealNonce: Long = 0L,
    val onboardingPersonalDrafts: List<OnboardingPersonalDraft> = OnboardingPersonalizer.defaultDrafts(),
    val pendingPhotoCrop: PendingPhotoCropTarget? = null,
    val pendingCroppedSharedPhotoPath: String? = null,
    // Always defaults OFF and never persisted across restarts (F44)
    val isEditMode: Boolean = false,
    val editReorderMode: TileDragReorderMode = TileDragReorderMode.SWAP,
    val canUndoEditReorder: Boolean = false,
    val tileEditSheetTarget: EditingTileTarget? = null,
    val tileEditInlineSymbols: List<SymbolSearchHit> = emptyList(),
    val addTileSlotTarget: AddTileSlotTarget? = null,
    val tileSymbolOverrides: Map<String, TileSymbolOverride> = emptyMap(),
    val tileVisibilityOverrides: Map<String, Boolean> = emptyMap(),
    val symbolPacks: SymbolPacksSnapshot = SymbolPacksSnapshot(),
    val symbolPicker: SymbolPickerState = SymbolPickerState(),
    val batchApplyProgress: BatchApplyProgress = BatchApplyProgress(),
    val batchApplySummary: BatchApplySummary? = null,
    val pendingImportPreview: ObzImportPreview? = null,
    val pendingCommercialFormatRedirect: PendingCommercialFormatRedirect? = null,
    val incomingFileNotice: IncomingFileNoticeKind? = null,
    val isBackupBusy: Boolean = false,
    val backupFeedback: BackupFeedbackKind? = null,
    val rollbackSnapshots: List<RollbackSnapshotEntry> = emptyList(),
    val driveSync: DriveSyncUiState = DriveSyncUiState(),
    val settings: CaregiverRuntimeSettings = CaregiverRuntimeSettings(),
    val voiceStatus: GreekVoiceStatus = GreekVoiceStatus.INITIALIZING,
    val availableGreekVoices: List<GreekVoiceInfo> = emptyList(),
    val selectedVoiceName: String? = null,
    val availableEnglishVoices: List<GreekVoiceInfo> = emptyList(),
    val selectedEnglishVoiceName: String? = null,
    val supertonicPackState: VoicePackUiState = VoicePackUiState(),
    val pocketPackState: VoicePackUiState = VoicePackUiState(),
    val pocketEnglishPackState: VoicePackUiState = VoicePackUiState(),
    val isPocketRamEligible: Boolean = true,
    val pocketFallbackNotice: PocketFallbackNotice? = null,
    val prewarmProgress: PrewarmProgress = PrewarmProgress(),
    val cacheSizeBytes: Long = 0L,
    val lastSynthesisLatency: SynthesisLatencyInfo? = null,
    val showWhatsNewBanner: Boolean = false,
    val appUpdateState: AppUpdateState = AppUpdateState()
) {
    val currentBoardId: String?
        get() = boardStack.lastOrNull() ?: boardset?.rootBoardId

    val currentBoard: ObfBoard?
        get() = currentBoardId?.let { boardset?.boardsById?.get(it) }

    val currentBoardPageIndex: Int
        get() = currentBoardId?.let { pageIndexByBoardId[it] } ?: 0

    val pinnedCoreBoard: ObfBoard?
        get() = currentBoard?.extHermesPinnedCoreBoardId?.let { boardset?.boardsById?.get(it) }

    val isAtHome: Boolean
        get() = boardStack.size <= 1

    val activeUserBoard: UserBoardRecord?
        get() = myBoards.firstOrNull { it.id == activeUserBoardId }
            ?: myBoards.firstOrNull { it.id == boardset?.boardsetId }
            ?: myBoards.firstOrNull()

    val caregiverLockState: CaregiverLockState
        get() = CaregiverLockState(
            requireCaregiverLock = settings.requireCaregiverLock,
            isSessionUnlocked = isCaregiverSessionUnlocked
        )

    val shouldShowFirstRunLockPointer: Boolean
        get() = CaregiverLockPolicy.shouldShowFirstRunLockPointer(
            isOnboardingOpen = isOnboardingOpen,
            hasUnlockedSettingsOnce = settings.hasUnlockedSettingsOnce,
            lockState = caregiverLockState,
            isDismissedForSession = isFirstRunLockCoachmarkDismissedInSession
        )

    /**
     * Locates the folder tile in the parent board that opens the currently visible folder
     * so the tinted folder header strip matches that folder's Fitzgerald Key color.
     */
    val currentFolderTile: ObfButton?
        get() {
            val activeId = currentBoardId ?: return null
            if (isAtHome) return null
            val parentId = boardStack.dropLast(1).lastOrNull() ?: boardset?.rootBoardId
            val parentBoard = parentId?.let { boardset?.boardsById?.get(it) }
            val matchInParent = parentBoard?.buttons?.firstOrNull { it.loadBoard?.id == activeId }
            if (matchInParent != null) return matchInParent
            return boardset?.boardsById?.values
                ?.asSequence()
                ?.flatMap { it.buttons.asSequence() }
                ?.firstOrNull { it.loadBoard?.id == activeId }
        }
}
