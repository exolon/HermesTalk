package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.MediaPlayer
import androidx.annotation.RawRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume

/**
 * Plays recorded per-tile audio clips (`.m4a` / `.wav`) using shared transient Audio Focus
 * (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) and `USAGE_MEDIA` / `CONTENT_TYPE_SPEECH` attributes,
 * supporting both one-shot playback and sequential mixed-strip playback via [playAndAwait] (F01).
 */
class TileAudioClipPlayer(
    private val speechAudioAttributes: AudioAttributes,
    private val focusLifecycle: AudioFocusLifecycle
) {
    private val lock = Any()

    @Volatile
    private var activePlayer: MediaPlayer? = null

    @Volatile
    private var activeUtteranceId: String? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    fun playOneShot(
        audioFile: File,
        preferredDevice: AudioDeviceInfo? = null,
        audioAttributesOverride: AudioAttributes? = null,
        onFinished: () -> Unit = {}
    ) {
        stop()
        if (!audioFile.isFile) {
            onFinished()
            return
        }
        val utteranceId = "clip_${UUID.randomUUID()}"
        focusLifecycle.onSpeechStarting(utteranceId)
        _isPlaying.value = true

        val started = runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(audioAttributesOverride ?: speechAudioAttributes)
                if (preferredDevice != null) {
                    runCatching { setPreferredDevice(preferredDevice) }
                }
                setDataSource(audioFile.absolutePath)
                setOnCompletionListener { player ->
                    releasePlayer(player, utteranceId)
                    onFinished()
                }
                setOnErrorListener { player, _, _ ->
                    releasePlayer(player, utteranceId)
                    onFinished()
                    true
                }
                prepare()
                start()
            }
            synchronized(lock) {
                activePlayer = mp
                activeUtteranceId = utteranceId
            }
            true
        }.getOrDefault(false)

        if (!started) {
            _isPlaying.value = false
            focusLifecycle.onSpeakDispatchFailed(utteranceId)
            onFinished()
        }
    }

    fun playRawResource(
        context: Context,
        @RawRes rawResId: Int,
        preferredDevice: AudioDeviceInfo? = null,
        audioAttributesOverride: AudioAttributes? = null,
        onFinished: () -> Unit = {}
    ) {
        stop()
        val utteranceId = "raw_preview_${UUID.randomUUID()}"
        focusLifecycle.onSpeechStarting(utteranceId)
        _isPlaying.value = true

        val started = runCatching {
            val afd = context.resources.openRawResourceFd(rawResId) ?: return@runCatching false
            val mp = MediaPlayer().apply {
                setAudioAttributes(audioAttributesOverride ?: speechAudioAttributes)
                if (preferredDevice != null) {
                    runCatching { setPreferredDevice(preferredDevice) }
                }
                afd.use { descriptor ->
                    setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length)
                }
                setOnCompletionListener { player ->
                    releasePlayer(player, utteranceId)
                    onFinished()
                }
                setOnErrorListener { player, _, _ ->
                    releasePlayer(player, utteranceId)
                    onFinished()
                    true
                }
                prepare()
                start()
            }
            synchronized(lock) {
                activePlayer = mp
                activeUtteranceId = utteranceId
            }
            true
        }.getOrDefault(false)

        if (!started) {
            _isPlaying.value = false
            focusLifecycle.onSpeakDispatchFailed(utteranceId)
            onFinished()
        }
    }

    suspend fun playAndAwait(
        audioFile: File,
        preferredDevice: AudioDeviceInfo? = null,
        audioAttributesOverride: AudioAttributes? = null
    ): Boolean {
        if (!audioFile.isFile) return false
        return suspendCancellableCoroutine { cont ->
            playOneShot(audioFile, preferredDevice, audioAttributesOverride) {
                if (cont.isActive) cont.resume(true)
            }
            cont.invokeOnCancellation {
                stop()
            }
        }
    }

    fun stop() {
        val (player, uttId) = synchronized(lock) {
            val pair = activePlayer to activeUtteranceId
            activePlayer = null
            activeUtteranceId = null
            pair
        }
        if (player != null) {
            runCatching {
                if (player.isPlaying) player.stop()
            }
            runCatching { player.release() }
        }
        if (_isPlaying.value) {
            _isPlaying.value = false
            if (uttId != null) {
                focusLifecycle.onUtteranceStopped(uttId)
            } else {
                focusLifecycle.onUserStop()
            }
        }
    }

    private fun releasePlayer(player: MediaPlayer, utteranceId: String) {
        val matched = synchronized(lock) {
            if (activePlayer === player) {
                activePlayer = null
                activeUtteranceId = null
                true
            } else {
                false
            }
        }
        runCatching { player.release() }
        if (matched) {
            _isPlaying.value = false
            focusLifecycle.onUtteranceDone(utteranceId)
        }
    }
}
