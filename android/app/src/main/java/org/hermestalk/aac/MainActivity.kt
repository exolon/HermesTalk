package org.hermestalk.aac

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.hermestalk.aac.audio.SoundPoolFolderSoundPlayer
import org.hermestalk.aac.audio.SpeechCoordinator
import org.hermestalk.aac.audio.TileVoiceRecorder
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.SentenceHistoryReducer
import org.hermestalk.aac.export.BoardPdfExporter
import org.hermestalk.aac.export.MessageCardRenderer
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.media.LocalPhotoStore
import org.hermestalk.aac.security.SensitiveClipboardHelper
import org.hermestalk.aac.symbols.SymbolLibraryCoordinator
import org.hermestalk.aac.ui.components.LocalSymbolBitmapLoader
import org.hermestalk.aac.ui.components.LocalSymbolPacksRevision
import org.hermestalk.aac.ui.components.SquareImageCropperDialog
import org.hermestalk.aac.ui.screen.CommunicatorScreen
import org.hermestalk.aac.ui.state.ApplySystemBarsEffect
import org.hermestalk.aac.ui.state.BoardsetPersistenceOps
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.DeviceLockdownManager
import org.hermestalk.aac.ui.state.LockdownStatus
import org.hermestalk.aac.ui.state.PhotoCaptureDestination
import org.hermestalk.aac.ui.state.StripItem
import org.hermestalk.aac.ui.state.SystemBarVisibilityPolicy
import org.hermestalk.aac.ui.theme.HermesTalkTheme
import org.hermestalk.aac.update.PlayStoreAppUpdateChecker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val viewModel: CommunicatorViewModel by viewModels {
        val repository = BoardsetRepository(applicationContext)
        val speechCoordinator = SpeechCoordinator(applicationContext)
        val symbolCoordinator = SymbolLibraryCoordinator(applicationContext)
        val folderSoundPlayer = SoundPoolFolderSoundPlayer(applicationContext)
        val appUpdateChecker = PlayStoreAppUpdateChecker(applicationContext)
        CommunicatorViewModel.factory(
            loadBoardset = { repository.loadActiveBoardset() },
            ttsSpeaker = speechCoordinator,
            saveProfile = { profile -> repository.saveProfile(profile) },
            symbolLibrary = symbolCoordinator,
            loadTileCustomizations = { repository.loadTileCustomizations() },
            saveTileCustomizations = { customizations -> repository.saveTileCustomizations(customizations) },
            boardsetOps = BoardsetPersistenceOps.fromRepository(repository),
            folderSoundPlayer = folderSoundPlayer,
            loadAutocompleteEngine = { BoardsetRepository.loadGreekAutocompleteEngine(applicationContext) },
            loadPersonalWordFrequencies = { repository.loadPersonalWordFrequencies() },
            savePersonalWordFrequencies = { counts -> repository.savePersonalWordFrequencies(counts) },
            loadSentenceHistory = { repository.loadSentenceHistory() },
            saveSentenceHistory = { history -> repository.saveSentenceHistory(history) },
            deleteOrphanedAudioFile = { relPath -> TileVoiceRecorder.deleteRecordingFile(applicationContext.filesDir, relPath) },
            appUpdateChecker = appUpdateChecker
        )
    }

    private val lockdownStatusState = mutableStateOf(LockdownStatus())
    private val isRecordingTileAudioState = mutableStateOf(false)
    private val micPermissionDeniedState = mutableStateOf(false)
    private val isPdfExportBusyState = mutableStateOf(false)
    private val isShareCardBusyState = mutableStateOf(false)
    private var pendingSharedPdfFile: java.io.File? = null
    private var isAwaitingMicPermission: Boolean = false
    private val tileVoiceRecorder: TileVoiceRecorder by lazy { TileVoiceRecorder(applicationContext) }

    private val sharePdfLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        BoardPdfExporter.deleteExportedFile(pendingSharedPdfFile)
        pendingSharedPdfFile = null
    }

    // Requested lazily ONLY when the caregiver taps Record inside the Tile Editor (F01)
    private val requestMicPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        isAwaitingMicPermission = false
        if (granted) {
            micPermissionDeniedState.value = false
            startTileVoiceRecordingInternal()
        } else {
            micPermissionDeniedState.value = true
        }
    }

    private val pickGalleryPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        viewModel.onGalleryImagePicked(uri?.toString())
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        viewModel.onCameraCaptureResult(success)
    }

    // Storage Access Framework launchers for .obz Export and .obz/.obf Import (Q11)
    private val exportObzLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            contentResolver.openOutputStream(uri)?.let { outStream ->
                viewModel.exportBackupToStream(outStream)
            }
        }
    }

    private val importObzLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            contentResolver.openInputStream(uri)?.let { inStream ->
                viewModel.inspectBackupForImport(inStream)
            }
        }
    }

    // Default Home / Launcher role & settings return launcher (F48)
    private val homeSettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep screenOrientation non-blocking on large screens (sw >= 600dp) so Android 16+
        // tablets rotate gracefully without compatibility letterboxing or state loss (T12).
        enableEdgeToEdge()
        lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
        lifecycleScope.launch(Dispatchers.IO) {
            BoardPdfExporter.pruneStaleExports(applicationContext.cacheDir)
        }
        handleIncomingShareIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lockdownStatus by lockdownStatusState

            LaunchedEffect(Unit) {
                viewModel.launchAppEvents.collect { pkgName ->
                    launchExternalAppSafely(pkgName)
                }
            }

            val systemDark = isSystemInDarkTheme()
            val resolvedDark = uiState.settings.themeMode.resolveDarkTheme(systemDark)
            val shouldHideStatusBar = SystemBarVisibilityPolicy.shouldHideStatusBar(
                fullScreenEnabled = uiState.settings.fullScreenHideStatusBar,
                isCaregiverSettingsOpen = uiState.isCaregiverSheetOpen
            )
            ApplySystemBarsEffect(
                hideStatusBar = shouldHideStatusBar,
                isDarkTheme = resolvedDark
            )

            CompositionLocalProvider(
                LocalSymbolBitmapLoader provides viewModel.symbolBitmapLoader,
                LocalSymbolPacksRevision provides uiState.symbolPacks.revision
            ) {
                HermesTalkTheme(
                    themeMode = uiState.settings.themeMode,
                    oledTrueBlack = uiState.settings.oledTrueBlack
                ) {
                    CommunicatorScreen(
                        uiState = uiState,
                        lockdownStatus = lockdownStatus,
                        onTileTapped = viewModel::onTileTapped,
                        onNavigateBack = viewModel::navigateBack,
                        onBoardPageChanged = viewModel::onBoardPageChanged,
                        onSpeakStrip = viewModel::speakStrip,
                        onStopSpeaking = viewModel::stopSpeaking,
                        onBackspace = viewModel::backspace,
                        onClearStrip = viewModel::clearStrip,
                        onUndoClear = viewModel::undoClear,
                        onToggleSelectStripToken = viewModel::toggleSelectStripToken,
                        onRemoveStripTokenAt = viewModel::removeStripTokenAt,
                        onClearStripTokenSelection = viewModel::clearStripTokenSelection,
                        onToggleFlipBanner = viewModel::toggleFlipBanner,
                        onDismissFlipBanner = viewModel::dismissFlipBanner,
                        onPlayAttentionChime = viewModel::playAttentionChime,
                        onOpenHistorySheet = viewModel::openHistorySheet,
                        onCloseHistorySheet = viewModel::closeHistorySheet,
                        onSpeakHistoryEntry = viewModel::speakAndLoadHistoryEntry,
                        onToggleFavoritePhrase = viewModel::toggleFavoritePhrase,
                        onClearSentenceHistory = viewModel::clearSentenceHistory,
                        onShareHistoryPlainText = { includeRecent ->
                            shareSentenceHistoryPlainText(uiState.sentenceHistory, includeRecent)
                        },
                        onCopyHistoryPhrase = { phrase ->
                            if (SensitiveClipboardHelper.copySensitivePhrase(
                                    context = this@MainActivity,
                                    label = getString(R.string.app_name),
                                    text = phrase
                                )
                            ) {
                                Toast.makeText(
                                    this@MainActivity,
                                    getString(R.string.history_copied_toast),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onOpenCaregiverSheet = {
                            lockdownStatusState.value = DeviceLockdownManager.queryStatus(this@MainActivity)
                            viewModel.openCaregiverSheet()
                        },
                        onUnlockCaregiverAndOpenSettings = {
                            lockdownStatusState.value = DeviceLockdownManager.queryStatus(this@MainActivity)
                            viewModel.unlockCaregiverAndOpenSettings()
                        },
                        onRelockCaregiverSession = viewModel::relockCaregiverSession,
                        onRequireCaregiverLockChange = viewModel::setRequireCaregiverLock,
                        onCaregiverAutoRelockMinutesChange = viewModel::setCaregiverAutoRelockMinutes,
                        onSelectCaregiverTab = viewModel::selectCaregiverTab,
                        onCloseCaregiverSheet = viewModel::closeCaregiverSheet,
                        onEnterEditMode = viewModel::enterEditMode,
                        onExitEditMode = {
                            cancelActiveVoiceRecording()
                            viewModel.exitEditMode()
                        },
                        onExploreModeChange = viewModel::setExploreMode,
                        onSwitchStarterBoardset = viewModel::switchStarterBoardset,
                        onEmptySlotTapped = viewModel::openAddTileSlot,
                        onOpenFolderFromEditSheet = {
                            cancelActiveVoiceRecording()
                            viewModel.openFolderFromEditSheet()
                        },
                        onSaveEditingTileDetails = { label, spoken, styleId, launchPkg, customHex, stayInFolder, seqLines ->
                            cancelActiveVoiceRecording()
                            viewModel.saveEditingTileDetails(label, spoken, styleId, launchPkg, customHex, stayInFolder, seqLines)
                        },
                        isRecordingTileAudio = isRecordingTileAudioState.value,
                        micPermissionDenied = micPermissionDeniedState.value,
                        onStartTileVoiceRecording = ::requestOrStartTileVoiceRecording,
                        onStopTileVoiceRecording = ::stopTileVoiceRecordingAndBind,
                        onPlayTileVoicePreview = viewModel::playEditingTileAudioPreview,
                        onDeleteTileVoiceRecording = viewModel::deleteCustomAudioFromEditingTile,
                        onDeleteEditingTile = {
                            cancelActiveVoiceRecording()
                            viewModel.deleteEditingTile()
                        },
                        onOpenPicturePickerForEditingTile = viewModel::openPicturePickerForEditingTile,
                        onTakePhotoForEditingTile = { launchCameraCapture(PhotoCaptureDestination.EDIT_EXISTING_TILE) },
                        onPickGalleryPhotoForEditingTile = { launchGalleryPick(PhotoCaptureDestination.EDIT_EXISTING_TILE) },
                        onToggleEditingTileVisibility = viewModel::toggleEditingTileVisibility,
                        onDismissTileEditSheet = {
                            cancelActiveVoiceRecording()
                            micPermissionDeniedState.value = false
                            viewModel.dismissTileEditSheet()
                        },
                        onPickPictureForAddDialog = viewModel::openPicturePickerForAddDialog,
                        onTakePhotoForAddDialog = { launchCameraCapture(PhotoCaptureDestination.ADD_NEW_TILE) },
                        onPickGalleryPhotoForAddDialog = { launchGalleryPick(PhotoCaptureDestination.ADD_NEW_TILE) },
                        onClearPictureForAddDialog = viewModel::clearPendingSymbolForAddDialog,
                        onCreateTileAtOpenSlot = viewModel::createTileAtOpenSlot,
                        onDismissAddTileDialog = viewModel::dismissAddTileDialog,
                        onToggleScreenPinning = {
                            lockdownStatusState.value = DeviceLockdownManager.toggleScreenPinning(this@MainActivity)
                        },
                        onEnableDedicatedHome = {
                            val intent = DeviceLockdownManager.prepareEnableHomeModeIntent(this@MainActivity)
                            lockdownStatusState.value = DeviceLockdownManager.queryStatus(this@MainActivity)
                            runCatching { homeSettingsLauncher.launch(intent) }
                        },
                        onSwitchDefaultHomeApp = {
                            runCatching { homeSettingsLauncher.launch(DeviceLockdownManager.homeSettingsIntent()) }
                        },
                        onDisableHomeMode = {
                            DeviceLockdownManager.setHomeAliasEnabled(this@MainActivity, enabled = false)
                            lockdownStatusState.value = DeviceLockdownManager.queryStatus(this@MainActivity)
                        },
                        onExportBackup = {
                            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                            exportObzLauncher.launch("hermestalk-boardset-$stamp.obz")
                        },
                        onImportBackup = {
                            importObzLauncher.launch(arrayOf("*/*"))
                        },
                        isPdfExportBusy = isPdfExportBusyState.value,
                        onExportPdf = { layout, includeSubFolders ->
                            exportPrintableBoardPdf(layout, includeSubFolders)
                        },
                        onConfirmImportBackup = viewModel::confirmPendingImport,
                        onDismissImportPreview = viewModel::dismissImportPreview,
                        onResetToDefaultBoard = viewModel::resetBoardsetToDefault,
                        onApplySymbolPackToBoard = viewModel::applySymbolPackToBoard,
                        onUndoBatchSymbolApply = viewModel::undoBatchSymbolApply,
                        onDismissBatchApplySummary = viewModel::dismissBatchApplySummary,
                        onBrowseSymbols = viewModel::openSymbolBrowser,
                        onSymbolSearchQueryChange = viewModel::updateSymbolSearchQuery,
                        onSymbolPackFilterChange = viewModel::updateSymbolPackFilter,
                        onAssignSymbolToTile = viewModel::assignSymbolToEditingTile,
                        onResetTileSymbol = viewModel::resetEditingTileSymbol,
                        onJumpToSymbolPacks = viewModel::jumpToSymbolPacksFromPicker,
                        onDismissSymbolPicker = viewModel::closeSymbolPicker,
                        onStartSymbolPackDownload = viewModel::startSymbolPackDownload,
                        onCancelSymbolPackDownload = viewModel::cancelSymbolPackDownload,
                        onDeleteSymbolPack = viewModel::deleteSymbolPack,
                        onPagingModeChange = viewModel::setPagingMode,
                        onLabelPositionChange = viewModel::setLabelPosition,
                        onSpeakOnTapChange = viewModel::setSpeakOnTap,
                        onAutoReturnChange = viewModel::setAutoReturnEnabled,
                        onModelingHaloChange = viewModel::setModelingHaloEnabled,
                        onThemeModeChange = viewModel::setThemeMode,
                        onOledTrueBlackChange = viewModel::setOledTrueBlack,
                        onFullScreenChange = viewModel::setFullScreenHideStatusBar,
                        onKeyboardLayoutChange = viewModel::setKeyboardLayout,
                        onKeyboardModeChange = viewModel::setKeyboardMode,
                        onKeyboardSpeakOnSpaceChange = viewModel::setKeyboardSpeakWordOnSpace,
                        onKeyboardUppercaseKeycapsChange = viewModel::setKeyboardUppercaseKeycaps,
                        onToggleKeyboard = viewModel::toggleKeyboard,
                        onKeyboardKeyPressed = viewModel::onKeyboardKeyPressed,
                        onKeyboardSpacePressed = viewModel::onKeyboardSpacePressed,
                        onAutocompleteSuggestionTapped = viewModel::onAutocompleteSuggestionTapped,
                        onQuickPhraseTapped = viewModel::onQuickPhraseTapped,
                        onReplayLearningLetter = viewModel::replayLearningLetter,
                        onToggleKeyboardLayout = viewModel::toggleKeyboardLayout,
                        onToggleKeyboardMode = viewModel::toggleKeyboardMode,
                        onToggleKeyboardLanguage = viewModel::toggleKeyboardLanguage,
                        onAssignSharedPhotoToExistingTile = viewModel::assignSharedPhotoToExistingTile,
                        onCreateTileFromSharedPhoto = viewModel::createTileFromSharedPhoto,
                        onDismissSharedPhotoDialog = viewModel::dismissSharedPhotoDialog,
                        onRunSetupWizard = viewModel::openSetupWizard,
                        onSelectOnboardingStarterLevel = viewModel::selectOnboardingStarterLevel,
                        onTestOnboardingVoice = viewModel::testOnboardingVoice,
                        onCompleteOnboarding = viewModel::completeOnboarding,
                        onSkipOnboarding = viewModel::skipOnboarding,
                        onFolderNavSoundChange = viewModel::setFolderNavSoundEnabled,
                        onSelectGreekVoice = viewModel::selectGreekVoice,
                        onSelectEnglishVoice = viewModel::selectEnglishVoice,
                        onSelectSpeechEngine = viewModel::selectSpeechEngine,
                        onSelectNeuralSpeaker = viewModel::selectNeuralSpeaker,
                        onSelectPocketVoice = viewModel::selectPocketVoice,
                        onSelectPocketEnglishVoice = viewModel::selectPocketEnglishVoice,
                        onStartVoicePackDownload = viewModel::startVoicePackDownload,
                        onCancelVoicePackDownload = viewModel::cancelVoicePackDownload,
                        onDeleteVoicePack = viewModel::deleteVoicePack,
                        onClearAudioCache = viewModel::clearAudioCache,
                        onSpeechRateChange = viewModel::setSpeechRate,
                        onSpeechPitchChange = viewModel::setSpeechPitch,
                        onResetSpeechTuning = viewModel::resetSpeechTuning,
                        onTestGreekVoice = viewModel::testGreekVoice,
                        onTestEnglishVoice = viewModel::testEnglishVoice,
                        onDismissWhatsNewBanner = viewModel::dismissWhatsNewBanner,
                        onCheckForUpdates = viewModel::checkForUpdatesManually,
                        onStartUpdateDownload = { viewModel.startFlexibleAppUpdate(this@MainActivity) },
                        onCompleteAppUpdate = viewModel::completeAppUpdate,
                        onOpenExternalUrl = { url -> openExternalBrowserSafely(url) },
                        onOpenFindWord = viewModel::openFindWord,
                        onDismissFindWord = viewModel::dismissFindWord,
                        onStartGuidedPathway = viewModel::startGuidedPathway,
                        onDismissGuidedPathway = viewModel::dismissGuidedPathway,
                        onOpenQuickAddWord = viewModel::openQuickAddWord,
                        onDismissQuickAddWord = viewModel::dismissQuickAddWord,
                        onQuickAddWordTextChange = viewModel::updateQuickAddWordText,
                        onQuickAddSelectFolder = viewModel::selectQuickAddFolder,
                        onQuickAddSelectSymbol = viewModel::selectQuickAddSymbol,
                        onQuickAddTakePhoto = { launchCameraCapture(PhotoCaptureDestination.QUICK_ADD_WORD) },
                        onQuickAddPickGallery = { launchGalleryPick(PhotoCaptureDestination.QUICK_ADD_WORD) },
                        onQuickAddClearPhoto = viewModel::clearQuickAddPhoto,
                        onQuickAddSelectStyle = viewModel::selectQuickAddStyle,
                        onQuickAddConfirm = { viewModel.confirmQuickAddWord() },
                        onTouchActivationModeChange = viewModel::setTouchActivationMode,
                        onTouchHoldDurationChange = viewModel::setTouchHoldDurationMs,
                        onShowStripShareButtonChange = viewModel::setShowStripShareButton,
                        onDeviceAlertsEnabledChange = viewModel::setDeviceAlertsEnabled,
                        onKeyguardFixedGeometryChange = viewModel::setKeyguardFixedGeometry,
                        onPrivateModeChange = viewModel::setPrivateMode,
                        isShareCardBusy = isShareCardBusyState.value,
                        onShareStripAsText = ::shareComposedPhraseAsText,
                        onShareStripAsCardPng = ::shareComposedPhraseAsCardPng
                    )

                    val activeCrop = uiState.pendingPhotoCrop
                    if (activeCrop != null) {
                        SquareImageCropperDialog(
                            sourceUri = Uri.parse(activeCrop.sourceUriString),
                            onCroppedSaved = { relativePath ->
                                viewModel.onPhotoCropConfirmed(relativePath, activeCrop)
                            },
                            onDismiss = viewModel::dismissPhotoCrop
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mime = intent.type ?: return
        if (!mime.startsWith("image/")) return
        val streamUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
        // Consume intent action so configuration changes do not re-trigger the cropper
        intent.action = null
        viewModel.onIncomingShareImage(streamUri.toString())
    }

    private fun launchGalleryPick(destination: PhotoCaptureDestination) {
        viewModel.prepareGalleryPick(destination)
        runCatching { pickGalleryPhotoLauncher.launch("image/*") }
            .onFailure { viewModel.onGalleryImagePicked(null) }
    }

    private fun launchCameraCapture(destination: PhotoCaptureDestination) {
        runCatching {
            val uri = LocalPhotoStore.createCameraCaptureUri(this)
            viewModel.prepareCameraCapture(uri.toString(), destination)
            takePictureLauncher.launch(uri)
        }.onFailure {
            viewModel.onCameraCaptureResult(false)
        }
    }

    override fun onResume() {
        super.onResume()
        lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
        viewModel.refreshVoiceStatus()
    }

    override fun onStop() {
        cancelActiveVoiceRecording()
        // Automatically lock Edit Mode OFF whenever the app is backgrounded or screen is locked (F44),
        // EXCEPT while waiting for an external Camera/Gallery capture, in-flight photo cropper, or mic permission dialog.
        if (!viewModel.isAwaitingExternalPhotoFlow() && !isAwaitingMicPermission) {
            viewModel.exitEditMode()
        }
        super.onStop()
    }

    private fun requestOrStartTileVoiceRecording() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micPermissionDeniedState.value = false
            startTileVoiceRecordingInternal()
        } else {
            isAwaitingMicPermission = true
            requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startTileVoiceRecordingInternal() {
        viewModel.stopSpeaking()
        val started = tileVoiceRecorder.startRecording()
        isRecordingTileAudioState.value = started
    }

    private fun stopTileVoiceRecordingAndBind() {
        val relativePath = tileVoiceRecorder.stopRecording()
        isRecordingTileAudioState.value = false
        if (relativePath != null) {
            viewModel.assignCustomAudioToEditingTile(relativePath)
        }
    }

    private fun cancelActiveVoiceRecording() {
        if (isRecordingTileAudioState.value || tileVoiceRecorder.isRecording) {
            tileVoiceRecorder.cancelRecording()
            isRecordingTileAudioState.value = false
        }
    }

    private fun shareSentenceHistoryPlainText(
        history: org.hermestalk.aac.data.repository.SentenceHistoryData,
        includeRecent: Boolean
    ) {
        val text = SentenceHistoryReducer.formatPlainTextExport(
            data = history,
            includeRecent = includeRecent,
            appHeader = getString(R.string.app_name),
            favoritesHeading = getString(R.string.history_export_heading_favorites),
            recentHeading = getString(R.string.history_export_heading_recent),
            emptyPlaceholder = getString(R.string.history_export_empty)
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.history_sheet_title))
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            startActivity(Intent.createChooser(shareIntent, getString(R.string.history_share_export_button)))
        }
    }

    private fun exportPrintableBoardPdf(layout: PdfExportLayout, includeSubFolders: Boolean) {
        val state = viewModel.uiState.value
        val boardset = state.boardset ?: return
        val activeBoardId = state.currentBoardId ?: boardset.rootBoardId
        if (isPdfExportBusyState.value) return
        isPdfExportBusyState.value = true
        lifecycleScope.launch {
            val result = runCatching {
                BoardPdfExporter.exportPdf(
                    context = applicationContext,
                    boardset = boardset,
                    activeBoardId = activeBoardId,
                    layout = layout,
                    includeSubFolders = includeSubFolders,
                    tileSymbolOverrides = state.tileSymbolOverrides,
                    tileVisibilityOverrides = state.tileVisibilityOverrides,
                    symbolBitmapLoader = viewModel.symbolBitmapLoader
                )
            }
            isPdfExportBusyState.value = false
            result.onSuccess { pdfFile ->
                val uri = FileProvider.getUriForFile(
                    this@MainActivity,
                    "${applicationContext.packageName}.fileprovider",
                    pdfFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, getString(R.string.pdf_export_dialog_title))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                pendingSharedPdfFile = pdfFile
                runCatching {
                    sharePdfLauncher.launch(
                        Intent.createChooser(shareIntent, getString(R.string.pdf_export_button))
                    )
                }.onFailure {
                    BoardPdfExporter.deleteExportedFile(pdfFile)
                    pendingSharedPdfFile = null
                }
            }.onFailure {
                Toast.makeText(this@MainActivity, getString(R.string.pdf_export_error), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun shareComposedPhraseAsText(phrase: String) {
        val clean = phrase.trim()
        if (clean.isEmpty()) return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, clean)
        }
        runCatching {
            startActivity(Intent.createChooser(shareIntent, getString(R.string.share_message_sheet_title)))
        }
    }

    private fun shareComposedPhraseAsCardPng(items: List<StripItem>, composingWord: String) {
        val boardset = viewModel.uiState.value.boardset ?: return
        if (isShareCardBusyState.value) return
        if (items.isEmpty() && composingWord.isBlank()) return
        isShareCardBusyState.value = true
        lifecycleScope.launch {
            val result = runCatching {
                MessageCardRenderer.renderMessageCardPng(
                    context = applicationContext,
                    items = items,
                    composingWord = composingWord,
                    boardsetDir = boardset.boardsetDir,
                    symbolBitmapLoader = viewModel.symbolBitmapLoader
                )
            }
            isShareCardBusyState.value = false
            result.onSuccess { cardFile ->
                val uri = FileProvider.getUriForFile(
                    this@MainActivity,
                    "${applicationContext.packageName}.fileprovider",
                    cardFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {
                    startActivity(Intent.createChooser(shareIntent, getString(R.string.share_message_sheet_title)))
                }
            }.onFailure {
                Toast.makeText(this@MainActivity, getString(R.string.share_message_error), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun launchExternalAppSafely(packageName: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            Toast.makeText(this, getString(R.string.open_app_not_installed), Toast.LENGTH_SHORT).show()
            return
        }
        runCatching { startActivity(launchIntent) }.onFailure {
            Toast.makeText(this, getString(R.string.open_app_not_installed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openExternalBrowserSafely(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        runCatching { startActivity(intent) }
    }
}
