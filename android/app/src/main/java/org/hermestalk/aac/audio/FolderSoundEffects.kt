package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import org.hermestalk.aac.R

/**
 * Low-latency subtle sonification cues for manual folder navigation.
 * Never requests Android Audio Focus so TTS speech playback is never ducked or interrupted.
 */
interface FolderNavigationSoundPlayer {
    fun playFolderOpen()
    fun playFolderBack()
    fun playAttentionChime() = Unit
    fun release()
}

object NoOpFolderNavigationSoundPlayer : FolderNavigationSoundPlayer {
    override fun playFolderOpen() = Unit
    override fun playFolderBack() = Unit
    override fun playAttentionChime() = Unit
    override fun release() = Unit
}

class SoundPoolFolderSoundPlayer(context: Context) : FolderNavigationSoundPlayer {

    private val soundPool: SoundPool
    private val openSoundId: Int
    private val backSoundId: Int
    private val chimeSoundId: Int

    @Volatile
    private var openLoaded = false

    @Volatile
    private var backLoaded = false

    @Volatile
    private var chimeLoaded = false

    @Volatile
    private var released = false

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(attrs)
            .build()

        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                if (sampleId == openSoundId) openLoaded = true
                if (sampleId == backSoundId) backLoaded = true
                if (sampleId == chimeSoundId) chimeLoaded = true
            }
        }

        openSoundId = soundPool.load(context, R.raw.sfx_folder_open, 1)
        backSoundId = soundPool.load(context, R.raw.sfx_folder_back, 1)
        chimeSoundId = soundPool.load(context, R.raw.sfx_attention_chime, 1)
    }

    override fun playFolderOpen() {
        if (released || !openLoaded) return
        runCatching {
            soundPool.play(openSoundId, RELATIVE_GAIN, RELATIVE_GAIN, 0, 0, 1.0f)
        }
    }

    override fun playFolderBack() {
        if (released || !backLoaded) return
        runCatching {
            soundPool.play(backSoundId, BACK_RELATIVE_GAIN, BACK_RELATIVE_GAIN, 0, 0, 1.0f)
        }
    }

    override fun playAttentionChime() {
        if (released || !chimeLoaded) return
        runCatching {
            soundPool.play(chimeSoundId, ATTENTION_CHIME_GAIN, ATTENTION_CHIME_GAIN, 1, 0, 1.0f)
        }
    }

    override fun release() {
        if (released) return
        released = true
        runCatching { soundPool.release() }
    }

    companion object {
        // ~ -14 dB relative to full-scale TTS speech (20 * log10(0.20) ≈ -13.98 dB)
        const val RELATIVE_GAIN: Float = 0.20f
        const val BACK_RELATIVE_GAIN: Float = 0.17f
        const val ATTENTION_CHIME_GAIN: Float = 0.90f
    }
}
