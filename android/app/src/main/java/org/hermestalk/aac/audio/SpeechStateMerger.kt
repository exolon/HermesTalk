package org.hermestalk.aac.audio

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

/**
 * Combines system TTS, neural TTS, voice-pack download states, prewarm progress,
 * cache size, and mixed-playback flags into a single [SpeechState] flow.
 */
internal object SpeechStateMerger {

    fun combineState(
        systemState: StateFlow<SystemTtsSnapshot>,
        neuralState: StateFlow<NeuralPlaybackSnapshot>,
        supertonicPackState: StateFlow<VoicePackUiState>,
        pocketPackState: StateFlow<VoicePackUiState>,
        pocketEnglishPackState: StateFlow<VoicePackUiState>,
        requestedEngineId: StateFlow<String>,
        neuralSpeakerId: StateFlow<Int>,
        pocketVoiceId: StateFlow<String>,
        pocketEnglishVoiceId: StateFlow<String>,
        prewarmProgress: StateFlow<PrewarmProgress>,
        cacheSizeBytes: StateFlow<Long>,
        clipPlaying: StateFlow<Boolean>,
        mixedPlaybackActive: StateFlow<Boolean>,
        mixedActiveWordIndex: StateFlow<Int?>,
        pocketFallbackNotice: StateFlow<PocketFallbackNotice?>,
        isPocketRamEligible: Boolean,
        onEffectiveNeuralEngine: (String) -> Unit
    ): Flow<SpeechState> {
        val packAndEngineFlow = combine(
            systemState,
            neuralState,
            supertonicPackState,
            pocketPackState,
            pocketEnglishPackState
        ) { sys, neural, supertonicPack, pocketPack, pocketEnPack ->
            EngineAndPackBundle(sys, neural, supertonicPack, pocketPack, pocketEnPack)
        }

        val voiceIdsFlow = combine(neuralSpeakerId, pocketVoiceId, pocketEnglishVoiceId) { sid, elV, enV ->
            Triple(sid, elV, enV)
        }

        val metaFlow = combine(
            requestedEngineId,
            voiceIdsFlow,
            prewarmProgress,
            cacheSizeBytes
        ) { req, (sid, pocketVoice, pocketEnVoice), prewarm, cacheBytes ->
            CoordinatorMeta(req, sid, pocketVoice, pocketEnVoice, prewarm, cacheBytes)
        }

        val audioClipFlow = combine(
            clipPlaying,
            mixedPlaybackActive,
            mixedActiveWordIndex,
            pocketFallbackNotice
        ) { clip, mixed, idx, fallbackNotice ->
            AudioClipBundle(clip, mixed, idx, fallbackNotice)
        }

        return combine(packAndEngineFlow, metaFlow, audioClipFlow) { bundle, meta, clipBundle ->
            val effectiveEngine = SpeechEngineId.resolveEffectiveEngineId(
                requestedEngineId = meta.requestedEngineId,
                isSupertonicInstalled = bundle.supertonicPack.isInstalled,
                isPocketInstalled = bundle.pocketPack.isInstalled,
                isPocketRamEligible = isPocketRamEligible,
                isPocketEnglishInstalled = bundle.pocketEnglishPack.isInstalled,
                pocketRuntimeFallbackActive = clipBundle.fallbackNotice != null
            )
            val usingNeural = SpeechEngineId.isNeural(effectiveEngine)
            if (usingNeural) {
                onEffectiveNeuralEngine(effectiveEngine)
            }
            val engineSpeaking = bundle.neural.isSpeaking || bundle.sys.isSpeaking
            val engineWordIdx = when {
                bundle.neural.isSpeaking -> bundle.neural.activeWordIndex
                bundle.sys.isSpeaking -> bundle.sys.activeWordIndex
                else -> null
            }
            SpeechState(
                isSpeaking = clipBundle.mixedActive || clipBundle.clip || engineSpeaking,
                activeWordIndex = if (clipBundle.mixedActive) clipBundle.mixedIdx else engineWordIdx,
                voiceStatus = bundle.sys.voiceStatus,
                availableVoices = bundle.sys.availableVoices,
                selectedVoiceName = bundle.sys.selectedVoiceName,
                availableEnglishVoices = bundle.sys.availableEnglishVoices,
                selectedEnglishVoiceName = bundle.sys.selectedEnglishVoiceName,
                activeEngineId = effectiveEngine,
                neuralSpeakerId = meta.neuralSpeakerId,
                pocketVoiceId = meta.pocketVoiceId,
                pocketEnglishVoiceId = meta.pocketEnglishVoiceId,
                lastLatency = if (usingNeural) bundle.neural.lastLatency else null,
                supertonicPackState = bundle.supertonicPack,
                pocketPackState = bundle.pocketPack,
                pocketEnglishPackState = bundle.pocketEnglishPack,
                isPocketRamEligible = isPocketRamEligible,
                pocketFallbackNotice = clipBundle.fallbackNotice,
                prewarmProgress = meta.prewarm,
                cacheSizeBytes = meta.cacheSizeBytes
            )
        }
    }

    private data class AudioClipBundle(
        val clip: Boolean,
        val mixedActive: Boolean,
        val mixedIdx: Int?,
        val fallbackNotice: PocketFallbackNotice?
    )

    private data class EngineAndPackBundle(
        val sys: SystemTtsSnapshot,
        val neural: NeuralPlaybackSnapshot,
        val supertonicPack: VoicePackUiState,
        val pocketPack: VoicePackUiState,
        val pocketEnglishPack: VoicePackUiState
    )

    private data class CoordinatorMeta(
        val requestedEngineId: String,
        val neuralSpeakerId: Int,
        val pocketVoiceId: String,
        val pocketEnglishVoiceId: String,
        val prewarm: PrewarmProgress,
        val cacheSizeBytes: Long
    )
}
