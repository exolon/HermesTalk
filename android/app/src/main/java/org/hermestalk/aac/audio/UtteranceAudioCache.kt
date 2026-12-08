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
 */
class UtteranceAudioCache(
    private val cacheDir: File,
    private val maxBytes: Long = DEFAULT_MAX_BYTES
) {
    init {
        ensureCacheDirReady()
    }

    @Synchronized
    fun has(engineId: String, speakerId: Int, text: String): Boolean {
        val file = fileFor(engineId, speakerId, text)
        return file.exists() && file.length() > WAV_HEADER_BYTES
    }

    @Synchronized
    fun get(engineId: String, speakerId: Int, text: String): CachedPcmAudio? {
        val file = fileFor(engineId, speakerId, text)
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
        speakerId: Int,
        text: String,
        pcm16: ShortArray,
        sampleRate: Int
    ) {
        if (pcm16.isEmpty() || sampleRate <= 0) return
        ensureCacheDirReady()
        val target = fileFor(engineId, speakerId, text)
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

    private fun fileFor(engineId: String, speakerId: Int, text: String): File {
        val key = buildCacheKey(engineId, speakerId, text)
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
        private const val WAV_HEADER_BYTES = 44
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val GREEK_LOCALE = Locale("el", "GR")

        fun normalizeText(text: String): String =
            text.trim()
                .replace(WHITESPACE_REGEX, " ")
                .lowercase(GREEK_LOCALE)

        /**
         * Cache key excludes speech rate and pitch since those are applied at playback time.
         */
        fun buildCacheKey(engineId: String, speakerId: Int, text: String): String {
            val canonical = "$engineId|$speakerId|${normalizeText(text)}"
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(canonical.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun floatSamplesToPcm16(samples: FloatArray): ShortArray {
            val out = ShortArray(samples.size)
            for (i in samples.indices) {
                val clamped = samples[i].coerceIn(-1.0f, 1.0f)
                out[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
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

        fun parseWavPcm16(bytes: ByteArray): CachedPcmAudio? {
            if (bytes.size <= WAV_HEADER_BYTES) return null
            val header = ByteBuffer.wrap(bytes, 0, WAV_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
                bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
            ) {
                return null
            }
            val sampleRate = header.getInt(24)
            val bitsPerSample = header.getShort(34).toInt()
            if (sampleRate <= 0 || bitsPerSample != 16) return null

            val sampleCount = (bytes.size - WAV_HEADER_BYTES) / 2
            val pcm = ShortArray(sampleCount)
            val dataBuf = ByteBuffer.wrap(bytes, WAV_HEADER_BYTES, sampleCount * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until sampleCount) {
                pcm[i] = dataBuf.short
            }
            return CachedPcmAudio(pcm16 = pcm, sampleRate = sampleRate)
        }
    }
}
