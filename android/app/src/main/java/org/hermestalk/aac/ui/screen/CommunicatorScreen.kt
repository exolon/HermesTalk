package org.hermestalk.aac.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.ui.components.FlippedBannerOverlay
import org.hermestalk.aac.ui.components.FringeGridPane
import org.hermestalk.aac.ui.components.MessageStrip
import org.hermestalk.aac.ui.components.PinnedCorePane
import org.hermestalk.aac.ui.state.CommunicatorUiState
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.PagingMode

@Composable
fun CommunicatorScreen(
    uiState: CommunicatorUiState,
    onTileTapped: (ObfButton, ObfBoard, Boolean) -> Unit,
    onNavigateBack: () -> Unit,
    onBoardPageChanged: (String, Int) -> Unit,
    onSpeakStrip: () -> Unit,
    onStopSpeaking: () -> Unit,
    onBackspace: () -> Unit,
    onClearStrip: () -> Unit,
    onUndoClear: () -> Unit,
    onToggleFlipBanner: () -> Unit,
    onDismissFlipBanner: () -> Unit,
    onOpenCaregiverSheet: () -> Unit,
    onCloseCaregiverSheet: () -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onLabelPositionChange: (LabelPosition) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onAutoReturnChange: (Boolean) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onSelectGreekVoice: (String) -> Unit,
    onSelectSpeechEngine: (String) -> Unit,
    onSelectNeuralSpeaker: (Int) -> Unit,
    onSelectPocketVoice: (String) -> Unit,
    onStartVoicePackDownload: (String) -> Unit,
    onCancelVoicePackDownload: (String) -> Unit,
    onDeleteVoicePack: (String) -> Unit,
    onClearAudioCache: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onResetSpeechTuning: () -> Unit,
    onTestGreekVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val boardset = uiState.boardset
    val currentBoard = uiState.currentBoard
    val pinnedCore = uiState.pinnedCoreBoard
    val holdDurationMs = boardset?.profile?.lock?.holdMs ?: 2000

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .systemGestureExclusion()
    ) {
        when {
            uiState.isLoading -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    CircularProgressIndicator()
                }
            }

            uiState.errorMessage != null || boardset == null || currentBoard == null -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Text(
                        text = uiState.errorMessage ?: "Unable to load boardset.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            else -> {
                val outerPadding = (currentBoard.extHermesLayoutGeometry?.gridPaddingDp ?: 12).dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(outerPadding)
                ) {
                    // Top Message Strip + subtle corner Caregiver Hold-to-Unlock button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MessageStrip(
                            stripState = uiState.stripState,
                            isSpeaking = uiState.isSpeaking,
                            activeSpokenWordIndex = uiState.activeSpokenWordIndex,
                            boardsetDir = boardset.boardsetDir,
                            onSpeak = onSpeakStrip,
                            onStopSpeaking = onStopSpeaking,
                            onBackspace = onBackspace,
                            onClear = onClearStrip,
                            onUndoClear = onUndoClear,
                            onToggleFlipBanner = onToggleFlipBanner,
                            modifier = Modifier.weight(1f)
                        )

                        CaregiverHoldLockButton(
                            holdDurationMs = holdDurationMs,
                            onUnlocked = onOpenCaregiverSheet
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        val isPortrait = maxHeight > maxWidth

                        if (isPortrait) {
                            // Portrait ergonomics: compact horizontal Pinned Core strip above full-width Fringe Grid
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (pinnedCore != null) {
                                    PinnedCorePane(
                                        coreBoard = pinnedCore,
                                        manifest = boardset.manifest,
                                        styleCatalog = boardset.styles,
                                        boardsetDir = boardset.boardsetDir,
                                        globalLabelPosition = uiState.settings.labelPosition,
                                        onTileTapped = { btn -> onTileTapped(btn, pinnedCore, true) },
                                        isHorizontalStrip = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                FringeGridPane(
                                    board = currentBoard,
                                    isAtHome = uiState.isAtHome,
                                    savedPageIndex = uiState.currentBoardPageIndex,
                                    manifest = boardset.manifest,
                                    styleCatalog = boardset.styles,
                                    boardsetDir = boardset.boardsetDir,
                                    pagingMode = uiState.settings.pagingMode,
                                    globalLabelPosition = uiState.settings.labelPosition,
                                    onTileTapped = { btn -> onTileTapped(btn, currentBoard, false) },
                                    onNavigateBack = onNavigateBack,
                                    onPageChanged = { pageIdx ->
                                        onBoardPageChanged(currentBoard.id, pageIdx)
                                    },
                                    isPortrait = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        } else {
                            // Wide/horizontal layout unchanged: Pinned Core (left) + Fringe Grid (right)
                            Row(modifier = Modifier.fillMaxSize()) {
                                if (pinnedCore != null) {
                                    PinnedCorePane(
                                        coreBoard = pinnedCore,
                                        manifest = boardset.manifest,
                                        styleCatalog = boardset.styles,
                                        boardsetDir = boardset.boardsetDir,
                                        globalLabelPosition = uiState.settings.labelPosition,
                                        onTileTapped = { btn -> onTileTapped(btn, pinnedCore, true) },
                                        isHorizontalStrip = false,
                                        modifier = Modifier
                                            .weight(0.32f)
                                            .fillMaxHeight()
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                }

                                FringeGridPane(
                                    board = currentBoard,
                                    isAtHome = uiState.isAtHome,
                                    savedPageIndex = uiState.currentBoardPageIndex,
                                    manifest = boardset.manifest,
                                    styleCatalog = boardset.styles,
                                    boardsetDir = boardset.boardsetDir,
                                    pagingMode = uiState.settings.pagingMode,
                                    globalLabelPosition = uiState.settings.labelPosition,
                                    onTileTapped = { btn -> onTileTapped(btn, currentBoard, false) },
                                    onNavigateBack = onNavigateBack,
                                    onPageChanged = { pageIdx ->
                                        onBoardPageChanged(currentBoard.id, pageIdx)
                                    },
                                    isPortrait = false,
                                    modifier = Modifier
                                        .weight(if (pinnedCore != null) 0.68f else 1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }
        }

        if (uiState.isBannerFlipped && uiState.stripState.items.isNotEmpty()) {
            FlippedBannerOverlay(
                items = uiState.stripState.items,
                isSpeaking = uiState.isSpeaking,
                onReplay = onSpeakStrip,
                onStopSpeaking = onStopSpeaking,
                onDismiss = onDismissFlipBanner
            )
        }

        if (uiState.isCaregiverSheetOpen) {
            CaregiverQuickSheet(
                settings = uiState.settings,
                voiceStatus = uiState.voiceStatus,
                availableVoices = uiState.availableGreekVoices,
                selectedVoiceName = uiState.selectedVoiceName,
                supertonicPackState = uiState.supertonicPackState,
                pocketPackState = uiState.pocketPackState,
                isPocketRamEligible = uiState.isPocketRamEligible,
                prewarmProgress = uiState.prewarmProgress,
                cacheSizeBytes = uiState.cacheSizeBytes,
                lastLatency = uiState.lastSynthesisLatency,
                onDismiss = onCloseCaregiverSheet,
                onPagingModeChange = onPagingModeChange,
                onLabelPositionChange = onLabelPositionChange,
                onSpeakOnTapChange = onSpeakOnTapChange,
                onAutoReturnChange = onAutoReturnChange,
                onDarkThemeChange = onDarkThemeChange,
                onSelectVoice = onSelectGreekVoice,
                onSelectSpeechEngine = onSelectSpeechEngine,
                onSelectNeuralSpeaker = onSelectNeuralSpeaker,
                onSelectPocketVoice = onSelectPocketVoice,
                onStartVoicePackDownload = onStartVoicePackDownload,
                onCancelVoicePackDownload = onCancelVoicePackDownload,
                onDeleteVoicePack = onDeleteVoicePack,
                onClearAudioCache = onClearAudioCache,
                onSpeechRateChange = onSpeechRateChange,
                onSpeechPitchChange = onSpeechPitchChange,
                onResetSpeechTuning = onResetSpeechTuning,
                onTestGreekVoice = onTestGreekVoice
            )
        }
    }
}

/**
 * Unobtrusive corner Caregiver Lock requiring a continuous 2-second hold
 * to prevent accidental activation by young communicators (SPEC 1.8).
 */
@Composable
private fun CaregiverHoldLockButton(
    holdDurationMs: Int,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var holdProgress by remember { mutableFloatStateOf(0f) }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = modifier
            .size(44.dp)
            .semantics { contentDescription = "Κλείδωμα Φροντιστή — κρατήστε πατημένο 2 δευτερόλεπτα" }
            .pointerInput(holdDurationMs) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val totalMs = holdDurationMs.coerceAtLeast(500).toLong()
                    val stepMs = 40L
                    val timerJob = scope.launch {
                        var elapsed = 0L
                        while (elapsed < totalMs) {
                            delay(stepMs)
                            elapsed += stepMs
                            holdProgress = (elapsed.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                        }
                        holdProgress = 0f
                        onUnlocked()
                    }
                    waitForUpOrCancellation()
                    timerJob.cancel()
                    holdProgress = 0f
                }
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (holdProgress > 0f) {
                CircularProgressIndicator(
                    progress = { holdProgress },
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(40.dp)
                )
            }
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
