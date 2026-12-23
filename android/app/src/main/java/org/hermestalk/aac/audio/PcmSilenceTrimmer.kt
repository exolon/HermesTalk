package org.hermestalk.aac.audio

import kotlin.math.abs

/**
 * Pure JVM PCM-16 silence trimmer & breath-pause joiner for neural TTS buffers (T92).
 *
 * Trims dead-air padding produced by ONNX neural decoders using a conservative amplitude floor
 * while preserving a short lead-in (`15 ms`) and tail (`20 ms`) so initial/final soft consonants
 * (`/s/`, `/f/`, `/θ/`, `/h/`, `/p/`, `/t/`) are never clipped.
 */
object PcmSilenceTrimmer {

    /** Conservative ~-43 dBFS floor (`220 / 32768`) that removes digital silence without clipping consonants. */
    const val DEFAULT_AMPLITUDE_FLOOR: Int = 220

    const val DEFAULT_KEEP_LEAD_MS: Int = 15
    const val DEFAULT_KEEP_TAIL_MS: Int = 20

    /** Natural inter-word breath pause (~45 ms) inserted between adjacent trimmed runs. */
    const val DEFAULT_BREATH_PAUSE_MS: Int = 45

    /**
     * Tighter bilingual Pocket TTS splice constants (`T112`, Variant C host-verified):
     * keeps terminal `.` to prevent runaway EOS hallucinations while tightening total
     * inter-chunk dead air from 145 ms to 61 ms (15 ms keepTail + 8 ms dither + 15 ms pause
     * + 8 ms dither + 15 ms keepLead) with safe 8 ms edge fades.
     */
    const val POCKET_BILINGUAL_KEEP_LEAD_MS: Int = 15
    const val POCKET_BILINGUAL_KEEP_TAIL_MS: Int = 15
    const val POCKET_BILINGUAL_DITHER_MS: Int = 8
    const val BILINGUAL_HANDOFF_PAUSE_MS: Int = 15

    /** Leading comfort-dither pre-roll (280 ms) so speaker amps / Bluetooth sinks wake before t=0 speech. */
    const val POCKET_PRE_ROLL_MS: Int = 280

    /** Trailing comfort-dither pad (80 ms) so final consonants are not clipped when AudioTrack stops. */
    const val POCKET_TAIL_ROLL_MS: Int = 80

    /** Inaudible -72.25 dBFS comfort dither (`±8 / 32768 ≈ ±0.000244f`), defeating hardware zero-gating. */
    const val COMFORT_DITHER_PCM16_AMPLITUDE: Short = 8

    /** Short edge fade-in / fade-out (8 ms) preventing non-zero sample-0 clicks at stitch boundaries. */
    const val DEFAULT_EDGE_FADE_MS: Int = 8

    private const val DC_OFFSET_REMOVAL_THRESHOLD: Float = 0.002f
    private const val RUNAWAY_CAP_FADE_MS: Int = 30

    /**
     * Sanitizes raw neural float samples before PCM-16 conversion:
     * 1. Replaces non-finite values (`NaN`/`Inf`) with `0.0f` and clamps to `[-1.0f, 1.0f]`.
     * 2. Removes significant DC offset (`|mean| > 0.002f`).
     * 3. Caps runaway Pocket EOS hallucinations to a plausible duration for [promptText] with a smooth 30 ms fade-out.
     */
    fun sanitizePocketFloatSamples(
        samples: FloatArray,
        sampleRate: Int,
        promptText: String
    ): FloatArray {
        if (samples.isEmpty() || sampleRate <= 0) return samples
        val wordCount = promptText.trim().split(Regex("\\s+")).count { it.isNotEmpty() }.coerceAtLeast(1)
        val maxDurationSec = maxOf(4.5f, wordCount * 1.25f + 3.0f)
        val maxSamples = (sampleRate * maxDurationSec).toInt().coerceAtLeast(1)
        val cappedLen = minOf(samples.size, maxSamples)
        val wasCapped = cappedLen < samples.size

        val out = FloatArray(cappedLen)
        var sum = 0.0
        for (i in 0 until cappedLen) {
            val raw = samples[i]
            val clean = if (raw.isFinite()) raw.coerceIn(-1.0f, 1.0f) else 0.0f
            out[i] = clean
            sum += clean.toDouble()
        }
        val mean = (sum / cappedLen.toDouble()).toFloat()
        if (abs(mean) > DC_OFFSET_REMOVAL_THRESHOLD) {
            for (i in out.indices) {
                out[i] = (out[i] - mean).coerceIn(-1.0f, 1.0f)
            }
        }
        if (wasCapped) {
            val fadeSamples = ((sampleRate.toLong() * RUNAWAY_CAP_FADE_MS) / 1000L).toInt()
                .coerceIn(1, out.size)
            val fadeStart = out.size - fadeSamples
            for (i in 0 until fadeSamples) {
                val factor = 1.0f - (i.toFloat() / fadeSamples.toFloat())
                out[fadeStart + i] *= factor
            }
        }
        return out
    }

