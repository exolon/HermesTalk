package org.hermestalk.aac.audio

import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Plays 16-bit mono PCM audio via Android AudioTrack with live PlaybackParams speed/pitch,
 * instant mid-utterance stop(), and proportional word-progress callbacks for Message Strip highlighting.
 */
class AudioTrackPcmPlayer(
    private val audioAttributes: AudioAttributes
) {
    private val activeTrackRef = AtomicReference<AudioTrack?>(null)
    private val cancelled = AtomicBoolean(false)

    fun playBlocking(
        pcm16: ShortArray,
        sampleRate: Int,
        speed: Float,
        pitch: Float,
        wordCount: Int,
        onWordProgress: (Int) -> Unit,
        preferredDevice: AudioDeviceInfo? = null,
        audioAttributesOverride: AudioAttributes? = null
    ) {
        if (pcm16.isEmpty() || sampleRate <= 0) return
        cancelled.set(false)

        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val bufferBytes = maxOf(minBufBytes, sampleRate / 5 * 2) // ~200ms stream buffer

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(audioAttributesOverride ?: audioAttributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bufferBytes)
            .build()

        if (preferredDevice != null) {
            runCatching { track.preferredDevice = preferredDevice }
        }
        activeTrackRef.set(track)
        try {
            val safeSpeed = speed.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE)
            val safePitch = pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
            runCatching {
                track.playbackParams = PlaybackParams().setSpeed(safeSpeed).setPitch(safePitch)
            }

            track.play()

            val chunkSamples = (sampleRate / 25).coerceAtLeast(512) // ~40ms chunks for fast stop() & highlight
            var offset = 0
            var lastReportedWord = -1

            while (offset < pcm16.size && !cancelled.get() && !Thread.currentThread().isInterrupted) {
                if (wordCount > 0) {
                    val progress = offset.toFloat() / pcm16.size.toFloat()
                    val wordIdx = (progress * wordCount).toInt().coerceIn(0, wordCount - 1)
                    if (wordIdx != lastReportedWord) {
                        lastReportedWord = wordIdx
                        onWordProgress(wordIdx)
                    }
                }
                val toWrite = minOf(chunkSamples, pcm16.size - offset)
                val written = track.write(pcm16, offset, toWrite, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
            }

            // Wait briefly for buffered tail samples to finish playing unless stopped
            if (!cancelled.get() && !Thread.currentThread().isInterrupted) {
                val tailDeadlineMs = System.currentTimeMillis() + 500L
                while (!cancelled.get() &&
                    track.playState == AudioTrack.PLAYSTATE_PLAYING &&
                    track.playbackHeadPosition < pcm16.size &&
                    System.currentTimeMillis() < tailDeadlineMs
                ) {
                    if (wordCount > 0 && pcm16.isNotEmpty()) {
                        val playedProgress = track.playbackHeadPosition.toFloat() / pcm16.size.toFloat()
                        val wordIdx = (playedProgress * wordCount).toInt().coerceIn(0, wordCount - 1)
                        if (wordIdx != lastReportedWord) {
                            lastReportedWord = wordIdx
                            onWordProgress(wordIdx)
                        }
                    }
                    runCatching { Thread.sleep(10L) }
                }
            }
        } finally {
            releaseTrack(track)
            activeTrackRef.compareAndSet(track, null)
        }
    }

    fun stop() {
        cancelled.set(true)
        activeTrackRef.getAndSet(null)?.let { releaseTrack(it) }
    }

    private fun releaseTrack(track: AudioTrack) {
        runCatching {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.pause()
                track.flush()
            }
            track.stop()
        }
        runCatching { track.release() }
    }
}
