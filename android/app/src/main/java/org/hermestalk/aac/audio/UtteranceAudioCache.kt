package org.hermestalk.aac.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale

data class CachedPcmAudio(
    val pcm16: ShortArray,
    val sampleRate: Int
)

/**
 * Capped device-local LRU cache (default 75 MB) storing synthesized neural utterances as
 * standard 16-bit mono PCM WAV files under app-internal tts_cache/ (with .nomedia, never synced).
 * Keyed by SHA-256 of `$engineId|$voiceKey|$lang|${normalizeText(text, lang)}` so Supertonic speakers,
 * Pocket Greek voices, and Greek vs. English utterances (`el` / `en`) never collide.
 */
class UtteranceAudioCache(
    private val cacheDir: File,
    private val maxBytes: Long = DEFAULT_MAX_BYTES
) {
    init {
        ensureCacheDirReady()
    }

    @Synchronized
    fun has(
        engineId: String,
        voiceKey: String,
        text: String,
        language: String = SpeechLanguageRouter.LANG_GREEK
    ): Boolean {
        val file = fileFor(engineId, voiceKey, text, language)
        return file.exists() && file.length() > WAV_HEADER_BYTES
    }

    @Synchronized
    fun get(
        engineId: String,
        voiceKey: String,
        text: String,
        language: String = SpeechLanguageRouter.LANG_GREEK
    ): CachedPcmAudio? {
        val file = fileFor(engineId, voiceKey, text, language)
        if (!file.exists() || file.length() <= WAV_HEADER_BYTES) return null
        return runCatching {
            val bytes = file.readBytes()
            val parsed = parseWavPcm16(bytes) ?: return null
            file.setLastModified(System.currentTimeMillis())
            parsed
        }.getOrNull()
    }

    @Synchronized
    fun put(
        engineId: String,
        voiceKey: String,
        text: String,
        pcm16: ShortArray,
        sampleRate: Int,
        language: String = SpeechLanguageRouter.LANG_GREEK
    ) {
        if (pcm16.isEmpty() || sampleRate <= 0) return
        ensureCacheDirReady()
        val target = fileFor(engineId, voiceKey, text, language)
        val temp = File(cacheDir, "${target.name}.tmp")
        val wavBytes = encodeWavPcm16(pcm16, sampleRate)
        temp.writeBytes(wavBytes)
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        target.setLastModified(System.currentTimeMillis())
        evictIfNeeded()
    }

    @Synchronized
    fun currentSizeBytes(): Long {
        if (!cacheDir.exists()) return 0L
        return cacheDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".wav") }
            ?.sumOf { it.length() }
            ?: 0L
    }

    @Synchronized
    fun clear() {
        cacheDir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".wav") || it.name.endsWith(".tmp")) }
            ?.forEach { it.delete() }
    }

    private fun ensureCacheDirReady() {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        val nomedia = File(cacheDir, ".nomedia")
        if (!nomedia.exists()) {
            runCatching { nomedia.createNewFile() }
        }
    }

    private fun fileFor(
        engineId: String,
        voiceKey: String,
        text: String,
        language: String = SpeechLanguageRouter.LANG_GREEK
    ): File {
        val key = buildCacheKey(engineId, voiceKey, text, language)
        return File(cacheDir, "$key.wav")
    }

    private fun evictIfNeeded() {
        val wavFiles = cacheDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".wav") }
            ?.sortedBy { it.lastModified() }
            ?.toMutableList()
            ?: return

        var totalBytes = wavFiles.sumOf { it.length() }
        val iterator = wavFiles.iterator()
        while (totalBytes > maxBytes && iterator.hasNext()) {
            val oldest = iterator.next()
            val len = oldest.length()
            if (oldest.delete()) {
                totalBytes -= len
            }
        }
    }

    companion object {
        const val DEFAULT_MAX_BYTES: Long = 75L * 1024L * 1024L
        const val POCKET_CACHE_VERSION_PREFIX: String = "pocket_v6:"
        const val SUPERTONIC_CACHE_VERSION_PREFIX: String = "supertonic_v2:"
        private const val WAV_HEADER_BYTES = 44
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val GREEK_LOCALE = Locale("el", "GR")

        fun normalizeText(
            text: String,
            language: String = SpeechLanguageRouter.LANG_GREEK
        ): String {
            val locale = if (SpeechLanguageRouter.normalizeLanguage(language) == SpeechLanguageRouter.LANG_ENGLISH) {
                Locale.US
            } else {
                GREEK_LOCALE
            }
            return text.trim()
                .replace(WHITESPACE_REGEX, " ")
                .lowercase(locale)
        }

        /**
         * Cache key excludes speech rate and pitch since those are applied at playback time.
         * Version prefixes (`pocket_v6:`, `supertonic_v2:`) ensure stale pre-fix or flat/ALL-CAPS
         * cached clips on existing devices are bypassed and regenerated cleanly.
         */
        fun buildCacheKey(
            engineId: String,
            voiceKey: String,
            text: String,
            language: String = SpeechLanguageRouter.LANG_GREEK
        ): String {
            val lang = SpeechLanguageRouter.normalizeLanguage(language)
            val versionedEngine = when {
                SpeechEngineId.isPocket(engineId) -> "$POCKET_CACHE_VERSION_PREFIX$engineId"
                engineId == SpeechEngineId.SUPERTONIC -> "$SUPERTONIC_CACHE_VERSION_PREFIX$engineId"
                else -> engineId
            }
            val canonical = "$versionedEngine|${voiceKey.trim().lowercase(Locale.ROOT)}|$lang|${normalizeText(text, lang)}"
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(canonical.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun floatSamplesToPcm16(samples: FloatArray): ShortArray {
            val out = ShortArray(samples.size)
            for (i in samples.indices) {
                val raw = samples[i]
                val clamped = if (raw.isFinite()) raw.coerceIn(-1.0f, 1.0f) else 0.0f
                out[i] = (clamped * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            return out
        }

        fun pcm16ToFloatSamples(pcm16: ShortArray): FloatArray {
            val out = FloatArray(pcm16.size)
            for (i in pcm16.indices) {
                out[i] = pcm16[i].toFloat() / 32768.0f
            }
            return out
        }

        fun encodeWavPcm16(pcm16: ShortArray, sampleRate: Int): ByteArray {
            val dataBytes = pcm16.size * 2
            val totalSize = WAV_HEADER_BYTES + dataBytes
            val buffer = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

            buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
            buffer.putInt(36 + dataBytes)
            buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
            buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
            buffer.putInt(16) // PCM chunk size
            buffer.putShort(1) // AudioFormat = PCM
            buffer.putShort(1) // NumChannels = mono
            buffer.putInt(sampleRate)
            buffer.putInt(sampleRate * 2) // ByteRate
            buffer.putShort(2) // BlockAlign
            buffer.putShort(16) // BitsPerSample
            buffer.put("data".toByteArray(Charsets.US_ASCII))
            buffer.putInt(dataBytes)
            for (sample in pcm16) {
                buffer.putShort(sample)
            }
            return buffer.array()
        }

        /**
         * Parses a 16-bit PCM WAV (mono or multi-channel, scanning RIFF chunks cleanly).
         * Multi-channel PCM is downmixed to mono so reference WAVs always yield 1-channel audio.
         */
        fun parseWavPcm16(bytes: ByteArray): CachedPcmAudio? {
            if (bytes.size <= WAV_HEADER_BYTES) return null
            if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
                bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
            ) {
                return null
            }
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var offset = 12
            var audioFormat = 0
            var sampleRate = 0
            var numChannels = 1
            var bitsPerSample = 0
            var dataOffset = -1
            var dataSize = 0

            while (offset + 8 <= bytes.size) {
                val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
                val chunkSize = buf.getInt(offset + 4)
                val payloadStart = offset + 8
                if (chunkSize < 0 || payloadStart + chunkSize > bytes.size) break
                when (chunkId) {
                    "fmt " -> if (chunkSize >= 16) {
                        audioFormat = buf.getShort(payloadStart).toInt() and 0xFFFF
                        numChannels = buf.getShort(payloadStart + 2).toInt().coerceAtLeast(1)
                        sampleRate = buf.getInt(payloadStart + 4)
                        bitsPerSample = buf.getShort(payloadStart + 14).toInt()
                    }
                    "data" -> {
                        dataOffset = payloadStart
                        dataSize = chunkSize
                        break
                    }
                }
                offset = payloadStart + chunkSize + (chunkSize and 1)
            }

            if (audioFormat != 1 || sampleRate <= 0 || bitsPerSample != 16 || dataOffset < 0 || dataSize < 2) return null

            val totalShorts = dataSize / 2
            val frameCount = totalShorts / numChannels
            if (frameCount <= 0) return null
            val pcm = ShortArray(frameCount)
            val dataBuf = ByteBuffer.wrap(bytes, dataOffset, frameCount * numChannels * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
            if (numChannels == 1) {
                for (i in 0 until frameCount) {
                    pcm[i] = dataBuf.short
                }
            } else {
                for (i in 0 until frameCount) {
                    var sum = 0
                    for (c in 0 until numChannels) {
                        sum += dataBuf.short.toInt()
                    }
                    pcm[i] = (sum / numChannels).toShort()
                }
            }
            return CachedPcmAudio(pcm16 = pcm, sampleRate = sampleRate)
        }
    }
}