    /**
     * Applies a short linear fade-in and fade-out ramp to [pcm16] so neural buffers starting or
     * ending at a non-zero sample never produce an audible step click at AudioTrack or bilingual
     * segment boundaries (T95 / T112).
     */
    fun applyEdgeFade(
        pcm16: ShortArray,
        sampleRate: Int,
        fadeInMs: Int = DEFAULT_EDGE_FADE_MS,
        fadeOutMs: Int = DEFAULT_EDGE_FADE_MS
    ): ShortArray {
        if (pcm16.size < 4 || sampleRate <= 0) return pcm16
        val fadeInSamples = ((sampleRate.toLong() * fadeInMs.coerceAtLeast(0)) / 1000L).toInt()
            .coerceAtMost(pcm16.size / 2)
        val fadeOutSamples = ((sampleRate.toLong() * fadeOutMs.coerceAtLeast(0)) / 1000L).toInt()
            .coerceAtMost(pcm16.size / 2)
        if (fadeInSamples <= 1 && fadeOutSamples <= 1) return pcm16

        val out = pcm16.copyOf()
        if (fadeInSamples > 1) {
            val denom = (fadeInSamples - 1).toFloat()
            for (i in 0 until fadeInSamples) {
                out[i] = (out[i].toFloat() * (i.toFloat() / denom)).toInt().toShort()
            }
        }
        if (fadeOutSamples > 1) {
            val denom = (fadeOutSamples - 1).toFloat()
            val start = out.size - fadeOutSamples
            for (i in 0 until fadeOutSamples) {
                val factor = 1.0f - (i.toFloat() / denom)
                out[start + i] = (out[start + i].toFloat() * factor).toInt().toShort()
            }
        }
        return out
    }

    /**
     * Wraps [pcm16] with non-zero inaudible `-72 dBFS` comfort dither: [leadMs] leading pre-roll
     * and [tailMs] trailing tail pad so Android HAL / Bluetooth zero-gating never clips initial or
     * final syllables.
     */
    fun wrapWithComfortDither(
        pcm16: ShortArray,
        sampleRate: Int,
        leadMs: Int = POCKET_PRE_ROLL_MS,
        tailMs: Int = POCKET_TAIL_ROLL_MS
    ): ShortArray {
        if (pcm16.isEmpty() || sampleRate <= 0) return pcm16
        val leadSamples = ((sampleRate.toLong() * leadMs.coerceAtLeast(0)) / 1000L).toInt()
        val tailSamples = ((sampleRate.toLong() * tailMs.coerceAtLeast(0)) / 1000L).toInt()
        if (leadSamples == 0 && tailSamples == 0) return pcm16

        val out = ShortArray(leadSamples + pcm16.size + tailSamples)
        fillComfortDither(out, start = 0, count = leadSamples)
        pcm16.copyInto(out, destinationOffset = leadSamples)
        fillComfortDither(out, start = leadSamples + pcm16.size, count = tailSamples)
        return out
    }

    fun prependLeadingSilence(
        pcm16: ShortArray,
        sampleRate: Int,
        preRollMs: Int = POCKET_PRE_ROLL_MS
    ): ShortArray = wrapWithComfortDither(
        pcm16 = pcm16,
        sampleRate = sampleRate,
        leadMs = preRollMs,
        tailMs = 0
    )

    private fun fillComfortDither(target: ShortArray, start: Int, count: Int) {
        val pos = COMFORT_DITHER_PCM16_AMPLITUDE
        val neg = (-COMFORT_DITHER_PCM16_AMPLITUDE.toInt()).toShort()
        for (i in 0 until count) {
            target[start + i] = if ((i and 1) == 0) pos else neg
        }
    }

