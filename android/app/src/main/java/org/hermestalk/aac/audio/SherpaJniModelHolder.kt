package org.hermestalk.aac.audio

import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import kotlinx.coroutines.CancellationException
import org.hermestalk.aac.BuildConfig
import java.io.File

/**
 * Serialized JNI model & reference-voice holder for [SherpaNeuralSpeechEngine].
 * All methods MUST be invoked exclusively from the engine's single-threaded JNI dispatcher so
 * at most one native [OfflineTts] instance is resident in memory at a time.
 */
internal class SherpaJniModelHolder(
    private val packDirProvider: (packId: String) -> File,
    private val audioCache: UtteranceAudioCache,
    private val onCacheMutated: () -> Unit
) {
    @Volatile
    private var offlineTts: OfflineTts? = null

    @Volatile
    private var loadedPackId: String? = null

    private var cachedReferenceKey: String? = null
    private var cachedReferenceSamples: FloatArray? = null
    private var cachedReferenceSampleRate: Int = 0

    fun isPackLoaded(packId: String): Boolean = loadedPackId == packId && offlineTts != null

    fun ensureModelLoaded(packId: String): OfflineTts? {
        if (loadedPackId == packId && offlineTts != null) {
            return offlineTts
        }
        releaseLoadedModel()

        val packDir = packDirProvider(packId)
        if (!VoicePackManager.isPackComplete(packDir, packId)) return null

        val modelConfig = SherpaModelConfigFactory.buildModelConfig(packId, packDir) ?: return null
        val instance = OfflineTts(assetManager = null, config = OfflineTtsConfig(model = modelConfig))
        offlineTts = instance
        loadedPackId = packId
        return instance
    }

    fun synthesize(
        packId: String,
        voiceKey: String,
        text: String,
        language: String,
        isSuperseded: () -> Boolean
    ): CachedPcmAudio? {
        return try {
            if (isSuperseded()) return null
            val normalizedPrompt = PocketTextNormalizer.normalizeForPack(text, packId, language)
            if (normalizedPrompt.isEmpty()) return null
            if (BuildConfig.DEBUG) {
                Log.d("HermesTtsF93", "pack=$packId lang=$language prompt=\"$normalizedPrompt\"")
            }

            val tts = ensureModelLoaded(packId) ?: return null
            if (isSuperseded()) return null

            val genConfig = SherpaModelConfigFactory.buildGenerationConfig(
                packId = packId,
                voiceKey = voiceKey,
                language = language,
                tts = tts,
                loadReferenceVoice = ::loadReferenceVoice
            ) ?: return null

            val generated = tts.generateWithConfig(text = normalizedPrompt, config = genConfig)
            if (generated.samples.isEmpty() || generated.sampleRate <= 0) {
                return null
            }
            val cleanFloats = if (SpeechEngineId.isPocket(packId)) {
                PcmSilenceTrimmer.sanitizePocketFloatSamples(
                    samples = generated.samples,
                    sampleRate = generated.sampleRate,
                    promptText = normalizedPrompt
                )
            } else {
                generated.samples
            }
            val rawPcm16 = UtteranceAudioCache.floatSamplesToPcm16(cleanFloats)
            val pcm16 = if (SpeechEngineId.isPocket(packId)) {
                val faded = PcmSilenceTrimmer.applyEdgeFade(rawPcm16, generated.sampleRate)
                PcmSilenceTrimmer.wrapWithComfortDither(faded, generated.sampleRate)
            } else {
                PcmSilenceTrimmer.trimSilence(rawPcm16, generated.sampleRate)
            }
            audioCache.put(packId, voiceKey, text, pcm16, generated.sampleRate, language)
            onCacheMutated()
            CachedPcmAudio(pcm16 = pcm16, sampleRate = generated.sampleRate)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            // Safely catch OutOfMemoryError, UnsatisfiedLinkError, and runtime synthesis failures (F82)
            releaseLoadedModel()
            null
        }
    }

    fun releaseIfMatches(targetPackId: String?) {
        if (targetPackId == null || loadedPackId == targetPackId) {
            releaseLoadedModel()
        }
    }

    fun releaseLoadedModel() {
        offlineTts?.let { tts ->
            runCatching { tts.release() }
        }
        offlineTts = null
        loadedPackId = null
        cachedReferenceKey = null
        cachedReferenceSamples = null
        cachedReferenceSampleRate = 0
    }

    private fun loadReferenceVoice(packId: String, voiceId: String): Pair<FloatArray, Int>? {
        val cacheKey = "$packId:$voiceId"
        val cached = cachedReferenceSamples
        if (cachedReferenceKey == cacheKey && cached != null && cachedReferenceSampleRate > 0) {
            return cached to cachedReferenceSampleRate
        }
        val wavFile = File(packDirProvider(packId), "voices/$voiceId.wav")
        val prepared = ReferenceAudioWavLoader.loadAndPrepareReferenceVoice(wavFile) ?: return null
        cachedReferenceKey = cacheKey
        cachedReferenceSamples = prepared.first
        cachedReferenceSampleRate = prepared.second
        return prepared
    }
}
