package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.hermestalk.aac.board.ExpressiveSoundEffect
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.ui.state.StripItem
import java.io.File

/**
 * Coordinates AndroidSystemSpeechEngine and SherpaNeuralSpeechEngine (Supertonic 3 + Pocket Greek)
 * behind one shared TtsSpeaker contract, AudioFocusLifecycle (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK),
 * multi-pack VoicePackManager, DeviceRamGate, UtteranceAudioCache, and idle HomePrewarmWorker.
 */
class SpeechCoordinator(
    context: Context
) : TtsSpeaker {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val expressiveSoundPlayer = ExpressiveSoundPlayer(coordinatorScope, appContext)

    @Volatile
    private var dualChannelAudioPreviewEnabled = false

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
    private val _pocketFallbackNotice = MutableStateFlow<PocketFallbackNotice?>(null)
    private var mixedPlaybackJob: Job? = null
    private val _speechState = MutableStateFlow(
        SpeechState(isPocketRamEligible = isPocketRamEligible, cacheSizeBytes = _cacheSizeBytes.value)
    )
    override val speechState: StateFlow<SpeechState> = _speechState.asStateFlow()
    private val tileAudioPlayer = TileAudioClipPlayer(speechAudioAttributes, focusLifecycle)
    @Volatile private var prewarmCoreBoard: ObfBoard? = null
    @Volatile private var prewarmHomeBoard: ObfBoard? = null
    @Volatile private var activeBoardLocale: String? = null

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
        onSpeechFinished = { prewarmWorker.onForegroundSpeechEnded() },
        onRuntimeEngineFailure = ::handlePocketRuntimeFailure
    )

    private val prewarmWorker: HomePrewarmWorker = HomePrewarmWorker(
        scope = coordinatorScope,
        isCachedWithLanguage = { engId, voiceKey, text, lang -> audioCache.has(engId, voiceKey, text, lang) },
        synthesizeToCacheWithLanguage = { engId, voiceKey, text, lang ->
            neuralEngine.synthesizeForCacheOnly(engId, voiceKey, text, lang)
        }
    )

    private val mixedRunHelper = MixedRunPlaybackHelper(
        scope = coordinatorScope,
        systemEngine = systemEngine,
        neuralEngine = neuralEngine,
        onActiveWordIndex = { _mixedActiveWordIndex.value = it }
    )

    private val previewPlayer = OnboardingVoicePreviewPlayer(
        appContext = appContext,
        speechAudioAttributes = speechAudioAttributes,
        systemEngine = systemEngine,
        neuralEngine = neuralEngine,
        tileAudioPlayer = tileAudioPlayer,
        voicePackManager = voicePackManager,
        onPreparePlayback = {
            cancelMixedPlayback()
            tileAudioPlayer.stop()
            expressiveSoundPlayer.stop()
            prewarmWorker.onForegroundSpeechStarted()
        },
        onFinished = { prewarmWorker.onForegroundSpeechEnded() }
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
                pocketFallbackNotice = _pocketFallbackNotice,
                isPocketRamEligible = isPocketRamEligible,
                onEffectiveNeuralEngine = { neuralEngine.setActivePack(it) }
            ).collect { combined ->
                _speechState.value = combined
            }
        }
    }

    override fun speakWord(text: String) = speakWord(text, PlaybackPurpose.TILE_TAP_PREVIEW)

    override fun previewSystemVoice(text: String, isEnglish: Boolean) = previewPlayer.previewSystemVoice(text, isEnglish)
    override fun previewInstalledNeuralVoice(packId: String, voiceId: String, text: String, isEnglish: Boolean) =
        previewPlayer.previewInstalledNeuralVoice(packId, voiceId, text, isEnglish)
    override fun previewBundledVoiceClip(clip: BundledVoicePreviewClip) = previewPlayer.previewBundledVoiceClip(clip)

    override fun speakWord(text: String, purpose: PlaybackPurpose) {
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        expressiveSoundPlayer.stop()
        prewarmWorker.onForegroundSpeechStarted()
        val lang = SpeechLanguageRouter.detectLanguage(text, activeBoardLocale)
        dispatchWordByRoute(text, resolveRouteForLanguage(lang), resolveAudioOutputRoute(purpose))
    }

    override fun speakSequence(words: List<String>) {
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        expressiveSoundPlayer.stop()
        prewarmWorker.onForegroundSpeechStarted()
        val runs = SpeechLanguageRouter.splitByLanguage(words, activeBoardLocale)
        if (runs.isEmpty()) {
            prewarmWorker.onForegroundSpeechEnded()
            return
        }
        val outputRoute = resolveAudioOutputRoute(PlaybackPurpose.MESSAGE_STRIP_SPEAK)
        if (runs.size == 1) {
            val run = runs.first()
            dispatchSequenceByRoute(run.words, resolveRouteForLanguage(run.language), outputRoute)
            return
        }
        // Mixed-script phrase (e.g. "Θέλω YouTube"): resolve routes upfront & overlap synthesis with playback (T92)
        systemEngine.stop()
        neuralEngine.stop()
        _mixedPlaybackActive.value = true
        mixedPlaybackJob = coordinatorScope.launch {
            try {
                playLanguageRunsWithLookahead(runs, outputRoute)
            } finally {
                _mixedPlaybackActive.value = false
                _mixedActiveWordIndex.value = null
                prewarmWorker.onForegroundSpeechEnded()
            }
        }
    }

    override fun playAudioClip(relativePath: String, fallbackText: String) =
        playAudioClip(relativePath, fallbackText, PlaybackPurpose.TILE_TAP_PREVIEW)

    override fun playAudioClip(relativePath: String, fallbackText: String, purpose: PlaybackPurpose) {
        cancelMixedPlayback()
        expressiveSoundPlayer.stop()
        prewarmWorker.onForegroundSpeechStarted()
        systemEngine.stop()
        neuralEngine.stop()
        val outputRoute = resolveAudioOutputRoute(purpose)
        val file = TileVoiceRecorder.resolveAudioFile(appContext.filesDir, relativePath)
        if (file != null) {
            tileAudioPlayer.playOneShot(
                audioFile = file,
                preferredDevice = DualChannelAudioRouter.resolvePreferredAndroidDevice(audioManager, outputRoute),
                audioAttributesOverride = DualChannelAudioRouter.audioAttributesForRoute(outputRoute, speechAudioAttributes)
            ) {
                prewarmWorker.onForegroundSpeechEnded()
            }
        } else if (fallbackText.isNotBlank()) {
            val lang = SpeechLanguageRouter.detectLanguage(fallbackText, activeBoardLocale)
            dispatchWordByRoute(fallbackText, resolveRouteForLanguage(lang), outputRoute)
        } else {
            prewarmWorker.onForegroundSpeechEnded()
        }
    }

    override fun playExpressiveSoundEffect(effect: ExpressiveSoundEffect) {
        val outputRoute = resolveAudioOutputRoute(PlaybackPurpose.MESSAGE_STRIP_SPEAK)
        val device = DualChannelAudioRouter.resolvePreferredAndroidDevice(audioManager, outputRoute)
        expressiveSoundPlayer.play(effect, device)
    }

    override fun setDualChannelAudioPreview(enabled: Boolean) { dualChannelAudioPreviewEnabled = enabled }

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
        val outputRoute = resolveAudioOutputRoute(PlaybackPurpose.MESSAGE_STRIP_SPEAK)
        val preferredDevice = DualChannelAudioRouter.resolvePreferredAndroidDevice(audioManager, outputRoute)
        val attrs = DualChannelAudioRouter.audioAttributesForRoute(outputRoute, speechAudioAttributes)
        _mixedPlaybackActive.value = true
        mixedPlaybackJob = coordinatorScope.launch {
            try {
                MixedSpeechSequencer.playSequentially(
                    segments = segments,
                    playTtsRun = { words, startIdx ->
                        playTtsSegmentAndAwait(words, startIdx, outputRoute)
                    },
                    playAudioClip = { clip ->
                        _mixedActiveWordIndex.value = clip.wordIndex
                        val file = TileVoiceRecorder.resolveAudioFile(appContext.filesDir, clip.relativePath)
                        if (file != null) {
                            tileAudioPlayer.playAndAwait(file, preferredDevice, attrs)
                        } else if (clip.fallbackText.isNotBlank()) {
                            playTtsSegmentAndAwait(listOf(clip.fallbackText), clip.wordIndex, outputRoute)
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
        expressiveSoundPlayer.stop()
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

    private suspend fun playTtsSegmentAndAwait(
        words: List<String>,
        startWordIndex: Int,
        outputRoute: AudioOutputRoute
    ) {
        val runs = SpeechLanguageRouter.splitByLanguage(words, activeBoardLocale, startWordIndex)
        playLanguageRunsWithLookahead(runs, outputRoute)
    }

    private suspend fun playLanguageRunsWithLookahead(
        runs: List<LanguageTokenRun>,
        outputRoute: AudioOutputRoute
    ) {
        mixedRunHelper.playLanguageRunsWithLookahead(
            runs = runs,
            resolveRouteForLanguage = ::resolveRouteForLanguage,
            preferredDevice = DualChannelAudioRouter.resolvePreferredAndroidDevice(audioManager, outputRoute),
            audioAttributesOverride = DualChannelAudioRouter.audioAttributesForRoute(outputRoute, speechAudioAttributes)
        )
    }

    override fun setPreferredVoice(voiceName: String?) = systemEngine.setPreferredVoice(voiceName)
    override fun setPreferredEnglishVoice(voiceName: String?) = systemEngine.setPreferredEnglishVoice(voiceName)
    override fun setBoardLocale(locale: String?) { activeBoardLocale = locale }

    override fun setSpeechTuning(rate: Float, pitch: Float) {
        systemEngine.setSpeechTuning(rate, pitch)
        neuralEngine.setSpeechTuning(rate, pitch)
    }

    override fun setSpeechEngine(engineId: String) {
        if (!SpeechEngineId.isPocket(engineId)) _pocketFallbackNotice.value = null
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

    override fun warmUpLanguageEngine(language: String) {
        val route = resolveRouteForLanguage(SpeechLanguageRouter.normalizeLanguage(language))
        if (SpeechEngineId.isNeural(route.engineId)) {
            neuralEngine.warmUpPack(route.engineId)
        }
    }

    override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) {
        prewarmCoreBoard = coreBoard
        prewarmHomeBoard = homeBoard
        activeBoardLocale = homeBoard?.locale ?: coreBoard?.locale ?: activeBoardLocale
        triggerHomePrewarmIfApplicable()
    }

    override fun startVoicePackDownload(packId: String) {
        voicePackManager.startDownload(
            packId = packId,
            onInstalled = {
                _pocketFallbackNotice.value = null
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

    override fun cancelVoicePackDownload(packId: String) = voicePackManager.cancelDownload(packId)

    override fun deleteVoicePack(packId: String) {
        coordinatorScope.launch {
            if (_requestedEngineId.value == packId) {
                prewarmWorker.cancel()
                _requestedEngineId.value = SpeechEngineId.SYSTEM
            }
            voicePackManager.deletePack(packId = packId, onBeforeDelete = { neuralEngine.releaseModel(packId) })
            _cacheSizeBytes.value = audioCache.currentSizeBytes()
        }
    }

    override fun clearAudioCache() {
        prewarmWorker.cancel()
        audioCache.clear()
        _cacheSizeBytes.value = audioCache.currentSizeBytes()
        triggerHomePrewarmIfApplicable()
    }

    override fun dismissPocketFallbackNotice() { _pocketFallbackNotice.value = null }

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

    private fun handlePocketRuntimeFailure(failedPackId: String, language: String, fullText: String, wordCount: Int) {
        val fallbackEngine = SpeechEngineId.resolvePocketRuntimeFallbackEngine(
            isSupertonicInstalled = voicePackManager.isPackInstalled(SpeechEngineId.SUPERTONIC)
        )
        _pocketFallbackNotice.value = PocketFallbackNotice(failedPackId, fallbackEngine)
        _requestedEngineId.value = fallbackEngine
        if (fallbackEngine == SpeechEngineId.SUPERTONIC) neuralEngine.setActivePack(fallbackEngine)
        coordinatorScope.launch {
            val route = SpeechRoute(engineId = fallbackEngine, language = language)
            val outputRoute = resolveAudioOutputRoute(
                if (wordCount > 0) PlaybackPurpose.MESSAGE_STRIP_SPEAK else PlaybackPurpose.TILE_TAP_PREVIEW
            )
            if (wordCount > 0) {
                dispatchSequenceByRoute(fullText.split(" ").filter { it.isNotBlank() }, route, outputRoute)
            } else {
                dispatchWordByRoute(fullText, route, outputRoute)
            }
        }
    }

    private fun resolveEffectiveEngineId(requested: String): String = SpeechEngineId.resolveEffectiveEngineId(
        requested, voicePackManager.isPackInstalled(SpeechEngineId.SUPERTONIC),
        voicePackManager.isPackInstalled(SpeechEngineId.POCKET_GREEK), isPocketRamEligible,
        voicePackManager.isPackInstalled(SpeechEngineId.POCKET_ENGLISH), _pocketFallbackNotice.value != null
    )

    private fun resolveRouteForLanguage(language: String): SpeechRoute = SpeechLanguageRouter.resolveRoute(
        _requestedEngineId.value, language, voicePackManager.isPackInstalled(SpeechEngineId.SUPERTONIC),
        voicePackManager.isPackInstalled(SpeechEngineId.POCKET_GREEK), isPocketRamEligible,
        voicePackManager.isPackInstalled(SpeechEngineId.POCKET_ENGLISH), _pocketFallbackNotice.value != null
    )

    private fun resolveAudioOutputRoute(purpose: PlaybackPurpose): AudioOutputRoute {
        if (!dualChannelAudioPreviewEnabled) return AudioOutputRoute.DEFAULT
        val am = audioManager ?: return AudioOutputRoute.DEFAULT
        return DualChannelAudioRouter.resolveRoute(
            dualChannelEnabled = true,
            purpose = purpose,
            devices = DualChannelAudioRouter.queryOutputDevices(am)
        )
    }

    private fun dispatchWordByRoute(text: String, route: SpeechRoute, outputRoute: AudioOutputRoute) {
        val device = DualChannelAudioRouter.resolvePreferredAndroidDevice(audioManager, outputRoute)
        val attrs = DualChannelAudioRouter.audioAttributesForRoute(outputRoute, speechAudioAttributes)
        if (SpeechEngineId.isNeural(route.engineId)) {
            systemEngine.stop()
            neuralEngine.speakWord(text, route.language, route.engineId, device, attrs)
        } else {
            neuralEngine.stop()
            systemEngine.speakWord(text, route.language, attrs)
        }
    }

    private fun dispatchSequenceByRoute(words: List<String>, route: SpeechRoute, outputRoute: AudioOutputRoute) {
        val device = DualChannelAudioRouter.resolvePreferredAndroidDevice(audioManager, outputRoute)
        val attrs = DualChannelAudioRouter.audioAttributesForRoute(outputRoute, speechAudioAttributes)
        if (SpeechEngineId.isNeural(route.engineId)) {
            systemEngine.stop()
            neuralEngine.speakSequence(words, route.language, route.engineId, device, attrs)
        } else {
            neuralEngine.stop()
            systemEngine.speakSequence(words, route.language, attrs)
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
            isPocketEnglishInstalled = voicePackManager.isPackInstalled(SpeechEngineId.POCKET_ENGLISH),
            pocketRuntimeFallbackActive = _pocketFallbackNotice.value != null
        )
        if (items.isNotEmpty()) prewarmWorker.startItems(items) else prewarmWorker.cancel()
    }
}
