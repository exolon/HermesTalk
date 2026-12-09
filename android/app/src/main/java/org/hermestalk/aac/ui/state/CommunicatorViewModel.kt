package org.hermestalk.aac.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SupertonicSpeakerPresets
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.symbols.SymbolLibraryController
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import java.io.InputStream
import java.io.OutputStream

class CommunicatorViewModel(
    private val loadBoardset: suspend () -> LoadedBoardset,
    private val ttsSpeaker: TtsSpeaker,
    private val saveProfile: suspend (UserProfile) -> Unit = {},
    private val symbolLibrary: SymbolLibraryController? = null,
    private val loadTileCustomizations: suspend () -> TileCustomizations = { TileCustomizations() },
    private val saveTileCustomizations: suspend (TileCustomizations) -> Unit = {},
    private val boardsetOps: BoardsetPersistenceOps = BoardsetPersistenceOps.NoOp
) : ViewModel() {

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
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    errorMessage = null,
                    boardset = loaded,
                    boardStack = listOf(loaded.rootBoardId),
                    pageIndexByBoardId = emptyMap(),
                    tileSymbolOverrides = customizations.symbolOverrides,
                    tileVisibilityOverrides = customizations.visibilityOverrides,
                    selectedVoiceName = loaded.profile.ttsVoiceName ?: state.selectedVoiceName,
                    settings = CaregiverRuntimeSettings(
                        pagingMode = paging,
                        labelPosition = labelPos,
                        speakOnTap = defaults.speakOnTap,
                        autoReturnEnabled = defaults.autoReturn,
                        darkTheme = state.settings.darkTheme,
                        speechRate = rate,
                        speechPitch = pitch,
                        speechEngineId = ttsSpeaker.speechState.value.activeEngineId,
                        neuralSpeakerId = sid,
                        pocketVoiceId = pocketVoice
                    )
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    isLoading = false,
                    errorMessage = null,
                    boardset = loaded,
                    boardStack = listOf(loaded.rootBoardId),
                    pageIndexByBoardId = emptyMap(),
                    stripState = MessageStripState(),
                    tileSymbolOverrides = customizations.symbolOverrides,
                    tileVisibilityOverrides = customizations.visibilityOverrides
                )
            }
        }
    }

    fun onTileTapped(button: ObfButton, sourceBoard: ObfBoard, isFromCorePane: Boolean) {
        val state = _uiState.value
        if (state.isEditMode) {
            openTileEditSheet(sourceBoard.id, button)
            return
        }
        if (TileSymbolOverrideStore.isTileHidden(button, sourceBoard.id, state.tileVisibilityOverrides)) return
        val boardset = state.boardset ?: return
        val targetBoardId = resolveTargetBoardId(button, boardset)
        if (targetBoardId != null) {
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
        _uiState.update { current ->
            val nextStack = if (shouldReturn && current.boardset != null) listOf(current.boardset.rootBoardId) else current.boardStack
            current.copy(stripState = current.stripState.append(item), boardStack = nextStack)
        }
        if (state.settings.speakOnTap && (button.extHermesBehavior?.speakOnTap ?: true)) {
            ttsSpeaker.speakWord(button.spokenText)
        }
    }

    // --- Caregiver-Gated Edit Mode, Tile & Folder Editor (F02 / F44) ---
    fun enterEditMode() = editorHandler.enterEditMode()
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

    fun navigateToBoard(boardId: String) = _uiState.update { s ->
        if (s.boardset?.boardsById?.containsKey(boardId) != true || s.currentBoardId == boardId) s
        else s.copy(boardStack = s.boardStack + boardId)
    }
    fun navigateBack() = _uiState.update { s -> if (s.boardStack.size <= 1) s else s.copy(boardStack = s.boardStack.dropLast(1)) }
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
    fun setPagingMode(mode: PagingMode) = _uiState.update { it.copy(settings = it.settings.copy(pagingMode = mode)) }
    fun setLabelPosition(position: LabelPosition) = _uiState.update { it.copy(settings = it.settings.copy(labelPosition = position)) }
    fun setSpeakOnTap(enabled: Boolean) = _uiState.update { it.copy(settings = it.settings.copy(speakOnTap = enabled)) }
    fun setAutoReturnEnabled(enabled: Boolean) = _uiState.update { it.copy(settings = it.settings.copy(autoReturnEnabled = enabled)) }
    fun setDarkTheme(enabled: Boolean) = _uiState.update { it.copy(settings = it.settings.copy(darkTheme = enabled)) }
    fun setSpeechRate(rate: Float) = updateSpeechTuning(rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE), _uiState.value.settings.speechPitch)
    fun setSpeechPitch(pitch: Float) = updateSpeechTuning(_uiState.value.settings.speechRate, pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH))
    fun resetSpeechTuning() = updateSpeechTuning(TtsSpeaker.DEFAULT_SPEECH_RATE, TtsSpeaker.DEFAULT_SPEECH_PITCH)

    fun selectGreekVoice(voiceName: String) {
        ttsSpeaker.setPreferredVoice(voiceName)
        persistProfileUpdate({ it.copy(ttsVoiceName = voiceName) }, { it.copy(selectedVoiceName = voiceName) })
    }
    fun selectSpeechEngine(engineId: String) {
        ttsSpeaker.setSpeechEngine(engineId)
        val effective = ttsSpeaker.speechState.value.activeEngineId
        persistProfileUpdate({ it.copy(speechEngineId = effective) }, { it.copy(settings = it.settings.copy(speechEngineId = effective)) })
    }
    fun selectNeuralSpeaker(sid: Int) {
        val safeSid = SupertonicSpeakerPresets.clampSpeakerId(sid, SupertonicSpeakerPresets.presets.size)
        ttsSpeaker.setNeuralSpeaker(safeSid)
        persistProfileUpdate({ it.copy(neuralSpeakerId = safeSid) }, { it.copy(settings = it.settings.copy(neuralSpeakerId = safeSid)) })
    }
    fun selectPocketVoice(voiceId: String) {
        val safeVoice = PocketVoicePresets.sanitizeVoiceId(voiceId)
        ttsSpeaker.setPocketVoice(safeVoice)
        persistProfileUpdate({ it.copy(pocketVoiceId = safeVoice) }, { it.copy(settings = it.settings.copy(pocketVoiceId = safeVoice)) })
    }
    fun startVoicePackDownload(packId: String) = ttsSpeaker.startVoicePackDownload(packId)
    fun cancelVoicePackDownload(packId: String) = ttsSpeaker.cancelVoicePackDownload(packId)
    fun deleteVoicePack(packId: String) {
        val wasActive = _uiState.value.settings.speechEngineId == packId
        ttsSpeaker.deleteVoicePack(packId)
        if (wasActive) {
            persistProfileUpdate({ it.copy(speechEngineId = SpeechEngineId.SYSTEM) }, { it.copy(settings = it.settings.copy(speechEngineId = SpeechEngineId.SYSTEM)) })
        }
    }
    fun clearAudioCache() = ttsSpeaker.clearAudioCache()
    fun testGreekVoice() = ttsSpeaker.speakWord("Γεια! Αυτή είναι η φωνή μου.")
    fun refreshVoiceStatus() {
        ttsSpeaker.refreshVoiceStatus()
        symbolLibrary?.refreshPacks()
    }

    override fun onCleared() {
        editorHandler.cancelSearch()
        ttsSpeaker.shutdown()
        symbolLibrary?.shutdown()
        super.onCleared()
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

    private fun updateSpeechTuning(rate: Float, pitch: Float) {
        ttsSpeaker.setSpeechTuning(rate = rate, pitch = pitch)
        persistProfileUpdate(
            { it.copy(tts = it.tts.copy(rate = rate, pitch = pitch)) },
            { it.copy(settings = it.settings.copy(speechRate = rate, speechPitch = pitch)) }
        )
    }

    private fun persistProfileUpdate(
        transformProfile: (UserProfile) -> UserProfile,
        transformState: (CommunicatorUiState) -> CommunicatorUiState
    ) {
        val currentBoardset = _uiState.value.boardset
        val updatedProfile = currentBoardset?.profile?.let(transformProfile)
        _uiState.update { state ->
            val updatedBoardset = if (state.boardset != null && updatedProfile != null) {
                state.boardset.copy(profile = updatedProfile)
            } else {
                state.boardset
            }
            transformState(state.copy(boardset = updatedBoardset))
        }
        if (updatedProfile != null) {
            viewModelScope.launch { runCatching { saveProfile(updatedProfile) } }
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
        fun factory(
            loadBoardset: suspend () -> LoadedBoardset,
            ttsSpeaker: TtsSpeaker,
            saveProfile: suspend (UserProfile) -> Unit = {},
            symbolLibrary: SymbolLibraryController? = null,
            loadTileCustomizations: suspend () -> TileCustomizations = { TileCustomizations() },
            saveTileCustomizations: suspend (TileCustomizations) -> Unit = {},
            boardsetOps: BoardsetPersistenceOps = BoardsetPersistenceOps.NoOp
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = CommunicatorViewModel(
                loadBoardset = loadBoardset,
                ttsSpeaker = ttsSpeaker,
                saveProfile = saveProfile,
                symbolLibrary = symbolLibrary,
                loadTileCustomizations = loadTileCustomizations,
                saveTileCustomizations = saveTileCustomizations,
                boardsetOps = boardsetOps
            ) as T
        }
    }
}
