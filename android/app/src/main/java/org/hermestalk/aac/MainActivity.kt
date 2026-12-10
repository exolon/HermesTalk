package org.hermestalk.aac

import android.content.Intent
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
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.hermestalk.aac.audio.SoundPoolFolderSoundPlayer
import org.hermestalk.aac.audio.SpeechCoordinator
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.media.LocalPhotoStore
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
import org.hermestalk.aac.ui.state.SystemBarVisibilityPolicy
import org.hermestalk.aac.ui.theme.HermesTalkTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val viewModel: CommunicatorViewModel by viewModels {
        val repository = BoardsetRepository(applicationContext)
        val speechCoordinator = SpeechCoordinator(applicationContext)
        val symbolCoordinator = SymbolLibraryCoordinator(applicationContext)
        val folderSoundPlayer = SoundPoolFolderSoundPlayer(applicationContext)
        CommunicatorViewModel.factory(
            loadBoardset = { repository.loadActiveBoardset() },
            ttsSpeaker = speechCoordinator,
            saveProfile = { profile -> repository.saveProfile(profile) },
            symbolLibrary = symbolCoordinator,
            loadTileCustomizations = { repository.loadTileCustomizations() },
            saveTileCustomizations = { customizations -> repository.saveTileCustomizations(customizations) },
            boardsetOps = BoardsetPersistenceOps.fromRepository(repository),
            folderSoundPlayer = folderSoundPlayer
        )
    }

    private enum class PhotoCropDestination { EDIT_EXISTING_TILE, ADD_NEW_TILE, SHARED_INTENT }

    private data class PendingPhotoCrop(
        val sourceUri: Uri,
        val destination: PhotoCropDestination
    )

    private val lockdownStatusState = mutableStateOf(LockdownStatus())
    private val pendingPhotoCropState = mutableStateOf<PendingPhotoCrop?>(null)
    private var pendingPhotoDestination: PhotoCropDestination = PhotoCropDestination.EDIT_EXISTING_TILE
    private var pendingCameraUri: Uri? = null

    private val pickGalleryPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pendingPhotoCropState.value = PendingPhotoCrop(uri, pendingPhotoDestination)
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            pendingPhotoCropState.value = PendingPhotoCrop(uri, pendingPhotoDestination)
        }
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
        handleIncomingShareIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lockdownStatus by lockdownStatusState
            val pendingCrop by pendingPhotoCropState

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
                        onToggleFlipBanner = viewModel::toggleFlipBanner,
                        onDismissFlipBanner = viewModel::dismissFlipBanner,
                        onOpenCaregiverSheet = {
                            lockdownStatusState.value = DeviceLockdownManager.queryStatus(this@MainActivity)
                            viewModel.openCaregiverSheet()
                        },
                        onSelectCaregiverTab = viewModel::selectCaregiverTab,
                        onCloseCaregiverSheet = viewModel::closeCaregiverSheet,
                        onEnterEditMode = viewModel::enterEditMode,
                        onExitEditMode = viewModel::exitEditMode,
                        onSwitchStarterBoardset = viewModel::switchStarterBoardset,
                        onEmptySlotTapped = viewModel::openAddTileSlot,
                        onOpenFolderFromEditSheet = viewModel::openFolderFromEditSheet,
                        onSaveEditingTileDetails = viewModel::saveEditingTileDetails,
                        onDeleteEditingTile = viewModel::deleteEditingTile,
                        onOpenPicturePickerForEditingTile = viewModel::openPicturePickerForEditingTile,
                        onTakePhotoForEditingTile = { launchCameraCapture(PhotoCropDestination.EDIT_EXISTING_TILE) },
                        onPickGalleryPhotoForEditingTile = { launchGalleryPick(PhotoCropDestination.EDIT_EXISTING_TILE) },
                        onToggleEditingTileVisibility = viewModel::toggleEditingTileVisibility,
                        onDismissTileEditSheet = viewModel::dismissTileEditSheet,
                        onPickPictureForAddDialog = viewModel::openPicturePickerForAddDialog,
                        onTakePhotoForAddDialog = { launchCameraCapture(PhotoCropDestination.ADD_NEW_TILE) },
                        onPickGalleryPhotoForAddDialog = { launchGalleryPick(PhotoCropDestination.ADD_NEW_TILE) },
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
                        onThemeModeChange = viewModel::setThemeMode,
                        onOledTrueBlackChange = viewModel::setOledTrueBlack,
                        onFullScreenChange = viewModel::setFullScreenHideStatusBar,
                        onKeyboardLayoutChange = viewModel::setKeyboardLayout,
                        onKeyboardModeChange = viewModel::setKeyboardMode,
                        onKeyboardSpeakOnSpaceChange = viewModel::setKeyboardSpeakWordOnSpace,
                        onToggleKeyboard = viewModel::toggleKeyboard,
                        onCloseKeyboard = viewModel::closeKeyboard,
                        onKeyboardKeyPressed = viewModel::onKeyboardKeyPressed,
                        onKeyboardSpacePressed = viewModel::onKeyboardSpacePressed,
                        onToggleKeyboardLayout = viewModel::toggleKeyboardLayout,
                        onToggleKeyboardMode = viewModel::toggleKeyboardMode,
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

                    val activeCrop = pendingCrop
                    if (activeCrop != null) {
                        SquareImageCropperDialog(
                            sourceUri = activeCrop.sourceUri,
                            onCroppedSaved = { relativePath ->
                                pendingPhotoCropState.value = null
                                when (activeCrop.destination) {
                                    PhotoCropDestination.EDIT_EXISTING_TILE ->
                                        viewModel.assignLocalPhotoToEditingTile(relativePath)
                                    PhotoCropDestination.ADD_NEW_TILE ->
                                        viewModel.assignLocalPhotoToAddSlot(relativePath)
                                    PhotoCropDestination.SHARED_INTENT ->
                                        viewModel.onSharedPhotoCropped(relativePath)
                                }
                            },
                            onDismiss = { pendingPhotoCropState.value = null }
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
        pendingPhotoCropState.value = PendingPhotoCrop(
            sourceUri = streamUri,
            destination = PhotoCropDestination.SHARED_INTENT
        )
    }

    private fun launchGalleryPick(destination: PhotoCropDestination) {
        pendingPhotoDestination = destination
        runCatching { pickGalleryPhotoLauncher.launch("image/*") }
    }

    private fun launchCameraCapture(destination: PhotoCropDestination) {
        pendingPhotoDestination = destination
        runCatching {
            val uri = LocalPhotoStore.createCameraCaptureUri(this)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }
    }

    override fun onResume() {
        super.onResume()
        lockdownStatusState.value = DeviceLockdownManager.queryStatus(this)
        viewModel.refreshVoiceStatus()
    }

    override fun onStop() {
        // Automatically lock Edit Mode OFF whenever the app is backgrounded or screen is locked (F44)
        viewModel.exitEditMode()
        super.onStop()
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
}
