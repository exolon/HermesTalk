package org.hermestalk.aac.ui.screen.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.DualChannelAudioRouter
import org.hermestalk.aac.audio.GreekVoiceInfo
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.PocketEnglishVoicePresets
import org.hermestalk.aac.audio.PocketFallbackNotice
import org.hermestalk.aac.audio.PocketVoicePresets
import org.hermestalk.aac.audio.PrewarmProgress
import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SupertonicSpeakerPresets
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.TtsSpeaker
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.language.el.GreekWordFormsProvider
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverLockPolicy
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.VoiceEngineTabPolicy
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoicesSpeechTab(
    caregiverPreset: String = "beginner",
    activeEngineId: String,
    neuralSpeakerId: Int,
    pocketVoiceId: String,
    pocketEnglishVoiceId: String = PocketEnglishVoicePresets.DEFAULT_VOICE_ID,
    voiceStatus: GreekVoiceStatus,
    availableVoices: List<GreekVoiceInfo>,
    selectedVoiceName: String?,
    availableEnglishVoices: List<GreekVoiceInfo> = emptyList(),
    selectedEnglishVoiceName: String? = null,
    supertonicPackState: VoicePackUiState,
    pocketPackState: VoicePackUiState,
    pocketEnglishPackState: VoicePackUiState = VoicePackUiState(),
    isPocketRamEligible: Boolean,
    pocketFallbackNotice: PocketFallbackNotice? = null,
    prewarmProgress: PrewarmProgress,
    cacheSizeBytes: Long,
    lastLatency: SynthesisLatencyInfo?,
    speechRate: Float,
    speechPitch: Float,
    dualChannelAudioPreviewEnabled: Boolean = false,
    smartGreekGrammarEnabled: Boolean = true,
    longPressWordFormsEnabled: Boolean = false,
    touchActivationMode: TouchActivationMode = TouchActivationMode.ON_TAP,
    folderNavSoundEnabled: Boolean = true,
    deviceAlertsEnabled: Boolean = true,
    onSelectVoice: (String) -> Unit,
    onSelectEnglishVoice: (String) -> Unit = {},
    onSelectSpeechEngine: (String) -> Unit,
    onSelectNeuralSpeaker: (Int) -> Unit,
    onSelectPocketVoice: (String) -> Unit,
    onSelectPocketEnglishVoice: (String) -> Unit = {},
    onStartVoicePackDownload: (String) -> Unit,
    onCancelVoicePackDownload: (String) -> Unit,
    onDeleteVoicePack: (String) -> Unit,
    onDismissPocketFallbackNotice: () -> Unit = {},
    onClearAudioCache: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onResetSpeechTuning: () -> Unit,
    onDualChannelAudioPreviewChange: (Boolean) -> Unit = {},
    onSmartGreekGrammarChange: (Boolean) -> Unit = {},
    onLongPressWordFormsChange: (Boolean) -> Unit = {},
    onFolderNavSoundChange: (Boolean) -> Unit = {},
    onDeviceAlertsEnabledChange: (Boolean) -> Unit = {},
    onEnterEditMode: () -> Unit = {},
    onTestGreekVoice: () -> Unit,
    onTestEnglishVoice: () -> Unit = {}
) {
    // T15 Fix: track which engine tab the caregiver is viewing and render ONLY that engine's panel.
    var viewedEngineId by remember { mutableStateOf<String?>(null) }
    val visibleEngineId = VoiceEngineTabPolicy.resolveVisiblePanel(viewedEngineId, activeEngineId)
    val activeTier = CaregiverExperienceTier.fromPersisted(caregiverPreset)
    val showFolderSounds = CaregiverTierPolicy.isVisibleInTier(SettingCardId.FOLDER_NAV_SOUND, activeTier)
    val showAudioCache = CaregiverTierPolicy.isVisibleInTier(SettingCardId.AUDIO_CACHE, activeTier)
    val showSmartGreekGrammar = CaregiverTierPolicy.isVisibleInTier(SettingCardId.SMART_GREEK_GRAMMAR, activeTier)
    val showLongPressWordForms = CaregiverTierPolicy.isVisibleInTier(SettingCardId.LONG_PRESS_WORD_FORMS, activeTier)
    val showDeviceAlerts = CaregiverTierPolicy.isVisibleInTier(SettingCardId.DEVICE_ALERTS, activeTier)
    val showAdvancedAudio = CaregiverTierPolicy.isVisibleInTier(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW, activeTier)
    val expandAdvancedByDefault = CaregiverLockPolicy.isAdvancedExpandedByDefault(caregiverPreset)

    Column(modifier = Modifier.fillMaxWidth()) {
        if (pocketFallbackNotice != null) {
            PocketRuntimeFallbackBanner(
                notice = pocketFallbackNotice,
                onDismiss = onDismissPocketFallbackNotice
            )
        }

        // 1. Voice Engine & Packs Card (T15 single-engine panel preserved)
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_voice_engine),
            isFirstSection = true,
            modifier = Modifier.settingsFocusTarget(SettingCardId.SPEECH_ENGINE, cornerRadius = 16.dp)
        ) {
            SpeechEngineSelectorCard(
                activeEngineId = activeEngineId,
                visibleEngineId = visibleEngineId,
                supertonicInstalled = supertonicPackState.isInstalled,
                pocketInstalled = pocketPackState.isInstalled,
                pocketEnglishInstalled = pocketEnglishPackState.isInstalled,
                isPocketRamEligible = isPocketRamEligible,
                pocketRuntimeFallbackActive = pocketFallbackNotice != null,
                onViewEngine = { viewedEngineId = it },
                onSelectSpeechEngine = onSelectSpeechEngine
            )
            SettingsRowDivider()
            when (visibleEngineId) {
                SpeechEngineId.SYSTEM -> SystemVoicePanel(
                    isActiveEngine = activeEngineId == SpeechEngineId.SYSTEM,
                    voiceStatus = voiceStatus,
                    availableVoices = availableVoices,
                    selectedVoiceName = selectedVoiceName,
                    availableEnglishVoices = availableEnglishVoices,
                    selectedEnglishVoiceName = selectedEnglishVoiceName,
                    onSelectVoice = onSelectVoice,
                    onSelectEnglishVoice = onSelectEnglishVoice,
                    onTestVoice = {
                        if (activeEngineId != SpeechEngineId.SYSTEM) {
                            onSelectSpeechEngine(SpeechEngineId.SYSTEM)
                        }
                        onTestGreekVoice()
                    },
                    onTestEnglishVoice = {
                        if (activeEngineId != SpeechEngineId.SYSTEM) {
                            onSelectSpeechEngine(SpeechEngineId.SYSTEM)
                        }
                        onTestEnglishVoice()
                    }
                )

                SpeechEngineId.SUPERTONIC -> NeuralEnginePanel(
                    title = stringResource(R.string.voice_pack_supertonic_title),
                    licenseNotice = stringResource(R.string.voice_pack_supertonic_notice),
                    bilingualRoutingNote = stringResource(R.string.voice_pack_supertonic_bilingual_note),
                    downloadButtonLabel = stringResource(R.string.voice_pack_supertonic_download),
                    approxSizeLabel = "~139 MB",
                    packState = supertonicPackState,
                    isRamEligible = true,
                    ramGateReason = null,
                    isActiveEngine = activeEngineId == SpeechEngineId.SUPERTONIC,
                    selectedVoiceLabel = SupertonicSpeakerPresets.labelFor(neuralSpeakerId),
                    pickerLabel = stringResource(R.string.voice_pack_supertonic_picker_label),
                    voiceOptions = SupertonicSpeakerPresets.presets.map { it.sid.toString() to it.label },
                    lastLatency = lastLatency?.takeIf { it.engineId == SpeechEngineId.SUPERTONIC },
                    prewarmProgress = prewarmProgress.takeIf { activeEngineId == SpeechEngineId.SUPERTONIC },
                    onSelectVoiceKey = { key -> key.toIntOrNull()?.let(onSelectNeuralSpeaker) },
                    onStartDownload = { onStartVoicePackDownload(SpeechEngineId.SUPERTONIC) },
                    onCancelDownload = { onCancelVoicePackDownload(SpeechEngineId.SUPERTONIC) },
                    onDeletePack = { onDeleteVoicePack(SpeechEngineId.SUPERTONIC) },
                    onTestVoice = {
                        if (activeEngineId != SpeechEngineId.SUPERTONIC) {
                            onSelectSpeechEngine(SpeechEngineId.SUPERTONIC)
                        }
                        onTestGreekVoice()
                    },
                    onSecondaryTestVoice = {
                        if (activeEngineId != SpeechEngineId.SUPERTONIC) {
                            onSelectSpeechEngine(SpeechEngineId.SUPERTONIC)
                        }
                        onTestEnglishVoice()
                    },
                    secondaryTestButtonLabel = stringResource(R.string.action_test_english_voice)
                )

                SpeechEngineId.POCKET_GREEK -> NeuralEnginePanel(
                    title = stringResource(R.string.voice_pack_pocket_title),
                    licenseNotice = stringResource(R.string.voice_pack_pocket_notice),
                    bilingualRoutingNote = stringResource(R.string.voice_pack_pocket_bilingual_note),
                    downloadButtonLabel = stringResource(R.string.voice_pack_pocket_download),
                    approxSizeLabel = "~207 MB",
                    packState = pocketPackState,
                    isRamEligible = isPocketRamEligible,
                    ramGateReason = if (isPocketRamEligible) null else stringResource(R.string.voice_pack_ram_gate),
                    isActiveEngine = activeEngineId == SpeechEngineId.POCKET_GREEK,
                    selectedVoiceLabel = PocketVoicePresets.labelFor(pocketVoiceId),
                    pickerLabel = stringResource(R.string.voice_pack_pocket_picker_label),
                    voiceOptions = PocketVoicePresets.presets.map { it.voiceId to it.label },
                    lastLatency = lastLatency?.takeIf { it.engineId == SpeechEngineId.POCKET_GREEK },
                    prewarmProgress = prewarmProgress.takeIf { activeEngineId == SpeechEngineId.POCKET_GREEK },
                    onSelectVoiceKey = onSelectPocketVoice,
                    onStartDownload = { onStartVoicePackDownload(SpeechEngineId.POCKET_GREEK) },
                    onCancelDownload = { onCancelVoicePackDownload(SpeechEngineId.POCKET_GREEK) },
                    onDeletePack = { onDeleteVoicePack(SpeechEngineId.POCKET_GREEK) },
                    onTestVoice = {
                        if (activeEngineId != SpeechEngineId.POCKET_GREEK) {
                            onSelectSpeechEngine(SpeechEngineId.POCKET_GREEK)
                        }
                        onTestGreekVoice()
                    }
                )

                SpeechEngineId.POCKET_ENGLISH -> NeuralEnginePanel(
                    title = stringResource(R.string.voice_pack_pocket_en_title),
                    licenseNotice = stringResource(R.string.voice_pack_pocket_en_notice),
                    bilingualRoutingNote = stringResource(R.string.voice_pack_pocket_en_bilingual_note),
                    downloadButtonLabel = stringResource(R.string.voice_pack_pocket_en_download),
                    approxSizeLabel = "~195 MB",
                    packState = pocketEnglishPackState,
                    isRamEligible = isPocketRamEligible,
                    ramGateReason = if (isPocketRamEligible) null else stringResource(R.string.voice_pack_ram_gate),
                    isActiveEngine = activeEngineId == SpeechEngineId.POCKET_ENGLISH ||
                        (activeEngineId == SpeechEngineId.POCKET_GREEK && pocketEnglishPackState.isInstalled),
                    selectedVoiceLabel = PocketEnglishVoicePresets.labelFor(pocketEnglishVoiceId),
                    pickerLabel = stringResource(R.string.voice_pack_pocket_en_picker_label),
                    voiceOptions = PocketEnglishVoicePresets.pickerPresets.map { it.voiceId to it.label },
                    lastLatency = lastLatency?.takeIf { it.engineId == SpeechEngineId.POCKET_ENGLISH },
                    prewarmProgress = prewarmProgress.takeIf { activeEngineId == SpeechEngineId.POCKET_ENGLISH },
                    onSelectVoiceKey = onSelectPocketEnglishVoice,
                    onStartDownload = { onStartVoicePackDownload(SpeechEngineId.POCKET_ENGLISH) },
                    onCancelDownload = { onCancelVoicePackDownload(SpeechEngineId.POCKET_ENGLISH) },
                    onDeletePack = { onDeleteVoicePack(SpeechEngineId.POCKET_ENGLISH) },
                    onTestVoice = {
                        if (!SpeechEngineId.isPocket(activeEngineId)) {
                            onSelectSpeechEngine(SpeechEngineId.POCKET_ENGLISH)
                        }
                        onTestEnglishVoice()
                    },
                    testButtonLabel = stringResource(R.string.action_test_english_voice)
                )
            }
            SettingsRowDivider()
            SettingsHelperNoteRow(
                text = stringResource(R.string.voice_custom_pronunciation_note),
                modifier = Modifier.settingsFocusTarget(SettingCardId.PRONUNCIATION_CUSTOM_SPEECH)
            )
        }

        // 2. Speech Tuning Card
        SettingsSectionCard(
            title = stringResource(R.string.settings_card_speech_tuning)
        ) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.settingsFocusTarget(SettingCardId.SPEECH_RATE_PITCH)
            ) {
                SpeechRatePitchSettingsCard(
                    speechRate = speechRate,
                    speechPitch = speechPitch,
                    onSpeechRateChange = onSpeechRateChange,
                    onSpeechPitchChange = onSpeechPitchChange,
                    onResetSpeechTuning = onResetSpeechTuning
                )
            }
        }

        // 2b. Greek Grammar & Word Forms Card (Tier 2: Smart Greek Grammar; Tier 3: + Long-Press Word Forms)
        if (showSmartGreekGrammar || showLongPressWordForms) {
            val isLongPressPausedByHoldMode = GreekWordFormsProvider.isSuppressedByTouchMode(touchActivationMode)
            SettingsSectionCard(
                title = stringResource(R.string.settings_card_greek_grammar)
            ) {
                if (showSmartGreekGrammar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .settingsFocusTarget(SettingCardId.SMART_GREEK_GRAMMAR)
                    ) {
                        SettingsSwitchRow(
                            title = stringResource(R.string.voice_smart_greek_grammar_title),
                            subtitle = stringResource(R.string.voice_smart_greek_grammar_desc),
                            checked = smartGreekGrammarEnabled,
                            onCheckedChange = onSmartGreekGrammarChange
                        )
                        Text(
                            text = stringResource(R.string.voice_smart_greek_grammar_tip),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        )
                    }
                }
                if (showLongPressWordForms) {
                    if (showSmartGreekGrammar) SettingsRowDivider()
                    SettingsSwitchRow(
                        title = stringResource(R.string.voice_long_press_word_forms_title),
                        subtitle = if (isLongPressPausedByHoldMode) {
                            "${stringResource(R.string.voice_long_press_word_forms_desc)} ${stringResource(R.string.voice_long_press_word_forms_dwell_paused)}"
                        } else {
                            stringResource(R.string.voice_long_press_word_forms_desc)
                        },
                        checked = longPressWordFormsEnabled,
                        onCheckedChange = onLongPressWordFormsChange,
                        modifier = Modifier.settingsFocusTarget(SettingCardId.LONG_PRESS_WORD_FORMS)
                    )
                }
            }
        }

        // 3. Sounds & Alerts Card (Tier 2: Folder Sound; Tier 3: + Device Alerts)
        if (showFolderSounds || showDeviceAlerts) {
            SettingsSectionCard(
                title = stringResource(R.string.settings_card_sounds_alerts)
            ) {
                if (showFolderSounds) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.voice_folder_nav_sound_title),
                        subtitle = stringResource(R.string.voice_folder_nav_sound_desc),
                        checked = folderNavSoundEnabled,
                        onCheckedChange = onFolderNavSoundChange,
                        modifier = Modifier.settingsFocusTarget(SettingCardId.FOLDER_NAV_SOUND)
                    )
                }
                if (showDeviceAlerts) {
                    if (showFolderSounds) SettingsRowDivider()
                    SettingsSwitchRow(
                        title = stringResource(R.string.board_device_alerts_title),
                        subtitle = stringResource(R.string.board_device_alerts_desc),
                        checked = deviceAlertsEnabled,
                        onCheckedChange = onDeviceAlertsEnabledChange,
                        modifier = Modifier.settingsFocusTarget(SettingCardId.DEVICE_ALERTS)
                    )
                }
            }
        }

        // 3b. Audio Cache Card (Tier 2+: split out of Advanced so non-advanced caregivers can find it)
        if (showAudioCache) {
            SettingsSectionCard(
                title = stringResource(R.string.settings_card_audio_cache)
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.settingsFocusTarget(SettingCardId.AUDIO_CACHE)
                ) {
                    AudioCacheSettingsCard(
                        cacheSizeBytes = cacheSizeBytes,
                        onClearAudioCache = onClearAudioCache
                    )
                }
            }
        }

        // 4. Tier 3 (Experienced / Pro): Dual-Channel Audio Preview
        if (showAdvancedAudio) {
            val context = LocalContext.current
            val headsetConnected = remember(dualChannelAudioPreviewEnabled) {
                DualChannelAudioRouter.hasConnectedHeadset(DualChannelAudioRouter.queryOutputDevices(context))
            }
            AdvancedSectionAccordion(
                title = stringResource(R.string.settings_adv_audio_title),
                initiallyExpanded = expandAdvancedByDefault,
                associatedCardIds = setOf(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW)
            ) {
                SettingsSwitchRow(
                    title = null,
                    subtitle = if (dualChannelAudioPreviewEnabled) {
                        val statusRes = if (headsetConnected) {
                            R.string.voice_dual_channel_status_connected
                        } else {
                            R.string.voice_dual_channel_status_no_headset
                        }
                        "${stringResource(R.string.voice_dual_channel_desc)} ${stringResource(statusRes)}"
                    } else {
                        stringResource(R.string.voice_dual_channel_desc)
                    },
                    checked = dualChannelAudioPreviewEnabled,
                    onCheckedChange = onDualChannelAudioPreviewChange,
                    modifier = Modifier.settingsFocusTarget(SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW)
                )
            }
        }
    }
}

