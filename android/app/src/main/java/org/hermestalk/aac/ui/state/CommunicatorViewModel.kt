package org.hermestalk.aac.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.symbols.SymbolBitmapLoader
import org.hermestalk.aac.symbols.SymbolLibraryController
import org.hermestalk.aac.symbols.SymbolSearchHit
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore

class CommunicatorViewModel(
    private val loadBoardset: suspend () -> LoadedBoardset,
    private val ttsSpeaker: TtsSpeaker,
    private val saveProfile: suspend (UserProfile) -> Unit = {},
    private val symbolLibrary: SymbolLibraryController? = null,
    private val loadTileOverrides: suspend () -> Map<String, TileSymbolOverride> = { emptyMap() },
    private val saveTileOverrides: suspend (Map<String, TileSymbolOverride>) -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(CommunicatorUiState())
    val uiState: StateFlow<CommunicatorUiState> = _uiState.asStateFlow()

    val symbolBitmapLoader: SymbolBitmapLoader?
        get() = symbolLibrary?.bitmapLoader

    private var symbolSearchJob: Job? = null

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
                val picker = _uiState.value.symbolPicker
                if (picker.isOpen) {
                    runSymbolSearch(picker.query, picker.packFilter)
                }
            }
        }
    }

    private fun loadInitialBoardset() {
        viewModelScope.launch {
            runCatching { loadBoardset() to loadTileOverrides() }
                .onSuccess { (loaded, savedOverrides) ->
                    val defaults = loaded.profile.defaults
                    val rootBoard = loaded.boardsById[loaded.rootBoardId]
                    val coreBoard = rootBoard?.extHermesPinnedCoreBoardId?.let { loaded.boardsById[it] }
                    val initialPaging = if (rootBoard?.extHermesPagingMode == "vertical_scroll") {
                        PagingMode.VERTICAL_SCROLL
                    } else {
                        PagingMode.VERTICAL_SNAP
                    }
                    val initialLabelPosition = if (defaults.textPosition == ObfButton.TextPosition.ABOVE) {
                        LabelPosition.ABOVE
                    } else {
                        LabelPosition.BELOW
                    }
                    val initialRate = loaded.profile.tts.rate
                        .coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE)
                    val initialPitch = loaded.profile.tts.pitch
                        .coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
                    val initialSid = SupertonicSpeakerPresets.clampSpeakerId(
                        loaded.profile.neuralSpeakerId,
                        SupertonicSpeakerPresets.presets.size
                    )
                    val initialPocketVoice = PocketVoicePresets.sanitizeVoiceId(loaded.profile.pocketVoiceId)

                    ttsSpeaker.setSpeechTuning(rate = initialRate, pitch = initialPitch)
                    ttsSpeaker.setPreferredVoice(loaded.profile.ttsVoiceName)
                    ttsSpeaker.setNeuralSpeaker(initialSid)
                    ttsSpeaker.setPocketVoice(initialPocketVoice)
                    ttsSpeaker.setSpeechEngine(loaded.profile.speechEngineId)
                    ttsSpeaker.updatePrewarmBoards(coreBoard = coreBoard, homeBoard = rootBoard)

                    val effectiveEngine = ttsSpeaker.speechState.value.activeEngineId
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = null,
                            boardset = loaded,
                            boardStack = listOf(loaded.rootBoardId),
                            tileSymbolOverrides = savedOverrides,
                            selectedVoiceName = loaded.profile.ttsVoiceName ?: state.selectedVoiceName,
                            settings = CaregiverRuntimeSettings(
                                pagingMode = initialPaging,
                                labelPosition = initialLabelPosition,
                                speakOnTap = defaults.speakOnTap,
                                autoReturnEnabled = defaults.autoReturn,
                                darkTheme = state.settings.darkTheme,
                                speechRate = initialRate,
                                speechPitch = initialPitch,
                                speechEngineId = effectiveEngine,
                                neuralSpeakerId = initialSid,
                                pocketVoiceId = initialPocketVoice
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load boardset")
                    }
                }
        }
    }

    fun onTileTapped(button: ObfButton, sourceBoard: ObfBoard, isFromCorePane: Boolean) {
        if (button.isHiddenSlot) return

        val state = _uiState.value
        if (state.isEditMode) {
            openTileSymbolPicker(sourceBoard.id, button)
            return
        }

        val boardset = state.boardset ?: return
        val targetBoardId = resolveTargetBoardId(button, boardset)
        if (targetBoardId != null) {
            navigateToBoard(targetBoardId)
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
            val nextStack = if (shouldReturn && current.boardset != null) {
                listOf(current.boardset.rootBoardId)
            } else {
                current.boardStack
            }
            current.copy(stripState = current.stripState.append(item), boardStack = nextStack)
        }

        val tileAllowsSpeak = button.extHermesBehavior?.speakOnTap ?: true
        if (state.settings.speakOnTap && tileAllowsSpeak) {
            ttsSpeaker.speakWord(button.spokenText)
        }
    }

    // Caregiver-gated Edit Mode & Tile Symbol Swapper (F44)
    fun enterEditMode() {
        _uiState.update {
            it.copy(
                isCaregiverSheetOpen = false,
                isEditMode = true,
                isBannerFlipped = false
            )
        }
    }

    fun exitEditMode() {
        symbolSearchJob?.cancel()
        _uiState.update {
            it.copy(
                isEditMode = false,
                symbolPicker = if (it.symbolPicker.isBrowseOnly) it.symbolPicker else SymbolPickerState()
            )
        }
    }

    fun openTileSymbolPicker(boardId: String, button: ObfButton) {
        if (!_uiState.value.isEditMode || button.isHiddenSlot) return
        val initialQuery = button.label.trim()
        _uiState.update {
            it.copy(
                symbolPicker = SymbolPickerState(
                    isOpen = true,
                    editingTarget = EditingTileTarget(boardId, button.id, button.label),
                    query = initialQuery,
                    packFilter = null,
                    isSearching = true
                )
            )
        }
        runSymbolSearch(initialQuery, packFilter = null)
    }

    fun openSymbolBrowser() {
        _uiState.update {
            it.copy(
                isCaregiverSheetOpen = false,
                symbolPicker = SymbolPickerState(
                    isOpen = true,
                    editingTarget = null,
                    query = "",
                    packFilter = null,
                    isSearching = true
                )
            )
        }
        runSymbolSearch("", packFilter = null)
    }

    fun closeSymbolPicker() {
        symbolSearchJob?.cancel()
        _uiState.update { it.copy(symbolPicker = SymbolPickerState()) }
    }

    fun jumpToSymbolPacksFromPicker() {
        closeSymbolPicker()
        openCaregiverSheet()
    }

    fun updateSymbolSearchQuery(query: String) {
        val filter = _uiState.value.symbolPicker.packFilter
        _uiState.update { it.copy(symbolPicker = it.symbolPicker.copy(query = query, isSearching = true)) }
        runSymbolSearch(query, filter)
    }

    fun updateSymbolPackFilter(packFilter: String?) {
        val query = _uiState.value.symbolPicker.query
        _uiState.update { it.copy(symbolPicker = it.symbolPicker.copy(packFilter = packFilter, isSearching = true)) }
        runSymbolSearch(query, packFilter)
    }

    fun assignSymbolToEditingTile(hit: SymbolSearchHit) {
        val target = _uiState.value.symbolPicker.editingTarget ?: return
        val key = TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
        val override = TileSymbolOverride(symbolPackId = hit.packId, symbolId = hit.symbolId)
        val updated = _uiState.value.tileSymbolOverrides + (key to override)
        _uiState.update {
            it.copy(
                tileSymbolOverrides = updated,
                symbolPicker = SymbolPickerState()
            )
        }
        viewModelScope.launch { runCatching { saveTileOverrides(updated) } }
    }

    fun resetEditingTileSymbol() {
        val target = _uiState.value.symbolPicker.editingTarget ?: return
        val key = TileSymbolOverrideStore.keyFor(target.boardId, target.buttonId)
        val updated = _uiState.value.tileSymbolOverrides - key
        _uiState.update {
            it.copy(
                tileSymbolOverrides = updated,
                symbolPicker = SymbolPickerState()
            )
        }
        viewModelScope.launch { runCatching { saveTileOverrides(updated) } }
    }

    fun startSymbolPackDownload(packId: String) = symbolLibrary?.startPackDownload(packId) ?: Unit
    fun cancelSymbolPackDownload(packId: String) = symbolLibrary?.cancelPackDownload(packId) ?: Unit
    fun deleteSymbolPack(packId: String) = symbolLibrary?.deletePack(packId) ?: Unit

    private fun runSymbolSearch(query: String, packFilter: String?) {
        val lib = symbolLibrary
        if (lib == null || !lib.packsState.value.hasAnyInstalledPack) {
            _uiState.update { it.copy(symbolPicker = it.symbolPicker.copy(results = emptyList(), isSearching = false)) }
            return
        }
        symbolSearchJob?.cancel()
        symbolSearchJob = viewModelScope.launch {
            val hits = runCatching { lib.search(query = query, packFilter = packFilter) }.getOrDefault(emptyList())
            _uiState.update { state ->
                if (state.symbolPicker.isOpen) {
                    state.copy(symbolPicker = state.symbolPicker.copy(results = hits, isSearching = false))
                } else {
                    state
                }
            }
        }
    }

    fun navigateToBoard(boardId: String) {
        _uiState.update { state ->
            if (state.boardset?.boardsById?.containsKey(boardId) != true) return@update state
            if (state.currentBoardId == boardId) return@update state
            state.copy(boardStack = state.boardStack + boardId)
        }
    }

    fun navigateBack() {
        _uiState.update { state ->
            if (state.boardStack.size <= 1) return@update state
            state.copy(boardStack = state.boardStack.dropLast(1))
        }
    }

    fun onBoardPageChanged(boardId: String, pageIndex: Int) {
        _uiState.update { state ->
            if (state.pageIndexByBoardId[boardId] == pageIndex) return@update state
            state.copy(pageIndexByBoardId = state.pageIndexByBoardId + (boardId to pageIndex))
        }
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
    fun openCaregiverSheet() {
        ttsSpeaker.refreshVoiceStatus()
        symbolLibrary?.refreshPacks()
        _uiState.update { it.copy(isCaregiverSheetOpen = true) }
    }
    fun closeCaregiverSheet() = _uiState.update { it.copy(isCaregiverSheetOpen = false) }
    fun setPagingMode(mode: PagingMode) = _uiState.update { it.copy(settings = it.settings.copy(pagingMode = mode)) }
    fun setLabelPosition(position: LabelPosition) = _uiState.update { it.copy(settings = it.settings.copy(labelPosition = position)) }
    fun setSpeakOnTap(enabled: Boolean) = _uiState.update { it.copy(settings = it.settings.copy(speakOnTap = enabled)) }
    fun setAutoReturnEnabled(enabled: Boolean) = _uiState.update { it.copy(settings = it.settings.copy(autoReturnEnabled = enabled)) }
    fun setDarkTheme(enabled: Boolean) = _uiState.update { it.copy(settings = it.settings.copy(darkTheme = enabled)) }

    fun setSpeechRate(rate: Float) = updateSpeechTuning(
        rate = rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE),
        pitch = _uiState.value.settings.speechPitch
    )
    fun setSpeechPitch(pitch: Float) = updateSpeechTuning(
        rate = _uiState.value.settings.speechRate,
        pitch = pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
    )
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
        symbolSearchJob?.cancel()
        ttsSpeaker.shutdown()
        symbolLibrary?.shutdown()
        super.onCleared()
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
        var updatedProfile: UserProfile? = null
        _uiState.update { state ->
            val currentBoardset = state.boardset
            val nextBase = transformState(state)
            if (currentBoardset != null) {
                val nextProfile = transformProfile(currentBoardset.profile)
                updatedProfile = nextProfile
                nextBase.copy(boardset = currentBoardset.copy(profile = nextProfile))
            } else {
                nextBase
            }
        }
        updatedProfile?.let { profile -> viewModelScope.launch { runCatching { saveProfile(profile) } } }
    }

    private fun resolveTargetBoardId(button: ObfButton, boardset: LoadedBoardset): String? {
        val ref = button.loadBoard ?: return null
        if (ref.id != null && boardset.boardsById.containsKey(ref.id)) return ref.id
        if (ref.path != null) return boardset.manifest.paths.boards.entries.firstOrNull { it.value == ref.path }?.key
        return null
    }

    companion object {
        fun factory(
            loadBoardset: suspend () -> LoadedBoardset,
            ttsSpeaker: TtsSpeaker,
            saveProfile: suspend (UserProfile) -> Unit = {},
            symbolLibrary: SymbolLibraryController? = null,
            loadTileOverrides: suspend () -> Map<String, TileSymbolOverride> = { emptyMap() },
            saveTileOverrides: suspend (Map<String, TileSymbolOverride>) -> Unit = {}
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CommunicatorViewModel(
                    loadBoardset = loadBoardset,
                    ttsSpeaker = ttsSpeaker,
                    saveProfile = saveProfile,
                    symbolLibrary = symbolLibrary,
                    loadTileOverrides = loadTileOverrides,
                    saveTileOverrides = saveTileOverrides
                ) as T
            }
        }
    }
}
