package org.hermestalk.aac.audio

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt

data class DecodedReferenceAudio(
    val samples: FloatArray,
    val sampleRate: Int,
    val originalChannels: Int,
    val audioFormat: Int
)

/**
 * Pure JVM RIFF/WAVE parser and Pocket TTS reference audio conditioner.
 *
 * Properly walks RIFF chunks (skipping `LIST`, `INFO`, `JUNK`, `fact`, etc. with word padding),
 * supports both PCM 16-bit (`audioFormat = 1`) and IEEE Float32 (`audioFormat = 3`), downmixes
 * stereo/multi-channel audio to mono by averaging channels, and prepares clean 24 kHz mono
 * `[-1.0f, 1.0f]` reference clips (DC offset removal, silence trim, 8 s cap + fade, RMS norm).
 */
object ReferenceAudioWavLoader {

    const val FORMAT_PCM: Int = 1
    const val FORMAT_IEEE_FLOAT: Int = 3
    private const val FORMAT_EXTENSIBLE: Int = 0xFFFE

    const val POCKET_TARGET_SAMPLE_RATE: Int = 24_000
    const val DEFAULT_MAX_REF_DURATION_SEC: Float = 8.0f
    const val TRAILING_SILENCE_PAD_MS: Int = 220
    private const val TRAILING_PAD_NOISE_AMPLITUDE: Float = 0.00005f
    private const val TARGET_RMS: Float = 0.11f
    private const val MAX_PEAK: Float = 0.88f
    private const val SILENCE_PEAK_RATIO: Float = 0.04f
    private const val TRIM_LEAD_GUARD_MS: Int = 30
    private const val TRIM_TAIL_GUARD_MS: Int = 80
    private const val CAP_FADE_OUT_MS: Int = 30

    fun loadAndPrepareReferenceVoice(
        wavFile: File,
        targetSampleRate: Int = POCKET_TARGET_SAMPLE_RATE,
        maxDurationSeconds: Float = DEFAULT_MAX_REF_DURATION_SEC
    ): Pair<FloatArray, Int>? {
        if (!wavFile.isFile || wavFile.length() <= 44L) return null
        val decoded = parseWavToMonoFloat(wavFile.readBytes()) ?: return null
        return preparePocketReferenceAudio(
            raw = decoded,
            targetSampleRate = targetSampleRate,
            maxDurationSeconds = maxDurationSeconds
        )
    }

