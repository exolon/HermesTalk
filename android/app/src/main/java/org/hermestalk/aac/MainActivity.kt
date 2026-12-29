package org.hermestalk.aac

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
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
import org.hermestalk.aac.board.SystemMacroFormatter
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.IncomingBoardFileClassifier
import org.hermestalk.aac.data.repository.IncomingBoardFileLoader
import org.hermestalk.aac.data.repository.SentenceHistoryReducer
import org.hermestalk.aac.drive.AndroidDriveAuthManager
import org.hermestalk.aac.drive.AndroidNetworkConnectivityChecker
import org.hermestalk.aac.drive.DriveRestClient
import org.hermestalk.aac.drive.DriveSyncCoordinator
import org.hermestalk.aac.drive.DriveUpdateChecker
import org.hermestalk.aac.export.BoardPdfExporter
import org.hermestalk.aac.export.MessageCardRenderer
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.media.LocalPhotoStore
import org.hermestalk.aac.security.SensitiveClipboardHelper
import org.hermestalk.aac.language.el.SqliteGreekLexicon
import org.hermestalk.aac.symbols.SymbolLibraryCoordinator
import org.hermestalk.aac.ui.components.LocalSymbolBitmapLoader
import org.hermestalk.aac.ui.components.LocalSymbolPacksRevision
import org.hermestalk.aac.ui.state.ApplySystemBarsEffect
import org.hermestalk.aac.ui.state.BoardsetPersistenceOps
import org.hermestalk.aac.ui.state.CommunicatorViewModel
import org.hermestalk.aac.ui.state.DeviceLockdownManager
import org.hermestalk.aac.ui.state.IncomingFileNoticeKind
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
        val greekLexicon = SqliteGreekLexicon(applicationContext)
        val driveRestClient = DriveRestClient()
        val driveAuthManager = AndroidDriveAuthManager(applicationContext, driveRestClient)
        val driveSyncCoordinator = DriveSyncCoordinator(driveRestClient, repository)
        val driveConnectivityChecker = AndroidNetworkConnectivityChecker(applicationContext)
        val driveUpdateChecker = DriveUpdateChecker(
            restClient = driveRestClient,
            authProvider = driveAuthManager,
            connectivityChecker = driveConnectivityChecker
        )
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
            appUpdateChecker = appUpdateChecker,
            batteryPercentProvider = { SystemMacroFormatter.queryBatteryPercent(applicationContext) },
            greekLexicon = greekLexicon,
            driveAuthProvider = driveAuthManager,
            driveSyncCoordinator = driveSyncCoordinator,
            driveUpdateChecker = driveUpdateChecker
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
    private val screenBindings: MainActivityScreenBindings by lazy {
        MainActivityScreenBindings(
            viewModel = viewModel,
            onShareHistoryPlainText = { includeRecent ->
                shareSentenceHistoryPlainText(viewModel.uiState.value.sentenceHistory, includeRecent)
            },
            onCopyHistoryPhrase = { phrase ->
                if (SensitiveClipboardHelper.copySensitivePhrase(
                        context = this,
                        label = getString(R.string.app_name),
                        text = phrase
                    )
                ) {
                    Toast.makeText(
                        this,
                        getString(R.string.history_copied_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onOpenCaregiverSheet = {
                lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
                viewModel.openCaregiverSheet()
            },
            onUnlockCaregiverAndOpenSettings = {
                lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
                viewModel.unlockCaregiverAndOpenSettings()
            },
            onExitEditMode = {
                cancelActiveVoiceRecording()
                viewModel.exitEditMode()
            },
            onOpenFolderFromEditSheet = {
                cancelActiveVoiceRecording()
                viewModel.openFolderFromEditSheet()
            },
            onSaveEditingTileDetails = { label, spoken, styleId, launchPkg, customHex, stayInFolder, actionType, actionPayload, countdownSec, visibility ->
                cancelActiveVoiceRecording()
                viewModel.saveEditingTileDetails(
                    displayLabel = label,
                    spokenTextOverride = spoken,
                    styleId = styleId,
                    launchPackageName = launchPkg,
                    customColorHex = customHex,
                    stayInFolder = stayInFolder,
                    tileActionType = actionType,
                    actionPayload = actionPayload,
                    countdownSeconds = countdownSec,
                    updateCountdownSeconds = true,
                    visibility = visibility
                )
            },
            onStartTileVoiceRecording = ::requestOrStartTileVoiceRecording,
            onStopTileVoiceRecording = ::stopTileVoiceRecordingAndBind,
            onDeleteEditingTile = {
                cancelActiveVoiceRecording()
                viewModel.deleteEditingTile()
            },
            onDismissTileEditSheet = {
                cancelActiveVoiceRecording()
                micPermissionDeniedState.value = false
                viewModel.dismissTileEditSheet()
            },
            onLaunchCamera = ::launchCameraCapture,
            onLaunchGallery = ::launchGalleryPick,
            onLaunchOnboardingPhotoPick = ::launchOnboardingGalleryPick,
            onToggleScreenPinning = {
                lockdownStatusState.value = DeviceLockdownManager.toggleScreenPinning(this)
            },
            onEnableDedicatedHome = {
                val intent = DeviceLockdownManager.prepareEnableHomeModeIntent(this)
                lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
                runCatching { homeSettingsLauncher.launch(intent) }
            },
            onSwitchDefaultHomeApp = {
                runCatching { homeSettingsLauncher.launch(DeviceLockdownManager.homeSettingsIntent()) }
            },
            onDisableHomeMode = {
                DeviceLockdownManager.setHomeAliasEnabled(this, enabled = false)
                lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
            },
            onExportBackup = {
                pendingExportBoardId = null
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                exportObzLauncher.launch("hermestalk-boardset-$stamp.obz")
            },
            onExportUserBoard = { board ->
                pendingExportBoardId = board.id
                exportObzLauncher.launch(org.hermestalk.aac.board.MyBoardsNamingPolicy.buildExportFileName(board.name))
            },
            onImportBackup = {
                importObzLauncher.launch(arrayOf("*/*"))
            },
            onExportPdf = ::exportPrintableBoardPdf,
            onStartUpdateDownload = { viewModel.startFlexibleAppUpdate(this) },
            onOpenExternalUrl = ::openExternalBrowserSafely,
            onCopyWebEditorUrl = ::copyWebEditorUrlToClipboard,
            onShareStripAsText = ::shareComposedPhraseAsText,
            onShareStripAsCardPng = ::shareComposedPhraseAsCardPng
        )
    }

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

    private var pendingExportBoardId: String? = null

    // Storage Access Framework launchers for .obz Export and .obz/.obf Import (Q11).
    // Use application/octet-stream (no MimeTypeMap extension) so SAF preserves the exact .obz
    // filename across Local Storage, Google Files, OEM providers, and Google Drive without appending .zip.
    private val exportObzLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val targetBoardId = pendingExportBoardId
        pendingExportBoardId = null
        if (uri != null) {
            contentResolver.openOutputStream(uri)?.let { outStream ->
                if (targetBoardId != null) {
                    viewModel.exportUserBoardToStream(targetBoardId, outStream)
                } else {
                    viewModel.exportBackupToStream(outStream)
                }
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

    private val driveAuthLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDriveAuthorizationIntentResult(
            resultOk = result.resultCode == RESULT_OK,
            data = result.data
        )
    }

    // Default Home / Launcher role & settings return launcher (F48)
    private val homeSettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Explicit transparent edge-to-edge before super.onCreate so Android 15/16+ displays
        // full-bleed without deprecated status/navigation bar color APIs (Play Console advisory).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        // Keep screenOrientation non-blocking on large screens (sw >= 600dp) so Android 16+
        // tablets rotate gracefully without compatibility letterboxing or state loss (T12).
        lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
        lifecycleScope.launch(Dispatchers.IO) {
            BoardPdfExporter.pruneStaleExports(applicationContext.cacheDir)
        }
        handleIncomingIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lockdownStatus by lockdownStatusState

            LaunchedEffect(Unit) {
                viewModel.launchAppEvents.collect { pkgName ->
                    launchExternalAppSafely(pkgName)
                }
            }
            LaunchedEffect(Unit) {
                viewModel.driveResolutionEvents.collect { pendingIntent ->
                    runCatching {
                        val req = IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        driveAuthLauncher.launch(req)
                    }.onFailure {
                        viewModel.onDriveAuthorizationIntentResult(resultOk = false, data = null)
                    }
                }
            }

            LaunchedEffect(uiState.incomingFileNotice) {
                val notice = uiState.incomingFileNotice ?: return@LaunchedEffect
                val resId = when (notice) {
                    IncomingFileNoticeKind.UNSUPPORTED_FILE -> R.string.incoming_file_unsupported_toast
                    IncomingFileNoticeKind.IMPORT_SUCCESS -> R.string.backup_feedback_import_ok
                    IncomingFileNoticeKind.ERROR_ZIP_SLIP -> R.string.backup_feedback_error_zip_slip
                    IncomingFileNoticeKind.ERROR_TOO_LARGE -> R.string.backup_feedback_error_too_large
                    IncomingFileNoticeKind.ERROR_INVALID_FORMAT -> R.string.backup_feedback_error_invalid
                    IncomingFileNoticeKind.ERROR_IO -> R.string.backup_feedback_error_io
                }
                Toast.makeText(this@MainActivity, getString(resId), Toast.LENGTH_LONG).show()
                viewModel.consumeIncomingFileNotice()
            }

            val systemDark = isSystemInDarkTheme()
            val resolvedDark = uiState.settings.themeMode.resolveDarkTheme(systemDark)
            val shouldHideStatusBar = SystemBarVisibilityPolicy.shouldHideStatusBar(
                fullScreenEnabled = uiState.settings.fullScreenHideStatusBar,
                isCaregiverSettingsOpen = uiState.isCaregiverSheetOpen,
                isOnboardingOpen = uiState.isOnboardingOpen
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
                    oledTrueBlack = uiState.settings.oledTrueBlack,
                    fitzgeraldColorMode = uiState.settings.fitzgeraldColorMode
                ) {
                    MainActivityCommunicatorHost(
                        uiState = uiState,
                        lockdownStatus = lockdownStatus,
                        isRecordingTileAudio = isRecordingTileAudioState.value,
                        micPermissionDenied = micPermissionDeniedState.value,
                        isPdfExportBusy = isPdfExportBusyState.value,
                        isShareCardBusy = isShareCardBusyState.value,
                        bindings = screenBindings
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val streamUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
            clearIncomingIntentPayload(intent)
            viewModel.onIncomingShareImage(streamUri.toString())
            return
        }

        val incomingUri: Uri? = when (action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (incomingUri == null) return

        // Clear immediately so configuration changes or activity recreation never replay the import
        clearIncomingIntentPayload(intent)

        lifecycleScope.launch(Dispatchers.IO) {
            val result = IncomingBoardFileLoader.loadFromUri(applicationContext, incomingUri)
            viewModel.onIncomingBoardFileResult(result)
        }
    }

    private fun clearIncomingIntentPayload(intent: Intent) {
        intent.action = null
        intent.data = null
        intent.removeExtra(Intent.EXTRA_STREAM)
    }

    private fun launchGalleryPick(destination: PhotoCaptureDestination) {
        viewModel.prepareGalleryPick(destination)
        runCatching { pickGalleryPhotoLauncher.launch("image/*") }
            .onFailure { viewModel.onGalleryImagePicked(null) }
    }

    private fun launchOnboardingGalleryPick(slotIndex: Int) {
        viewModel.prepareGalleryPick(PhotoCaptureDestination.ONBOARDING_PERSONALIZE, onboardingSlotIndex = slotIndex)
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

    override fun onStart() {
        super.onStart()
        viewModel.checkForRemoteDriveUpdates(manual = false)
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

    private fun copyWebEditorUrlToClipboard() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(
            ClipData.newPlainText("HermesTalk Web Board Editor", IncomingBoardFileClassifier.WEB_EDITOR_URL)
        )
        Toast.makeText(this, getString(R.string.commercial_format_link_copied), Toast.LENGTH_SHORT).show()
    }
}
