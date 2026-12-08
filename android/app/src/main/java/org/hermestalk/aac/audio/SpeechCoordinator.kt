package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.data.model.ObfBoard
import java.io.File

/**
 * Coordinates AndroidSystemSpeechEngine and SherpaSupertonicSpeechEngine behind one shared
 * TtsSpeaker contract, AudioFocusLifecycle (AUDIOFOCUS_GAIN_TRANSIENT), VoicePackManager,
 * UtteranceAudioCache, and idle HomePrewarmWorker.
 */
class SpeechCoordinator(
    context: Context
) : TtsSpeaker {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val speechAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Shared AUDIOFOCUS_GAIN_TRANSIENT across both System TTS and AudioTrack neural playback (T03)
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
    private val _cacheSizeBytes = MutableStateFlow(audioCache.currentSizeBytes())
    private val _speechState = MutableStateFlow(SpeechState(cacheSizeBytes = _cacheSizeBytes.value))
    override val speechState: StateFlow<SpeechState> = _speechState.asStateFlow()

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

    private val neuralEngine: SherpaSupertonicSpeechEngine = SherpaSupertonicSpeechEngine(
        packDir = voicePackManager.packDir,
        audioCache = audioCache,
        speechAudioAttributes = speechAudioAttributes,
        focusLifecycle = focusLifecycle,
        scope = coordinatorScope,
        onCacheMutated = { _cacheSizeBytes.value = audioCache.currentSizeBytes() },
        onSpeechFinished = { prewarmWorker.onForegroundSpeechEnded() }
    )

    private val prewarmWorker: HomePrewarmWorker = HomePrewarmWorker(
        scope = coordinatorScope,
        isCached = { text, sid -> audioCache.has(SpeechEngineId.SUPERTONIC, sid, text) },
        synthesizeToCache = { text, sid -> neuralEngine.synthesizeForCacheOnly(text, sid) }
    )

    init {
        observeCombinedState()
    }

    private fun observeCombinedState() {
        coordinatorScope.launch {
            combine(
                combine(systemEngine.state, neuralEngine.state, voicePackManager.state) { sys, neural, pack ->
                    Triple(sys, neural, pack)
                },
                combine(_requestedEngineId, _neuralSpeakerId, prewarmWorker.progress, _cacheSizeBytes) { req, sid, prewarm, cacheBytes ->
                    CoordinatorMeta(req, sid, prewarm, cacheBytes)
                }
            ) { (sys, neural, pack), meta ->
                val effectiveEngine = SpeechEngineId.resolveEffectiveEngineId(
                    requestedEngineId = meta.requestedEngineId,
                    isNeuralPackInstalled = pack.isInstalled
                )
                val usingNeural = effectiveEngine == SpeechEngineId.SUPERTONIC
                SpeechState(
                    isSpeaking = if (usingNeural) neural.isSpeaking else sys.isSpeaking,
                    activeWordIndex = if (usingNeural) neural.activeWordIndex else sys.activeWordIndex,
                    voiceStatus = sys.voiceStatus,
                    availableVoices = sys.availableVoices,
                    selectedVoiceName = sys.selectedVoiceName,
                    activeEngineId = effectiveEngine,
                    neuralSpeakerId = meta.neuralSpeakerId,
                    lastLatency = if (usingNeural) neural.lastLatency else null,
                    voicePackState = pack,
                    prewarmProgress = meta.prewarm,
                    cacheSizeBytes = meta.cacheSizeBytes
                )
            }.collect { combined ->
                _speechState.value = combined
            }
        }
    }

    override fun speakWord(text: String) {
        prewarmWorker.onForegroundSpeechStarted()
        val engine = resolveActiveEngine()
        stopInactiveEngine(engine)
        engine.speakWord(text)
    }

    override fun speakSequence(words: List<String>) {
        prewarmWorker.onForegroundSpeechStarted()
        val engine = resolveActiveEngine()
        stopInactiveEngine(engine)
        engine.speakSequence(words)
    }

    override fun stop() {
        systemEngine.stop()
        neuralEngine.stop()
        prewarmWorker.onForegroundSpeechEnded()
    }

    override fun setPreferredVoice(voiceName: String?) {
        systemEngine.setPreferredVoice(voiceName)
    }

    override fun setSpeechTuning(rate: Float, pitch: Float) {
        systemEngine.setSpeechTuning(rate, pitch)
        neuralEngine.setSpeechTuning(rate, pitch)
    }

    override fun setSpeechEngine(engineId: String) {
        val effective = SpeechEngineId.resolveEffectiveEngineId(engineId, voicePackManager.isPackInstalled())
        _requestedEngineId.value = effective
        if (effective == SpeechEngineId.SUPERTONIC) {
            triggerHomePrewarmIfApplicable()
        } else {
            prewarmWorker.cancel()
        }
    }

    override fun setNeuralSpeaker(sid: Int) {
        val safeSid = sid.coerceIn(0, SupertonicSpeakerPresets.presets.lastIndex)
        _neuralSpeakerId.value = safeSid
        neuralEngine.setSpeakerId(safeSid)
        triggerHomePrewarmIfApplicable()
    }

    override fun updatePrewarmBoards(coreBoard: ObfBoard?, homeBoard: ObfBoard?) {
        prewarmCoreBoard = coreBoard
        prewarmHomeBoard = homeBoard
        triggerHomePrewarmIfApplicable()
    }

    override fun startNeuralPackDownload() {
        voicePackManager.startDownload(
            onInstalled = {
                _requestedEngineId.value = SpeechEngineId.SUPERTONIC
                triggerHomePrewarmIfApplicable()
            }
        )
    }

    override fun cancelNeuralPackDownload() {
        voicePackManager.cancelDownload()
    }

    override fun deleteNeuralPack() {
        coordinatorScope.launch {
            prewarmWorker.cancel()
            _requestedEngineId.value = SpeechEngineId.SYSTEM
            voicePackManager.deletePack(
                onBeforeDelete = {
                    neuralEngine.releaseModel()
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
        voicePackManager.refreshState()
        _cacheSizeBytes.value = audioCache.currentSizeBytes()
    }

    override fun shutdown() {
        prewarmWorker.cancel()
        voicePackManager.cancelDownload()
        systemEngine.shutdown()
        neuralEngine.shutdown()
        coordinatorScope.cancel()
    }

    private fun resolveActiveEngine(): SpeechEngine {
        val effective = SpeechEngineId.resolveEffectiveEngineId(
            requestedEngineId = _requestedEngineId.value,
            isNeuralPackInstalled = voicePackManager.isPackInstalled()
        )
        return if (effective == SpeechEngineId.SUPERTONIC) neuralEngine else systemEngine
    }

    private fun stopInactiveEngine(active: SpeechEngine) {
        if (active === neuralEngine) {
            systemEngine.stop()
        } else {
            neuralEngine.stop()
        }
    }

    private fun triggerHomePrewarmIfApplicable() {
        val isNeuralActive = SpeechEngineId.resolveEffectiveEngineId(
            requestedEngineId = _requestedEngineId.value,
            isNeuralPackInstalled = voicePackManager.isPackInstalled()
        ) == SpeechEngineId.SUPERTONIC
        if (!isNeuralActive) {
            prewarmWorker.cancel()
            return
        }
        val utterances = HomePrewarmWorker.extractVisibleUtterances(prewarmCoreBoard, prewarmHomeBoard)
        if (utterances.isNotEmpty()) {
            prewarmWorker.start(utterances = utterances, speakerId = _neuralSpeakerId.value)
        }
    }

    private data class CoordinatorMeta(
        val requestedEngineId: String,
        val neuralSpeakerId: Int,
        val prewarm: PrewarmProgress,
        val cacheSizeBytes: Long
    )
}
