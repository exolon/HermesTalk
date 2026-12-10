package org.hermestalk.aac.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SupertonicSpeakerPresets
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.keyboard.GreekKeyboardEngine
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.keyboard.KeyAudioProvider
import org.hermestalk.aac.keyboard.KeyboardDraftState
import org.hermestalk.aac.keyboard.KeyboardKey
import org.hermestalk.aac.keyboard.TtsGreekLetterAudioProvider
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.symbols.SymbolLibraryController
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.theme.ThemeMode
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
    private val keyAudioProvider: KeyAudioProvider = TtsGreekLetterAudioProvider
) : ViewModel() {

    private var pendingAutoReturnJob: Job? = null

    private val _uiState = MutableStateFlow(CommunicatorUiState())
    val uiState: StateFlow<CommunicatorUiState> = _uiState.asStateFlow()

    private val _launchAppEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val launchAppEvents: SharedFlow<String> = _launchAppEvents.asSharedFlow()

    val symbolBitmapLoader: SymbolBitmapLoader?
        get() = symbolLibrary?.bitmapLoader

    private val editorHandler = TileEditorHandler(
        scope = viewModelScope,
        uiState = _uiState,
        symbolLibrary = symbolLibrary,
        resolveTargetBoardId = ::resolveTargetBoardId,
        onNavigateToBoard = ::navigateToBoard,
        onPersistBoardset = ::persistBoardset,
        onPersistCustomizations = ::persistCurrentCustomizations
    )
    private val backupHandler = BackupRestoreHandler(
        scope = viewModelScope,
        uiState = _uiState,
        boardsetOps = boardsetOps,
        loadPackBlob = { p, s -> symbolLibrary?.loadRawBlob(p, s) },
        saveTileCustomizations = saveTileCustomizations,
        saveProfile = saveProfile,
        onBoardsetReplaced = { loaded, cust -> applyLoadedBoardset(loaded, cust, initializeSpeechFromProfile = false) }
    )
    private val settingsHandler = SettingsPreferencesHandler(
        scope = viewModelScope,
        uiState = _uiState,
        ttsSpeaker = ttsSpeaker,
        saveProfile = saveProfile
    )

    init {
        observeSpeechState()
        observeSymbolPacks()
        loadInitialBoardset()
    }

    private fun observeSpeechState() {
        viewModelScope.launch {
            ttsSpeaker.speechState.collect { speech ->
                _uiState.update { state ->
                    state.copy(
                        isSpeaking = speech.isSpeaking,
                        activeSpokenWordIndex = speech.activeWordIndex,
                        voiceStatus = speech.voiceStatus,
                        availableGreekVoices = speech.availableVoices,
                        selectedVoiceName = speech.selectedVoiceName ?: state.selectedVoiceName,
                        supertonicPackState = speech.supertonicPackState,
                        pocketPackState = speech.pocketPackState,
                        isPocketRamEligible = speech.isPocketRamEligible,
                        prewarmProgress = speech.prewarmProgress,
                        cacheSizeBytes = speech.cacheSizeBytes,
                        lastSynthesisLatency = speech.lastLatency,
                        settings = state.settings.copy(
                            speechEngineId = speech.activeEngineId,
                            neuralSpeakerId = speech.neuralSpeakerId,
                            pocketVoiceId = speech.pocketVoiceId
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
        ttsSpeaker.updatePrewarmBoards(coreBoard = coreBoard, homeBoard = rootBoard)

        if (initializeSpeechFromProfile) {
            val defaults = loaded.profile.defaults
            val paging = if (rootBoard?.extHermesPagingMode == "vertical_scroll") PagingMode.VERTICAL_SCROLL else PagingMode.VERTICAL_SNAP
            val labelPos = if (defaults.textPosition == ObfButton.TextPosition.ABOVE) LabelPosition.ABOVE else LabelPosition.BELOW
            val rate = loaded.profile.tts.rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE)
            val pitch = loaded.profile.tts.pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
            val sid = SupertonicSpeakerPresets.clampSpeakerId(loaded.profile.neuralSpeakerId, SupertonicSpeakerPresets.presets.size)
            val pocketVoice = PocketVoicePresets.sanitizeVoiceId(loaded.profile.pocketVoiceId)
            ttsSpeaker.setSpeechTuning(rate = rate, pitch = pitch)
            ttsSpeaker.setPreferredVoice(loaded.profile.ttsVoiceName)
            ttsSpeaker.setNeuralSpeaker(sid)
            ttsSpeaker.setPocketVoice(pocketVoice)
            ttsSpeaker.setSpeechEngine(loaded.profile.speechEngineId)
            val themeMode = ThemeMode.fromPersisted(
                themeMode = loaded.profile.themeMode,
                legacyDarkTheme = loaded.profile.legacyDarkTheme
            )
            val kbLayout = GreekKeyboardLayout.fromPersisted(loaded.profile.keyboardLayout)
            val kbMode = GreekKeyboardMode.fromPersisted(loaded.profile.keyboardMode)
            val showWizard = OnboardingPolicy.shouldShowOnStartup(
                onboardingCompleted = loaded.profile.onboardingCompleted
            )
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    errorMessage = null,
                    boardset = loaded,
                    boardStack = listOf(loaded.rootBoardId),
                    folderTransitionDirection = FolderTransitionDirection.NONE,
                    autoReturnHighlightedTileId = null,
                    pageIndexByBoardId = emptyMap(),
                    isOnboardingOpen = showWizard,
                    tileSymbolOverrides = customizations.symbolOverrides,
                    tileVisibilityOverrides = customizations.visibilityOverrides,
                    selectedVoiceName = loaded.profile.ttsVoiceName ?: state.selectedVoiceName,
                    settings = CaregiverRuntimeSettings(
                        pagingMode = paging,
                        labelPosition = labelPos,
                        speakOnTap = defaults.speakOnTap,
                        autoReturnEnabled = defaults.autoReturn,
                        themeMode = themeMode,
                        oledTrueBlack = loaded.profile.oledTrueBlack,
                        fullScreenHideStatusBar = loaded.profile.fullScreenHideStatusBar,
                        folderNavSoundEnabled = loaded.profile.folderNavSoundEnabled,
                        keyboardLayout = kbLayout,
                        keyboardMode = kbMode,
                        keyboardSpeakWordOnSpace = loaded.profile.keyboardSpeakWordOnSpace,
                        speechRate = rate,
                        speechPitch = pitch,
                        speechEngineId = ttsSpeaker.speechState.value.activeEngineId,
                        neuralSpeakerId = sid,
                        pocketVoiceId = pocketVoice
                    )
                )
            }
        } else {
            cancelPendingAutoReturn()
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    errorMessage = null,
                    boardset = loaded,
                    boardStack = listOf(loaded.rootBoardId),
                    folderTransitionDirection = FolderTransitionDirection.NONE,
                    autoReturnHighlightedTileId = null,
                    pageIndexByBoardId = emptyMap(),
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
        if (TileSymbolOverrideStore.isTileHidden(button, sourceBoard.id, state.tileVisibilityOverrides)) return
        val boardset = state.boardset ?: return
        val targetBoardId = resolveTargetBoardId(button, boardset)
        if (targetBoardId != null) {
            if (state.settings.folderNavSoundEnabled) {
                folderSoundPlayer.playFolderOpen()
            }
            navigateToBoard(targetBoardId)
            return
        }

        // Open App tile action (F47): speak label/vocalization if Speak-on-Tap is enabled, then launch app
        val launchPkg = button.extHermestalkLaunchPackage?.takeIf { it.isNotBlank() }
        if (launchPkg != null) {
            if (state.settings.speakOnTap && (button.extHermesBehavior?.speakOnTap ?: true)) {
                ttsSpeaker.speakWord(button.spokenText)
            }
            _launchAppEvents.tryEmit(launchPkg)
            return
        }

        val imagePath = button.imageId?.let { id ->
            sourceBoard.images.firstOrNull { it.id == id }?.path ?: boardset.manifest.paths.images[id]
        }
        val tileOverride = state.tileSymbolOverrides[TileSymbolOverrideStore.keyFor(sourceBoard.id, button.id)]
        val item = StripItem(
            buttonId = button.id,
            label = button.label,
            vocalization = button.spokenText,
            imageId = button.imageId,
            imagePath = imagePath,
            symbolOverride = tileOverride
        )
        val currentBoard = state.currentBoard
        val shouldReturn = currentBoard != null && AutoReturnPolicy.shouldAutoReturn(
            currentBoard = currentBoard,
            isRootBoard = state.isAtHome,
            isFromCorePane = isFromCorePane,
            button = button,
            globalAutoReturnEnabled = state.settings.autoReturnEnabled
        )

        if (shouldReturn) {
            // Speak and append immediately; keep visual highlight for 250 ms before returning Home (no folder sound)
            _uiState.update { current ->
                current.copy(
                    stripState = current.stripState.append(item),
                    autoReturnHighlightedTileId = button.id
                )
            }
            if (state.settings.speakOnTap && (button.extHermesBehavior?.speakOnTap ?: true)) {
                ttsSpeaker.speakWord(button.spokenText)
            }
            scheduleAutoReturnDwell()
        } else {
            _uiState.update { current ->
                current.copy(stripState = current.stripState.append(item))
            }
            if (state.settings.speakOnTap && (button.extHermesBehavior?.speakOnTap ?: true)) {
                ttsSpeaker.speakWord(button.spokenText)
            }
        }
    }

    // --- Caregiver-Gated Edit Mode, Tile & Folder Editor (F02 / F44) ---
    fun enterEditMode() {
        cancelPendingAutoReturn()
        editorHandler.enterEditMode()
    }
    fun exitEditMode() = editorHandler.exitEditMode()
    fun openTileEditSheet(boardId: String, button: ObfButton) = editorHandler.openTileEditSheet(boardId, button)
    fun dismissTileEditSheet() = editorHandler.dismissTileEditSheet()
    fun openFolderFromEditSheet() = editorHandler.openFolderFromEditSheet()
    fun saveEditingTileDetails(
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        launchPackageName: String? = null
    ) = editorHandler.saveEditingTileDetails(displayLabel, spokenTextOverride, styleId, launchPackageName)
    fun deleteEditingTile() = editorHandler.deleteEditingTile()
    fun openAddTileSlot(boardId: String, row: Int, col: Int) = editorHandler.openAddTileSlot(boardId, row, col)
    fun dismissAddTileDialog() = editorHandler.dismissAddTileDialog()
    fun clearPendingSymbolForAddDialog() = editorHandler.clearPendingSymbolForAddDialog()
    fun openPicturePickerForAddDialog(initialQuery: String) = editorHandler.openPicturePickerForAddDialog(initialQuery)
    fun createTileAtOpenSlot(
        displayLabel: String,
        spokenTextOverride: String?,
        styleId: String?,
        isFolder: Boolean,
        openCreatedFolder: Boolean = false,
        launchPackageName: String? = null
    ) = editorHandler.createTileAtOpenSlot(displayLabel, spokenTextOverride, styleId, isFolder, openCreatedFolder, launchPackageName)
    fun openPicturePickerForEditingTile() = editorHandler.openPicturePickerForEditingTile()
    fun toggleEditingTileVisibility() = editorHandler.toggleEditingTileVisibility()
    fun resetEditingTileSymbol() = editorHandler.resetEditingTileSymbol()
    fun openSymbolBrowser() = editorHandler.openSymbolBrowser()
    fun closeSymbolPicker() = editorHandler.closeSymbolPicker()
    fun jumpToSymbolPacksFromPicker() {
        editorHandler.closeSymbolPicker()
        openCaregiverSheet(CaregiverSettingsTab.SYMBOLS)
    }
    fun updateSymbolSearchQuery(query: String) = editorHandler.updateSymbolSearchQuery(query)
    fun updateSymbolPackFilter(packFilter: String?) = editorHandler.updateSymbolPackFilter(packFilter)
    fun assignSymbolToEditingTile(hit: SymbolSearchHit) = editorHandler.assignSymbolToEditingTile(hit)
    fun assignLocalPhotoToEditingTile(relativePhotoPath: String) = editorHandler.assignLocalPhotoToEditingTile(relativePhotoPath)
    fun assignLocalPhotoToAddSlot(relativePhotoPath: String) = editorHandler.assignLocalPhotoToAddSlot(relativePhotoPath)
    fun onSharedPhotoCropped(relativePhotoPath: String) = _uiState.update { it.copy(pendingCroppedSharedPhotoPath = relativePhotoPath) }
    fun dismissSharedPhotoDialog() = _uiState.update { it.copy(pendingCroppedSharedPhotoPath = null) }
    fun assignSharedPhotoToExistingTile(boardId: String, buttonId: String, relativePhotoPath: String) =
        editorHandler.assignLocalPhotoToTile(boardId, buttonId, relativePhotoPath)
    fun createTileFromSharedPhoto(boardId: String, displayLabel: String, styleId: String?, relativePhotoPath: String) =
        editorHandler.createTileFromSharedPhoto(boardId, displayLabel, styleId, relativePhotoPath)

    // --- In-App Greek Keyboard (F54) ---
    fun toggleKeyboard() = _uiState.update {
        val nextOpen = !it.isKeyboardOpen && !it.isEditMode
        it.copy(isKeyboardOpen = nextOpen)
    }
    fun closeKeyboard() = _uiState.update { it.copy(isKeyboardOpen = false) }
    fun onKeyboardKeyPressed(key: KeyboardKey) {
        val state = _uiState.value
        val outcome = GreekKeyboardEngine.onKeyPressed(
            state = state.keyboardDraft,
            key = key,
            mode = state.settings.keyboardMode,
            audioProvider = keyAudioProvider
        )
        _uiState.update { it.copy(keyboardDraft = outcome.nextState) }
        outcome.speechCue?.let { ttsSpeaker.speakWord(it) }
    }
    fun onKeyboardSpacePressed() {
        val state = _uiState.value
        val outcome = GreekKeyboardEngine.onSpacePressed(
            state = state.keyboardDraft,
            mode = state.settings.keyboardMode,
            speakWordOnSpace = state.settings.keyboardSpeakWordOnSpace
        )
        _uiState.update { current ->
            val nextStrip = outcome.committedWord?.let { word ->
                current.stripState.append(StripItem(buttonId = "kb_$word", label = word, vocalization = word))
            } ?: current.stripState
            current.copy(keyboardDraft = outcome.nextState, stripState = nextStrip)
        }
        outcome.speechCue?.let { ttsSpeaker.speakWord(it) }
    }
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
        settingsHandler.setKeyboardMode(next)
    }

    // --- First-Run Onboarding Setup Wizard (F38) ---
    fun openSetupWizard() = _uiState.update { it.copy(isCaregiverSheetOpen = false, isOnboardingOpen = true) }
    fun completeOnboarding() = settingsHandler.markOnboardingCompleted()
    fun skipOnboarding() = settingsHandler.markOnboardingCompleted()
    fun testOnboardingVoice() = ttsSpeaker.speakWord(OnboardingPolicy.VOICE_CHECK_SAMPLE_EL)
    fun selectOnboardingStarterLevel(starterId: String) {
        if (_uiState.value.boardset?.profile?.activeStarterId == starterId) return
        switchStarterBoardset(starterId = starterId, autoApplyPackId = null)
    }

    // --- Backup, Restore, Reset & Batch Symbol Apply (Q11 / F50) ---
    fun exportBackupToStream(outputStream: OutputStream) = backupHandler.exportToStream(outputStream)
    fun inspectBackupForImport(inputStream: InputStream) = backupHandler.inspectForImport(inputStream)
    fun dismissImportPreview() = _uiState.update { it.copy(pendingImportPreview = null) }
    fun confirmPendingImport() = backupHandler.confirmPendingImport()
    fun resetBoardsetToDefault() = backupHandler.resetToDefault()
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

    fun clearBackupFeedback() = _uiState.update { it.copy(backupFeedback = null) }
    fun startSymbolPackDownload(packId: String) = symbolLibrary?.startPackDownload(packId) ?: Unit
    fun cancelSymbolPackDownload(packId: String) = symbolLibrary?.cancelPackDownload(packId) ?: Unit
    fun deleteSymbolPack(packId: String) = symbolLibrary?.deletePack(packId) ?: Unit

    fun navigateToBoard(boardId: String) {
        cancelPendingAutoReturn()
        _uiState.update { s ->
            if (s.boardset?.boardsById?.containsKey(boardId) != true || s.currentBoardId == boardId) s
            else s.copy(
                boardStack = s.boardStack + boardId,
                folderTransitionDirection = FolderTransitionDirection.ENTER_FOLDER
            )
        }
    }

    fun navigateBack() {
        cancelPendingAutoReturn()
        val state = _uiState.value
        if (state.boardStack.size <= 1) return
        if (!state.isEditMode && state.settings.folderNavSoundEnabled) {
            folderSoundPlayer.playFolderBack()
        }
        _uiState.update { s ->
            if (s.boardStack.size <= 1) s
            else s.copy(
                boardStack = s.boardStack.dropLast(1),
                folderTransitionDirection = FolderTransitionDirection.RETURN_HOME
            )
        }
    }
    fun onBoardPageChanged(boardId: String, pageIndex: Int) = _uiState.update { s ->
        if (s.pageIndexByBoardId[boardId] == pageIndex) s else s.copy(pageIndexByBoardId = s.pageIndexByBoardId + (boardId to pageIndex))
    }
    fun backspace() = _uiState.update { it.copy(stripState = it.stripState.backspace()) }
    fun clearStrip() {
        if (_uiState.value.isSpeaking) ttsSpeaker.stop()
        _uiState.update { it.copy(stripState = it.stripState.clear()) }
    }
    fun undoClear() = _uiState.update { it.copy(stripState = it.stripState.undoClear()) }
    fun speakStrip() {
        // Commit any in-progress typed keyboard draft word cleanly before speaking the full sentence
        val pendingDraft = _uiState.value.keyboardDraft.draftWord.trim()
        if (pendingDraft.isNotEmpty()) {
            _uiState.update { current ->
                current.copy(
                    keyboardDraft = KeyboardDraftState(),
                    stripState = current.stripState.append(
                        StripItem(buttonId = "kb_$pendingDraft", label = pendingDraft, vocalization = pendingDraft)
                    )
                )
            }
        }
        val items = _uiState.value.stripState.items
        if (items.isNotEmpty()) ttsSpeaker.speakSequence(items.map { it.vocalization })
    }
    fun stopSpeaking() = ttsSpeaker.stop()
    fun toggleFlipBanner() {
        val shouldOpen = !_uiState.value.isBannerFlipped
        _uiState.update { it.copy(isBannerFlipped = shouldOpen) }
        if (shouldOpen) speakStrip()
    }
    fun dismissFlipBanner() = _uiState.update { it.copy(isBannerFlipped = false) }
    fun openCaregiverSheet(initialTab: CaregiverSettingsTab = CaregiverSettingsTab.BOARD_DISPLAY) {
        ttsSpeaker.refreshVoiceStatus()
        symbolLibrary?.refreshPacks()
        _uiState.update { it.copy(isCaregiverSheetOpen = true, caregiverSettingsTab = initialTab) }
    }
    fun selectCaregiverTab(tab: CaregiverSettingsTab) = _uiState.update { it.copy(caregiverSettingsTab = tab) }
    fun closeCaregiverSheet() = _uiState.update { it.copy(isCaregiverSheetOpen = false, backupFeedback = null) }
    fun setPagingMode(mode: PagingMode) = settingsHandler.setPagingMode(mode)
    fun setLabelPosition(position: LabelPosition) = settingsHandler.setLabelPosition(position)
    fun setSpeakOnTap(enabled: Boolean) = settingsHandler.setSpeakOnTap(enabled)
    fun setAutoReturnEnabled(enabled: Boolean) = settingsHandler.setAutoReturnEnabled(enabled)
    fun setThemeMode(mode: ThemeMode) = settingsHandler.setThemeMode(mode)
    fun setOledTrueBlack(enabled: Boolean) = settingsHandler.setOledTrueBlack(enabled)
    fun setFullScreenHideStatusBar(enabled: Boolean) = settingsHandler.setFullScreenHideStatusBar(enabled)
    fun setFolderNavSoundEnabled(enabled: Boolean) = settingsHandler.setFolderNavSoundEnabled(enabled)
    fun setKeyboardLayout(layout: GreekKeyboardLayout) = settingsHandler.setKeyboardLayout(layout)
    fun setKeyboardMode(mode: GreekKeyboardMode) = settingsHandler.setKeyboardMode(mode)
    fun setKeyboardSpeakWordOnSpace(enabled: Boolean) = settingsHandler.setKeyboardSpeakWordOnSpace(enabled)
    fun setSpeechRate(rate: Float) = settingsHandler.setSpeechRate(rate)
    fun setSpeechPitch(pitch: Float) = settingsHandler.setSpeechPitch(pitch)
    fun resetSpeechTuning() = settingsHandler.resetSpeechTuning()
    fun selectGreekVoice(voiceName: String) = settingsHandler.selectGreekVoice(voiceName)
    fun selectSpeechEngine(engineId: String) = settingsHandler.selectSpeechEngine(engineId)
    fun selectNeuralSpeaker(sid: Int) = settingsHandler.selectNeuralSpeaker(sid)
    fun selectPocketVoice(voiceId: String) = settingsHandler.selectPocketVoice(voiceId)
    fun startVoicePackDownload(packId: String) = ttsSpeaker.startVoicePackDownload(packId)
    fun cancelVoicePackDownload(packId: String) = ttsSpeaker.cancelVoicePackDownload(packId)
    fun deleteVoicePack(packId: String) = settingsHandler.deleteVoicePack(packId)
    fun clearAudioCache() = ttsSpeaker.clearAudioCache()
    fun testGreekVoice() = ttsSpeaker.speakWord("Γεια! Αυτή είναι η φωνή μου.")
    fun refreshVoiceStatus() {
        ttsSpeaker.refreshVoiceStatus()
        symbolLibrary?.refreshPacks()
    }

    override fun onCleared() {
        cancelPendingAutoReturn()
        editorHandler.cancelSearch()
        ttsSpeaker.shutdown()
        folderSoundPlayer.release()
        symbolLibrary?.shutdown()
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
        viewModelScope.launch { runCatching { boardsetOps.saveBoardset(boardset) } }
    }

    private fun persistCurrentCustomizations() {
        val s = _uiState.value
        val snapshot = TileCustomizations(s.tileSymbolOverrides, s.tileVisibilityOverrides)
        viewModelScope.launch { runCatching { saveTileCustomizations(snapshot) } }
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

        fun factory(
            loadBoardset: suspend () -> LoadedBoardset,
            ttsSpeaker: TtsSpeaker,
            saveProfile: suspend (UserProfile) -> Unit = {},
            symbolLibrary: SymbolLibraryController? = null,
            loadTileCustomizations: suspend () -> TileCustomizations = { TileCustomizations() },
            saveTileCustomizations: suspend (TileCustomizations) -> Unit = {},
            boardsetOps: BoardsetPersistenceOps = BoardsetPersistenceOps.NoOp,
            folderSoundPlayer: FolderNavigationSoundPlayer = NoOpFolderNavigationSoundPlayer
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = CommunicatorViewModel(
                loadBoardset = loadBoardset,
                ttsSpeaker = ttsSpeaker,
                saveProfile = saveProfile,
                symbolLibrary = symbolLibrary,
                loadTileCustomizations = loadTileCustomizations,
                saveTileCustomizations = saveTileCustomizations,
                boardsetOps = boardsetOps,
                folderSoundPlayer = folderSoundPlayer
            ) as T
        }
    }
}
