package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.ui.state.StripItem
import java.io.File

/**
 * Coordinates AndroidSystemSpeechEngine and SherpaNeuralSpeechEngine (Supertonic 3 + Pocket Greek)
 * behind one shared TtsSpeaker contract, AudioFocusLifecycle (AUDIOFOCUS_GAIN_TRANSIENT),
 * multi-pack VoicePackManager, DeviceRamGate, UtteranceAudioCache, and idle HomePrewarmWorker.
 */
class SpeechCoordinator(
    context: Context
) : TtsSpeaker {

    private val appContext = context.applicationContext
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val isPocketRamEligible: Boolean =
        DeviceRamGate.isPocketEligible(DeviceRamGate.queryTotalRamBytes(appContext))

    private val speechAudioAttributes: AudioAttributes = AndroidAudioFocusHelper.createSpeechAudioAttributes()

    private val focusLifecycle = AndroidAudioFocusHelper.createTransientFocusLifecycle(
        context = appContext,
        speechAudioAttributes = speechAudioAttributes,
        onFocusLost = ::stop
    )

    private val audioCache = UtteranceAudioCache(File(appContext.filesDir, "tts_cache"))
    private val voicePackManager = VoicePackManager(appContext.filesDir, coordinatorScope)

    private val _requestedEngineId = MutableStateFlow(SpeechEngineId.SYSTEM)
    private val _neuralSpeakerId = MutableStateFlow(0)
    private val _pocketVoiceId = MutableStateFlow(PocketVoicePresets.DEFAULT_VOICE_ID)
    private val _pocketEnglishVoiceId = MutableStateFlow(PocketEnglishVoicePresets.DEFAULT_VOICE_ID)
    private val _cacheSizeBytes = MutableStateFlow(audioCache.currentSizeBytes())
    private val _mixedPlaybackActive = MutableStateFlow(false)
    private val _mixedActiveWordIndex = MutableStateFlow<Int?>(null)
    private var mixedPlaybackJob: Job? = null
    private val _speechState = MutableStateFlow(
        SpeechState(
            isPocketRamEligible = isPocketRamEligible,
            cacheSizeBytes = _cacheSizeBytes.value
        )
    )
    override val speechState: StateFlow<SpeechState> = _speechState.asStateFlow()

    private val tileAudioPlayer = TileAudioClipPlayer(
        speechAudioAttributes = speechAudioAttributes,
        focusLifecycle = focusLifecycle
    )

    @Volatile
    private var prewarmCoreBoard: ObfBoard? = null

    @Volatile
    private var prewarmHomeBoard: ObfBoard? = null

    @Volatile
    private var activeBoardLocale: String? = null

    private val systemEngine: AndroidSystemSpeechEngine = AndroidSystemSpeechEngine(
        context = appContext,
        speechAudioAttributes = speechAudioAttributes,
        focusLifecycle = focusLifecycle,
        onSpeechFinished = { prewarmWorker.onForegroundSpeechEnded() }
    )

    private val neuralEngine: SherpaNeuralSpeechEngine = SherpaNeuralSpeechEngine(
        packDirProvider = { packId -> voicePackManager.packDirFor(packId) },
        audioCache = audioCache,
        speechAudioAttributes = speechAudioAttributes,
        focusLifecycle = focusLifecycle,
        scope = coordinatorScope,
        onCacheMutated = { _cacheSizeBytes.value = audioCache.currentSizeBytes() },
        onSpeechFinished = { prewarmWorker.onForegroundSpeechEnded() }
    )

    private val prewarmWorker: HomePrewarmWorker = HomePrewarmWorker(
        scope = coordinatorScope,
        isCachedWithLanguage = { engId, voiceKey, text, lang -> audioCache.has(engId, voiceKey, text, lang) },
        synthesizeToCacheWithLanguage = { engId, voiceKey, text, lang ->
            neuralEngine.synthesizeForCacheOnly(engId, voiceKey, text, lang)
        }
    )

    init {
        observeCombinedState()
    }

    private fun observeCombinedState() {
        coordinatorScope.launch {
            SpeechStateMerger.combineState(
                systemState = systemEngine.state,
                neuralState = neuralEngine.state,
                supertonicPackState = voicePackManager.supertonicState,
                pocketPackState = voicePackManager.pocketState,
                pocketEnglishPackState = voicePackManager.pocketEnglishState,
                requestedEngineId = _requestedEngineId,
                neuralSpeakerId = _neuralSpeakerId,
                pocketVoiceId = _pocketVoiceId,
                pocketEnglishVoiceId = _pocketEnglishVoiceId,
                prewarmProgress = prewarmWorker.progress,
                cacheSizeBytes = _cacheSizeBytes,
                clipPlaying = tileAudioPlayer.isPlaying,
                mixedPlaybackActive = _mixedPlaybackActive,
                mixedActiveWordIndex = _mixedActiveWordIndex,
                isPocketRamEligible = isPocketRamEligible,
                onEffectiveNeuralEngine = { neuralEngine.setActivePack(it) }
            ).collect { combined ->
                _speechState.value = combined
            }
        }
    }

    override fun speakWord(text: String) {
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        prewarmWorker.onForegroundSpeechStarted()
        val lang = SpeechLanguageRouter.detectLanguage(text, activeBoardLocale)
        dispatchWordByRoute(text, resolveRouteForLanguage(lang))
    }

    override fun speakSequence(words: List<String>) {
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        prewarmWorker.onForegroundSpeechStarted()
        val runs = SpeechLanguageRouter.splitByLanguage(words, activeBoardLocale)
        if (runs.isEmpty()) {
            prewarmWorker.onForegroundSpeechEnded()
            return
        }
        if (runs.size == 1) {
            val run = runs.first()
            dispatchSequenceByRoute(run.words, resolveRouteForLanguage(run.language))
            return
        }
        // Mixed-script phrase (e.g. "Θέλω YouTube"): resolve routes upfront & overlap synthesis with playback (T92)
        systemEngine.stop()
        neuralEngine.stop()
        _mixedPlaybackActive.value = true
        mixedPlaybackJob = coordinatorScope.launch {
            try {
                playLanguageRunsWithLookahead(runs)
            } finally {
                _mixedPlaybackActive.value = false
                _mixedActiveWordIndex.value = null
                prewarmWorker.onForegroundSpeechEnded()
            }
        }
    }

    override fun playAudioClip(relativePath: String, fallbackText: String) {
        cancelMixedPlayback()
        prewarmWorker.onForegroundSpeechStarted()
        systemEngine.stop()
        neuralEngine.stop()
        val file = TileVoiceRecorder.resolveAudioFile(appContext.filesDir, relativePath)
        if (file != null) {
            tileAudioPlayer.playOneShot(file) {
                prewarmWorker.onForegroundSpeechEnded()
            }
        } else if (fallbackText.isNotBlank()) {
            val lang = SpeechLanguageRouter.detectLanguage(fallbackText, activeBoardLocale)
            dispatchWordByRoute(fallbackText, resolveRouteForLanguage(lang))
        } else {
            prewarmWorker.onForegroundSpeechEnded()
        }
    }

    override fun speakMixedSequence(items: List<StripItem>) {
        if (items.isEmpty()) return
        if (!MixedSpeechSequencer.hasCustomAudio(items)) {
            speakSequence(items.map { it.vocalization })
            return
        }
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        systemEngine.stop()
        neuralEngine.stop()
        prewarmWorker.onForegroundSpeechStarted()

        val segments = MixedSpeechSequencer.buildSegments(items)
        _mixedPlaybackActive.value = true
        mixedPlaybackJob = coordinatorScope.launch {
            try {
                MixedSpeechSequencer.playSequentially(
                    segments = segments,
                    playTtsRun = { words, startIdx ->
                        playTtsSegmentAndAwait(words, startIdx)
                    },
                    playAudioClip = { clip ->
                        _mixedActiveWordIndex.value = clip.wordIndex
                        val file = TileVoiceRecorder.resolveAudioFile(appContext.filesDir, clip.relativePath)
                        if (file != null) {
                            tileAudioPlayer.playAndAwait(file)
                        } else if (clip.fallbackText.isNotBlank()) {
                            playTtsSegmentAndAwait(listOf(clip.fallbackText), clip.wordIndex)
                        }
                    }
                )
            } finally {
                _mixedPlaybackActive.value = false
                _mixedActiveWordIndex.value = null
                prewarmWorker.onForegroundSpeechEnded()
            }
        }
    }

    override fun stop() {
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        systemEngine.stop()
        neuralEngine.stop()
        prewarmWorker.onForegroundSpeechEnded()
    }

    private fun cancelMixedPlayback() {
        mixedPlaybackJob?.cancel()
        mixedPlaybackJob = null
        _mixedPlaybackActive.value = false
        _mixedActiveWordIndex.value = null
    }

    private suspend fun playTtsSegmentAndAwait(words: List<String>, startWordIndex: Int) {
        val runs = SpeechLanguageRouter.splitByLanguage(words, activeBoardLocale, startWordIndex)
        playLanguageRunsWithLookahead(runs)
    }

    private suspend fun playLanguageRunsWithLookahead(runs: List<LanguageTokenRun>) {
        if (runs.isEmpty()) return
        val planned = runs.map { run ->
            PlannedLanguageRun(
                words = run.words,
                startWordIndex = run.startWordIndex,
                route = resolveRouteForLanguage(run.language)
            )
        }
        LookaheadSpeechRunner.playRunsWithLookahead(
            runs = planned,
            prepareNeuralAudio = { route, text ->
                neuralEngine.prepareAudioForRun(route.engineId, route.language, text)
            },
            playNeuralAudio = { audio, wordCount, startWordIndex, appendPause ->
                systemEngine.stop()
                _mixedActiveWordIndex.value = startWordIndex
                neuralEngine.playPreparedAndAwait(
                    audio = audio,
                    wordCount = wordCount,
                    appendBreathPause = appendPause,
                    onWordProgress = { relIdx ->
                        _mixedActiveWordIndex.value = startWordIndex + relIdx
                    }
                )
            },
            playSystemRun = { words, startWordIndex, language ->
                playSystemRunAndAwait(words, startWordIndex, language)
            }
        )
    }

    private suspend fun playSystemRunAndAwait(words: List<String>, startWordIndex: Int, language: String) {
        if (words.isEmpty()) return
        neuralEngine.stop()
        _mixedActiveWordIndex.value = startWordIndex
        systemEngine.speakSequence(words = words, language = language)
        val observerJob = coordinatorScope.launch {
            systemEngine.state.collect { snap ->
                if (snap.isSpeaking) {
                    _mixedActiveWordIndex.value = startWordIndex + (snap.activeWordIndex ?: 0)
                }
            }
        }
        try {
            withTimeoutOrNull(1_500L) { systemEngine.state.first { it.isSpeaking } }
            withTimeoutOrNull(25_000L) { systemEngine.state.first { !it.isSpeaking } }
        } finally {
            observerJob.cancel()
        }
    }

    override fun setPreferredVoice(voiceName: String?) {
        systemEngine.setPreferredVoice(voiceName)
    }

    override fun setPreferredEnglishVoice(voiceName: String?) {
        systemEngine.setPreferredEnglishVoice(voiceName)
    }

    override fun setBoardLocale(locale: String?) {
        activeBoardLocale = locale
    }

    override fun setSpeechTuning(rate: Float, pitch: Float) {
        systemEngine.setSpeechTuning(rate, pitch)
        neuralEngine.setSpeechTuning(rate, pitch)
    }

    override fun setSpeechEngine(engineId: String) {
        val effective = resolveEffectiveEngineId(engineId)
        _requestedEngineId.value = effective
        if (SpeechEngineId.isNeural(effective)) {
            neuralEngine.setActivePack(effective)
            triggerHomePrewarmIfApplicable()
        } else {
            prewarmWorker.cancel()
        }
    }

    override fun setNeuralSpeaker(sid: Int) {
        val safeSid = sid.coerceIn(0, SupertonicSpeakerPresets.presets.lastIndex)
        _neuralSpeakerId.value = safeSid
        neuralEngine.setSupertonicSpeakerId(safeSid)
        triggerHomePrewarmIfApplicable()
    }

    override fun setPocketVoice(voiceId: String) {
        val safeVoice = PocketVoicePresets.sanitizeVoiceId(voiceId)
        _pocketVoiceId.value = safeVoice
        neuralEngine.setPocketVoiceId(safeVoice)
        triggerHomePrewarmIfApplicable()
    }

    override fun setPocketEnglishVoice(voiceId: String) {
        val safeVoice = PocketEnglishVoicePresets.sanitizeVoiceId(voiceId)
        _pocketEnglishVoiceId.value = safeVoice
        neuralEngine.setPocketEnglishVoiceId(safeVoice)
        triggerHomePrewarmIfApplicable()
    }

    override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) {
        prewarmCoreBoard = coreBoard
        prewarmHomeBoard = homeBoard
        activeBoardLocale = homeBoard?.locale ?: coreBoard?.locale ?: activeBoardLocale
        triggerHomePrewarmIfApplicable()
    }

    override fun startVoicePackDownload(packId: String) {
        if (SpeechEngineId.isPocket(packId) && !isPocketRamEligible) return
        voicePackManager.startDownload(
            packId = packId,
            onInstalled = {
                // Installing Pocket English while Pocket Greek is active keeps Greek active & enables instant English routing
                val keepCurrent = packId == SpeechEngineId.POCKET_ENGLISH &&
                    _requestedEngineId.value == SpeechEngineId.POCKET_GREEK
                if (!keepCurrent) {
                    _requestedEngineId.value = packId
                    neuralEngine.setActivePack(packId)
                }
                triggerHomePrewarmIfApplicable()
            }
        )
    }

    override fun cancelVoicePackDownload(packId: String) {
        voicePackManager.cancelDownload(packId)
    }

    override fun deleteVoicePack(packId: String) {
        coordinatorScope.launch {
            val wasActive = _requestedEngineId.value == packId
            if (wasActive) {
                prewarmWorker.cancel()
                _requestedEngineId.value = SpeechEngineId.SYSTEM
            }
            voicePackManager.deletePack(
                packId = packId,
                onBeforeDelete = {
                    neuralEngine.releaseModel(packId)
                }
            )
            _cacheSizeBytes.value = audioCache.currentSizeBytes()
        }
    }

    override fun clearAudioCache() {
        prewarmWorker.cancel()
        audioCache.clear()
        _cacheSizeBytes.value = audioCache.currentSizeBytes()
        triggerHomePrewarmIfApplicable()
    }

    override fun refreshVoiceStatus() {
        systemEngine.refreshVoiceStatus()
        voicePackManager.refreshStates()
        _cacheSizeBytes.value = audioCache.currentSizeBytes()
    }

    override fun shutdown() {
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        prewarmWorker.cancel()
        voicePackManager.cancelAllDownloads()
        systemEngine.shutdown()
        neuralEngine.shutdown()
        coordinatorScope.cancel()
    }

    private fun resolveEffectiveEngineId(requested: String): String =
        SpeechEngineId.resolveEffectiveEngineId(
            requestedEngineId = requested,
            isSupertonicInstalled = voicePackManager.isPackInstalled(SpeechEngineId.SUPERTONIC),
            isPocketInstalled = voicePackManager.isPackInstalled(SpeechEngineId.POCKET_GREEK),
            isPocketRamEligible = isPocketRamEligible,
            isPocketEnglishInstalled = voicePackManager.isPackInstalled(SpeechEngineId.POCKET_ENGLISH)
        )

    private fun resolveRouteForLanguage(language: String): SpeechRoute =
        SpeechLanguageRouter.resolveRoute(
            requestedEngineId = _requestedEngineId.value,
            language = language,
            isSupertonicInstalled = voicePackManager.isPackInstalled(SpeechEngineId.SUPERTONIC),
            isPocketInstalled = voicePackManager.isPackInstalled(SpeechEngineId.POCKET_GREEK),
            isPocketRamEligible = isPocketRamEligible,
            isPocketEnglishInstalled = voicePackManager.isPackInstalled(SpeechEngineId.POCKET_ENGLISH)
        )

    private fun dispatchWordByRoute(text: String, route: SpeechRoute) {
        if (SpeechEngineId.isNeural(route.engineId)) {
            systemEngine.stop()
            neuralEngine.speakWord(text = text, language = route.language, overridePackId = route.engineId)
        } else {
            neuralEngine.stop()
            systemEngine.speakWord(text = text, language = route.language)
        }
    }

    private fun dispatchSequenceByRoute(words: List<String>, route: SpeechRoute) {
        if (SpeechEngineId.isNeural(route.engineId)) {
            systemEngine.stop()
            neuralEngine.speakSequence(words = words, language = route.language, overridePackId = route.engineId)
        } else {
            neuralEngine.stop()
            systemEngine.speakSequence(words = words, language = route.language)
        }
    }

    private fun triggerHomePrewarmIfApplicable() {
        val utterances = HomePrewarmWorker.extractVisibleUtterances(prewarmCoreBoard, prewarmHomeBoard)
        val items = SpeechLanguageRouter.planPrewarmItems(
            utterances = utterances,
            boardLocale = activeBoardLocale,
            requestedEngineId = _requestedEngineId.value,
            supertonicSpeakerId = _neuralSpeakerId.value,
            pocketVoiceId = _pocketVoiceId.value,
            isSupertonicInstalled = voicePackManager.isPackInstalled(SpeechEngineId.SUPERTONIC),
            isPocketInstalled = voicePackManager.isPackInstalled(SpeechEngineId.POCKET_GREEK),
            isPocketRamEligible = isPocketRamEligible,
            pocketEnglishVoiceId = _pocketEnglishVoiceId.value,
            isPocketEnglishInstalled = voicePackManager.isPackInstalled(SpeechEngineId.POCKET_ENGLISH)
        )
        if (items.isNotEmpty()) prewarmWorker.startItems(items) else prewarmWorker.cancel()
    }
}
