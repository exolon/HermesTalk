package org.hermestalk.aac

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.hermestalk.aac.audio.GreekTtsEngine
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.ui.screen.CommunicatorScreen
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.theme.HermesTalkTheme

class MainActivity : ComponentActivity() {

    private lateinit var ttsEngine: GreekTtsEngine
    private lateinit var repository: BoardsetRepository

    private val viewModel: CommunicatorViewModel by viewModels {
        CommunicatorViewModel.factory(
            loadBoardset = { repository.loadActiveBoardset() },
            ttsSpeaker = ttsEngine
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Default landscape orientation lock on tablets; phones retain portrait opt-in (SPEC 1.2)
        if (resources.configuration.smallestScreenWidthDp >= 600) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

        enableEdgeToEdge()

        repository = BoardsetRepository(applicationContext)
        ttsEngine = GreekTtsEngine(applicationContext)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            HermesTalkTheme(darkTheme = uiState.settings.darkTheme) {
                CommunicatorScreen(
                    uiState = uiState,
                    onTileTapped = viewModel::onTileTapped,
                    onNavigateBack = viewModel::navigateBack,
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
                    onTestGreekVoice = viewModel::testGreekVoice
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::ttsEngine.isInitialized) {
            viewModel.refreshVoiceStatus()
        }
    }

    override fun onDestroy() {
        if (::ttsEngine.isInitialized) {
            ttsEngine.shutdown()
        }
        super.onDestroy()
    }
}