    /**
     * Parses a RIFF/WAVE byte array into mono float samples in `[-1.0f, 1.0f]` along with the
     * true sample rate from the `fmt ` chunk. Supports PCM16 (`1`), IEEE Float32 (`3`), and
     * `WAVE_FORMAT_EXTENSIBLE` (`0xFFFE`) wrapping either PCM16 or IEEE Float32.
     */
    fun parseWavToMonoFloat(bytes: ByteArray): DecodedReferenceAudio? {
        if (bytes.size < 44) return null
        if (!matchesAscii(bytes, 0, "RIFF") || !matchesAscii(bytes, 8, "WAVE")) {
            return null
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var audioFormat = 0
        var numChannels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0

        while (offset + 8 <= bytes.size) {
            val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
            val rawChunkSize = buf.getInt(offset + 4).toLong() and 0xFFFF_FFFFL
            val payloadStart = offset + 8
            if (payloadStart > bytes.size) break
            val available = (bytes.size - payloadStart).toLong()
            val boundedSize = min(rawChunkSize, available).toInt()
            if (boundedSize < 0) break

            when (chunkId) {
                "fmt " -> if (boundedSize >= 16) {
                    val rawFormat = buf.getShort(payloadStart).toInt() and 0xFFFF
                    numChannels = buf.getShort(payloadStart + 2).toInt() and 0xFFFF
                    sampleRate = buf.getInt(payloadStart + 4)
                    bitsPerSample = buf.getShort(payloadStart + 14).toInt() and 0xFFFF
                    audioFormat = if (rawFormat == FORMAT_EXTENSIBLE && boundedSize >= 26) {
                        buf.getShort(payloadStart + 24).toInt() and 0xFFFF
                    } else {
                        rawFormat
                    }
                }

                "data" -> {
                    dataOffset = payloadStart
                    dataSize = boundedSize
                    if (sampleRate > 0 && audioFormat > 0) break
                }
            }

            // RIFF chunks are padded to even byte boundaries
            val step = rawChunkSize + (rawChunkSize and 1L)
            if (step <= 0L || payloadStart.toLong() + step > bytes.size.toLong()) break
            offset = (payloadStart.toLong() + step).toInt()
        }

        if (sampleRate <= 0 || numChannels <= 0 || dataOffset < 0 || dataSize <= 0) return null

        val bytesPerSample = when {
            audioFormat == FORMAT_PCM && bitsPerSample == 16 -> 2
            audioFormat == FORMAT_IEEE_FLOAT && bitsPerSample == 32 -> 4
            else -> return null
        }
        val frameBytes = bytesPerSample * numChannels
        val frameCount = dataSize / frameBytes
        if (frameCount <= 0) return null

        val samples = FloatArray(frameCount)
        val dataBuf = ByteBuffer.wrap(bytes, dataOffset, frameCount * frameBytes)
            .order(ByteOrder.LITTLE_ENDIAN)

        if (audioFormat == FORMAT_PCM) {
            if (numChannels == 1) {
                for (i in 0 until frameCount) {
                    samples[i] = (dataBuf.short.toFloat() / 32768.0f).coerceIn(-1.0f, 1.0f)
                }
            } else {
                val invChannels = 1.0f / numChannels.toFloat()
                for (i in 0 until frameCount) {
                    var sum = 0.0f
                    for (c in 0 until numChannels) {
                        sum += dataBuf.short.toFloat() / 32768.0f
                    }
                    samples[i] = (sum * invChannels).coerceIn(-1.0f, 1.0f)
                }
            }
        } else {
            if (numChannels == 1) {
                for (i in 0 until frameCount) {
                    val v = dataBuf.float
                    samples[i] = if (v.isFinite()) v.coerceIn(-1.0f, 1.0f) else 0.0f
                }
            } else {
                val invChannels = 1.0f / numChannels.toFloat()
                for (i in 0 until frameCount) {
                    var sum = 0.0f
                    for (c in 0 until numChannels) {
                        val v = dataBuf.float
                        if (v.isFinite()) sum += v
                    }
                    samples[i] = (sum * invChannels).coerceIn(-1.0f, 1.0f)
                }
            }
        }

        return DecodedReferenceAudio(
            samples = samples,
            sampleRate = sampleRate,
            originalChannels = numChannels,
            audioFormat = audioFormat
        )
    }

    /**
     * Conditions a decoded reference clip for Pocket TTS voice cloning:
     * 1. Removes DC offset.
     * 2. Trims leading/trailing dead silence (keeping 30 ms lead and 80 ms tail guards).
     * 3. Linearly resamples cleanly to [targetSampleRate] (24,000 Hz native Pocket rate).
     * 4. Caps active speech duration so active speech + 220 ms trailing silence stays within [maxDurationSeconds],
     *    applying a smooth 30 ms fade-out to prevent abrupt mid-word clicks.
     * 5. RMS-normalizes active speech to -19 dBFS (peak-clamped at 0.88) so quiet donor clips stay clear & natural.
     * 6. Appends [TRAILING_SILENCE_PAD_MS] (220 ms) of low-level trailing silence so the causal Pocket codec
     *    always sees a clean pause between the reference speaker prompt and `t = 0` of synthesis.
     */
    fun preparePocketReferenceAudio(
        raw: DecodedReferenceAudio,
        targetSampleRate: Int = POCKET_TARGET_SAMPLE_RATE,
        maxDurationSeconds: Float = DEFAULT_MAX_REF_DURATION_SEC
    ): Pair<FloatArray, Int> {
        if (raw.samples.isEmpty() || raw.sampleRate <= 0) {
            return raw.samples to targetSampleRate
        }

        // 1. Remove DC offset
        var sum = 0.0
        for (s in raw.samples) sum += s.toDouble()
        val mean = (sum / raw.samples.size.toDouble()).toFloat()
        var working = FloatArray(raw.samples.size) { i -> raw.samples[i] - mean }

        // 2. Trim leading & trailing silence relative to peak
        var peak = 0.0f
        for (s in working) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        if (peak > 1e-5f) {
            val threshold = peak * SILENCE_PEAK_RATIO
            var firstActive = -1
            for (i in working.indices) {
                if (abs(working[i]) >= threshold) {
                    firstActive = i
                    break
                }
            }
            if (firstActive >= 0) {
                var lastActive = firstActive
                for (i in working.lastIndex downTo firstActive) {
                    if (abs(working[i]) >= threshold) {
                        lastActive = i
                        break
                    }
                }
                val leadGuard = ((raw.sampleRate.toLong() * TRIM_LEAD_GUARD_MS) / 1000L).toInt()
                val tailGuard = ((raw.sampleRate.toLong() * TRIM_TAIL_GUARD_MS) / 1000L).toInt()
                val start = (firstActive - leadGuard).coerceAtLeast(0)
                val endExclusive = (lastActive + tailGuard + 1).coerceAtMost(working.size)
                if (start > 0 || endExclusive < working.size) {
                    working = working.copyOfRange(start, endExclusive)
                }
            }
        }

        // 3. Resample cleanly to targetSampleRate (24,000 Hz)
        val effectiveRate = if (targetSampleRate > 0) targetSampleRate else raw.sampleRate
        if (raw.sampleRate != effectiveRate) {
            working = resampleLinearFloat(working, raw.sampleRate, effectiveRate)
        }

        // 4. Cap active speech duration cleanly with a short fade-out, reserving room for the 220 ms trailing pad
        val trailingPadSamples = ((effectiveRate.toLong() * TRAILING_SILENCE_PAD_MS) / 1000L).toInt().coerceAtLeast(0)
        val maxTotalSamples = (effectiveRate * maxDurationSeconds).toInt().coerceAtLeast(1)
        val maxActiveSamples = (maxTotalSamples - trailingPadSamples).coerceAtLeast(1)
        if (working.size > maxActiveSamples) {
            working = working.copyOfRange(0, maxActiveSamples)
            val fadeSamples = ((effectiveRate.toLong() * CAP_FADE_OUT_MS) / 1000L).toInt()
                .coerceIn(1, working.size)
            val fadeStart = working.size - fadeSamples
            for (i in 0 until fadeSamples) {
                val factor = 1.0f - (i.toFloat() / fadeSamples.toFloat())
                working[fadeStart + i] *= factor
            }
        }

        // 5. RMS normalize active speech with peak guard
        var sumSq = 0.0
        var workingPeak = 0.0f
        for (s in working) {
            sumSq += s.toDouble() * s.toDouble()
            val a = abs(s)
            if (a > workingPeak) workingPeak = a
        }
        val rms = sqrt(sumSq / working.size.toDouble()).toFloat()
        if (rms > 1e-5f && workingPeak > 1e-5f) {
            val gain = min(TARGET_RMS / rms, MAX_PEAK / workingPeak)
            for (i in working.indices) {
                working[i] = (working[i] * gain).coerceIn(-1.0f, 1.0f)
            }
        }

        // 6. Append 220 ms trailing low-level silence so Pocket TTS always sees a clean speaker boundary
        val padded = FloatArray(working.size + trailingPadSamples)
        working.copyInto(padded, destinationOffset = 0)
        for (i in 0 until trailingPadSamples) {
            padded[working.size + i] = if ((i and 1) == 0) TRAILING_PAD_NOISE_AMPLITUDE else -TRAILING_PAD_NOISE_AMPLITUDE
        }

        return padded to effectiveRate
    }

    internal fun resampleLinearFloat(samples: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (samples.isEmpty() || fromRate <= 0 || toRate <= 0 || fromRate == toRate) return samples
        val outLen = ((samples.size.toLong() * toRate) / fromRate).toInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val lastIdx = samples.lastIndex
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = floor(srcPos).toInt().coerceIn(0, lastIdx)
            val idx1 = (idx0 + 1).coerceAtMost(lastIdx)
            val frac = (srcPos - idx0).toFloat()
            out[i] = (samples[idx0] * (1.0f - frac) + samples[idx1] * frac).coerceIn(-1.0f, 1.0f)
        }
        return out
    }

    private fun matchesAscii(bytes: ByteArray, offset: Int, expected: String): Boolean {
        if (offset + expected.length > bytes.size) return false
        for (i in expected.indices) {
            if (bytes[offset + i] != expected[i].code.toByte()) return false
        }
        return true
    }
}
