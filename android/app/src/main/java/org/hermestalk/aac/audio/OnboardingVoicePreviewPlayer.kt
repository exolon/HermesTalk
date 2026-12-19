package org.hermestalk.aac.audio

import android.content.Context
import android.media.AudioAttributes
import org.hermestalk.aac.R

/**
 * Isolated onboarding voice preview router kept separate from [SpeechCoordinator] to maintain
 * modular file boundaries. Routes Step 2 "Tap to Hear" previews explicitly without ever
 * silently falling back to Android System TTS under a Neural Female/Male selection:
 * 1. System voice -> always plays directly through [AndroidSystemSpeechEngine].
 * 2. Installed neural pack -> synthesizes directly through [SherpaNeuralSpeechEngine] with the
 *    exact Female/Male preset (`allowRuntimeFallback = false`).
 * 3. Pre-download bundled Greek preview clip -> plays the bundled offline `res/raw` OGG clip
 *    recorded from the exact shipped Pocket Greek Female (`athina`) / Male (`kostas`) voices.
 */
internal class OnboardingVoicePreviewPlayer(
    private val appContext: Context,
    private val speechAudioAttributes: AudioAttributes,
    private val systemEngine: AndroidSystemSpeechEngine,
    private val neuralEngine: SherpaNeuralSpeechEngine,
    private val tileAudioPlayer: TileAudioClipPlayer,
    private val voicePackManager: VoicePackManager,
    private val onPreparePlayback: () -> Unit,
    private val onFinished: () -> Unit
) {
    fun previewSystemVoice(text: String, isEnglish: Boolean) {
        onPreparePlayback()
        neuralEngine.stop()
        val language = if (isEnglish) SpeechLanguageRouter.LANG_ENGLISH else SpeechLanguageRouter.LANG_GREEK
        systemEngine.speakWord(
            text = text,
            language = language,
            audioAttributesOverride = speechAudioAttributes
        )
    }

    fun previewInstalledNeuralVoice(
        packId: String,
        voiceId: String,
        text: String,
        isEnglish: Boolean
    ) {
        if (!voicePackManager.isPackInstalled(packId)) return
        onPreparePlayback()
        systemEngine.stop()
        val language = if (isEnglish) SpeechLanguageRouter.LANG_ENGLISH else SpeechLanguageRouter.LANG_GREEK
        val sanitizedVoiceKey = when (packId) {
            SpeechEngineId.POCKET_GREEK -> PocketVoicePresets.sanitizeVoiceId(voiceId)
            SpeechEngineId.POCKET_ENGLISH -> PocketEnglishVoicePresets.sanitizeVoiceId(voiceId)
            else -> voiceId
        }
        neuralEngine.speakWord(
            text = text,
            language = language,
            overridePackId = packId,
            audioAttributesOverride = speechAudioAttributes,
            overrideVoiceKey = sanitizedVoiceKey,
            allowRuntimeFallback = false
        )
    }

    fun previewBundledVoiceClip(clip: BundledVoicePreviewClip) {
        onPreparePlayback()
        systemEngine.stop()
        neuralEngine.stop()
        val rawResId = when (clip) {
            BundledVoicePreviewClip.POCKET_GREEK_FEMALE -> R.raw.voice_preview_pocket_el_female
            BundledVoicePreviewClip.POCKET_GREEK_MALE -> R.raw.voice_preview_pocket_el_male
        }
        tileAudioPlayer.playRawResource(
            context = appContext,
            rawResId = rawResId,
            audioAttributesOverride = speechAudioAttributes,
            onFinished = onFinished
        )
    }
}
