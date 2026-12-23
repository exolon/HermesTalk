package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.hermestalk.aac.R
import org.hermestalk.aac.board.ExpressiveSoundEffect
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure JVM offline PCM-16 synthesizer generating friendly, expressive AAC sound effects (F11)
 * with zero network calls and zero large raw audio blobs.
 */
object ExpressiveSoundSynthesizer {

    const val SAMPLE_RATE = 24_000

    fun synthesize(effect: ExpressiveSoundEffect): ShortArray = when (effect) {
        ExpressiveSoundEffect.LAUGH -> synthesizeLaugh()
        ExpressiveSoundEffect.CHEER -> synthesizeCheer()
        ExpressiveSoundEffect.SIGH_OOPS -> synthesizeSighOops()
        ExpressiveSoundEffect.DRUMROLL -> synthesizeDrumroll()
        ExpressiveSoundEffect.ATTENTION_CHIME -> synthesizeChimeFallback()
    }

    /** Cheerful 4-syllable bouncy giggle cadence ("ha-ha-ha-ha!"). */
    private fun synthesizeLaugh(): ShortArray {
        val durationSec = 0.72
        val total = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(total)
        val bursts = listOf(
            Triple(0.00, 0.13, 440.0),
            Triple(0.16, 0.13, 495.0),
            Triple(0.32, 0.13, 540.0),
            Triple(0.48, 0.18, 470.0)
        )
        for ((startSec, lenSec, baseHz) in bursts) {
            val startIdx = (startSec * SAMPLE_RATE).toInt()
            val lenSamples = (lenSec * SAMPLE_RATE).toInt()
            for (i in 0 until lenSamples) {
                val idx = startIdx + i
                if (idx >= total) break
                val t = i.toDouble() / SAMPLE_RATE
                val progress = i.toDouble() / lenSamples.toDouble()
                val env = sin(PI * progress) * exp(-2.2 * progress)
                val freq = baseHz + 90.0 * sin(PI * progress)
                val sample = (0.65 * sin(2.0 * PI * freq * t) + 0.30 * sin(2.0 * PI * freq * 2.0 * t)) * env
                out[idx] = (out[idx] + (sample * 17_000.0).toInt()).coerceIn(-32_767, 32_767).toShort()
            }
        }
        return out
    }

    /** Warm celebratory major-triad fanfare arpeggio (C5-E5-G5-C6) with soft sparkle. */
    private fun synthesizeCheer(): ShortArray {
        val durationSec = 0.95
        val total = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(total)
        val notes = listOf(
            Triple(0.00, 0.28, 523.25), // C5
            Triple(0.11, 0.30, 659.25), // E5
            Triple(0.22, 0.32, 783.99), // G5
            Triple(0.34, 0.56, 1046.50) // C6
        )
        for ((startSec, lenSec, freq) in notes) {
            val startIdx = (startSec * SAMPLE_RATE).toInt()
            val lenSamples = (lenSec * SAMPLE_RATE).toInt()
            for (i in 0 until lenSamples) {
                val idx = startIdx + i
                if (idx >= total) break
                val t = i.toDouble() / SAMPLE_RATE
                val attack = (i.toDouble() / (0.012 * SAMPLE_RATE)).coerceAtMost(1.0)
                val decay = exp(-4.0 * t)
                val env = attack * decay
                val wave = 0.72 * sin(2.0 * PI * freq * t) + 0.28 * sin(2.0 * PI * freq * 2.0 * t)
                out[idx] = (out[idx] + (wave * env * 13_500.0).toInt()).coerceIn(-32_767, 32_767).toShort()
            }
        }
        return out
    }

