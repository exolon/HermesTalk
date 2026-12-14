package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager

enum class PlaybackPurpose {
    /** Single-tile tap feedback while building a phrase. */
    TILE_TAP_PREVIEW,

    /** Composed Message Strip Speak or public announcement for communication partners. */
    MESSAGE_STRIP_SPEAK
}

enum class AudioOutputRoute {
    /** Normal single-channel playback (setting OFF or no headset connected). */
    DEFAULT,

    /** Private auditory preview routed to the connected wired or Bluetooth headset. */
    HEADSET_PREVIEW,

    /** Public broadcast routed to the device's built-in main speaker. */
    MAIN_SPEAKER
}

/**
 * Pure JVM descriptor for an Android [AudioDeviceInfo] output endpoint.
 */
data class AudioDeviceDescriptor(
    val id: Int,
    val type: Int,
    val productName: String = ""
)

/**
 * Pure JVM + permission-free Android audio routing policy for Dual-Channel Audio Preview (F70b).
 * Uses only standard `AudioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)` and
 * `AudioTrack.setPreferredDevice` / `MediaPlayer.setPreferredDevice` (zero extra permissions).
 */
object DualChannelAudioRouter {

    // Stable Android AudioDeviceInfo.TYPE_* integer constants kept here for pure JVM tests
    const val TYPE_BUILTIN_SPEAKER = 2
    const val TYPE_WIRED_HEADSET = 3
    const val TYPE_WIRED_HEADPHONES = 4
    const val TYPE_BLUETOOTH_SCO = 7
    const val TYPE_BLUETOOTH_A2DP = 8
    const val TYPE_USB_HEADSET = 22
    const val TYPE_HEARING_AID = 23
    const val TYPE_BLE_HEADSET = 26

    private val HEADSET_TYPES = setOf(
        TYPE_WIRED_HEADSET,
        TYPE_WIRED_HEADPHONES,
        TYPE_USB_HEADSET,
        TYPE_BLUETOOTH_A2DP,
        TYPE_BLUETOOTH_SCO,
        TYPE_HEARING_AID,
        TYPE_BLE_HEADSET
    )

    fun isHeadsetDeviceType(type: Int): Boolean = type in HEADSET_TYPES

    fun isMainSpeakerDeviceType(type: Int): Boolean = type == TYPE_BUILTIN_SPEAKER

    fun hasConnectedHeadset(devices: List<AudioDeviceDescriptor>): Boolean =
        devices.any { isHeadsetDeviceType(it.type) }

    fun resolveRoute(
        dualChannelEnabled: Boolean,
        purpose: PlaybackPurpose,
        devices: List<AudioDeviceDescriptor>
    ): AudioOutputRoute {
        if (!dualChannelEnabled) return AudioOutputRoute.DEFAULT
        if (!hasConnectedHeadset(devices)) return AudioOutputRoute.DEFAULT
        return when (purpose) {
            PlaybackPurpose.TILE_TAP_PREVIEW -> AudioOutputRoute.HEADSET_PREVIEW
            PlaybackPurpose.MESSAGE_STRIP_SPEAK -> AudioOutputRoute.MAIN_SPEAKER
        }
    }

    fun queryOutputDevices(context: Context): List<AudioDeviceDescriptor> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return emptyList()
        return queryOutputDevices(am)
    }

    fun queryOutputDevices(audioManager: AudioManager): List<AudioDeviceDescriptor> =
        runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { dev ->
                AudioDeviceDescriptor(
                    id = dev.id,
                    type = dev.type,
                    productName = dev.productName?.toString().orEmpty()
                )
            }
        }.getOrDefault(emptyList())

    fun resolvePreferredAndroidDevice(
        audioManager: AudioManager?,
        route: AudioOutputRoute
    ): AudioDeviceInfo? {
        if (audioManager == null || route == AudioOutputRoute.DEFAULT) return null
        val outputs = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }.getOrDefault(emptyList())
        return when (route) {
            AudioOutputRoute.DEFAULT -> null
            AudioOutputRoute.HEADSET_PREVIEW -> outputs.firstOrNull { isHeadsetDeviceType(it.type) }
            AudioOutputRoute.MAIN_SPEAKER -> outputs.firstOrNull { isMainSpeakerDeviceType(it.type) }
        }
    }

    fun audioAttributesForRoute(
        route: AudioOutputRoute,
        defaultSpeechAttributes: AudioAttributes
    ): AudioAttributes = when (route) {
        AudioOutputRoute.HEADSET_PREVIEW -> AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        AudioOutputRoute.MAIN_SPEAKER,
        AudioOutputRoute.DEFAULT -> defaultSpeechAttributes
    }
}
