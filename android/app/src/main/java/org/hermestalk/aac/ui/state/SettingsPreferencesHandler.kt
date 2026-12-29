package org.hermestalk.aac.ui.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.hermestalk.aac.audio.PocketEnglishVoicePresets
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SupertonicSpeakerPresets
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.board.MessageStripHeightPreset
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.ui.components.HoverDwellConfig
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.theme.FitzgeraldColorMode
import org.hermestalk.aac.ui.theme.ThemeMode

/**
 * Encapsulates Caregiver Settings mutations (display, theme, full-screen, audio cues,
 * and speech voice/engine tuning) along with atomic [UserProfile] persistence.
 */
internal class SettingsPreferencesHandler(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<CommunicatorUiState>,
    private val ttsSpeaker: TtsSpeaker,
    private val saveProfile: suspend (UserProfile) -> Unit
) {
    fun setPagingMode(mode: PagingMode) = persistProfileUpdate(
        transformProfile = { it.copy(pagingMode = mode.persistedValue) },
        transformState = { it.copy(settings = it.settings.copy(pagingMode = mode)) }
    )

    fun setScrollSensitivity(sensitivity: ScrollSensitivity) = persistProfileUpdate(
        transformProfile = { it.copy(scrollSensitivity = sensitivity.persistedValue) },
        transformState = { it.copy(settings = it.settings.copy(scrollSensitivity = sensitivity)) }
    )

    fun setLabelPosition(position: LabelPosition) =
        uiState.update { it.copy(settings = it.settings.copy(labelPosition = position)) }

    fun setSpeakOnTap(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(defaults = it.defaults.copy(speakOnTap = enabled)) },
        transformState = { it.copy(settings = it.settings.copy(speakOnTap = enabled)) }
    )

    fun setSoftTapClickEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(softTapClickEnabled = enabled) },
        transformState = { it.copy(settings = it.settings.copy(softTapClickEnabled = enabled)) }
    )

    fun setAutoReturnEnabled(enabled: Boolean) =
        uiState.update { it.copy(settings = it.settings.copy(autoReturnEnabled = enabled)) }

    fun setThemeMode(mode: ThemeMode) = persistProfileUpdate(
        transformProfile = { it.copy(themeMode = mode.persistedValue, legacyDarkTheme = null) },
        transformState = { it.copy(settings = it.settings.copy(themeMode = mode)) }
    )

    fun setOledTrueBlack(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(oledTrueBlack = enabled) },
        transformState = { it.copy(settings = it.settings.copy(oledTrueBlack = enabled)) }
    )

    fun applyScreenFeel(themeMode: ThemeMode, oledTrueBlack: Boolean) = persistProfileUpdate(
        transformProfile = {
            it.copy(
                themeMode = themeMode.persistedValue,
                legacyDarkTheme = null,
                oledTrueBlack = oledTrueBlack
            )
        },
        transformState = {
            it.copy(
                settings = it.settings.copy(
                    themeMode = themeMode,
                    oledTrueBlack = oledTrueBlack
                )
            )
        }
    )

    fun setFitzgeraldColorMode(mode: FitzgeraldColorMode) = persistProfileUpdate(
        transformProfile = { it.copy(fitzgeraldColorMode = mode.persistedValue) },
        transformState = { it.copy(settings = it.settings.copy(fitzgeraldColorMode = mode)) }
    )

    fun setCaregiverPreset(preset: String) {
        val safeTier = CaregiverExperienceTier.fromPersisted(preset)
        setCaregiverExperienceTier(safeTier)
    }

    /**
     * Non-destructive tier switch (Q23 / F84): updates ONLY the displayed settings tier
     * and redirects the active settings tab only if that tab is hidden in the target tier.
     * Never resets or disables any feature the user already enabled.
     */
    fun setCaregiverExperienceTier(tier: CaregiverExperienceTier) {
        persistProfileUpdate(
            transformProfile = { it.copy(caregiverPreset = tier.persistedValue) },
            transformState = { state ->
                val safeTab = CaregiverTierPolicy.resolveVisibleTab(
                    currentTab = state.caregiverSettingsTab,
                    activeTier = tier
                )
                state.copy(
                    caregiverSettingsTab = safeTab,
                    settings = state.settings.copy(caregiverPreset = tier.persistedValue)
                )
            }
        )
    }

    fun markSettingsUnlockedOnce() {
        if (uiState.value.settings.hasUnlockedSettingsOnce) return
        persistProfileUpdate(
            transformProfile = { it.copy(hasUnlockedSettingsOnce = true) },
            transformState = { it.copy(settings = it.settings.copy(hasUnlockedSettingsOnce = true)) }
        )
    }

    fun setFullScreenHideStatusBar(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(fullScreenHideStatusBar = enabled) },
        transformState = { it.copy(settings = it.settings.copy(fullScreenHideStatusBar = enabled)) }
    )

    fun setFolderNavSoundEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(folderNavSoundEnabled = enabled) },
        transformState = { it.copy(settings = it.settings.copy(folderNavSoundEnabled = enabled)) }
    )

    fun setSmartGreekGrammarEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(defaults = it.defaults.copy(autoInflect = enabled)) },
        transformState = { it.copy(settings = it.settings.copy(smartGreekGrammarEnabled = enabled)) }
    )

    fun setLongPressWordFormsEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(longPressWordFormsEnabled = enabled) },
        transformState = { it.copy(settings = it.settings.copy(longPressWordFormsEnabled = enabled)) }
    )

    fun setKeyboardLayout(layout: GreekKeyboardLayout) = persistProfileUpdate(
        transformProfile = { it.copy(keyboardLayout = layout.persistedValue) },
        transformState = { it.copy(settings = it.settings.copy(keyboardLayout = layout)) }
    )

    fun setKeyboardMode(mode: GreekKeyboardMode) = persistProfileUpdate(
        transformProfile = { it.copy(keyboardMode = mode.persistedValue) },
        transformState = { it.copy(settings = it.settings.copy(keyboardMode = mode)) }
    )

    fun setKeyboardSpeakWordOnSpace(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(keyboardSpeakWordOnSpace = enabled) },
        transformState = { it.copy(settings = it.settings.copy(keyboardSpeakWordOnSpace = enabled)) }
    )

    fun setKeyboardUppercaseKeycaps(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(keyboardUppercaseKeycaps = enabled) },
        transformState = { it.copy(settings = it.settings.copy(keyboardUppercaseKeycaps = enabled)) }
    )

    fun setModelingHaloEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(modelingHaloEnabled = enabled) },
        transformState = { it.copy(settings = it.settings.copy(modelingHaloEnabled = enabled)) }
    )

    fun setMessageStripHeightPreset(preset: MessageStripHeightPreset) = persistProfileUpdate(
        transformProfile = { it.copy(messageStripHeightPreset = preset.persistedValue) },
        transformState = { it.copy(settings = it.settings.copy(messageStripHeightPreset = preset)) }
    )

    fun setBigFolderBackTileEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(bigFolderBackTileEnabled = enabled) },
        transformState = { it.copy(settings = it.settings.copy(bigFolderBackTileEnabled = enabled)) }
    )

    fun setShowFolderHeaderBackPillWithBigTile(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(showFolderHeaderBackPillWithBigTile = enabled) },
        transformState = { it.copy(settings = it.settings.copy(showFolderHeaderBackPillWithBigTile = enabled)) }
    )

    fun setSentenceHistoryEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(sentenceHistoryEnabled = enabled) },
        transformState = { state ->
            state.copy(
                isPrivateMode = if (enabled) state.isPrivateMode else false,
                settings = state.settings.copy(sentenceHistoryEnabled = enabled)
            )
        }
    )

    fun setShowStripShareButton(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(showStripShareButton = enabled) },
        transformState = { it.copy(settings = it.settings.copy(showStripShareButton = enabled)) }
    )

    fun setDeviceAlertsEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(deviceAlertsEnabled = enabled) },
        transformState = { it.copy(settings = it.settings.copy(deviceAlertsEnabled = enabled)) }
    )

    fun setDriveAutoCheckWifiOnly(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(driveAutoCheckWifiOnly = enabled) },
        transformState = { it.copy(settings = it.settings.copy(driveAutoCheckWifiOnly = enabled)) }
    )

    fun setKeyguardFixedGeometry(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(keyguardFixedGeometry = enabled) },
        transformState = { it.copy(settings = it.settings.copy(keyguardFixedGeometry = enabled)) }
    )

    fun setTouchActivationMode(mode: TouchActivationMode) = persistProfileUpdate(
        transformProfile = {
            it.copy(
                touch = it.touch.copy(
                    activationMode = mode.persistedValue,
                    activateOnRelease = mode == TouchActivationMode.ON_RELEASE
                )
            )
        },
        transformState = { it.copy(settings = it.settings.copy(touchActivationMode = mode)) }
    )

    fun setTouchHoldDurationMs(durationMs: Int) {
        val safeMs = TouchActivationMode.sanitizeHoldDurationMs(durationMs)
        persistProfileUpdate(
            transformProfile = { it.copy(touch = it.touch.copy(holdDurationMs = safeMs)) },
            transformState = { it.copy(settings = it.settings.copy(touchHoldDurationMs = safeMs)) }
        )
    }

    fun setRequireCaregiverLock(required: Boolean) {
        val nextLock = CaregiverLockPolicy.onRequireLockChanged(
            state = uiState.value.caregiverLockState,
            requireLock = required
        )
        persistProfileUpdate(
            transformProfile = { it.copy(lock = it.lock.copy(requireLock = required)) },
            transformState = {
                it.copy(
                    isCaregiverSessionUnlocked = nextLock.isSessionUnlocked,
                    settings = it.settings.copy(requireCaregiverLock = nextLock.requireCaregiverLock)
                )
            }
        )
    }

    fun setCaregiverAutoRelockMinutes(minutes: Int) {
        val safeMinutes = CaregiverLockPolicy.sanitizeAutoRelockMinutes(minutes)
        persistProfileUpdate(
            transformProfile = { it.copy(caregiverAutoRelockMinutes = safeMinutes) },
            transformState = { it.copy(settings = it.settings.copy(caregiverAutoRelockMinutes = safeMinutes)) }
        )
    }

    fun setDualChannelAudioPreviewEnabled(enabled: Boolean) {
        ttsSpeaker.setDualChannelAudioPreview(enabled)
        persistProfileUpdate(
            transformProfile = { it.copy(dualChannelAudioPreviewEnabled = enabled) },
            transformState = { it.copy(settings = it.settings.copy(dualChannelAudioPreviewEnabled = enabled)) }
        )
    }

    fun setPointerHoverHighlightEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(pointerHoverHighlightEnabled = enabled) },
        transformState = { it.copy(settings = it.settings.copy(pointerHoverHighlightEnabled = enabled)) }
    )

    fun setHoverDwellActivationEnabled(enabled: Boolean) = persistProfileUpdate(
        transformProfile = { it.copy(hoverDwellActivationEnabled = enabled) },
        transformState = { it.copy(settings = it.settings.copy(hoverDwellActivationEnabled = enabled)) }
    )

    fun setHoverDwellDurationMs(durationMs: Int) {
        val safeMs = HoverDwellConfig.sanitizeDwellDurationMs(durationMs)
        persistProfileUpdate(
            transformProfile = { it.copy(hoverDwellDurationMs = safeMs) },
            transformState = { it.copy(settings = it.settings.copy(hoverDwellDurationMs = safeMs)) }
        )
    }

    fun setHoverSaccadeGraceMs(graceMs: Int) {
        val safeMs = HoverDwellConfig.sanitizeSaccadeGraceMs(graceMs)
        persistProfileUpdate(
            transformProfile = { it.copy(hoverSaccadeGraceMs = safeMs) },
            transformState = { it.copy(settings = it.settings.copy(hoverSaccadeGraceMs = safeMs)) }
        )
    }

    fun markOnboardingCompleted() = persistProfileUpdate(
        transformProfile = { it.copy(onboardingCompleted = true) },
        transformState = { it.copy(isOnboardingOpen = false) }
    )

    fun dismissWhatsNewBanner(currentVersionCode: Int) = persistProfileUpdate(
        transformProfile = { it.copy(lastSeenVersionCode = currentVersionCode) },
        transformState = { it.copy(showWhatsNewBanner = false) }
    )

    fun setSpeechRate(rate: Float) = updateSpeechTuning(
        rate = rate.coerceIn(TtsSpeaker.MIN_SPEECH_RATE, TtsSpeaker.MAX_SPEECH_RATE),
        pitch = uiState.value.settings.speechPitch
    )

    fun setSpeechPitch(pitch: Float) = updateSpeechTuning(
        rate = uiState.value.settings.speechRate,
        pitch = pitch.coerceIn(TtsSpeaker.MIN_SPEECH_PITCH, TtsSpeaker.MAX_SPEECH_PITCH)
    )

    fun resetSpeechTuning() = updateSpeechTuning(
        rate = TtsSpeaker.DEFAULT_SPEECH_RATE,
        pitch = TtsSpeaker.DEFAULT_SPEECH_PITCH
    )

    fun selectGreekVoice(voiceName: String) {
        ttsSpeaker.setPreferredVoice(voiceName)
        persistProfileUpdate(
            transformProfile = { it.copy(ttsVoiceName = voiceName) },
            transformState = { it.copy(selectedVoiceName = voiceName) }
        )
    }

    fun selectEnglishVoice(voiceName: String) {
        ttsSpeaker.setPreferredEnglishVoice(voiceName)
        persistProfileUpdate(
            transformProfile = { it.copy(ttsEnglishVoiceName = voiceName) },
            transformState = { it.copy(selectedEnglishVoiceName = voiceName) }
        )
    }

    fun selectSpeechEngine(engineId: String) {
        ttsSpeaker.setSpeechEngine(engineId)
        val effective = ttsSpeaker.speechState.value.activeEngineId
        persistProfileUpdate(
            transformProfile = { it.copy(speechEngineId = effective) },
            transformState = { it.copy(settings = it.settings.copy(speechEngineId = effective)) }
        )
    }

    fun selectNeuralSpeaker(sid: Int) {
        val safeSid = SupertonicSpeakerPresets.clampSpeakerId(sid, SupertonicSpeakerPresets.presets.size)
        ttsSpeaker.setNeuralSpeaker(safeSid)
        persistProfileUpdate(
            transformProfile = { it.copy(neuralSpeakerId = safeSid) },
            transformState = { it.copy(settings = it.settings.copy(neuralSpeakerId = safeSid)) }
        )
    }

    fun selectPocketVoice(voiceId: String) {
        val safeVoice = PocketVoicePresets.sanitizeVoiceId(voiceId)
        val greekGender = PocketVoicePresets.genderFor(safeVoice)
        val currentEn = uiState.value.settings.pocketEnglishVoiceId
        val alignedEn = when {
            currentEn == PocketEnglishVoicePresets.DEFAULT_VOICE_ID && greekGender == "male" ->
                PocketEnglishVoicePresets.DEFAULT_MALE_VOICE_ID
            currentEn == PocketEnglishVoicePresets.DEFAULT_MALE_VOICE_ID && greekGender == "female" ->
                PocketEnglishVoicePresets.DEFAULT_VOICE_ID
            else -> currentEn
        }
        ttsSpeaker.setPocketVoice(safeVoice)
        if (alignedEn != currentEn) {
            ttsSpeaker.setPocketEnglishVoice(alignedEn)
        }
        persistProfileUpdate(
            transformProfile = { it.copy(pocketVoiceId = safeVoice, selectedPocketEnglishVoice = alignedEn) },
            transformState = {
                it.copy(
                    settings = it.settings.copy(
                        pocketVoiceId = safeVoice,
                        pocketEnglishVoiceId = alignedEn
                    )
                )
            }
        )
    }

    fun selectPocketEnglishVoice(voiceId: String) {
        val safeVoice = PocketEnglishVoicePresets.sanitizeVoiceId(voiceId)
        ttsSpeaker.setPocketEnglishVoice(safeVoice)
        persistProfileUpdate(
            transformProfile = { it.copy(selectedPocketEnglishVoice = safeVoice) },
            transformState = { it.copy(settings = it.settings.copy(pocketEnglishVoiceId = safeVoice)) }
        )
    }

    fun deleteVoicePack(packId: String) {
        val wasActive = uiState.value.settings.speechEngineId == packId
        ttsSpeaker.deleteVoicePack(packId)
        if (wasActive) {
            persistProfileUpdate(
                transformProfile = { it.copy(speechEngineId = SpeechEngineId.SYSTEM) },
                transformState = { it.copy(settings = it.settings.copy(speechEngineId = SpeechEngineId.SYSTEM)) }
            )
        }
    }

    private fun updateSpeechTuning(rate: Float, pitch: Float) {
        ttsSpeaker.setSpeechTuning(rate = rate, pitch = pitch)
        persistProfileUpdate(
            transformProfile = { it.copy(tts = it.tts.copy(rate = rate, pitch = pitch)) },
            transformState = { it.copy(settings = it.settings.copy(speechRate = rate, speechPitch = pitch)) }
        )
    }

    private fun persistProfileUpdate(
        transformProfile: (UserProfile) -> UserProfile,
        transformState: (CommunicatorUiState) -> CommunicatorUiState
    ) {
        val updatedProfile = uiState.value.boardset?.profile?.let(transformProfile)
        uiState.update { state ->
            val updatedBoardset = if (state.boardset != null && updatedProfile != null) {
                state.boardset.copy(profile = updatedProfile)
            } else {
                state.boardset
            }
            transformState(state.copy(boardset = updatedBoardset))
        }
        if (updatedProfile != null) {
            scope.launch { runCatching { saveProfile(updatedProfile) } }
        }
    }
}