    /** Playful descending two-tone "uh-oh / oops" slide. */
    private fun synthesizeSighOops(): ShortArray {
        val durationSec = 0.68
        val total = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(total)
        var phase = 0.0
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val (freq, env) = if (t < 0.28) {
                val p = t / 0.28
                val f = 460.0 - 110.0 * p
                val e = sin(PI * p) * 0.85
                f to e
            } else if (t < 0.34) {
                320.0 to 0.0
            } else {
                val p = ((t - 0.34) / 0.34).coerceIn(0.0, 1.0)
                val f = 310.0 - 135.0 * p
                val e = sin(PI * p) * exp(-1.2 * p) * 0.90
                f to e
            }
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val wave = 0.80 * sin(phase) + 0.20 * sin(phase * 2.0)
            out[i] = (wave * env * 16_000.0).toInt().coerceIn(-32_767, 32_767).toShort()
        }
        return out
    }

    /** Crisp accelerating snare drumroll ending in a bright accent hit. */
    private fun synthesizeDrumroll(): ShortArray {
        val durationSec = 1.05
        val total = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(total)
        var rng = 0x5A17_9C31L
        val tapStarts = listOf(0.00, 0.11, 0.21, 0.30, 0.38, 0.45, 0.51, 0.56, 0.61, 0.65, 0.69, 0.73, 0.77)
        tapStarts.forEachIndexed { tapIdx, startSec ->
            val gain = 0.40 + 0.55 * (tapIdx.toDouble() / tapStarts.size.toDouble())
            val startSample = (startSec * SAMPLE_RATE).toInt()
            val hitSamples = (0.045 * SAMPLE_RATE).toInt()
            for (i in 0 until hitSamples) {
                val idx = startSample + i
                if (idx >= total) break
                rng = (rng * 1103515245L + 12345L) and 0x7FFF_FFFFL
                val noise = (rng.toDouble() / 0x3FFF_FFFF.toDouble()) - 1.0
                val t = i.toDouble() / SAMPLE_RATE
                val body = sin(2.0 * PI * 185.0 * t)
                val env = exp(-55.0 * t) * gain
                val sample = (0.65 * noise + 0.35 * body) * env
                out[idx] = (out[idx] + (sample * 15_000.0).toInt()).coerceIn(-32_767, 32_767).toShort()
            }
        }
        // Final bright ta-da rim/cymbal hit at 0.83 s
        val crashStart = (0.83 * SAMPLE_RATE).toInt()
        val crashLen = total - crashStart
        for (i in 0 until crashLen) {
            val idx = crashStart + i
            rng = (rng * 1103515245L + 12345L) and 0x7FFF_FFFFL
            val noise = (rng.toDouble() / 0x3FFF_FFFF.toDouble()) - 1.0
            val t = i.toDouble() / SAMPLE_RATE
            val chime = sin(2.0 * PI * 880.0 * t) + 0.5 * sin(2.0 * PI * 1320.0 * t)
            val env = exp(-9.0 * t)
            val sample = (0.45 * noise + 0.55 * chime) * env
            out[idx] = (out[idx] + (sample * 15_000.0).toInt()).coerceIn(-32_767, 32_767).toShort()
        }
        return out
    }

    /** Warm dual-harmonic bell chime fallback for Attention Chime. */
    private fun synthesizeChimeFallback(): ShortArray {
        val durationSec = 0.65
        val total = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(total)
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = (i.toDouble() / (0.008 * SAMPLE_RATE)).coerceAtMost(1.0) * exp(-5.5 * t)
            val wave = 0.65 * sin(2.0 * PI * 880.0 * t) + 0.35 * sin(2.0 * PI * 1318.5 * t)
            out[i] = (wave * env * 16_000.0).toInt().coerceIn(-32_767, 32_767).toShort()
        }
        return out
    }
}

/**
 * Pure JVM RIFF PCM-16 mono/stereo WAV decoder used to load bundled CC0/Public Domain
 * expressive sound effects (`res/raw/sfx_*.wav`) directly into [AudioTrack] without codec overhead.
 */
internal object WavPcm16Parser {

