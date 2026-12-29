package org.hermestalk.aac.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    @SerialName("schema_version") val schemaVersion: String = "0.1",
    val id: String,
    val name: String = "Default Profile",
    @SerialName("caregiver_preset") val caregiverPreset: String = "first_time",
    @SerialName("paging_mode") val pagingMode: String? = null,
    @SerialName("scroll_sensitivity") val scrollSensitivity: String = "standard",
    @SerialName("speech_engine_id") val speechEngineId: String = "system",
    @SerialName("neural_speaker_id") val neuralSpeakerId: Int = 0,
    @SerialName("pocket_voice_id") val pocketVoiceId: String = "athina",
    @SerialName("pocket_english_voice_id") val selectedPocketEnglishVoice: String = "alba",
    @SerialName("tts_voice_name") val ttsVoiceName: String? = null,
    @SerialName("tts_english_voice_name") val ttsEnglishVoiceName: String? = null,
    @SerialName("active_starter_id") val activeStarterId: String = "starter_el_l2_4x5",
    @SerialName("last_applied_symbol_pack_id") val lastAppliedSymbolPackId: String? = null,
    @SerialName("theme_mode") val themeMode: String? = null,
    @SerialName("dark_theme") val legacyDarkTheme: Boolean? = null,
    @SerialName("oled_true_black") val oledTrueBlack: Boolean = false,
    @SerialName("fitzgerald_color_mode") val fitzgeraldColorMode: String = "accent_band",
    @SerialName("full_screen_hide_status_bar") val fullScreenHideStatusBar: Boolean = true,
    @SerialName("folder_nav_sound_enabled") val folderNavSoundEnabled: Boolean = true,
    @SerialName("soft_tap_click_enabled") val softTapClickEnabled: Boolean = false,
    @SerialName("keyboard_layout") val keyboardLayout: String = "qwerty",
    @SerialName("keyboard_mode") val keyboardMode: String = "typing",
    @SerialName("keyboard_speak_word_on_space") val keyboardSpeakWordOnSpace: Boolean = true,
    @SerialName("keyboard_uppercase_keycaps") val keyboardUppercaseKeycaps: Boolean = true,
    @SerialName("modeling_halo_enabled") val modelingHaloEnabled: Boolean = false,
    @SerialName("show_strip_share_button") val showStripShareButton: Boolean = false,
    @SerialName("message_strip_height_preset") val messageStripHeightPreset: String = "standard",
    // Raw default is false so existing persisted profiles upgrading from <=Build 43 preserve OFF;
    // fresh installs seed true explicitly in BoardsetRepository.ensureProfileSeeded() (F92).
    @SerialName("big_folder_back_tile") val bigFolderBackTileEnabled: Boolean = false,
    @SerialName("show_folder_header_back_pill") val showFolderHeaderBackPillWithBigTile: Boolean = false,
    // Raw default is true so existing persisted profiles upgrading from <=Build 47 preserve ON;
    // fresh installs seed false explicitly in BoardsetRepository.ensureProfileSeededLocked().
    @SerialName("sentence_history_enabled") val sentenceHistoryEnabled: Boolean = true,
    @SerialName("device_alerts_enabled") val deviceAlertsEnabled: Boolean = true,
    @SerialName("drive_auto_check_wifi_only") val driveAutoCheckWifiOnly: Boolean = true,
    @SerialName("keyguard_fixed_geometry") val keyguardFixedGeometry: Boolean = false,
    @SerialName("caregiver_auto_relock_minutes") val caregiverAutoRelockMinutes: Int = 0,
    @SerialName("dual_channel_audio_preview") val dualChannelAudioPreviewEnabled: Boolean = false,
    @SerialName("long_press_word_forms_enabled") val longPressWordFormsEnabled: Boolean = false,
    @SerialName("pointer_hover_highlight_enabled") val pointerHoverHighlightEnabled: Boolean = true,
    @SerialName("hover_dwell_activation_enabled") val hoverDwellActivationEnabled: Boolean = false,
    @SerialName("hover_dwell_duration_ms") val hoverDwellDurationMs: Int = 1000,
    @SerialName("hover_saccade_grace_ms") val hoverSaccadeGraceMs: Int = 120,
    // Defaults true so legacy Builds 1-13 upgrades never interrupt existing users; fresh installs set false explicitly.
    @SerialName("onboarding_completed") val onboardingCompleted: Boolean = true,
    // Defaults true so upgrades never nag veteran caregivers; fresh installs set false until first lock unlock or dismiss.
    @SerialName("has_unlocked_settings_once") val hasUnlockedSettingsOnce: Boolean = true,
    // Defaults 0 so existing upgrades trigger the offline "What's New" card once; fresh installs seed BuildConfig.VERSION_CODE.
    @SerialName("last_seen_version_code") val lastSeenVersionCode: Int = 0,
    val lock: CaregiverLockConfig = CaregiverLockConfig(),
    val tts: TtsConfig = TtsConfig(),
    val touch: TouchConfig = TouchConfig(),
    val defaults: ProfileDefaults = ProfileDefaults(),
    @SerialName("access_flags") val accessFlags: AccessFlags = AccessFlags()
)

@Serializable
data class CaregiverLockConfig(
    val method: String = "hold",
    @SerialName("pin_hash") val pinHash: String? = null,
    @SerialName("hold_ms") val holdMs: Int = 2000,
    @SerialName("require_lock") val requireLock: Boolean = true
)

@Serializable
data class TtsConfig(
    val engine: String = "android_system",
    @SerialName("voice_id") val voiceId: String? = "el-GR-default",
    val rate: Float = 1.0f,
    val pitch: Float = 1.0f
)

@Serializable
data class TouchConfig(
    @SerialName("activate_on_release") val activateOnRelease: Boolean = false,
    @SerialName("activation_mode") val activationMode: String? = null,
    @SerialName("hold_delay_ms") val holdDelayMs: Int = 0,
    @SerialName("hold_duration_ms") val holdDurationMs: Int = 400,
    @SerialName("debounce_ms") val debounceMs: Int = 150
)

@Serializable
data class ProfileDefaults(
    @SerialName("speak_on_tap") val speakOnTap: Boolean = true,
    @SerialName("auto_return") val autoReturn: Boolean = true,
    @SerialName("auto_inflect") val autoInflect: Boolean = true,
    @SerialName("text_position") val textPosition: String = "below",
    @SerialName("orientation_lock") val orientationLock: String = "landscape",
    @SerialName("layout_geometry") val layoutGeometry: LayoutGeometry = LayoutGeometry()
)

@Serializable
data class LayoutGeometry(
    @SerialName("cell_gap_dp") val cellGapDp: Int = 8,
    @SerialName("grid_padding_dp") val gridPaddingDp: Int = 12
)

@Serializable
data class AccessFlags(
    @SerialName("t2l_enabled") val t2lEnabled: Boolean = false,
    @SerialName("highlight_spoken_word") val highlightSpokenWord: Boolean = true,
    @SerialName("cvi_theme") val cviTheme: Boolean = false,
    @SerialName("auditory_preview") val auditoryPreview: Boolean = false,
    @SerialName("min_volume_floor") val minVolumeFloor: Float = 0.25f,
    @SerialName("reduced_motion") val reducedMotion: Boolean = false,
    @SerialName("logging_opt_in") val loggingOptIn: Boolean = false
)
