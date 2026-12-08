package org.hermestalk.aac.audio

interface AudioFocusGateway {
    fun requestTransientFocus(): Boolean
    fun abandonFocus()
}

/**
 * Coordinates transient Android Audio Focus acquisition and release across TTS utterance
 * callbacks, rapid QUEUE_FLUSH replacements, user stop(), and engine shutdown() (T03).
 */
class AudioFocusLifecycle(
    private val gateway: AudioFocusGateway
) {
    @Volatile
    var isFocusHeld: Boolean = false
        private set

    private var activeUtteranceId: String? = null

    @Synchronized
    fun onSpeechStarting(utteranceId: String): Boolean {
        activeUtteranceId = utteranceId
        if (!isFocusHeld) {
            isFocusHeld = gateway.requestTransientFocus()
        }
        return isFocusHeld
    }

    @Synchronized
    fun onSpeakDispatchFailed(utteranceId: String) {
        if (activeUtteranceId == utteranceId) {
            activeUtteranceId = null
            releaseFocusIfHeld()
        }
    }

    @Synchronized
    fun onUtteranceDone(utteranceId: String?): Boolean = finishUtterance(utteranceId)

    @Synchronized
    fun onUtteranceStopped(utteranceId: String?): Boolean = finishUtterance(utteranceId)

    @Synchronized
    fun onUtteranceError(utteranceId: String?): Boolean = finishUtterance(utteranceId)

    @Synchronized
    fun onUserStop() {
        activeUtteranceId = null
        releaseFocusIfHeld()
    }

    @Synchronized
    fun onShutdown() {
        activeUtteranceId = null
        releaseFocusIfHeld()
    }

    @Synchronized
    fun isUtteranceActive(utteranceId: String?): Boolean =
        utteranceId != null && utteranceId == activeUtteranceId

    private fun finishUtterance(utteranceId: String?): Boolean {
        if (utteranceId == null || utteranceId != activeUtteranceId) {
            return false
        }
        activeUtteranceId = null
        releaseFocusIfHeld()
        return true
    }

    private fun releaseFocusIfHeld() {
        if (isFocusHeld) {
            gateway.abandonFocus()
            isFocusHeld = false
        }
    }
}