    fun parse(bytes: ByteArray): Pair<ShortArray, Int>? {
        if (bytes.size < 44) return null
        if (readAscii(bytes, 0, 4) != "RIFF" || readAscii(bytes, 8, 4) != "WAVE") return null

        var sampleRate = 0
        var channels = 1
        var bitsPerSample = 16
        var audioFormat = 1
        var dataOffset = -1
        var dataLength = 0

        var cursor = 12
        while (cursor + 8 <= bytes.size) {
            val chunkId = readAscii(bytes, cursor, 4)
            val chunkSize = readIntLE(bytes, cursor + 4)
            if (chunkSize < 0) return null
            val payloadStart = cursor + 8
            val available = (bytes.size - payloadStart).coerceAtLeast(0)
            val safeSize = minOf(chunkSize, available)

            when (chunkId) {
                "fmt " -> {
                    if (safeSize >= 16) {
                        audioFormat = readShortLE(bytes, payloadStart)
                        channels = readShortLE(bytes, payloadStart + 2)
                        sampleRate = readIntLE(bytes, payloadStart + 4)
                        bitsPerSample = readShortLE(bytes, payloadStart + 14)
                    }
                }
                "data" -> {
                    dataOffset = payloadStart
                    dataLength = safeSize
                    break
                }
            }
            val paddedSize = chunkSize + (chunkSize and 1)
            cursor = payloadStart + paddedSize
        }

        if (audioFormat != 1 || bitsPerSample != 16 || sampleRate <= 0 || channels <= 0) return null
        if (dataOffset < 0 || dataLength < 2 * channels) return null

        val frameBytes = 2 * channels
        val frameCount = dataLength / frameBytes
        val mono = ShortArray(frameCount)
        for (i in 0 until frameCount) {
            val base = dataOffset + i * frameBytes
            if (channels == 1) {
                mono[i] = readSignedShortLE(bytes, base)
            } else {
                var sum = 0
                for (ch in 0 until channels) {
                    sum += readSignedShortLE(bytes, base + ch * 2).toInt()
                }
                mono[i] = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return mono to sampleRate
    }

    private fun readAscii(bytes: ByteArray, offset: Int, len: Int): String =
        String(bytes, offset, len, Charsets.US_ASCII)

    private fun readShortLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readSignedShortLE(bytes: ByteArray, offset: Int): Short =
        readShortLE(bytes, offset).toShort()

    private fun readIntLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}

/**
 * Lightweight offline player for [ExpressiveSoundEffect] cues (F11 / T103).
 * Loads verified CC0 / Public Domain bundled WAV recordings (`res/raw/sfx_laugh.wav`,
 * `sfx_cheer.wav`, `sfx_sigh_oops.wav`) and preserves synthesized Drumroll & Attention Chime.
 */
class ExpressiveSoundPlayer(
    private val scope: CoroutineScope,
    private val appContext: Context? = null
) {
    private var activeJob: Job? = null
    private val cachedClips = mutableMapOf<ExpressiveSoundEffect, Pair<ShortArray, Int>>()

    fun play(effect: ExpressiveSoundEffect, preferredDevice: AudioDeviceInfo? = null) {
        activeJob?.cancel()
        activeJob = scope.launch(Dispatchers.IO) {
            val (pcm, sampleRate) = synchronized(cachedClips) {
                cachedClips.getOrPut(effect) {
                    loadBundledRawClip(effect)
                        ?: (ExpressiveSoundSynthesizer.synthesize(effect) to ExpressiveSoundSynthesizer.SAMPLE_RATE)
                }
            }
            playPcmBlocking(pcm, sampleRate, preferredDevice)
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
    }

    private fun loadBundledRawClip(effect: ExpressiveSoundEffect): Pair<ShortArray, Int>? {
        val ctx = appContext ?: return null
        val resId = rawResIdFor(effect) ?: return null
        return runCatching {
            ctx.resources.openRawResource(resId).use { input ->
                WavPcm16Parser.parse(input.readBytes())
            }
        }.getOrNull()
    }

    companion object {
        internal fun rawResIdFor(effect: ExpressiveSoundEffect): Int? = when (effect) {
            ExpressiveSoundEffect.LAUGH -> R.raw.sfx_laugh
            ExpressiveSoundEffect.CHEER -> R.raw.sfx_cheer
            ExpressiveSoundEffect.SIGH_OOPS -> R.raw.sfx_sigh_oops
            ExpressiveSoundEffect.DRUMROLL -> null
            ExpressiveSoundEffect.ATTENTION_CHIME -> null
        }
    }

    private fun playPcmBlocking(pcm: ShortArray, sampleRate: Int, preferredDevice: AudioDeviceInfo?) {
        if (pcm.isEmpty()) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
                .build()
        }.getOrNull() ?: return

        try {
            if (preferredDevice != null) {
                runCatching { track.preferredDevice = preferredDevice }
            }
            track.write(pcm, 0, pcm.size)
            track.play()
            val durationMs = ((pcm.size.toLong() * 1000L) / sampleRate.toLong()).coerceAtLeast(100L)
            Thread.sleep(durationMs + 40L)
        } catch (_: InterruptedException) {
            // Cancelled cleanly
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
