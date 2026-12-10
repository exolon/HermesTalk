package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val isPocketRamEligible: Boolean =
        DeviceRamGate.isPocketEligible(DeviceRamGate.queryTotalRamBytes(appContext))

    private val speechAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Shared AUDIOFOCUS_GAIN_TRANSIENT across System TTS and AudioTrack neural playback (T03)
    private val audioFocusRequest: AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(speechAudioAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { focusChange ->
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                    focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    stop()
                }
            }
            .build()

    private val focusLifecycle = AudioFocusLifecycle(
        gateway = object : AudioFocusGateway {
            override fun requestTransientFocus(): Boolean =
                audioManager.requestAudioFocus(audioFocusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

            override fun abandonFocus() {
                audioManager.abandonAudioFocusRequest(audioFocusRequest)
            }
        }
    )

    private val audioCache = UtteranceAudioCache(File(appContext.filesDir, "tts_cache"))
    private val voicePackManager = VoicePackManager(appContext.filesDir, coordinatorScope)

    private val _requestedEngineId = MutableStateFlow(SpeechEngineId.SYSTEM)
    private val _neuralSpeakerId = MutableStateFlow(0)
    private val _pocketVoiceId = MutableStateFlow(PocketVoicePresets.DEFAULT_VOICE_ID)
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
        isCached = { engId, voiceKey, text -> audioCache.has(engId, voiceKey, text) },
        synthesizeToCache = { engId, voiceKey, text ->
            neuralEngine.synthesizeForCacheOnly(engId, voiceKey, text)
        }
    )

    init {
        observeCombinedState()
    }

    private fun observeCombinedState() {
        coordinatorScope.launch {
            val packAndEngineFlow = combine(
                systemEngine.state,
                neuralEngine.state,
                voicePackManager.supertonicState,
                voicePackManager.pocketState
            ) { sys, neural, supertonicPack, pocketPack ->
                EngineAndPackBundle(sys, neural, supertonicPack, pocketPack)
            }

            val metaFlow = combine(
                _requestedEngineId,
                _neuralSpeakerId,
                _pocketVoiceId,
                prewarmWorker.progress,
                _cacheSizeBytes
            ) { req, sid, pocketVoice, prewarm, cacheBytes ->
                CoordinatorMeta(req, sid, pocketVoice, prewarm, cacheBytes)
            }

            val audioClipFlow = combine(
                tileAudioPlayer.isPlaying,
                _mixedPlaybackActive,
                _mixedActiveWordIndex
            ) { clipPlaying, mixedActive, mixedIdx ->
                Triple(clipPlaying, mixedActive, mixedIdx)
            }

            combine(packAndEngineFlow, metaFlow, audioClipFlow) { bundle, meta, (clipPlaying, mixedActive, mixedIdx) ->
                val effectiveEngine = SpeechEngineId.resolveEffectiveEngineId(
                    requestedEngineId = meta.requestedEngineId,
                    isSupertonicInstalled = bundle.supertonicPack.isInstalled,
                    isPocketInstalled = bundle.pocketPack.isInstalled,
                    isPocketRamEligible = isPocketRamEligible
                )
                val usingNeural = SpeechEngineId.isNeural(effectiveEngine)
                if (usingNeural) {
                    neuralEngine.setActivePack(effectiveEngine)
                }
                val engineSpeaking = if (usingNeural) bundle.neural.isSpeaking else bundle.sys.isSpeaking
                val engineWordIdx = if (usingNeural) bundle.neural.activeWordIndex else bundle.sys.activeWordIndex
                SpeechState(
                    isSpeaking = mixedActive || clipPlaying || engineSpeaking,
                    activeWordIndex = if (mixedActive) mixedIdx else engineWordIdx,
                    voiceStatus = bundle.sys.voiceStatus,
                    availableVoices = bundle.sys.availableVoices,
                    selectedVoiceName = bundle.sys.selectedVoiceName,
                    activeEngineId = effectiveEngine,
                    neuralSpeakerId = meta.neuralSpeakerId,
                    pocketVoiceId = meta.pocketVoiceId,
                    lastLatency = if (usingNeural) bundle.neural.lastLatency else null,
                    supertonicPackState = bundle.supertonicPack,
                    pocketPackState = bundle.pocketPack,
                    isPocketRamEligible = isPocketRamEligible,
                    prewarmProgress = meta.prewarm,
                    cacheSizeBytes = meta.cacheSizeBytes
                )
            }.collect { combined ->
                _speechState.value = combined
            }
        }
    }

    override fun speakWord(text: String) {
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        prewarmWorker.onForegroundSpeechStarted()
        val engine = resolveActiveEngine()
        stopInactiveEngine(engine)
        engine.speakWord(text)
    }

    override fun speakSequence(words: List<String>) {
        cancelMixedPlayback()
        tileAudioPlayer.stop()
        prewarmWorker.onForegroundSpeechStarted()
        val engine = resolveActiveEngine()
        stopInactiveEngine(engine)
        engine.speakSequence(words)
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
            val engine = resolveActiveEngine()
            engine.speakWord(fallbackText)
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
        if (words.isEmpty()) return
        val engine = resolveActiveEngine()
        stopInactiveEngine(engine)
        val usingNeural = engine === neuralEngine
        _mixedActiveWordIndex.value = startWordIndex
        engine.speakSequence(words)

        // Track active word highlight and wait until the active TTS engine finishes this segment
        val observerJob = coordinatorScope.launch {
            if (usingNeural) {
                neuralEngine.state.collect { snap ->
                    if (snap.isSpeaking) {
                        _mixedActiveWordIndex.value = startWordIndex + (snap.activeWordIndex ?: 0)
                    }
                }
            } else {
                systemEngine.state.collect { snap ->
                    if (snap.isSpeaking) {
                        _mixedActiveWordIndex.value = startWordIndex + (snap.activeWordIndex ?: 0)
                    }
                }
            }
        }
        try {
            withTimeoutOrNull(1_500L) {
                if (usingNeural) neuralEngine.state.first { it.isSpeaking }
                else systemEngine.state.first { it.isSpeaking }
            }
            withTimeoutOrNull(25_000L) {
                if (usingNeural) neuralEngine.state.first { !it.isSpeaking }
                else systemEngine.state.first { !it.isSpeaking }
            }
        } finally {
            observerJob.cancel()
        }
    }

    override fun setPreferredVoice(voiceName: String?) {
        systemEngine.setPreferredVoice(voiceName)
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

    override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) {
        prewarmCoreBoard = coreBoard
        prewarmHomeBoard = homeBoard
        triggerHomePrewarmIfApplicable()
    }

    override fun startVoicePackDownload(packId: String) {
        if (packId == SpeechEngineId.POCKET_GREEK && !isPocketRamEligible) return
        voicePackManager.startDownload(
            packId = packId,
            onInstalled = {
                _requestedEngineId.value = packId
                neuralEngine.setActivePack(packId)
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
            isPocketRamEligible = isPocketRamEligible
        )

    private fun resolveActiveEngine(): SpeechEngine {
        val effective = resolveEffectiveEngineId(_requestedEngineId.value)
        return if (SpeechEngineId.isNeural(effective)) {
            neuralEngine.setActivePack(effective)
            neuralEngine
        } else {
            systemEngine
        }
    }

    private fun stopInactiveEngine(active: SpeechEngine) {
        if (active === neuralEngine) {
            systemEngine.stop()
        } else {
            neuralEngine.stop()
        }
    }

    private fun triggerHomePrewarmIfApplicable() {
        val effective = resolveEffectiveEngineId(_requestedEngineId.value)
        if (!SpeechEngineId.isNeural(effective)) {
            prewarmWorker.cancel()
            return
        }
        val voiceKey = when (effective) {
            SpeechEngineId.POCKET_GREEK -> _pocketVoiceId.value
            else -> _neuralSpeakerId.value.toString()
        }
        val utterances = HomePrewarmWorker.extractVisibleUtterances(prewarmCoreBoard, prewarmHomeBoard)
        if (utterances.isNotEmpty()) {
            prewarmWorker.start(engineId = effective, voiceKey = voiceKey, utterances = utterances)
        }
    }

    private data class EngineAndPackBundle(
        val sys: SystemTtsSnapshot,
        val neural: NeuralPlaybackSnapshot,
        val supertonicPack: VoicePackUiState,
        val pocketPack: VoicePackUiState
    )

    private data class CoordinatorMeta(
        val requestedEngineId: String,
        val neuralSpeakerId: Int,
        val pocketVoiceId: String,
        val prewarm: PrewarmProgress,
        val cacheSizeBytes: Long
    )
}