    fun trimSilence(
        pcm16: ShortArray,
        sampleRate: Int,
        amplitudeFloor: Int = DEFAULT_AMPLITUDE_FLOOR,
        keepLeadMs: Int = DEFAULT_KEEP_LEAD_MS,
        keepTailMs: Int = DEFAULT_KEEP_TAIL_MS
    ): ShortArray {
        if (pcm16.isEmpty() || sampleRate <= 0) return pcm16
        val floor = amplitudeFloor.coerceAtLeast(1)

        var firstLoud = -1
        for (i in pcm16.indices) {
            if (abs(pcm16[i].toInt()) >= floor) {
                firstLoud = i
                break
            }
        }
        if (firstLoud < 0) return pcm16 // All-silent buffer: keep intact rather than returning empty

        var lastLoud = firstLoud
        for (i in pcm16.lastIndex downTo firstLoud) {
            if (abs(pcm16[i].toInt()) >= floor) {
                lastLoud = i
                break
            }
        }

        val leadSamples = ((sampleRate.toLong() * keepLeadMs.coerceAtLeast(0)) / 1000L).toInt()
        val tailSamples = ((sampleRate.toLong() * keepTailMs.coerceAtLeast(0)) / 1000L).toInt()

        val start = (firstLoud - leadSamples).coerceAtLeast(0)
        val endInclusive = (lastLoud + tailSamples).coerceAtMost(pcm16.lastIndex)
        if (start == 0 && endInclusive == pcm16.lastIndex) return pcm16

        return pcm16.copyOfRange(start, endInclusive + 1)
    }

    /**
     * Trims excess leading/trailing silence on a Pocket TTS bilingual chunk (`T112` Variant C),
     * applies safe 8 ms edge fades, and wraps with minimal 8 ms comfort dither to avoid audible
     * splice clicks or HAL zero-gating while keeping cross-language cadence crisp (~61 ms boundary).
     */
    fun prepareBilingualPocketSegment(
        pcm16: ShortArray,
        sampleRate: Int
    ): ShortArray {
        val core = trimSilence(
            pcm16 = pcm16,
            sampleRate = sampleRate,
            keepLeadMs = POCKET_BILINGUAL_KEEP_LEAD_MS,
            keepTailMs = POCKET_BILINGUAL_KEEP_TAIL_MS
        )
        val faded = applyEdgeFade(core, sampleRate)
        return wrapWithComfortDither(
            pcm16 = faded,
            sampleRate = sampleRate,
            leadMs = POCKET_BILINGUAL_DITHER_MS,
            tailMs = POCKET_BILINGUAL_DITHER_MS
        )
    }

    /**
     * Appends a brief trailing breath pause (zero samples) to separate consecutive speech runs naturally.
     */
    fun appendBreathPause(
        pcm16: ShortArray,
        sampleRate: Int,
        pauseMs: Int = DEFAULT_BREATH_PAUSE_MS
    ): ShortArray {
        if (pcm16.isEmpty() || sampleRate <= 0 || pauseMs <= 0) return pcm16
        val pauseSamples = ((sampleRate.toLong() * pauseMs) / 1000L).toInt()
        if (pauseSamples <= 0) return pcm16
        return ShortArray(pcm16.size + pauseSamples).also { out ->
            pcm16.copyInto(out, destinationOffset = 0)
        }
    }

    /**
     * Joins multiple neural [CachedPcmAudio] segments with trimmed silence and a natural [pauseMs] gap,
     * linearly resampling any segment whose sample rate differs from the first segment.
     */
    fun joinSegmentsWithBreathPause(
        segments: List<CachedPcmAudio>,
        pauseMs: Int = DEFAULT_BREATH_PAUSE_MS
    ): CachedPcmAudio? {
        val valid = segments.filter { it.pcm16.isNotEmpty() && it.sampleRate > 0 }
        if (valid.isEmpty()) return null
        val targetRate = valid.first().sampleRate
        val pauseSamples = ((targetRate.toLong() * pauseMs.coerceAtLeast(0)) / 1000L).toInt()

        val prepared = valid.map { seg ->
            val trimmed = trimSilence(seg.pcm16, seg.sampleRate)
            if (seg.sampleRate == targetRate) trimmed else resampleLinear(trimmed, seg.sampleRate, targetRate)
        }

        val totalSamples = prepared.sumOf { it.size } + pauseSamples * (prepared.size - 1)
        val combined = ShortArray(totalSamples)
        var cursor = 0
        prepared.forEachIndexed { idx, chunk ->
            chunk.copyInto(combined, destinationOffset = cursor)
            cursor += chunk.size
            if (idx < prepared.lastIndex) {
                cursor += pauseSamples
            }
        }
        return CachedPcmAudio(pcm16 = combined, sampleRate = targetRate)
    }

    internal fun resampleLinear(pcm16: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (pcm16.isEmpty() || fromRate <= 0 || toRate <= 0 || fromRate == toRate) return pcm16
        val outLen = ((pcm16.size.toLong() * toRate) / fromRate).toInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val lastIdx = pcm16.lastIndex
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, lastIdx)
            val idx1 = (idx0 + 1).coerceAtMost(lastIdx)
            val frac = srcPos - idx0
            val sample = pcm16[idx0] * (1.0 - frac) + pcm16[idx1] * frac
            out[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}
