package org.hermestalk.aac.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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

class CommunicatorViewModel(
    private val loadBoardset: suspend () -> LoadedBoardset,
    private val ttsSpeaker: TtsSpeaker,
    private val saveProfile: suspend (UserProfile) -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(CommunicatorUiState())
    val uiState: StateFlow<CommunicatorUiState> = _uiState.asStateFlow()

    init {
        observeSpeechState()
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

    private fun loadInitialBoardset() {
        viewModelScope.launch {
            runCatching { loadBoardset() }
                .onSuccess { loaded ->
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
                    val initialPocketVoice = PocketVoicePresets.sanitizeVoiceId(
                        loaded.profile.pocketVoiceId
                    )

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
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to load boardset"
                        )
                    }
                }
        }
    }

    fun onTileTapped(button: ObfButton, sourceBoard: ObfBoard, isFromCorePane: Boolean) {
        if (button.isHiddenSlot) return

        val state = _uiState.value
        val boardset = state.boardset ?: return

        val targetBoardId = resolveTargetBoardId(button, boardset)
        if (targetBoardId != null) {
            navigateToBoard(targetBoardId)
            return
        }

        val imagePath = button.imageId?.let { id ->
            sourceBoard.images.firstOrNull { it.id == id }?.path
                ?: boardset.manifest.paths.images[id]
        }

        val item = StripItem(
            buttonId = button.id,
            label = button.label,
            vocalization = button.spokenText,
            imageId = button.imageId,
            imagePath = imagePath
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
            current.copy(
                stripState = current.stripState.append(item),
                boardStack = nextStack
            )
        }

        val tileAllowsSpeak = button.extHermesBehavior?.speakOnTap ?: true
        if (state.settings.speakOnTap && tileAllowsSpeak) {
            ttsSpeaker.speakWord(button.spokenText)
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
        _uiState.update { it.copy(isCaregiverSheetOpen = true) }
    }

    fun closeCaregiverSheet() = _uiState.update { it.copy(isCaregiverSheetOpen = false) }

    fun setPagingMode(mode: PagingMode) =
        _uiState.update { it.copy(settings = it.settings.copy(pagingMode = mode)) }

    fun setLabelPosition(position: LabelPosition) =
        _uiState.update { it.copy(settings = it.settings.copy(labelPosition = position)) }

    fun setSpeakOnTap(enabled: Boolean) =
        _uiState.update { it.copy(settings = it.settings.copy(speakOnTap = enabled)) }

    fun setAutoReturnEnabled(enabled: Boolean) =
        _uiState.update { it.copy(settings = it.settings.copy(autoReturnEnabled = enabled)) }

    fun setDarkTheme(enabled: Boolean) =
        _uiState.update { it.copy(settings = it.settings.copy(darkTheme = enabled)) }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE)
        updateSpeechTuning(rate = clamped, pitch = _uiState.value.settings.speechPitch)
    }

    fun setSpeechPitch(pitch: Float) {
        val clamped = pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
        updateSpeechTuning(rate = _uiState.value.settings.speechRate, pitch = clamped)
    }

    fun resetSpeechTuning() {
        updateSpeechTuning(
            rate = TtsSpeaker.DEFAULT_SPEECH_RATE,
            pitch = TtsSpeaker.DEFAULT_SPEECH_PITCH
        )
    }

    fun selectGreekVoice(voiceName: String) {
        ttsSpeaker.setPreferredVoice(voiceName)
        persistProfileUpdate(
            transformProfile = { it.copy(ttsVoiceName = voiceName) },
            transformState = { it.copy(selectedVoiceName = voiceName) }
        )
    }

    fun selectSpeechEngine(engineId: String) {
        ttsSpeaker.setSpeechEngine(engineId)
        val effective = ttsSpeaker.speechState.value.activeEngineId
        persistProfileUpdate(
            transformProfile = { it.copy(speechEngineId = effective) },
            transformState = { it.copy(settings = it.settings.copy(speechEngineId = effective)) }
        )
    }

    fun selectNeuralSpeaker(sid: Int) {
        val safeSid = SupertonicSpeakerPresets.clampSpeakerId(sid, SupertonicSpeakerPresets.presets.size)
        ttsSpeaker.setNeuralSpeaker(safeSid)
        persistProfileUpdate(
            transformProfile = { it.copy(neuralSpeakerId = safeSid) },
            transformState = { it.copy(settings = it.settings.copy(neuralSpeakerId = safeSid)) }
        )
    }

    fun selectPocketVoice(voiceId: String) {
        val safeVoice = PocketVoicePresets.sanitizeVoiceId(voiceId)
        ttsSpeaker.setPocketVoice(safeVoice)
        persistProfileUpdate(
            transformProfile = { it.copy(pocketVoiceId = safeVoice) },
            transformState = { it.copy(settings = it.settings.copy(pocketVoiceId = safeVoice)) }
        )
    }

    fun startVoicePackDownload(packId: String) {
        ttsSpeaker.startVoicePackDownload(packId)
    }

    fun cancelVoicePackDownload(packId: String) {
        ttsSpeaker.cancelVoicePackDownload(packId)
    }

    fun deleteVoicePack(packId: String) {
        val wasActive = _uiState.value.settings.speechEngineId == packId
        ttsSpeaker.deleteVoicePack(packId)
        if (wasActive) {
            persistProfileUpdate(
                transformProfile = { it.copy(speechEngineId = SpeechEngineId.SYSTEM) },
                transformState = {
                    it.copy(settings = it.settings.copy(speechEngineId = SpeechEngineId.SYSTEM))
                }
            )
        }
    }

    fun clearAudioCache() {
        ttsSpeaker.clearAudioCache()
    }

    fun testGreekVoice() {
        ttsSpeaker.speakWord("Γεια! Αυτή είναι η φωνή μου.")
    }

    fun refreshVoiceStatus() {
        ttsSpeaker.refreshVoiceStatus()
    }

    override fun onCleared() {
        ttsSpeaker.shutdown()
        super.onCleared()
    }

    private fun updateSpeechTuning(rate: Float, pitch: Float) {
        ttsSpeaker.setSpeechTuning(rate = rate, pitch = pitch)
        persistProfileUpdate(
            transformProfile = { profile ->
                profile.copy(tts = profile.tts.copy(rate = rate, pitch = pitch))
            },
            transformState = { state ->
                state.copy(
                    settings = state.settings.copy(
                        speechRate = rate,
                        speechPitch = pitch
                    )
                )
            }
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
        updatedProfile?.let { profile ->
            viewModelScope.launch {
                runCatching { saveProfile(profile) }
            }
        }
    }

    private fun resolveTargetBoardId(button: ObfButton, boardset: LoadedBoardset): String? {
        val ref = button.loadBoard ?: return null
        if (ref.id != null && boardset.boardsById.containsKey(ref.id)) {
            return ref.id
        }
        if (ref.path != null) {
            return boardset.manifest.paths.boards.entries
                .firstOrNull { it.value == ref.path }?.key
        }
        return null
    }

    companion object {
        fun factory(
            loadBoardset: suspend () -> LoadedBoardset,
            ttsSpeaker: TtsSpeaker,
            saveProfile: suspend (UserProfile) -> Unit = {}
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CommunicatorViewModel(loadBoardset, ttsSpeaker, saveProfile) as T
            }
        }
    }
}
