package org.hermestalk.aac

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.hermestalk.aac.audio.SpeechCoordinator
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.ui.screen.CommunicatorScreen
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.theme.HermesTalkTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CommunicatorViewModel by viewModels {
        val repository = BoardsetRepository(applicationContext)
        val speechCoordinator = SpeechCoordinator(applicationContext)
        CommunicatorViewModel.factory(
            loadBoardset = { repository.loadActiveBoardset() },
            ttsSpeaker = speechCoordinator,
            saveProfile = { profile -> repository.saveProfile(profile) }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep screenOrientation non-blocking on large screens (sw >= 600dp) so Android 16+
        // tablets rotate gracefully without compatibility letterboxing or state loss (T12).
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            HermesTalkTheme(darkTheme = uiState.settings.darkTheme) {
                CommunicatorScreen(
                    uiState = uiState,
                    onTileTapped = viewModel::onTileTapped,
                    onNavigateBack = viewModel::navigateBack,
                    onBoardPageChanged = viewModel::onBoardPageChanged,
                    onSpeakStrip = viewModel::speakStrip,
                    onStopSpeaking = viewModel::stopSpeaking,
                    onBackspace = viewModel::backspace,
                    onClearStrip = viewModel::clearStrip,
                    onUndoClear = viewModel::undoClear,
                    onToggleFlipBanner = viewModel::toggleFlipBanner,
                    onDismissFlipBanner = viewModel::dismissFlipBanner,
                    onOpenCaregiverSheet = viewModel::openCaregiverSheet,
                    onCloseCaregiverSheet = viewModel::closeCaregiverSheet,
                    onPagingModeChange = viewModel::setPagingMode,
                    onLabelPositionChange = viewModel::setLabelPosition,
                    onSpeakOnTapChange = viewModel::setSpeakOnTap,
                    onAutoReturnChange = viewModel::setAutoReturnEnabled,
                    onDarkThemeChange = viewModel::setDarkTheme,
                    onSelectGreekVoice = viewModel::selectGreekVoice,
                    onSelectSpeechEngine = viewModel::selectSpeechEngine,
                    onSelectNeuralSpeaker = viewModel::selectNeuralSpeaker,
                    onSelectPocketVoice = viewModel::selectPocketVoice,
                    onStartVoicePackDownload = viewModel::startVoicePackDownload,
                    onCancelVoicePackDownload = viewModel::cancelVoicePackDownload,
                    onDeleteVoicePack = viewModel::deleteVoicePack,
                    onClearAudioCache = viewModel::clearAudioCache,
                    onSpeechRateChange = viewModel::setSpeechRate,
                    onSpeechPitchChange = viewModel::setSpeechPitch,
                    onResetSpeechTuning = viewModel::resetSpeechTuning,
                    onTestGreekVoice = viewModel::testGreekVoice
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshVoiceStatus()
    }
}
