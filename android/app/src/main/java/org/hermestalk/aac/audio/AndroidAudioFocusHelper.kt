package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * Builds Android's shared [AudioAttributes] and transient [AudioFocusLifecycle]
 * (`AUDIOFOCUS_GAIN_TRANSIENT`, `USAGE_ASSISTANCE_ACCESSIBILITY`, `CONTENT_TYPE_SPEECH`)
 * reused across System TTS, Sherpa neural AudioTrack playback, and custom tile voice clips (T03).
 */
internal object AndroidAudioFocusHelper {

    fun createSpeechAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    fun createTransientFocusLifecycle(
        context: Context,
        speechAudioAttributes: AudioAttributes,
        onFocusLost: () -> Unit
    ): AudioFocusLifecycle {
        val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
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
