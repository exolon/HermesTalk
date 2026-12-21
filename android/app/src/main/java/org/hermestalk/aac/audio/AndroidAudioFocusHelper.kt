package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Builds Android's shared [AudioAttributes] and transient [AudioFocusLifecycle]
 * (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, `USAGE_MEDIA`, `CONTENT_TYPE_SPEECH`)
 * reused across System TTS, Sherpa neural AudioTrack playback, and custom tile voice clips (T03).
 *
 * `USAGE_MEDIA` ensures Android's built-in Screen Recorder ("Record device audio") captures
 * speech playback cleanly while controlling output through the standard Media volume slider.
 */
internal object AndroidAudioFocusHelper {

    const val SPEECH_AUDIO_USAGE: Int = AudioAttributes.USAGE_MEDIA
    const val SPEECH_AUDIO_CONTENT_TYPE: Int = AudioAttributes.CONTENT_TYPE_SPEECH
    const val SPEECH_AUDIO_FOCUS_GAIN: Int = AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK

    fun createSpeechAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(SPEECH_AUDIO_USAGE)
        .setContentType(SPEECH_AUDIO_CONTENT_TYPE)
        .build()

    fun createTransientFocusLifecycle(
        context: Context,
        speechAudioAttributes: AudioAttributes,
        onFocusLost: () -> Unit
    ): AudioFocusLifecycle {
        val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val request = AudioFocusRequest.Builder(SPEECH_AUDIO_FOCUS_GAIN)
            .setAudioAttributes(speechAudioAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { focusChange ->
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                    focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    onFocusLost()
                }
            }
            .build()

        return AudioFocusLifecycle(
            gateway = object : AudioFocusGateway {
                override fun requestTransientFocus(): Boolean =
                    audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

                override fun abandonFocus() {
                    audioManager.abandonAudioFocusRequest(request)
                }
            }
        )
    }
}
