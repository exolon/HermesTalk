package org.hermestalk.aac.ui.state

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.audio.FolderNavigationSoundPlayer
import org.hermestalk.aac.audio.NoOpFolderNavigationSoundPlayer
import org.hermestalk.aac.audio.PlaybackPurpose
import org.hermestalk.aac.audio.PocketEnglishVoicePresets
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.SoftTapClickPolicy
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SupertonicSpeakerPresets
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.audio.VoicePackStatus
import org.hermestalk.aac.audio.WhQuestionIntonation
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.HistoryPhraseEntry
import org.hermestalk.aac.data.repository.IncomingBoardFileLoadResult
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.OnboardingPersonalizer
import org.hermestalk.aac.data.repository.RollbackReason
import org.hermestalk.aac.data.repository.SentenceHistoryData
import org.hermestalk.aac.data.repository.SentenceHistoryPolicy
import org.hermestalk.aac.data.repository.SentenceHistoryReducer
import org.hermestalk.aac.data.repository.SpokenToken
import org.hermestalk.aac.data.repository.TileAudioBoardBinder
import org.hermestalk.aac.drive.DriveAuthProvider
import org.hermestalk.aac.drive.DriveSyncCoordinator
import org.hermestalk.aac.drive.DriveUpdateChecker
import org.hermestalk.aac.keyboard.GreekAutocompleteEngine
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyAudioProvider
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.audio.MixedSpeechSequencer
import org.hermestalk.aac.keyboard.KeyboardLanguage
import org.hermestalk.aac.keyboard.TtsGreekLetterAudioProvider
import org.hermestalk.aac.language.el.GreekLexiconLookup
import org.hermestalk.aac.language.el.GreekPhraseInflector
import org.hermestalk.aac.language.el.GreekWordFormsProvider
import org.hermestalk.aac.language.el.InflectedPhraseResult
import org.hermestalk.aac.language.el.PhraseTileInput
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.symbols.SymbolLibraryController
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.board.BoardDragRegion
import org.hermestalk.aac.board.BoardWordFinder
import org.hermestalk.aac.board.CommunicatorLayoutPolicy
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.board.GridCellCoord
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.board.SystemMacroFormatter
import org.hermestalk.aac.board.SystemMacroType
import org.hermestalk.aac.board.TileActionType
import org.hermestalk.aac.board.TileCountdownReducer
import org.hermestalk.aac.board.TileDragReorderMode
import org.hermestalk.aac.board.TileTimerPhase
import org.hermestalk.aac.board.WordSearchResult
import org.hermestalk.aac.ui.components.HoverDwellConfig
import org.hermestalk.aac.ui.components.PageScrollRequest
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.theme.FitzgeraldColorMode
import org.hermestalk.aac.ui.theme.ThemeMode
import org.hermestalk.aac.update.AppUpdateChecker
import org.hermestalk.aac.update.AppUpdatePolicy
import org.hermestalk.aac.update.NoOpAppUpdateChecker
import java.io.InputStream
import java.io.OutputStream