@Composable
private fun PocketRuntimeFallbackBanner(
    notice: PocketFallbackNotice,
    onDismiss: () -> Unit
) {
    val fallbackName = when (notice.fallbackEngineId) {
        SpeechEngineId.SUPERTONIC -> stringResource(R.string.voice_engine_supertonic)
        else -> stringResource(R.string.voice_engine_system)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.voice_pack_fallback_notice_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = stringResource(R.string.voice_pack_fallback_notice_body, fallbackName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.whats_new_dismiss))
                }
            }
        }
    }
}

@Composable
internal fun PronunciationCustomSpeechCard(
    onEnterEditMode: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    ActionSettingsCard(
        title = stringResource(R.string.voice_pronunciation_card_title),
        subtitle = stringResource(R.string.voice_pronunciation_card_desc),
        tabBadgeRes = tabBadgeRes,
        onJumpToTab = onJumpToTab
    ) { buttonModifier ->
        FilledTonalButton(onClick = onEnterEditMode, modifier = buttonModifier) {
            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.board_enter_edit_mode))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeechEngineSelectorCard(
    activeEngineId: String,
    visibleEngineId: String,
    supertonicInstalled: Boolean,
    pocketInstalled: Boolean,
    pocketEnglishInstalled: Boolean = false,
    isPocketRamEligible: Boolean,
    pocketRuntimeFallbackActive: Boolean = false,
    onViewEngine: (String) -> Unit,
    onSelectSpeechEngine: (String) -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        val engineTabs = listOf(
            SpeechEngineId.SYSTEM to R.string.voice_engine_system,
            SpeechEngineId.SUPERTONIC to R.string.voice_engine_supertonic,
            SpeechEngineId.POCKET_GREEK to R.string.voice_engine_pocket,
            SpeechEngineId.POCKET_ENGLISH to R.string.voice_engine_pocket_en
        )
        val onSelectTab: (String) -> Unit = { engineId ->
            onViewEngine(engineId)
            if (VoiceEngineTabPolicy.shouldActivateOnSelect(
                    engineId = engineId,
                    isSupertonicInstalled = supertonicInstalled,
                    isPocketInstalled = pocketInstalled,
                    isPocketRamEligible = isPocketRamEligible,
                    isPocketEnglishInstalled = pocketEnglishInstalled,
                    pocketRuntimeFallbackActive = pocketRuntimeFallbackActive
                )
            ) {
                onSelectSpeechEngine(engineId)
            }
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth < 420.dp) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    engineTabs.chunked(2).forEach { rowTabs ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowTabs.forEach { (engineId, labelRes) ->
                                FilterChip(
                                    selected = visibleEngineId == engineId,
                                    onClick = { onSelectTab(engineId) },
                                    colors = settingsFilterChipColors(),
                                    border = settingsFilterChipBorder(selected = visibleEngineId == engineId),
                                    label = {
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.labelMedium,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            softWrap = true,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            } else {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    engineTabs.forEachIndexed { idx, (engineId, labelRes) ->
                        SegmentedButton(
                            selected = visibleEngineId == engineId,
                            onClick = { onSelectTab(engineId) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = engineTabs.size),
                            colors = settingsSegmentedButtonColors(),
                            icon = {}
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SpeechRatePitchSettingsCard(
    speechRate: Float,
    speechPitch: Float,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onResetSpeechTuning: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.voice_tuning_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onResetSpeechTuning,
                enabled = speechRate != TtsSpeaker.DEFAULT_SPEECH_RATE ||
                    speechPitch != TtsSpeaker.DEFAULT_SPEECH_PITCH
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.action_reset))
            }
        }

        SpeechSliderRow(
            label = stringResource(R.string.voice_rate_label),
            value = speechRate,
            valueRange = TtsSpeaker.MIN_SPEECH_RATE..TtsSpeaker.MAX_SPEECH_RATE,
            steps = 15,
            onValueChange = onSpeechRateChange
        )
        SpeechSliderRow(
            label = stringResource(R.string.voice_pitch_label),
            value = speechPitch,
            valueRange = TtsSpeaker.MIN_SPEECH_PITCH..TtsSpeaker.MAX_SPEECH_PITCH,
            steps = 9,
            onValueChange = onSpeechPitchChange
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AudioCacheSettingsCard(
    cacheSizeBytes: Long,
    onClearAudioCache: () -> Unit,
    @StringRes tabBadgeRes: Int? = null,
    onJumpToTab: (() -> Unit)? = null
) {
    SettingsCard(tabBadgeRes = tabBadgeRes, onJumpToTab = onJumpToTab) {
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val cacheMb = (cacheSizeBytes / (1024.0 * 1024.0)).toFloat()
            Text(
                text = stringResource(R.string.voice_cache_label, cacheMb),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(end = 12.dp)
            )
            OutlinedButton(
                onClick = onClearAudioCache,
                modifier = Modifier.align(Alignment.CenterVertically)
            ) {
                Text(stringResource(R.string.voice_cache_clear))
            }
        }
    }
}

@Composable
private fun SpeechSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = String.format(Locale.US, "%.2fx", value),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun ActiveBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            text = stringResource(R.string.status_active),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

internal fun formatBytes(bytes: Long, unknownLabel: String): String {
    if (bytes <= 0L) return unknownLabel
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.1f GB", gb)
    } else {
        val mb = bytes / (1024.0 * 1024.0)
        String.format(Locale.US, "%.1f MB", mb)
    }
}