class CommunicatorViewModel(
    private val loadBoardset: suspend () -> LoadedBoardset,
    private val ttsSpeaker: TtsSpeaker,
    private val saveProfile: suspend (UserProfile) -> Unit = {},
    private val symbolLibrary: SymbolLibraryController? = null,
    private val loadTileCustomizations: suspend () -> TileCustomizations = { TileCustomizations() },
    private val saveTileCustomizations: suspend (TileCustomizations) -> Unit = {},
    private val boardsetOps: BoardsetPersistenceOps = BoardsetPersistenceOps.NoOp,
    private val folderSoundPlayer: FolderNavigationSoundPlayer = NoOpFolderNavigationSoundPlayer,
    private val autoReturnDwellMs: Long = DEFAULT_AUTO_RETURN_DWELL_MS,
    private val keyAudioProvider: KeyAudioProvider = TtsGreekLetterAudioProvider,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    loadAutocompleteEngine: suspend () -> GreekAutocompleteEngine = { GreekAutocompleteEngine.EMPTY },
    loadPersonalWordFrequencies: suspend () -> Map<String, Int> = { emptyMap() },
    savePersonalWordFrequencies: suspend (Map<String, Int>) -> Unit = {},
    private val loadSentenceHistory: suspend () -> SentenceHistoryData = { SentenceHistoryData() },
    private val saveSentenceHistory: suspend (SentenceHistoryData) -> Unit = {},
    private val deleteOrphanedAudioFile: (String) -> Unit = {},
    private val appUpdateChecker: AppUpdateChecker = NoOpAppUpdateChecker(),
    private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    private val batteryPercentProvider: () -> Int = { 100 },
    private val greekLexicon: GreekLexiconLookup = GreekLexiconLookup.Empty,
    private val driveAuthProvider: DriveAuthProvider = DriveAuthProvider.NoOp,
    private val driveSyncCoordinator: DriveSyncCoordinator? = null,
    private val driveUpdateChecker: DriveUpdateChecker? = null
) : ViewModel() {

    private var pendingAutoReturnJob: Job? = null
    private var modelingHaloJob: Job? = null
    private var countdownTickerJob: Job? = null
    private val onboardingSymbolSearchJobs = mutableMapOf<Int, Job>()
    private val countdownLabelByKey = mutableMapOf<String, String>()
    private var pathwayScrollNonce: Long = 0L
    private val greekPhraseInflector = GreekPhraseInflector(greekLexicon)
    private val preEditCheckedBoardIdsInEditSession = mutableSetOf<String>()
    @Volatile
    private var activeSpokenTokenToTileMap: List<Int> = emptyList()

    private val _uiState = MutableStateFlow(CommunicatorUiState())
    val uiState: StateFlow<CommunicatorUiState> = _uiState.asStateFlow()

    private val _launchAppEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val launchAppEvents: SharedFlow<String> = _launchAppEvents.asSharedFlow()

    private val _driveResolutionEvents = MutableSharedFlow<PendingIntent>(extraBufferCapacity = 2)
    val driveResolutionEvents: SharedFlow<PendingIntent> = _driveResolutionEvents.asSharedFlow()

    val symbolBitmapLoader: SymbolBitmapLoader?
        get() = symbolLibrary?.bitmapLoader

    private val editorHandler = TileEditorHandler(
        scope = viewModelScope,
        uiState = _uiState,
        symbolLibrary = symbolLibrary,
        resolveTargetBoardId = ::resolveTargetBoardId,
        onNavigateToBoard = ::navigateToBoard,
        onPersistBoardset = ::persistBoardset,
        onPersistCustomizations = ::persistCurrentCustomizations,
        onDeleteOrphanedAudio = deleteOrphanedAudioFile,
        onBeforeFolderDelete = ::captureFolderDeleteRollback,
        onBeforeEditMutation = ::capturePreEditRollbackIfNeeded
    )
    private val backupHandler: BackupRestoreHandler = BackupRestoreHandler(
        scope = viewModelScope,
        uiState = _uiState,
        boardsetOps = boardsetOps,
        loadPackBlob = { p, s -> symbolLibrary?.loadRawBlob(p, s) },
        saveTileCustomizations = saveTileCustomizations,
        saveProfile = saveProfile,
        onBoardsetReplaced = { loaded, cust ->
            applyLoadedBoardset(loaded, cust, initializeSpeechFromProfile = false)
            boardsManagerHandler.refreshMyBoards()
        }
    )
    private val boardsManagerHandler: BoardsManagerHandler = BoardsManagerHandler(
        scope = viewModelScope,
        uiState = _uiState,
        boardsetOps = boardsetOps,
        loadPackBlob = { p, s -> symbolLibrary?.loadRawBlob(p, s) },
        onBoardsetActivated = { loaded, cust ->
            applyLoadedBoardset(loaded, cust, initializeSpeechFromProfile = false)
        },
        onRollbackSnapshotsChanged = { backupHandler.refreshRollbackSnapshots() }
    )
    private val settingsHandler = SettingsPreferencesHandler(
        scope = viewModelScope,
        uiState = _uiState,
        ttsSpeaker = ttsSpeaker,
        saveProfile = saveProfile
    )
    private val keyboardHandler = KeyboardSessionHandler(
        scope = viewModelScope,
        uiState = _uiState,
        ttsSpeaker = ttsSpeaker,
        keyAudioProvider = keyAudioProvider,
        loadAutocompleteEngine = loadAutocompleteEngine,
        loadPersonalWordFrequencies = loadPersonalWordFrequencies,
        savePersonalWordFrequencies = savePersonalWordFrequencies
    )
    private val quickAddHandler = QuickAddHandler(
        scope = viewModelScope,
        uiState = _uiState,
        symbolLibrary = symbolLibrary,
        onPersistBoardset = ::persistBoardset,
        onPersistCustomizations = ::persistCurrentCustomizations,
        onBeforeEditMutation = ::capturePreEditRollbackIfNeeded
    )
    private val photoHandler = PhotoSessionHandler(
        savedStateHandle = savedStateHandle,
        uiState = _uiState,
        resolveTargetBoardId = ::resolveTargetBoardId,
        onAssignLocalPhotoToExistingTile = { boardId, buttonId, relPath ->
            editorHandler.assignLocalPhotoToTile(
                boardId = boardId,
                buttonId = buttonId,
                relativePhotoPath = relPath,
                keepEditSheetOpen = true
            )
        }
    )
    private val driveSyncHandler = DriveSyncHandler(
        scope = viewModelScope,
        uiState = _uiState,
        resolutionEvents = _driveResolutionEvents,
        authProvider = driveAuthProvider,
        coordinator = driveSyncCoordinator,
        updateChecker = driveUpdateChecker,
        boardsetOps = boardsetOps,
        loadPackBlob = { p, s -> symbolLibrary?.loadRawBlob(p, s) },
        searchSinglePack = symbolLibrary?.let { library ->
            { packId, query -> library.search(query = query, packFilter = packId, limit = 12) }
        },
        onBoardsetUpdated = { loaded, cust ->
            applyLoadedBoardset(loaded, cust, initializeSpeechFromProfile = false)
        },
        onBoardsOrSnapshotsChanged = {
            boardsManagerHandler.refreshMyBoards()
            backupHandler.refreshRollbackSnapshots()
        }
    )

    init {
        observeSpeechState()
        observeSymbolPacks()
        observeAppUpdateState()
        keyboardHandler.initializeAsync()
        loadInitialSentenceHistory()
        backupHandler.refreshSavedRoutines()
        backupHandler.refreshRollbackSnapshots()
        boardsManagerHandler.refreshMyBoards()
        loadInitialBoardset()
    }

    private fun observeAppUpdateState() {
        viewModelScope.launch {
            appUpdateChecker.updateState.collect { updateState ->
                _uiState.update { it.copy(appUpdateState = updateState) }
            }
        }
    }

    private fun loadInitialSentenceHistory() {
        viewModelScope.launch {
            val loaded = runCatching { loadSentenceHistory() }.getOrDefault(SentenceHistoryData())
            _uiState.update { it.copy(sentenceHistory = loaded) }
        }
    }

    private fun observeSpeechState() {
        viewModelScope.launch {
            ttsSpeaker.speechState.collect { speech ->
                if (!speech.isSpeaking) {
                    activeSpokenTokenToTileMap = emptyList()
                }
                val mappedWordIndex = speech.activeWordIndex?.let { rawIdx ->
                    activeSpokenTokenToTileMap.getOrNull(rawIdx) ?: rawIdx
                }
                _uiState.update { state ->
                    state.copy(
                        isSpeaking = speech.isSpeaking,
                        activeSpokenWordIndex = mappedWordIndex,
                        voiceStatus = speech.voiceStatus,
                        availableGreekVoices = speech.availableVoices,
                        selectedVoiceName = speech.selectedVoiceName ?: state.selectedVoiceName,
                        availableEnglishVoices = speech.availableEnglishVoices,
                        selectedEnglishVoiceName = speech.selectedEnglishVoiceName ?: state.selectedEnglishVoiceName,
                        supertonicPackState = speech.supertonicPackState,
                        pocketPackState = speech.pocketPackState,
                        pocketEnglishPackState = speech.pocketEnglishPackState,
                        isPocketRamEligible = speech.isPocketRamEligible,
                        pocketFallbackNotice = speech.pocketFallbackNotice,
                        prewarmProgress = speech.prewarmProgress,
                        cacheSizeBytes = speech.cacheSizeBytes,
                        lastSynthesisLatency = speech.lastLatency,
                        settings = state.settings.copy(
                            speechEngineId = speech.activeEngineId,
                            neuralSpeakerId = speech.neuralSpeakerId,
                            pocketVoiceId = speech.pocketVoiceId,
                            pocketEnglishVoiceId = speech.pocketEnglishVoiceId
                        )
                    )
                }
            }
        }
    }

    private fun observeSymbolPacks() {
        val lib = symbolLibrary ?: return
        viewModelScope.launch {
            lib.packsState.collect { snapshot ->
                _uiState.update { it.copy(symbolPacks = snapshot) }
                editorHandler.refreshActiveSearchIfOpen()
            }
        }
    }

    private fun loadInitialBoardset() {
        viewModelScope.launch {
            runCatching { loadBoardset() to loadTileCustomizations() }
                .onSuccess { (loaded, legacyCustomizations) ->
                    val merged = BoardsetEditorEngine.mergeCustomizationsFromBoards(loaded, legacyCustomizations)
                    applyLoadedBoardset(loaded, merged, initializeSpeechFromProfile = true)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load boardset") }
                }
        }
    }

    private fun applyLoadedBoardset(
        loaded: LoadedBoardset,
        customizations: TileCustomizations,
        initializeSpeechFromProfile: Boolean
    ) {
        val rootBoard = loaded.boardsById[loaded.rootBoardId]
        val coreBoard = rootBoard?.extHermesPinnedCoreBoardId?.let { loaded.boardsById[it] }
        val resolvedLocale = rootBoard?.locale ?: loaded.manifest.extHermesBoardset?.defaultLocale
        val defaultKeyboardLang = KeyboardLanguage.fromLocale(resolvedLocale)
        ttsSpeaker.setBoardLocale(resolvedLocale)
        ttsSpeaker.updatePrewarmBoards(coreBoard = coreBoard, homeBoard = rootBoard)

        if (initializeSpeechFromProfile) {
            val defaults = loaded.profile.defaults
            val paging = PagingMode.fromPersisted(
                raw = loaded.profile.pagingMode,
                boardFallbackRaw = rootBoard?.extHermesPagingMode
            )
            val scrollSensitivity = ScrollSensitivity.fromPersisted(loaded.profile.scrollSensitivity)
            val labelPos = if (defaults.textPosition == ObfButton.TextPosition.ABOVE) LabelPosition.ABOVE else LabelPosition.BELOW
            val rate = loaded.profile.tts.rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE)
            val pitch = loaded.profile.tts.pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
            val sid = SupertonicSpeakerPresets.clampSpeakerId(loaded.profile.neuralSpeakerId, SupertonicSpeakerPresets.presets.size)
            val pocketVoice = PocketVoicePresets.sanitizeVoiceId(loaded.profile.pocketVoiceId)
            val pocketEnglishVoice = PocketEnglishVoicePresets.sanitizeVoiceId(loaded.profile.selectedPocketEnglishVoice)
            val autoRelockMins = CaregiverLockPolicy.sanitizeAutoRelockMinutes(loaded.profile.caregiverAutoRelockMinutes)
            ttsSpeaker.setSpeechTuning(rate = rate, pitch = pitch)
            ttsSpeaker.setPreferredVoice(loaded.profile.ttsVoiceName)
            ttsSpeaker.setPreferredEnglishVoice(loaded.profile.ttsEnglishVoiceName)
            ttsSpeaker.setNeuralSpeaker(sid)
            ttsSpeaker.setPocketVoice(pocketVoice)
            ttsSpeaker.setPocketEnglishVoice(pocketEnglishVoice)
            ttsSpeaker.setDualChannelAudioPreview(loaded.profile.dualChannelAudioPreviewEnabled)
            ttsSpeaker.setSpeechEngine(loaded.profile.speechEngineId)
            val themeMode = ThemeMode.fromPersisted(
                themeMode = loaded.profile.themeMode,
                legacyDarkTheme = loaded.profile.legacyDarkTheme
            )
            val kbLayout = GreekKeyboardLayout.fromPersisted(loaded.profile.keyboardLayout)
            val kbMode = GreekKeyboardMode.fromPersisted(loaded.profile.keyboardMode)
            val touchMode = TouchActivationMode.fromPersisted(
                raw = loaded.profile.touch.activationMode,
                legacyActivateOnRelease = loaded.profile.touch.activateOnRelease
            )
            val touchHoldMs = TouchActivationMode.sanitizeHoldDurationMs(loaded.profile.touch.holdDurationMs)
            val showWizard = OnboardingPolicy.shouldShowOnStartup(
                onboardingCompleted = loaded.profile.onboardingCompleted
            )
            val showWhatsNew = AppUpdatePolicy.shouldShowWhatsNewBanner(
                currentVersionCode = currentVersionCode,
                lastSeenVersionCode = loaded.profile.lastSeenVersionCode
            )
            val initialLockState = CaregiverLockPolicy.onColdStart(loaded.profile.lock.requireLock)
            _uiState.update { state ->
                val base = state.copy(
                    isLoading = false,
                    errorMessage = null,
                    boardset = loaded,
                    boardStack = listOf(loaded.rootBoardId),
                    folderTransitionDirection = FolderTransitionDirection.NONE,
                    autoReturnHighlightedTileId = null,
                    pageIndexByBoardId = emptyMap(),
                    keyboardLanguage = defaultKeyboardLang,
                    isOnboardingOpen = showWizard,
                    showWhatsNewBanner = showWhatsNew,
                    isCaregiverSessionUnlocked = initialLockState.isSessionUnlocked,
                    tileSymbolOverrides = customizations.symbolOverrides,
                    tileVisibilityOverrides = customizations.visibilityOverrides,
                    selectedVoiceName = loaded.profile.ttsVoiceName ?: state.selectedVoiceName,
                    selectedEnglishVoiceName = loaded.profile.ttsEnglishVoiceName ?: state.selectedEnglishVoiceName,
                    settings = CaregiverRuntimeSettings(
                        pagingMode = paging,
                        scrollSensitivity = scrollSensitivity,
                        labelPosition = labelPos,
                        speakOnTap = defaults.speakOnTap,
                        softTapClickEnabled = loaded.profile.softTapClickEnabled,
                        autoReturnEnabled = defaults.autoReturn,
                        themeMode = themeMode,
                        oledTrueBlack = loaded.profile.oledTrueBlack,
                        fitzgeraldColorMode = FitzgeraldColorMode.fromPersisted(loaded.profile.fitzgeraldColorMode),
                        caregiverPreset = CaregiverExperienceTier.fromPersisted(loaded.profile.caregiverPreset).persistedValue,
                        hasUnlockedSettingsOnce = loaded.profile.hasUnlockedSettingsOnce,
                        fullScreenHideStatusBar = loaded.profile.fullScreenHideStatusBar,
                        folderNavSoundEnabled = loaded.profile.folderNavSoundEnabled,
                        keyboardLayout = kbLayout,
                        keyboardMode = kbMode,
                        keyboardSpeakWordOnSpace = loaded.profile.keyboardSpeakWordOnSpace,
                        keyboardUppercaseKeycaps = loaded.profile.keyboardUppercaseKeycaps,
                        modelingHaloEnabled = loaded.profile.modelingHaloEnabled,
                        messageStripHeightPreset = MessageStripHeightPreset.fromPersisted(loaded.profile.messageStripHeightPreset),
                        bigFolderBackTileEnabled = loaded.profile.bigFolderBackTileEnabled,
                        showFolderHeaderBackPillWithBigTile = loaded.profile.showFolderHeaderBackPillWithBigTile,
                        sentenceHistoryEnabled = loaded.profile.sentenceHistoryEnabled,
                        touchActivationMode = touchMode,
                        touchHoldDurationMs = touchHoldMs,
                        requireCaregiverLock = initialLockState.requireCaregiverLock,
                        caregiverAutoRelockMinutes = autoRelockMins,
                        showStripShareButton = loaded.profile.showStripShareButton,
                        deviceAlertsEnabled = loaded.profile.deviceAlertsEnabled,
                        driveAutoCheckWifiOnly = loaded.profile.driveAutoCheckWifiOnly,
                        keyguardFixedGeometry = loaded.profile.keyguardFixedGeometry,
                        speechRate = rate,
                        speechPitch = pitch,
                        speechEngineId = ttsSpeaker.speechState.value.activeEngineId,
                        neuralSpeakerId = sid,
                        pocketVoiceId = pocketVoice,
                        pocketEnglishVoiceId = pocketEnglishVoice,
                        dualChannelAudioPreviewEnabled = loaded.profile.dualChannelAudioPreviewEnabled,
                        smartGreekGrammarEnabled = defaults.autoInflect,
                        longPressWordFormsEnabled = loaded.profile.longPressWordFormsEnabled,
                        pointerHoverHighlightEnabled = loaded.profile.pointerHoverHighlightEnabled,
                        hoverDwellActivationEnabled = loaded.profile.hoverDwellActivationEnabled,
                        hoverDwellDurationMs = HoverDwellConfig.sanitizeDwellDurationMs(loaded.profile.hoverDwellDurationMs),
                        hoverSaccadeGraceMs = HoverDwellConfig.sanitizeSaccadeGraceMs(loaded.profile.hoverSaccadeGraceMs)
                    )
                )
                photoHandler.applyRestoredState(loaded, customizations, base)
            }
        } else {
            cancelPendingAutoReturn()
            countdownTickerJob?.cancel()
            countdownLabelByKey.clear()
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    errorMessage = null,
                    boardset = loaded,
                    boardStack = listOf(loaded.rootBoardId),
                    folderTransitionDirection = FolderTransitionDirection.NONE,
                    autoReturnHighlightedTileId = null,
                    pageIndexByBoardId = emptyMap(),
                    keyboardLanguage = defaultKeyboardLang,
                    activeTileCountdowns = emptyMap(),
                    stripState = MessageStripState(),
                    tileSymbolOverrides = customizations.symbolOverrides,
                    tileVisibilityOverrides = customizations.visibilityOverrides
                )
            }
        }
    }

    fun onTileTapped(button: ObfButton, sourceBoard: ObfBoard, isFromCorePane: Boolean) {
        cancelPendingAutoReturn()
        val state = _uiState.value
        if (state.isEditMode) {
            openTileEditSheet(sourceBoard.id, button)
            return
        }
        val isHidden = TileSymbolOverrideStore.isTileHidden(button, sourceBoard.id, state.tileVisibilityOverrides)
        if (isHidden && !state.isExploreMode) return
        if (state.settings.modelingHaloEnabled) {
            triggerModelingHalo(button.id)
        }
        val activePathway = state.guidedPathway
        if (activePathway != null &&
            activePathway.targetButtonId == button.id &&
            activePathway.targetBoardId == sourceBoard.id
        ) {
            _uiState.update { it.copy(guidedPathway = null, pathwayScrollRequest = null) }
        }
        val boardset = state.boardset ?: return
        val targetBoardId = resolveTargetBoardId(button, boardset)
        if (targetBoardId != null) {
            if (state.settings.folderNavSoundEnabled) {
                folderSoundPlayer.playFolderOpen()
            }
            navigateToBoard(targetBoardId)
            val nextPage = _uiState.value.guidedPathway?.targetPageIndexForBoard(targetBoardId)
            if (nextPage != null) {
                emitPathwayScroll(targetBoardId, nextPage)
            }
            return
        }

        // Single-tile visual countdown ring action (F12): start / pause / resume quietly in-cell
        val configuredCountdownSec = button.countdownSeconds
        if (configuredCountdownSec != null && !button.isFolder) {
            toggleTileCountdown(
                boardId = sourceBoard.id,
                buttonId = button.id,
                configuredSeconds = configuredCountdownSec,
                completionSpeechLabel = button.spokenText
            )
            return
        }

        // Expressive Sound Effect tile action (F11)
        if (button.isSoundEffectTile) {
            playExpressiveEffect(ExpressiveSoundEffect.fromPayload(button.extHermesActionPayload))
            return
        }

        // System Macro tile action (F11: Battery Level / Current Time spoken in board locale)
        if (button.isSystemMacroTile) {
            val macro = SystemMacroType.fromPayload(button.extHermesActionPayload)
            val speech = SystemMacroFormatter.formatMacroSpeech(
                macro = macro,
                boardLocale = sourceBoard.locale,
                batteryPercent = batteryPercentProvider()
            )
            ttsSpeaker.speakWord(speech, PlaybackPurpose.MESSAGE_STRIP_SPEAK)
            return
        }

        // Open App tile action (F47): speak label/vocalization if Speak-on-Tap is enabled, then launch app
        val launchPkg = (button.extHermestalkLaunchPackage ?: button.extHermesActionPayload)
            ?.takeIf { button.isLaunchApp && it.isNotBlank() }
        if (launchPkg != null) {
            if (state.settings.speakOnTap && (button.extHermesBehavior?.speakOnTap ?: true)) {
                ttsSpeaker.speakWord(button.spokenText, PlaybackPurpose.TILE_TAP_PREVIEW)
            }
            _launchAppEvents.tryEmit(launchPkg)
            return
        }

        val imagePath = button.imageId?.let { id ->
            sourceBoard.images.firstOrNull { it.id == id }?.path ?: boardset.manifest.paths.images[id]
        }
        val tileOverride = TileSymbolOverrideStore.resolveSymbolOverride(
            button = button,
            boardId = sourceBoard.id,
            overrides = state.tileSymbolOverrides
        )
        val soundPath = TileAudioBoardBinder.resolveSoundPath(sourceBoard, boardset.manifest, button)
        val effectiveSpoken = button.spokenText
        val effectiveLabel = button.label

        val item = StripItem(
            buttonId = button.id,
            label = effectiveLabel,
            vocalization = effectiveSpoken,
            imageId = button.imageId,
            imagePath = imagePath,
            symbolOverride = tileOverride,
            soundPath = soundPath
        )
        appendStripItemAndFinishTap(
            item = item,
            button = button,
            isFromCorePane = isFromCorePane,
            spokenText = effectiveSpoken,
            soundPath = soundPath
        )
    }

    /**
     * Opt-in Long-Press Word Forms popover trigger (D03) guarded by the hard `F65` safety check:
     * never opens in Edit Mode or when Hold-Delay (`TOUCH_AND_HOLD`) activation is active.
     */
    fun onTileLongPressed(
        button: ObfButton,
        sourceBoard: ObfBoard,
        isFromCorePane: Boolean,
        anchorBounds: TileAnchorBounds? = null
    ) {
        val state = _uiState.value
        if (!GreekWordFormsProvider.isLongPressPopoverAllowed(
                longPressWordFormsEnabled = state.settings.longPressWordFormsEnabled,
                touchActivationMode = state.settings.touchActivationMode,
                isEditMode = state.isEditMode
            )
        ) {
            return
        }
        val isHidden = TileSymbolOverrideStore.isTileHidden(button, sourceBoard.id, state.tileVisibilityOverrides)
        if ((isHidden && !state.isExploreMode) || button.isFolder || button.isCountdownTile ||
            button.isSoundEffectTile || button.isSystemMacroTile || button.isLaunchApp
        ) {
            return
        }
        val options = GreekWordFormsProvider.formsForWord(button.spokenText, greekLexicon)
        if (options.isEmpty()) return
        _uiState.update {
            it.copy(
                wordFormsPopoverTarget = WordFormsPopoverState(
                    sourceBoard = sourceBoard,
                    button = button,
                    isFromCorePane = isFromCorePane,
                    options = options,
                    anchorBounds = anchorBounds
                )
            )
        }
    }

    fun dismissWordFormsPopover() {
        _uiState.update { it.copy(wordFormsPopoverTarget = null) }
    }

    fun onWordFormSelected(form: String) {
        val cleanForm = form.trim()
        val state = _uiState.value
        val target = state.wordFormsPopoverTarget ?: return
        _uiState.update { it.copy(wordFormsPopoverTarget = null) }
        if (cleanForm.isEmpty()) return
        val boardset = state.boardset ?: return
        val sourceBoard = target.sourceBoard
        val button = target.button
        val imagePath = button.imageId?.let { id ->
            sourceBoard.images.firstOrNull { it.id == id }?.path ?: boardset.manifest.paths.images[id]
        }
        val tileOverride = TileSymbolOverrideStore.resolveSymbolOverride(
            button = button,
            boardId = sourceBoard.id,
            overrides = state.tileSymbolOverrides
        )
        val item = StripItem(
            buttonId = button.id,
            label = cleanForm,
            vocalization = cleanForm,
            imageId = button.imageId,
            imagePath = imagePath,
            symbolOverride = tileOverride,
            soundPath = null,
            lockedInflectedForm = cleanForm
        )
        appendStripItemAndFinishTap(
            item = item,
            button = button,
            isFromCorePane = target.isFromCorePane,
            spokenText = cleanForm,
            soundPath = null
        )
    }

    private fun appendStripItemAndFinishTap(
        item: StripItem,
        button: ObfButton,
        isFromCorePane: Boolean,
        spokenText: String,
        soundPath: String?
    ) {
        val state = _uiState.value
        val currentBoard = state.currentBoard
        val shouldReturn = currentBoard != null && AutoReturnPolicy.shouldAutoReturn(
            currentBoard = currentBoard,
            isRootBoard = state.isAtHome,
            isFromCorePane = isFromCorePane,
            button = button,
            globalAutoReturnEnabled = state.settings.autoReturnEnabled
        )

        val shouldSpeakOnTap = state.settings.speakOnTap && (button.extHermesBehavior?.speakOnTap ?: true)
        val shouldPlaySoftClick = !shouldSpeakOnTap && SoftTapClickPolicy.shouldPlaySoftTapClick(
            speakOnTapEnabled = state.settings.speakOnTap,
            softTapClickEnabled = state.settings.softTapClickEnabled
        )
        if (shouldReturn) {
            // Speak and append immediately; keep visual highlight for 250 ms before returning Home (no folder sound)
            _uiState.update { current ->
                current.copy(
                    stripState = current.stripState.append(item),
                    autoReturnHighlightedTileId = button.id
                )
            }
            if (shouldSpeakOnTap) {
                playTileVoiceOrTts(soundPath, spokenText)
            } else if (shouldPlaySoftClick) {
                folderSoundPlayer.playSoftTapClick()
            }
            scheduleAutoReturnDwell()
        } else {
            _uiState.update { current ->
                current.copy(
                    stripState = current.stripState.append(item)
                )
            }
            if (shouldSpeakOnTap) {
                playTileVoiceOrTts(soundPath, spokenText)
            } else if (shouldPlaySoftClick) {
                folderSoundPlayer.playSoftTapClick()
            }
        }
    }

    // --- Caregiver-Gated Edit Mode, Explore Mode, Tile & Folder Editor (F02 / F06 / F44 / T52) ---
    fun enterEditMode() {
        cancelPendingAutoReturn()
        preEditCheckedBoardIdsInEditSession.clear()
        _uiState.update { it.copy(isExploreMode = false, stripState = it.stripState.clearSelection()) }
        editorHandler.enterEditMode()
        photoHandler.syncEnterEditMode(_uiState.value.currentBoardId, _uiState.value.currentBoardPageIndex)
    }
    fun setExploreMode(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                isExploreMode = enabled && !state.isEditMode,
                isCaregiverSheetOpen = if (enabled) false else state.isCaregiverSheetOpen
            )
        }
    }
    fun toggleExploreMode() = setExploreMode(!_uiState.value.isExploreMode)
    fun exitEditMode() {
        preEditCheckedBoardIdsInEditSession.clear()
        photoHandler.syncExitEditMode()
        editorHandler.exitEditMode()
    }
    fun openTileEditSheet(boardId: String, button: ObfButton) {
        editorHandler.openTileEditSheet(boardId, button)
        if (_uiState.value.tileEditSheetTarget != null) {
            photoHandler.syncOpenEditingTile(boardId, button.id)
        }
    }
    fun dismissTileEditSheet() {
        photoHandler.syncDismissEditingTile()
        editorHandler.dismissTileEditSheet()
    }
    fun openFolderFromEditSheet() {
        photoHandler.syncDismissEditingTile()
        editorHandler.openFolderFromEditSheet()
    }
    fun setEditReorderMode(mode: TileDragReorderMode) = editorHandler.setEditReorderMode(mode)
    fun reorderTileInEditMode(
        boardId: String,
        region: BoardDragRegion,
        from: GridCellCoord,
        to: GridCellCoord
    ) = editorHandler.reorderTileInEditMode(boardId, region, from, to)
    fun undoLastEditReorder() = editorHandler.undoLastEditReorder()

    fun saveEditingTileDetails(
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        launchPackageName: String? = null,
        customColorHex: String? = null,
        stayInFolder: Boolean? = null,
        tileActionType: TileActionType? = null,
        actionPayload: String? = null,
        countdownSeconds: Int? = null,
        updateCountdownSeconds: Boolean = false,
        visibility: String? = null
    ) {
        photoHandler.syncDismissEditingTile()
        val editingTarget = _uiState.value.tileEditSheetTarget
        if (editingTarget != null && updateCountdownSeconds) {
            resetTileCountdown(editingTarget.boardId, editingTarget.buttonId)
        }
        editorHandler.saveEditingTileDetails(
            displayLabel = displayLabel,
            spokenTextOverride = spokenTextOverride,
            styleId = styleId,
            launchPackageName = launchPackageName,
            customColorHex = customColorHex,
            stayInFolder = stayInFolder,
            tileActionType = tileActionType,
            actionPayload = actionPayload,
            countdownSeconds = countdownSeconds,
            updateCountdownSeconds = updateCountdownSeconds,
            visibility = visibility
        )
    }

    // --- Single-Tile Visual Countdown Timer (F12) ---
    fun resetTileCountdown(boardId: String, buttonId: String) {
        val key = TileCountdownReducer.tileKey(boardId, buttonId)
        countdownLabelByKey.remove(key)
        _uiState.update { state ->
            if (key !in state.activeTileCountdowns) state
            else state.copy(activeTileCountdowns = state.activeTileCountdowns - key)
        }
    }

    private fun toggleTileCountdown(
        boardId: String,
        buttonId: String,
        configuredSeconds: Int,
        completionSpeechLabel: String
    ) {
        val key = TileCountdownReducer.tileKey(boardId, buttonId)
        countdownLabelByKey[key] = completionSpeechLabel.trim()
        _uiState.update { state ->
            val next = TileCountdownReducer.onTap(state.activeTileCountdowns[key], configuredSeconds)
            state.copy(activeTileCountdowns = state.activeTileCountdowns + (key to next))
        }
        ensureCountdownTickerRunning()
    }

    private fun ensureCountdownTickerRunning() {
        if (countdownTickerJob?.isActive == true) return
        countdownTickerJob = viewModelScope.launch {
            var lastNs = System.nanoTime()
            while (true) {
                delay(100L)
                val nowNs = System.nanoTime()
                val deltaMs = ((nowNs - lastNs) / 1_000_000L).coerceIn(1L, 1000L)
                lastNs = nowNs

                val currentMap = _uiState.value.activeTileCountdowns
                val hasRunning = currentMap.values.any { it.phase == TileTimerPhase.RUNNING }
                if (!hasRunning) break

                val completedKeys = mutableListOf<String>()
                val nextMap = linkedMapOf<String, org.hermestalk.aac.board.TileCountdownState>()
                for ((key, timerState) in currentMap) {
                    val tick = TileCountdownReducer.onTick(timerState, deltaMs)
                    if (tick.completedThisTick) {
                        completedKeys += key
                    } else {
                        nextMap[key] = tick.state
                    }
                }
                _uiState.update { it.copy(activeTileCountdowns = nextMap) }

                for (doneKey in completedKeys) {
                    folderSoundPlayer.playAttentionChime()
                    val label = countdownLabelByKey.remove(doneKey).orEmpty()
                    if (label.isNotBlank()) {
                        ttsSpeaker.speakWord(label, PlaybackPurpose.MESSAGE_STRIP_SPEAK)
                    }
                }

                if (nextMap.values.none { it.phase == TileTimerPhase.RUNNING }) break
            }
            countdownTickerJob = null
        }
    }

    fun previewExpressiveSoundEffect(effect: ExpressiveSoundEffect) = playExpressiveEffect(effect)

    fun previewSystemMacro(macro: SystemMacroType) {
        val locale = _uiState.value.currentBoard?.locale
        val speech = SystemMacroFormatter.formatMacroSpeech(
            macro = macro,
            boardLocale = locale,
            batteryPercent = batteryPercentProvider()
        )
        ttsSpeaker.speakWord(speech, PlaybackPurpose.MESSAGE_STRIP_SPEAK)
    }

    private fun playExpressiveEffect(effect: ExpressiveSoundEffect) {
        if (effect == ExpressiveSoundEffect.ATTENTION_CHIME) {
            folderSoundPlayer.playAttentionChime()
        } else {
            ttsSpeaker.playExpressiveSoundEffect(effect)
        }
    }

    // --- Find Word Vocabulary Finder & Guided Pathway Spotlight (F64) ---
    fun openFindWord() = _uiState.update {
        it.copy(isCaregiverSheetOpen = false, isFindWordOpen = true, isKeyboardOpen = false)
    }
    fun dismissFindWord() = _uiState.update { it.copy(isFindWordOpen = false) }
    fun dismissGuidedPathway() = _uiState.update { it.copy(guidedPathway = null, pathwayScrollRequest = null) }
    fun startGuidedPathway(result: WordSearchResult) {
        val boardset = _uiState.value.boardset ?: return
        val pathway = BoardWordFinder.toGuidedPathway(result)
        val currentId = _uiState.value.currentBoardId
        val shouldStayOnCurrent = pathway.isCoreTile ||
            currentId == pathway.targetBoardId ||
            pathway.pathSteps.any { it.boardId == currentId }
        val nextStack = if (shouldStayOnCurrent && _uiState.value.boardStack.isNotEmpty()) {
            _uiState.value.boardStack
        } else {
            listOf(boardset.rootBoardId)
        }
        val visibleBoardId = nextStack.lastOrNull() ?: boardset.rootBoardId
        val targetPage = pathway.targetPageIndexForBoard(visibleBoardId)
        val scrollReq = if (targetPage != null) {
            pathwayScrollNonce += 1L
            PageScrollRequest(boardId = visibleBoardId, pageIndex = targetPage, nonce = pathwayScrollNonce)
        } else {
            null
        }
        _uiState.update {
            it.copy(
                isFindWordOpen = false,
                isCaregiverSheetOpen = false,
                isKeyboardOpen = false,
                boardStack = nextStack,
                folderTransitionDirection = FolderTransitionDirection.NONE,
                guidedPathway = pathway,
                pathwayScrollRequest = scrollReq
            )
        }
    }

    // --- Rapid Quick Add to Folder Sheet (F66 / F83) ---
    fun openQuickAddWord(initialFolderBoardId: String? = null, initialWordText: String? = null) =
        quickAddHandler.open(initialFolderBoardId, initialWordText)
    fun openQuickAddFromFindWord(wordText: String) {
        _uiState.update { it.copy(isFindWordOpen = false) }
        quickAddHandler.open(initialFolderBoardId = null, initialWordText = wordText)
    }
    fun dismissQuickAddWord() = quickAddHandler.dismiss()
    fun updateQuickAddWordText(word: String) = quickAddHandler.updateWordText(word)
    fun selectQuickAddFolder(boardId: String, suggestedStyleId: String?) = quickAddHandler.selectTargetFolder(boardId, suggestedStyleId)
    fun selectQuickAddSymbol(hit: SymbolSearchHit?) = quickAddHandler.selectSymbolHit(hit)
    fun clearQuickAddPhoto() = quickAddHandler.clearLocalPhoto()
    fun selectQuickAddStyle(styleId: String?, customHex: String?) = quickAddHandler.selectStyle(styleId, customHex)
    fun confirmQuickAddWord(): Boolean = quickAddHandler.confirmAdd()

    private fun emitPathwayScroll(boardId: String, pageIndex: Int) {
        pathwayScrollNonce += 1L
        val req = PageScrollRequest(boardId = boardId, pageIndex = pageIndex, nonce = pathwayScrollNonce)
        _uiState.update { it.copy(pathwayScrollRequest = req) }
    }
    fun assignCustomAudioToEditingTile(relativeAudioPath: String) =
        editorHandler.assignCustomAudioToEditingTile(relativeAudioPath)
    fun deleteCustomAudioFromEditingTile() {
        ttsSpeaker.stop()
        editorHandler.deleteCustomAudioFromEditingTile()
    }
    fun playEditingTileAudioPreview() {
        val target = _uiState.value.tileEditSheetTarget ?: return
        val soundPath = target.soundPath ?: return
        ttsSpeaker.playAudioClip(soundPath, target.vocalization ?: target.tileLabel)
    }
    fun deleteEditingTile() {
        photoHandler.syncDismissEditingTile()
        editorHandler.deleteEditingTile()
    }
    fun openAddTileSlot(boardId: String, row: Int, col: Int) {
        editorHandler.openAddTileSlot(boardId, row, col)
        if (_uiState.value.addTileSlotTarget != null) {
            photoHandler.syncOpenAddSlot(boardId, row, col)
        }
    }
    fun dismissAddTileDialog() {
        photoHandler.syncDismissAddSlot()
        editorHandler.dismissAddTileDialog()
    }
    fun clearPendingSymbolForAddDialog() = editorHandler.clearPendingSymbolForAddDialog()
    fun openPicturePickerForAddDialog(initialQuery: String) = editorHandler.openPicturePickerForAddDialog(initialQuery)
    fun createTileAtOpenSlot(
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        isFolder: Boolean,
        openCreatedFolder: Boolean = false,
        launchPackageName: String? = null,
        customColorHex: String? = null,
        tileActionType: TileActionType? = null,
        actionPayload: String? = null,
        countdownSeconds: Int? = null,
        visibility: String = ObfButton.Visibility.VISIBLE
    ) {
        photoHandler.syncDismissAddSlot()
        editorHandler.createTileAtOpenSlot(
            displayLabel = displayLabel,
            spokenTextOverride = spokenTextOverride,
            styleId = styleId,
            isFolder = isFolder,
            openCreatedFolder = openCreatedFolder,
            launchPackageName = launchPackageName,
            customColorHex = customColorHex,
            tileActionType = tileActionType,
            actionPayload = actionPayload,
            countdownSeconds = countdownSeconds,
            visibility = visibility
        )
    }
    fun openPicturePickerForEditingTile() = editorHandler.openPicturePickerForEditingTile()
    fun updateTileEditInlineSymbols(query: String) = editorHandler.updateInlineSymbolSearch(query)
    fun applyInlineSymbolToEditingTile(hit: SymbolSearchHit) = editorHandler.applyInlineSymbolToEditingTile(hit)
    fun toggleEditingTileVisibility() {
        photoHandler.syncDismissEditingTile()
        editorHandler.toggleEditingTileVisibility()
    }
    fun clearEditingTileImage() = editorHandler.clearEditingTileImage()
    fun resetEditingTileSymbol() = editorHandler.resetEditingTileSymbol()
    fun openSymbolBrowser() = editorHandler.openSymbolBrowser()
    fun closeSymbolPicker() = editorHandler.closeSymbolPicker()
    fun jumpToSymbolPacksFromPicker() {
        editorHandler.closeSymbolPicker()
        openCaregiverSheet(CaregiverSettingsTab.BOARDS_DISPLAY)
        _uiState.update { it.copy(isBoardsManagerOpen = false, isSymbolLibrariesOpen = true) }
    }
    fun updateSymbolSearchQuery(query: String) = editorHandler.updateSymbolSearchQuery(query)
    fun updateSymbolPackFilter(packFilter: String?) = editorHandler.updateSymbolPackFilter(packFilter)
    fun assignSymbolToEditingTile(hit: SymbolSearchHit) = editorHandler.assignSymbolToEditingTile(hit)
    fun assignLocalPhotoToEditingTile(relativePhotoPath: String) = editorHandler.assignLocalPhotoToEditingTile(relativePhotoPath)
    fun assignLocalPhotoToAddSlot(relativePhotoPath: String) = editorHandler.assignLocalPhotoToAddSlot(relativePhotoPath)
    fun onSharedPhotoCropped(relativePhotoPath: String) = _uiState.update { it.copy(pendingCroppedSharedPhotoPath = relativePhotoPath) }
    fun dismissSharedPhotoDialog() = _uiState.update { it.copy(pendingCroppedSharedPhotoPath = null) }
    fun assignSharedPhotoToExistingTile(boardId: String, buttonId: String, relativePhotoPath: String) =
        editorHandler.assignLocalPhotoToTile(boardId, buttonId, relativePhotoPath, keepEditSheetOpen = false)
    fun createTileFromSharedPhoto(boardId: String, displayLabel: String, styleId: String?, relativePhotoPath: String) =
        editorHandler.createTileFromSharedPhoto(boardId, displayLabel, styleId, relativePhotoPath)

    // --- SavedStateHandle-Backed Camera / Gallery / Share Photo Flow (T52 / F55) ---
    fun isAwaitingExternalPhotoFlow(): Boolean = photoHandler.isAwaitingExternalPhotoFlow()
    fun prepareCameraCapture(uriString: String, destination: PhotoCaptureDestination) =
        photoHandler.prepareCameraCapture(uriString, destination)
    fun prepareGalleryPick(destination: PhotoCaptureDestination, onboardingSlotIndex: Int? = null) =
        photoHandler.prepareGalleryPick(destination, onboardingSlotIndex)
    fun onCameraCaptureResult(success: Boolean) = photoHandler.onCameraCaptureResult(success)
    fun onGalleryImagePicked(uriString: String?) = photoHandler.onGalleryImagePicked(uriString)
    fun onIncomingShareImage(uriString: String) = photoHandler.onIncomingShareImage(uriString)
    fun onPhotoCropConfirmed(relativePhotoPath: String, target: PendingPhotoCropTarget) =
        photoHandler.onPhotoCropConfirmed(relativePhotoPath, target)
    fun dismissPhotoCrop() = photoHandler.dismissPhotoCrop()

    // --- In-App Greek Keyboard, Autocomplete & Learning Mode (F54) ---
    fun toggleKeyboard() = keyboardHandler.toggleKeyboard()
    fun closeKeyboard() = keyboardHandler.closeKeyboard()
    fun toggleKeyboardLanguage() = keyboardHandler.toggleKeyboardLanguage()
    fun onKeyboardKeyPressed(key: KeyboardKey) = keyboardHandler.onKeyboardKeyPressed(key)
    fun onKeyboardSpacePressed() = keyboardHandler.onKeyboardSpacePressed()
    fun onAutocompleteSuggestionTapped(word: String) = keyboardHandler.onAutocompleteSuggestionTapped(word)
    fun onQuickPhraseTapped(phrase: String) = keyboardHandler.onQuickPhraseTapped(phrase)
    fun replayLearningLetter() = keyboardHandler.replayLearningLetter()
    fun toggleKeyboardLayout() {
        val next = if (_uiState.value.settings.keyboardLayout == GreekKeyboardLayout.QWERTY) {
            GreekKeyboardLayout.ABC
        } else {
            GreekKeyboardLayout.QWERTY
        }
        settingsHandler.setKeyboardLayout(next)
    }
    fun toggleKeyboardMode() {
        val next = if (_uiState.value.settings.keyboardMode == GreekKeyboardMode.TYPING) {
            GreekKeyboardMode.LEARNING
        } else {
            GreekKeyboardMode.TYPING
        }
        setKeyboardMode(next)
    }

    // --- First-Run Onboarding Setup Wizard (F38 / U01 / U08) ---
    fun openSetupWizard() = _uiState.update {
        it.copy(
            isCaregiverSheetOpen = false,
            isOnboardingOpen = true,
            onboardingPersonalDrafts = OnboardingPersonalizer.defaultDrafts()
        )
    }
    fun completeOnboarding() = settingsHandler.markOnboardingCompleted()
    fun skipOnboarding() {
        onboardingSymbolSearchJobs.values.forEach { it.cancel() }
        onboardingSymbolSearchJobs.clear()
        _uiState.update {
            it.copy(
                onboardingPersonalDrafts = OnboardingPersonalizer.defaultDrafts(),
                isFirstRunLockCoachmarkDismissedInSession = false,
                postWizardRevealNonce = it.postWizardRevealNonce + 1L
            )
        }
        settingsHandler.markOnboardingCompleted()
    }
    fun testOnboardingVoice(isEnglish: Boolean = false) {
        previewOnboardingVoice(
            OnboardingVoicePreviewAction.PreviewSystem(
                text = OnboardingPolicy.sampleForLanguage(isEnglish),
                isEnglish = isEnglish
            )
        )
    }

    fun previewOnboardingVoice(action: OnboardingVoicePreviewAction) {
        when (action) {
            is OnboardingVoicePreviewAction.PreviewSystem ->
                ttsSpeaker.previewSystemVoice(action.text, action.isEnglish)
            is OnboardingVoicePreviewAction.PreviewInstalledNeural ->
                ttsSpeaker.previewInstalledNeuralVoice(
                    packId = action.packId,
                    voiceId = action.voiceId,
                    text = action.text,
                    isEnglish = action.isEnglish
                )
            is OnboardingVoicePreviewAction.PreviewBundledClip ->
                ttsSpeaker.previewBundledVoiceClip(action.clip)
            is OnboardingVoicePreviewAction.PreviewSystemOnlyWithPendingNeuralNote ->
                ttsSpeaker.previewSystemVoice(action.systemText, action.isEnglish)
        }
    }
    fun selectOnboardingStarterLevel(starterId: String) {
        if (_uiState.value.boardset?.profile?.activeStarterId == starterId) return
        switchStarterBoardset(starterId = starterId, autoApplyPackId = null)
    }

    /**
     * Kicks off optional natural neural voice download asynchronously in the background when
     * advancing past Onboarding Step 2 so the communicator reaches the board immediately (F38).
     */
    fun startBackgroundNeuralVoiceFromOnboarding(packId: String, voiceId: String) {
        when (packId) {
            SpeechEngineId.POCKET_ENGLISH -> selectPocketEnglishVoice(voiceId)
            SpeechEngineId.POCKET_GREEK -> selectPocketVoice(voiceId)
        }
        val state = _uiState.value
        val packState = when (packId) {
            SpeechEngineId.POCKET_ENGLISH -> state.pocketEnglishPackState
            SpeechEngineId.POCKET_GREEK -> state.pocketPackState
            SpeechEngineId.SUPERTONIC -> state.supertonicPackState
            else -> null
        }
        if (packState?.isInstalled == true) {
            selectSpeechEngine(packId)
        } else if (packState?.status != VoicePackStatus.DOWNLOADING) {
            startVoicePackDownload(packId)
        }
    }
    fun updateOnboardingPersonalWord(slotIndex: Int, word: String) {
        _uiState.update { state ->
            val updated = state.onboardingPersonalDrafts.mapIndexed { idx, draft ->
                if (idx == slotIndex) {
                    draft.copy(word = word, matchedSymbol = if (word.isBlank()) null else draft.matchedSymbol)
                } else {
                    draft
                }
            }
            state.copy(onboardingPersonalDrafts = updated)
        }
        onboardingSymbolSearchJobs[slotIndex]?.cancel()
        val trimmed = word.trim()
        val lib = symbolLibrary
        if (trimmed.isEmpty() || lib == null || !lib.packsState.value.hasAnyInstalledPack) return
        onboardingSymbolSearchJobs[slotIndex] = viewModelScope.launch {
            delay(140L)
            val best = runCatching { lib.search(query = trimmed, packFilter = null, limit = 1) }
                .getOrDefault(emptyList())
                .firstOrNull()
            _uiState.update { state ->
                val current = state.onboardingPersonalDrafts.getOrNull(slotIndex)
                if (current == null || current.word.trim() != trimmed) {
                    state
                } else {
                    val updated = state.onboardingPersonalDrafts.mapIndexed { idx, draft ->
                        if (idx == slotIndex) draft.copy(matchedSymbol = best) else draft
                    }
                    state.copy(onboardingPersonalDrafts = updated)
                }
            }
        }
    }
    fun clearOnboardingPersonalPhoto(slotIndex: Int) {
        _uiState.update { state ->
            val updated = state.onboardingPersonalDrafts.mapIndexed { idx, draft ->
                if (idx == slotIndex) draft.copy(localPhotoPath = null) else draft
            }
            state.copy(onboardingPersonalDrafts = updated)
        }
    }
    fun completeOnboardingWithPersonalizations() {
        onboardingSymbolSearchJobs.values.forEach { it.cancel() }
        onboardingSymbolSearchJobs.clear()
        val state = _uiState.value
        val boardset = state.boardset
        val drafts = state.onboardingPersonalDrafts
        if (boardset != null && drafts.any { it.word.isNotBlank() }) {
            val result = OnboardingPersonalizer.applyPersonalizations(boardset, drafts)
            if (result.addedCount > 0) {
                _uiState.update { current ->
                    current.copy(
                        boardset = result.boardset,
                        tileSymbolOverrides = current.tileSymbolOverrides + result.addedSymbolOverrides,
                        onboardingPersonalDrafts = OnboardingPersonalizer.defaultDrafts()
                    )
                }
                persistBoardset(result.boardset)
                if (result.addedSymbolOverrides.isNotEmpty()) {
                    persistCurrentCustomizations()
                }
            }
        } else {
            _uiState.update { it.copy(onboardingPersonalDrafts = OnboardingPersonalizer.defaultDrafts()) }
        }
        _uiState.update { it.copy(postWizardRevealNonce = it.postWizardRevealNonce + 1L) }
        settingsHandler.markOnboardingCompleted()
    }
    fun openBackupRestoreFromOnboarding() {
        onboardingSymbolSearchJobs.values.forEach { it.cancel() }
        onboardingSymbolSearchJobs.clear()
        _uiState.update {
            it.copy(
                onboardingPersonalDrafts = OnboardingPersonalizer.defaultDrafts(),
                isFirstRunLockCoachmarkDismissedInSession = false
            )
        }
        settingsHandler.markOnboardingCompleted()
        openCaregiverSheet(CaregiverSettingsTab.BACKUP_PRINT)
    }

    // --- Backup, Restore, Reset & Batch Symbol Apply (Q11 / F50) ---
    fun exportBackupToStream(outputStream: OutputStream) = backupHandler.exportToStream(outputStream)
    fun inspectBackupForImport(inputStream: InputStream) = backupHandler.inspectForImport(inputStream)
    fun dismissImportPreview() = _uiState.update { it.copy(pendingImportPreview = null) }
    fun dismissIncomingExternalFile() = _uiState.update {
        it.copy(pendingImportPreview = null, pendingCommercialFormatRedirect = null)
    }
    fun consumeIncomingFileNotice() = _uiState.update { it.copy(incomingFileNotice = null) }

    fun onIncomingBoardFileResult(result: IncomingBoardFileLoadResult) {
        when (result) {
            is IncomingBoardFileLoadResult.ImportPreviewReady -> _uiState.update {
                it.copy(
                    pendingImportPreview = result.preview,
                    pendingCommercialFormatRedirect = null,
                    incomingFileNotice = null
                )
            }
            is IncomingBoardFileLoadResult.CommercialFormatDetected -> _uiState.update {
                it.copy(
                    pendingImportPreview = null,
                    pendingCommercialFormatRedirect = PendingCommercialFormatRedirect(
                        format = result.format,
                        displayName = result.displayName
                    ),
                    incomingFileNotice = null
                )
            }
            is IncomingBoardFileLoadResult.UnsupportedFile -> _uiState.update {
                it.copy(incomingFileNotice = IncomingFileNoticeKind.UNSUPPORTED_FILE)
            }
            is IncomingBoardFileLoadResult.ImportFailed -> {
                val notice = when (result.feedbackKind) {
                    BackupFeedbackKind.ERROR_ZIP_SLIP -> IncomingFileNoticeKind.ERROR_ZIP_SLIP
                    BackupFeedbackKind.ERROR_TOO_LARGE -> IncomingFileNoticeKind.ERROR_TOO_LARGE
                    BackupFeedbackKind.ERROR_INVALID_FORMAT -> IncomingFileNoticeKind.ERROR_INVALID_FORMAT
                    else -> IncomingFileNoticeKind.ERROR_IO
                }
                _uiState.update { it.copy(incomingFileNotice = notice) }
            }
        }
    }

    fun unlockCaregiverSession() {
        val nextLock = CaregiverLockPolicy.onHoldUnlockCompleted(_uiState.value.caregiverLockState)
        settingsHandler.markSettingsUnlockedOnce()
        _uiState.update { it.copy(isCaregiverSessionUnlocked = nextLock.isSessionUnlocked) }
    }
    fun confirmPendingImport() = backupHandler.confirmPendingImport(
        searchSinglePack = symbolLibrary?.let { library ->
            { packId, query -> library.search(query = query, packFilter = packId, limit = 12) }
        }
    )
    fun resetBoardsetToDefault() = backupHandler.resetToDefault()
    fun refreshRollbackSnapshots() = backupHandler.refreshRollbackSnapshots()
    fun restoreRollbackSnapshot(snapshotId: String) = backupHandler.restoreRollbackSnapshot(snapshotId)

    // --- Google Drive Manual .obz Sync (Phase 3B PR 2) ---
    fun startDrivePickFromDrive() = driveSyncHandler.startPickFromDrive()
    fun onDriveAuthorizationIntentResult(resultOk: Boolean, data: Intent?) =
        driveSyncHandler.onAuthorizationIntentResult(resultOk, data)
    fun saveActiveBoardToDrive() = driveSyncHandler.saveActiveBoardToDrive()
    fun checkForRemoteDriveUpdates(manual: Boolean = false) =
        driveSyncHandler.checkForRemoteDriveUpdates(manual)
    fun setDriveAutoCheckWifiOnly(enabled: Boolean) = settingsHandler.setDriveAutoCheckWifiOnly(enabled)
    fun pushBoardToDrive(boardId: String) = driveSyncHandler.pushBoardToDrive(boardId)
    fun pullBoardFromDrive(boardId: String) = driveSyncHandler.pullBoardFromDrive(boardId)
    fun openDriveBoardVersions(boardId: String) = driveSyncHandler.openBoardVersions(boardId)
    fun retryLoadDriveVersions() = driveSyncHandler.retryLoadVersions()
    fun restoreDriveRevision(boardId: String, revisionId: String) =
        driveSyncHandler.restoreDriveRevision(boardId, revisionId)
    fun dismissDriveVersions() = driveSyncHandler.dismissVersions()
    fun unlinkBoardFromDrive(boardId: String) = driveSyncHandler.unlinkBoardFromDrive(boardId)
    fun disconnectGoogleDrive() = driveSyncHandler.disconnectDrive()
    fun confirmDriveLinkMatch() = driveSyncHandler.confirmPendingLinkMatch()
    fun importDriveLinkMatchAsNew() = driveSyncHandler.importPendingLinkMatchAsNew()
    fun dismissDriveLinkMatch() = driveSyncHandler.dismissPendingLinkMatch()
    fun resolveDriveConflictPull() = driveSyncHandler.resolveConflictPullFromDrive()
    fun resolveDriveConflictSaveCopy() = driveSyncHandler.resolveConflictSaveAsCopy()
    fun resolveDriveConflictOverwrite() = driveSyncHandler.resolveConflictOverwriteDrive()
    fun dismissDriveConflict() = driveSyncHandler.dismissPendingConflict()
    fun clearDriveFeedback() = driveSyncHandler.clearFeedback()
    fun switchStarterBoardset(starterId: String, autoApplyPackId: String?) = backupHandler.switchStarterBoardset(
        starterId = starterId,
        autoApplyPackId = autoApplyPackId,
        searchSinglePack = { packId, query ->
            symbolLibrary?.search(query = query, packFilter = packId, limit = 12) ?: emptyList()
        }
    )
    fun applySymbolPackToBoard(options: BatchApplyOptions) = backupHandler.applySymbolPackToBoard(
        options = options,
        searchSinglePack = { packId, query ->
            symbolLibrary?.search(query = query, packFilter = packId, limit = 12) ?: emptyList()
        }
    )
    fun undoBatchSymbolApply() = backupHandler.undoBatchApply()
    fun dismissBatchApplySummary() = _uiState.update { it.copy(batchApplySummary = null) }

    // --- Quick Board Switcher & Boards Manager ---
    fun openRoutineSwitcher() {
        boardsManagerHandler.refreshMyBoards()
        _uiState.update {
            it.copy(
                isCaregiverSheetOpen = false,
                isRoutineSwitcherOpen = true,
                isKeyboardOpen = false
            )
        }
    }
    fun dismissRoutineSwitcher() = _uiState.update { it.copy(isRoutineSwitcherOpen = false) }
    fun openBoardsManagerFromSwitcher() {
        boardsManagerHandler.refreshMyBoards()
        ttsSpeaker.refreshVoiceStatus()
        symbolLibrary?.refreshPacks()
        _uiState.update {
            it.copy(
                isRoutineSwitcherOpen = false,
                isCaregiverSheetOpen = true,
                caregiverSettingsTab = CaregiverSettingsTab.BOARDS_DISPLAY,
                isBoardsManagerOpen = true,
                isSymbolLibrariesOpen = false
            )
        }
    }
    fun openBoardsManagerInSettings() {
        boardsManagerHandler.refreshMyBoards()
        _uiState.update {
            it.copy(
                caregiverSettingsTab = CaregiverSettingsTab.BOARDS_DISPLAY,
                isBoardsManagerOpen = true,
                isSymbolLibrariesOpen = false
            )
        }
    }
    fun closeBoardsManagerInSettings() = _uiState.update { it.copy(isBoardsManagerOpen = false) }
    fun openSymbolLibrariesInSettings() {
        symbolLibrary?.refreshPacks()
        _uiState.update {
            it.copy(
                caregiverSettingsTab = CaregiverSettingsTab.BOARDS_DISPLAY,
                isBoardsManagerOpen = false,
                isSymbolLibrariesOpen = true
            )
        }
    }
    fun closeSymbolLibrariesInSettings() = _uiState.update { it.copy(isSymbolLibrariesOpen = false) }
    fun activateUserBoard(boardId: String) = boardsManagerHandler.activateBoard(boardId)
    fun addBoardFromBuiltInTemplate(templateId: String, localizedTitle: String?) =
        boardsManagerHandler.addBoardFromTemplate(templateId, localizedTitle)
    fun createEmptyUserBoard(name: String, gridRows: Int, gridColumns: Int, language: String) =
        boardsManagerHandler.createEmptyBoard(name, gridRows, gridColumns, language)
    fun renameUserBoard(boardId: String, newName: String) = boardsManagerHandler.renameBoard(boardId, newName)
    fun duplicateUserBoard(boardId: String) = boardsManagerHandler.duplicateBoard(boardId)
    fun deleteUserBoard(boardId: String) = boardsManagerHandler.deleteBoard(boardId)
    fun exportUserBoardToStream(boardId: String, outputStream: OutputStream) =
        boardsManagerHandler.exportBoardToStream(boardId, outputStream)
    fun consumeBoardsManagerNotice() = boardsManagerHandler.consumeNotice()
    fun unlockCaregiverAndEnterEditMode() {
        val nextLock = CaregiverLockPolicy.onHoldUnlockCompleted(_uiState.value.caregiverLockState)
        settingsHandler.markSettingsUnlockedOnce()
        _uiState.update { it.copy(isCaregiverSessionUnlocked = nextLock.isSessionUnlocked) }
        enterEditMode()
    }
    fun dismissFirstRunLockTip() {
        _uiState.update { it.copy(isFirstRunLockCoachmarkDismissedInSession = true) }
    }
    fun saveCurrentBoardAsRoutine(name: String) = backupHandler.saveCurrentBoardAsRoutine(name)
    fun switchToBuiltInRoutine(starterId: String) = backupHandler.switchToBuiltInRoutine(starterId)
    fun switchToSavedRoutine(routineId: String) = backupHandler.switchToSavedRoutine(routineId)
    fun deleteSavedRoutine(routineId: String) = backupHandler.deleteSavedRoutine(routineId)

    fun clearBackupFeedback() = _uiState.update { it.copy(backupFeedback = null) }
    fun startSymbolPackDownload(packId: String) = symbolLibrary?.startPackDownload(packId) ?: Unit
    fun cancelSymbolPackDownload(packId: String) = symbolLibrary?.cancelPackDownload(packId) ?: Unit
    fun deleteSymbolPack(packId: String) = symbolLibrary?.deletePack(packId) ?: Unit

    fun navigateToBoard(boardId: String) {
        cancelPendingAutoReturn()
        _uiState.update { s ->
            if (s.boardset?.boardsById?.containsKey(boardId) != true || s.currentBoardId == boardId) s.copy(stripState = s.stripState.clearSelection())
            else s.copy(
                boardStack = s.boardStack + boardId,
                folderTransitionDirection = FolderTransitionDirection.ENTER_FOLDER,
                stripState = s.stripState.clearSelection()
            )
        }
        photoHandler.syncActiveBoard(_uiState.value.currentBoardId, _uiState.value.currentBoardPageIndex)
        ttsSpeaker.setBoardLocale(_uiState.value.currentBoard?.locale)
    }

    fun navigateBack() {
        cancelPendingAutoReturn()
        val state = _uiState.value
        if (state.boardStack.size <= 1) return
        if (!state.isEditMode && state.settings.folderNavSoundEnabled) {
            folderSoundPlayer.playFolderBack()
        }
        _uiState.update { s ->
            if (s.boardStack.size <= 1) s.copy(stripState = s.stripState.clearSelection())
            else s.copy(
                boardStack = s.boardStack.dropLast(1),
                folderTransitionDirection = FolderTransitionDirection.RETURN_HOME,
                stripState = s.stripState.clearSelection()
            )
        }
        photoHandler.syncActiveBoard(_uiState.value.currentBoardId, _uiState.value.currentBoardPageIndex)
        ttsSpeaker.setBoardLocale(_uiState.value.currentBoard?.locale)
    }
    fun onBoardPageChanged(boardId: String, pageIndex: Int) {
        _uiState.update { s ->
            if (s.pageIndexByBoardId[boardId] == pageIndex) s else s.copy(pageIndexByBoardId = s.pageIndexByBoardId + (boardId to pageIndex))
        }
        photoHandler.syncPageIndex(pageIndex)
    }
    fun toggleSelectStripToken(index: Int) = _uiState.update { it.copy(stripState = it.stripState.toggleSelectToken(index)) }
    fun removeStripTokenAt(index: Int) = _uiState.update { it.copy(stripState = it.stripState.removeAt(index)) }
    fun clearStripTokenSelection() = _uiState.update { it.copy(stripState = it.stripState.clearSelection()) }
    fun backspace() {
        val state = _uiState.value
        if (state.stripState.selectedTokenIndex == null &&
            state.isKeyboardOpen &&
            state.keyboardDraft.draftWord.isNotEmpty()
        ) {
            keyboardHandler.onKeyboardKeyPressed(KeyboardKey.Backspace)
        } else {
            _uiState.update { it.copy(stripState = it.stripState.backspace()) }
        }
    }
    fun clearStrip() {
        if (_uiState.value.isSpeaking) ttsSpeaker.stop()
        _uiState.update {
            it.copy(
                stripState = it.stripState.clear(),
                keyboardDraft = org.hermestalk.aac.keyboard.KeyboardDraftState(),
                keyboardSuggestions = emptyList()
            )
        }
    }
    fun undoClear() = _uiState.update { it.copy(stripState = it.stripState.undoClear()) }
    fun speakStrip() {
        _uiState.update { it.copy(stripState = it.stripState.clearSelection()) }
        keyboardHandler.commitPendingDraftBeforeSpeak()
        val items = _uiState.value.stripState.items
        if (items.isNotEmpty()) {
            speakInflectedItems(items)
        }
    }

    private fun inflectStripItems(items: List<StripItem>): InflectedPhraseResult {
        val state = _uiState.value
        val boardLocale = state.currentBoard?.locale
        return greekPhraseInflector.inflect(
            tiles = items.map { item ->
                val isFreeTypedToken = item.buttonId.startsWith("kb_") || item.buttonId.startsWith("qp_")
                PhraseTileInput(
                    text = item.vocalization,
                    languageHint = boardLocale,
                    hasCustomAudio = !item.soundPath.isNullOrBlank(),
                    lockedInflectedForm = item.lockedInflectedForm ?: if (isFreeTypedToken) item.vocalization else null
                )
            },
            autoInflectEnabled = state.settings.smartGreekGrammarEnabled
        )
    }

    private fun speakInflectedItems(items: List<StripItem>) {
        val inflected = inflectStripItems(items)
        val whIntonationEnabled = _uiState.value.settings.smartGreekGrammarEnabled
        val phraseForHistory = inflected.spokenText.ifBlank { items.joinToString(" ") { it.vocalization } }
        val structuredTokens = items.mapIndexed { idx, item ->
            SpokenToken(
                label = item.label,
                spokenText = inflected.perTileSpokenText.getOrNull(idx)?.ifBlank { item.vocalization } ?: item.vocalization,
                customAudioPath = item.soundPath
            )
        }
        recordSpokenPhraseToHistory(phraseForHistory, structuredTokens)
        if (!MixedSpeechSequencer.hasCustomAudio(items)) {
            activeSpokenTokenToTileMap = inflected.tokenToSourceTileIndex
            val spokenTokens = WhQuestionIntonation.applyToSpokenTokens(
                tokens = inflected.spokenTokens,
                enabled = whIntonationEnabled
            )
            ttsSpeaker.speakSequence(spokenTokens)
        } else {
            activeSpokenTokenToTileMap = items.indices.toList()
            val rawAdapted = items.mapIndexed { idx, item ->
                if (!item.soundPath.isNullOrBlank()) {
                    item
                } else {
                    item.copy(
                        vocalization = inflected.perTileSpokenText.getOrNull(idx)?.ifBlank { item.vocalization }
                            ?: item.vocalization
                    )
                }
            }
            val lastIdx = rawAdapted.lastIndex
            val adaptedItems = if (whIntonationEnabled &&
                lastIdx >= 0 &&
                rawAdapted[lastIdx].soundPath.isNullOrBlank() &&
                !WhQuestionIntonation.hasExplicitTerminalPunctuation(rawAdapted[lastIdx].vocalization) &&
                WhQuestionIntonation.isWhQuestionPhrase(rawAdapted.map { it.vocalization })
            ) {
                rawAdapted.mapIndexed { idx, item ->
                    if (idx == lastIdx) item.copy(vocalization = "${item.vocalization.trimEnd()}?") else item
                }
            } else {
                rawAdapted
            }
            ttsSpeaker.speakMixedSequence(adaptedItems)
        }
    }
    fun playAttentionChime() = folderSoundPlayer.playAttentionChime()
    fun openHistorySheet() = _uiState.update { it.copy(isHistorySheetOpen = true) }
    fun closeHistorySheet() = _uiState.update { it.copy(isHistorySheetOpen = false) }
    fun setPrivateMode(enabled: Boolean) = _uiState.update { state ->
        state.copy(isPrivateMode = enabled && state.settings.sentenceHistoryEnabled)
    }
    fun togglePrivateMode() = _uiState.update { state ->
        state.copy(isPrivateMode = !state.isPrivateMode && state.settings.sentenceHistoryEnabled)
    }
    fun speakAndLoadHistoryEntry(entry: HistoryPhraseEntry) {
        val tokens = entry.resolvedTokens()
        if (tokens.isEmpty()) return
        val loadedItems = tokens.mapIndexed { idx, token ->
            StripItem(
                buttonId = "hist_${idx}_${token.label}",
                label = token.label,
                vocalization = token.spokenText,
                soundPath = token.customAudioPath
            )
        }
        _uiState.update { current ->
            current.copy(
                stripState = MessageStripState(items = loadedItems),
                keyboardDraft = org.hermestalk.aac.keyboard.KeyboardDraftState(),
                keyboardSuggestions = emptyList()
            )
        }
        recordSpokenPhraseToHistory(entry.text, tokens)
        val whIntonationEnabled = _uiState.value.settings.smartGreekGrammarEnabled
        val lastIdx = loadedItems.lastIndex
        val spokenItems = if (whIntonationEnabled &&
            lastIdx >= 0 &&
            loadedItems[lastIdx].soundPath.isNullOrBlank() &&
            !WhQuestionIntonation.hasExplicitTerminalPunctuation(loadedItems[lastIdx].vocalization) &&
            WhQuestionIntonation.isWhQuestionPhrase(loadedItems.map { it.vocalization })
        ) {
            loadedItems.mapIndexed { idx, item ->
                if (idx == lastIdx) item.copy(vocalization = "${item.vocalization.trimEnd()}?") else item
            }
        } else {
            loadedItems
        }
        ttsSpeaker.speakMixedSequence(spokenItems)
    }
    fun speakAndLoadHistoryPhrase(phraseText: String) {
        val clean = phraseText.trim()
        if (clean.isEmpty()) return
        speakAndLoadHistoryEntry(HistoryPhraseEntry(text = clean))
    }
    fun toggleFavoritePhrase(phraseText: String, tokens: List<SpokenToken> = emptyList()) {
        val updated = SentenceHistoryReducer.toggleFavorite(
            data = _uiState.value.sentenceHistory,
            phraseText = phraseText,
            tokens = tokens
        )
        _uiState.update { it.copy(sentenceHistory = updated) }
        viewModelScope.launch { runCatching { saveSentenceHistory(updated) } }
    }
    fun clearSentenceHistory() {
        val updated = SentenceHistoryReducer.clearRecent(_uiState.value.sentenceHistory)
        _uiState.update { it.copy(sentenceHistory = updated) }
        viewModelScope.launch { runCatching { saveSentenceHistory(updated) } }
    }
    private fun recordSpokenPhraseToHistory(phraseText: String, tokens: List<SpokenToken> = emptyList()) {
        val state = _uiState.value
        if (!SentenceHistoryPolicy.shouldRecordSpoken(
                sentenceHistoryEnabled = state.settings.sentenceHistoryEnabled,
                isPrivateMode = state.isPrivateMode
            )
        ) return
        val updated = SentenceHistoryReducer.recordSpoken(
            data = state.sentenceHistory,
            phraseText = phraseText,
            tokens = tokens
        )
        if (updated == state.sentenceHistory) return
        _uiState.update { it.copy(sentenceHistory = updated) }
        viewModelScope.launch { runCatching { saveSentenceHistory(updated) } }
    }
    private fun triggerModelingHalo(buttonId: String) {
        modelingHaloJob?.cancel()
        _uiState.update { it.copy(modelingHaloTileId = buttonId) }
        modelingHaloJob = viewModelScope.launch {
            delay(MODELING_HALO_DURATION_MS)
            _uiState.update { state ->
                if (state.modelingHaloTileId == buttonId) state.copy(modelingHaloTileId = null) else state
            }
            modelingHaloJob = null
        }
    }
    private fun playTileVoiceOrTts(soundPath: String?, spokenText: String) {
        if (!soundPath.isNullOrBlank()) {
            ttsSpeaker.playAudioClip(soundPath, spokenText, PlaybackPurpose.TILE_TAP_PREVIEW)
        } else {
            val formatted = WhQuestionIntonation.applyToSpokenWord(
                text = spokenText,
                enabled = _uiState.value.settings.smartGreekGrammarEnabled
            )
            ttsSpeaker.speakWord(formatted, PlaybackPurpose.TILE_TAP_PREVIEW)
        }
    }
    fun stopSpeaking() = ttsSpeaker.stop()
    fun toggleFlipBanner() {
        val state = _uiState.value
        val shouldOpen = !state.isBannerFlipped
        if (shouldOpen) {
            val activeDraft = if (state.isKeyboardOpen && !state.isEditMode) {
                state.keyboardDraft.draftWord
            } else {
                ""
            }
            val canFlip = CommunicatorLayoutPolicy.canFlipPartnerBanner(
                stripLabels = state.stripState.items.map { it.label },
                composingWord = activeDraft
            )
            if (!canFlip) return
            _uiState.update { it.copy(isBannerFlipped = true) }
            speakPartnerFlipBanner()
        } else {
            _uiState.update { it.copy(isBannerFlipped = false) }
        }
    }

    /**
     * Speaks the full partner-facing 180° banner phrase (finalized strip tokens + any in-progress
     * Typing Mode composing word) WITHOUT mutating `isKeyboardOpen` or `keyboardDraft` so rotating
     * back restores the exact in-progress typed + symbol buffer intact (F24 + F54).
     */
    fun speakPartnerFlipBanner() {
        val state = _uiState.value
        val baseItems = state.stripState.items
        val activeDraft = if (state.isKeyboardOpen && !state.isEditMode) {
            state.keyboardDraft.draftWord.trim()
        } else {
            ""
        }
        val combinedItems = if (activeDraft.isNotEmpty()) {
            baseItems + StripItem(
                buttonId = "kb_draft_$activeDraft",
                label = activeDraft,
                vocalization = activeDraft
            )
        } else {
            baseItems
        }
        if (combinedItems.isEmpty()) return
        speakInflectedItems(combinedItems)
    }

    fun dismissFlipBanner() = _uiState.update { it.copy(isBannerFlipped = false) }
    fun unlockCaregiverAndOpenSettings(initialTab: CaregiverSettingsTab = CaregiverSettingsTab.BOARDS_DISPLAY) {
        val nextLock = CaregiverLockPolicy.onHoldUnlockCompleted(_uiState.value.caregiverLockState)
        settingsHandler.markSettingsUnlockedOnce()
        _uiState.update { it.copy(isCaregiverSessionUnlocked = nextLock.isSessionUnlocked) }
        openCaregiverSheet(initialTab)
    }

    fun relockCaregiverSession() {
        val nextLock = CaregiverLockPolicy.onExplicitRelock(_uiState.value.caregiverLockState)
        if (_uiState.value.isEditMode) {
            exitEditMode()
        }
        _uiState.update {
            it.copy(
                isCaregiverSessionUnlocked = nextLock.isSessionUnlocked,
                isCaregiverSheetOpen = false,
                isBoardsManagerOpen = false,
                isSymbolLibrariesOpen = false,
                isRoutineSwitcherOpen = false,
                isFindWordOpen = false,
                isExploreMode = false,
                quickAddWord = QuickAddWordState(),
                backupFeedback = null
            )
        }
    }

    fun openCaregiverSheet(initialTab: CaregiverSettingsTab = CaregiverSettingsTab.BOARDS_DISPLAY) {
        ttsSpeaker.refreshVoiceStatus()
        symbolLibrary?.refreshPacks()
        appUpdateChecker.checkForUpdates(manual = false)
        backupHandler.refreshRollbackSnapshots()
        driveSyncHandler.checkForRemoteDriveUpdates(manual = false)
        _uiState.update {
            it.copy(
                isCaregiverSheetOpen = true,
                caregiverSettingsTab = initialTab,
                isBoardsManagerOpen = false,
                isSymbolLibrariesOpen = false,
                stripState = it.stripState.clearSelection()
            )
        }
    }
    fun selectCaregiverTab(tab: CaregiverSettingsTab) {
        if (tab == CaregiverSettingsTab.BACKUP_PRINT) {
            driveSyncHandler.checkForRemoteDriveUpdates(manual = false)
        }
        _uiState.update {
            it.copy(
                caregiverSettingsTab = tab,
                isBoardsManagerOpen = if (tab != CaregiverSettingsTab.BOARDS_DISPLAY) false else it.isBoardsManagerOpen,
                isSymbolLibrariesOpen = if (tab != CaregiverSettingsTab.BOARDS_DISPLAY) false else it.isSymbolLibrariesOpen
            )
        }
    }
    fun closeCaregiverSheet() = _uiState.update {
        it.copy(
            isCaregiverSheetOpen = false,
            isBoardsManagerOpen = false,
            isSymbolLibrariesOpen = false,
            backupFeedback = null
        )
    }
    fun dismissWhatsNewBanner() = settingsHandler.dismissWhatsNewBanner(currentVersionCode)
    fun checkForUpdatesManually() = appUpdateChecker.checkForUpdates(manual = true)
    fun startFlexibleAppUpdate(activity: Activity): Boolean = appUpdateChecker.startFlexibleUpdate(activity)
    fun completeAppUpdate() = appUpdateChecker.completeUpdate()
    fun setPagingMode(mode: PagingMode) = settingsHandler.setPagingMode(mode)
    fun setScrollSensitivity(sensitivity: ScrollSensitivity) = settingsHandler.setScrollSensitivity(sensitivity)
    fun setLabelPosition(position: LabelPosition) = settingsHandler.setLabelPosition(position)
    fun setSpeakOnTap(enabled: Boolean) = settingsHandler.setSpeakOnTap(enabled)
    fun setSoftTapClickEnabled(enabled: Boolean) = settingsHandler.setSoftTapClickEnabled(enabled)
    fun setAutoReturnEnabled(enabled: Boolean) = settingsHandler.setAutoReturnEnabled(enabled)
    fun setThemeMode(mode: ThemeMode) = settingsHandler.setThemeMode(mode)
    fun setOledTrueBlack(enabled: Boolean) = settingsHandler.setOledTrueBlack(enabled)
    fun applyScreenFeel(themeMode: ThemeMode, oledTrueBlack: Boolean) =
        settingsHandler.applyScreenFeel(themeMode, oledTrueBlack)
    fun setFitzgeraldColorMode(mode: FitzgeraldColorMode) =
        settingsHandler.setFitzgeraldColorMode(mode)
    fun setCaregiverPreset(preset: String) = settingsHandler.setCaregiverPreset(preset)
    fun setCaregiverExperienceTier(tier: CaregiverExperienceTier) =
        settingsHandler.setCaregiverExperienceTier(tier)
    fun setFullScreenHideStatusBar(enabled: Boolean) = settingsHandler.setFullScreenHideStatusBar(enabled)
    fun setFolderNavSoundEnabled(enabled: Boolean) = settingsHandler.setFolderNavSoundEnabled(enabled)
    fun setKeyboardLayout(layout: GreekKeyboardLayout) = settingsHandler.setKeyboardLayout(layout)
    fun setKeyboardMode(mode: GreekKeyboardMode) {
        settingsHandler.setKeyboardMode(mode)
        keyboardHandler.onKeyboardModeChanged(mode)
    }
    fun setKeyboardSpeakWordOnSpace(enabled: Boolean) = settingsHandler.setKeyboardSpeakWordOnSpace(enabled)
    fun setKeyboardUppercaseKeycaps(enabled: Boolean) = settingsHandler.setKeyboardUppercaseKeycaps(enabled)
    fun setModelingHaloEnabled(enabled: Boolean) = settingsHandler.setModelingHaloEnabled(enabled)
    fun setMessageStripHeightPreset(preset: MessageStripHeightPreset) = settingsHandler.setMessageStripHeightPreset(preset)
    fun setBigFolderBackTileEnabled(enabled: Boolean) = settingsHandler.setBigFolderBackTileEnabled(enabled)
    fun setShowFolderHeaderBackPillWithBigTile(enabled: Boolean) =
        settingsHandler.setShowFolderHeaderBackPillWithBigTile(enabled)
    fun setSentenceHistoryEnabled(enabled: Boolean) = settingsHandler.setSentenceHistoryEnabled(enabled)
    fun setShowStripShareButton(enabled: Boolean) = settingsHandler.setShowStripShareButton(enabled)
    fun setDeviceAlertsEnabled(enabled: Boolean) = settingsHandler.setDeviceAlertsEnabled(enabled)
    fun setKeyguardFixedGeometry(enabled: Boolean) = settingsHandler.setKeyguardFixedGeometry(enabled)
    fun setTouchActivationMode(mode: TouchActivationMode) = settingsHandler.setTouchActivationMode(mode)
    fun setTouchHoldDurationMs(durationMs: Int) = settingsHandler.setTouchHoldDurationMs(durationMs)
    fun setRequireCaregiverLock(required: Boolean) = settingsHandler.setRequireCaregiverLock(required)
    fun setCaregiverAutoRelockMinutes(minutes: Int) = settingsHandler.setCaregiverAutoRelockMinutes(minutes)
    fun setDualChannelAudioPreviewEnabled(enabled: Boolean) = settingsHandler.setDualChannelAudioPreviewEnabled(enabled)
    fun setSmartGreekGrammarEnabled(enabled: Boolean) = settingsHandler.setSmartGreekGrammarEnabled(enabled)
    fun setLongPressWordFormsEnabled(enabled: Boolean) = settingsHandler.setLongPressWordFormsEnabled(enabled)
    fun setPointerHoverHighlightEnabled(enabled: Boolean) = settingsHandler.setPointerHoverHighlightEnabled(enabled)
    fun setHoverDwellActivationEnabled(enabled: Boolean) = settingsHandler.setHoverDwellActivationEnabled(enabled)
    fun setHoverDwellDurationMs(durationMs: Int) = settingsHandler.setHoverDwellDurationMs(durationMs)
    fun setHoverSaccadeGraceMs(graceMs: Int) = settingsHandler.setHoverSaccadeGraceMs(graceMs)
    fun setSpeechRate(rate: Float) = settingsHandler.setSpeechRate(rate)
    fun setSpeechPitch(pitch: Float) = settingsHandler.setSpeechPitch(pitch)
    fun resetSpeechTuning() = settingsHandler.resetSpeechTuning()
    fun selectGreekVoice(voiceName: String) = settingsHandler.selectGreekVoice(voiceName)
    fun selectEnglishVoice(voiceName: String) = settingsHandler.selectEnglishVoice(voiceName)
    fun selectSpeechEngine(engineId: String) = settingsHandler.selectSpeechEngine(engineId)
    fun selectNeuralSpeaker(sid: Int) = settingsHandler.selectNeuralSpeaker(sid)
    fun selectPocketVoice(voiceId: String) = settingsHandler.selectPocketVoice(voiceId)
    fun selectPocketEnglishVoice(voiceId: String) = settingsHandler.selectPocketEnglishVoice(voiceId)
    fun startVoicePackDownload(packId: String) = ttsSpeaker.startVoicePackDownload(packId)
    fun cancelVoicePackDownload(packId: String) = ttsSpeaker.cancelVoicePackDownload(packId)
    fun deleteVoicePack(packId: String) = settingsHandler.deleteVoicePack(packId)
    fun dismissPocketFallbackNotice() = ttsSpeaker.dismissPocketFallbackNotice()
    fun clearAudioCache() = ttsSpeaker.clearAudioCache()
    fun testGreekVoice() = ttsSpeaker.speakWord("Γεια! Αυτή είναι η φωνή μου.")
    fun testEnglishVoice() = ttsSpeaker.speakWord("Hello, I am ready to talk.")
    fun refreshVoiceStatus() {
        ttsSpeaker.refreshVoiceStatus()
        symbolLibrary?.refreshPacks()
    }

    override fun onCleared() {
        cancelPendingAutoReturn()
        modelingHaloJob?.cancel()
        countdownTickerJob?.cancel()
        editorHandler.cancelSearch()
        quickAddHandler.cancelSearch()
        ttsSpeaker.shutdown()
        folderSoundPlayer.release()
        symbolLibrary?.shutdown()
        greekLexicon.close()
        appUpdateChecker.release()
        super.onCleared()
    }

    private fun scheduleAutoReturnDwell() {
        pendingAutoReturnJob?.cancel()
        pendingAutoReturnJob = viewModelScope.launch {
            if (autoReturnDwellMs > 0L) {
                delay(autoReturnDwellMs)
            }
            _uiState.update { current ->
                val rootId = current.boardset?.rootBoardId
                if (rootId != null && !current.isAtHome) {
                    current.copy(
                        boardStack = listOf(rootId),
                        folderTransitionDirection = FolderTransitionDirection.RETURN_HOME,
                        autoReturnHighlightedTileId = null
                    )
                } else {
                    current.copy(autoReturnHighlightedTileId = null)
                }
            }
            pendingAutoReturnJob = null
        }
    }

    private fun cancelPendingAutoReturn() {
        pendingAutoReturnJob?.cancel()
        pendingAutoReturnJob = null
        if (_uiState.value.autoReturnHighlightedTileId != null) {
            _uiState.update { it.copy(autoReturnHighlightedTileId = null) }
        }
    }

    private fun persistBoardset(boardset: LoadedBoardset) {
        val rootBoard = boardset.boardsById[boardset.rootBoardId]
        val coreBoard = rootBoard?.extHermesPinnedCoreBoardId?.let { boardset.boardsById[it] }
        ttsSpeaker.updatePrewarmBoards(coreBoard = coreBoard, homeBoard = rootBoard)
        viewModelScope.launch {
            runCatching { boardsetOps.saveBoardset(boardset) }
            boardsManagerHandler.refreshMyBoards()
        }
    }

    private fun persistCurrentCustomizations() {
        val s = _uiState.value
        val snapshot = TileCustomizations(s.tileSymbolOverrides, s.tileVisibilityOverrides)
        viewModelScope.launch { runCatching { saveTileCustomizations(snapshot) } }
    }

    private fun captureFolderDeleteRollback(
        boardset: LoadedBoardset,
        customizations: TileCustomizations
    ) {
        val boardName = _uiState.value.myBoards.firstOrNull { it.id == boardset.boardsetId }?.name.orEmpty()
        viewModelScope.launch {
            runCatching {
                boardsetOps.captureRollbackSnapshot(
                    reason = RollbackReason.PRE_DELETE_FOLDER,
                    boardId = boardset.boardsetId,
                    boardName = boardName,
                    boardset = boardset,
                    customizations = customizations,
                    loadPackBlob = { p, s -> symbolLibrary?.loadRawBlob(p, s) }
                )
            }
            backupHandler.refreshRollbackSnapshots()
        }
    }

    private fun capturePreEditRollbackIfNeeded(
        boardset: LoadedBoardset,
        customizations: TileCustomizations
    ) {
        if (_uiState.value.isEditMode && !preEditCheckedBoardIdsInEditSession.add(boardset.boardsetId)) {
            return
        }
        viewModelScope.launch {
            val captured = runCatching {
                boardsetOps.capturePreEditRollbackIfNeeded(
                    boardset = boardset,
                    customizations = customizations,
                    loadPackBlob = { p, s -> symbolLibrary?.loadRawBlob(p, s) }
                )
            }.getOrNull()
            if (captured != null) {
                backupHandler.refreshRollbackSnapshots()
            }
        }
    }

    private fun resolveTargetBoardId(button: ObfButton, boardset: LoadedBoardset): String? {
        val loadRef = button.loadBoard ?: return null
        if (loadRef.id != null && boardset.boardsById.containsKey(loadRef.id)) return loadRef.id
        if (loadRef.path != null) {
            return boardset.manifest.paths.boards.entries.firstOrNull { (_, p) -> p == loadRef.path }?.key
        }
        return null
    }

    companion object {
        const val DEFAULT_AUTO_RETURN_DWELL_MS: Long = 250L
        const val MODELING_HALO_DURATION_MS: Long = 450L

        fun factory(
            loadBoardset: suspend () -> LoadedBoardset,
            ttsSpeaker: TtsSpeaker,
            saveProfile: suspend (UserProfile) -> Unit = {},
            symbolLibrary: SymbolLibraryController? = null,
            loadTileCustomizations: suspend () -> TileCustomizations = { TileCustomizations() },
            saveTileCustomizations: suspend (TileCustomizations) -> Unit = {},
            boardsetOps: BoardsetPersistenceOps = BoardsetPersistenceOps.NoOp,
            folderSoundPlayer: FolderNavigationSoundPlayer = NoOpFolderNavigationSoundPlayer,
            loadAutocompleteEngine: suspend () -> GreekAutocompleteEngine = { GreekAutocompleteEngine.EMPTY },
            loadPersonalWordFrequencies: suspend () -> Map<String, Int> = { emptyMap() },
            savePersonalWordFrequencies: suspend (Map<String, Int>) -> Unit = {},
            loadSentenceHistory: suspend () -> SentenceHistoryData = { SentenceHistoryData() },
            saveSentenceHistory: suspend (SentenceHistoryData) -> Unit = {},
            deleteOrphanedAudioFile: (String) -> Unit = {},
            appUpdateChecker: AppUpdateChecker = NoOpAppUpdateChecker(),
            currentVersionCode: Int = BuildConfig.VERSION_CODE,
            batteryPercentProvider: () -> Int = { 100 },
            greekLexicon: GreekLexiconLookup = GreekLexiconLookup.Empty,
            driveAuthProvider: DriveAuthProvider = DriveAuthProvider.NoOp,
            driveSyncCoordinator: DriveSyncCoordinator? = null,
            driveUpdateChecker: DriveUpdateChecker? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = CommunicatorViewModel(
                loadBoardset = loadBoardset,
                ttsSpeaker = ttsSpeaker,
                saveProfile = saveProfile,
                symbolLibrary = symbolLibrary,
                loadTileCustomizations = loadTileCustomizations,
                saveTileCustomizations = saveTileCustomizations,
                boardsetOps = boardsetOps,
                folderSoundPlayer = folderSoundPlayer,
                savedStateHandle = extras.createSavedStateHandle(),
                loadAutocompleteEngine = loadAutocompleteEngine,
                loadPersonalWordFrequencies = loadPersonalWordFrequencies,
                savePersonalWordFrequencies = savePersonalWordFrequencies,
                loadSentenceHistory = loadSentenceHistory,
                saveSentenceHistory = saveSentenceHistory,
                deleteOrphanedAudioFile = deleteOrphanedAudioFile,
                appUpdateChecker = appUpdateChecker,
                currentVersionCode = currentVersionCode,
                batteryPercentProvider = batteryPercentProvider,
                greekLexicon = greekLexicon,
                driveAuthProvider = driveAuthProvider,
                driveSyncCoordinator = driveSyncCoordinator,
                driveUpdateChecker = driveUpdateChecker
            ) as T

            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = CommunicatorViewModel(
                loadBoardset = loadBoardset,
                ttsSpeaker = ttsSpeaker,
                saveProfile = saveProfile,
                symbolLibrary = symbolLibrary,
                loadTileCustomizations = loadTileCustomizations,
                saveTileCustomizations = saveTileCustomizations,
                boardsetOps = boardsetOps,
                folderSoundPlayer = folderSoundPlayer,
                savedStateHandle = SavedStateHandle(),
                loadAutocompleteEngine = loadAutocompleteEngine,
                loadPersonalWordFrequencies = loadPersonalWordFrequencies,
                savePersonalWordFrequencies = savePersonalWordFrequencies,
                loadSentenceHistory = loadSentenceHistory,
                saveSentenceHistory = saveSentenceHistory,
                deleteOrphanedAudioFile = deleteOrphanedAudioFile,
                appUpdateChecker = appUpdateChecker,
                currentVersionCode = currentVersionCode,
                batteryPercentProvider = batteryPercentProvider,
                greekLexicon = greekLexicon,
                driveAuthProvider = driveAuthProvider,
                driveSyncCoordinator = driveSyncCoordinator,
                driveUpdateChecker = driveUpdateChecker
            ) as T
        }
    }
}
