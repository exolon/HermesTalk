package org.hermestalk.aac.ui.screen.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.hermestalk.aac.BuildConfig
import org.hermestalk.aac.R
import org.hermestalk.aac.audio.GreekVoiceInfo
import org.hermestalk.aac.audio.GreekVoiceStatus
import org.hermestalk.aac.audio.PrewarmProgress
import org.hermestalk.aac.audio.SynthesisLatencyInfo
import org.hermestalk.aac.audio.VoicePackUiState
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.repository.ObzImportPreview
import org.hermestalk.aac.export.PdfExportLayout
import org.hermestalk.aac.keyboard.GreekKeyboardLayout
import org.hermestalk.aac.keyboard.GreekKeyboardMode
import org.hermestalk.aac.symbols.BatchApplyOptions
import org.hermestalk.aac.symbols.BatchApplyProgress
import org.hermestalk.aac.symbols.BatchApplySummary
import org.hermestalk.aac.symbols.SymbolPacksSnapshot
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.state.ApplySystemBarsEffect
import org.hermestalk.aac.ui.state.BackupFeedbackKind
import org.hermestalk.aac.ui.state.CaregiverRuntimeSettings
import org.hermestalk.aac.ui.state.CaregiverSettingsTab
import org.hermestalk.aac.ui.state.EdgeToEdgeDialogWindowEffect
import org.hermestalk.aac.ui.state.LabelPosition
import org.hermestalk.aac.ui.state.LockdownStatus
import org.hermestalk.aac.ui.state.PagingMode
import org.hermestalk.aac.ui.state.SettingsLayoutPolicy
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.hermestalk.aac.ui.theme.LocalIsDarkTheme
import org.hermestalk.aac.ui.theme.ThemeMode
import org.hermestalk.aac.update.AppUpdateState
import org.hermestalk.aac.update.AppUpdateUiStatus

private data class SettingsNavItem(
    val tab: CaregiverSettingsTab,
    val labelRes: Int,
    val icon: ImageVector
)

private val SETTINGS_NAV_ITEMS = listOf(
    SettingsNavItem(CaregiverSettingsTab.BOARD_DISPLAY, R.string.settings_tab_board, Icons.Rounded.GridView),
    SettingsNavItem(CaregiverSettingsTab.VOICES_SPEECH, R.string.settings_tab_voices, Icons.AutoMirrored.Rounded.VolumeUp),
    SettingsNavItem(CaregiverSettingsTab.SYMBOLS, R.string.settings_tab_symbols, Icons.Rounded.Collections),
    SettingsNavItem(CaregiverSettingsTab.HELP_GUIDE, R.string.settings_tab_help, Icons.AutoMirrored.Rounded.HelpOutline),
    SettingsNavItem(CaregiverSettingsTab.CHANGELOG, R.string.settings_tab_changelog, Icons.Rounded.History),
    SettingsNavItem(CaregiverSettingsTab.CREDITS_LICENSES, R.string.settings_tab_credits, Icons.Rounded.Gavel)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverSettingsScreen(
    selectedTab: CaregiverSettingsTab,
    settings: CaregiverRuntimeSettings,
    isExploreMode: Boolean,
    isPrivateMode: Boolean = false,
    activeStarterId: String,
    lastAppliedSymbolPackId: String?,
    voiceStatus: GreekVoiceStatus,
    availableVoices: List<GreekVoiceInfo>,
    selectedVoiceName: String?,
    supertonicPackState: VoicePackUiState,
    pocketPackState: VoicePackUiState,
    isPocketRamEligible: Boolean,
    symbolPacks: SymbolPacksSnapshot,
    batchApplyProgress: BatchApplyProgress,
    batchApplySummary: BatchApplySummary?,
    lockdownStatus: LockdownStatus,
    prewarmProgress: PrewarmProgress,
    cacheSizeBytes: Long,
    lastLatency: SynthesisLatencyInfo?,
    isBackupBusy: Boolean,
    isPdfExportBusy: Boolean,
    backupFeedback: BackupFeedbackKind?,
    pendingImportPreview: ObzImportPreview?,
    onSelectTab: (CaregiverSettingsTab) -> Unit,
    onDismiss: () -> Unit,
    onOpenFindWord: () -> Unit = {},
    onOpenQuickAddWord: () -> Unit = {},
    onEnterEditMode: () -> Unit,
    onExploreModeChange: (Boolean) -> Unit,
    onSwitchStarterBoardset: (starterId: String, autoApplyPackId: String?) -> Unit,
    onTouchActivationModeChange: (TouchActivationMode) -> Unit = {},
    onTouchHoldDurationChange: (Int) -> Unit = {},
    onToggleScreenPinning: () -> Unit,
    onEnableDedicatedHome: () -> Unit,
    onSwitchDefaultHomeApp: () -> Unit,
    onDisableHomeMode: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportPdf: (layout: PdfExportLayout, includeSubFolders: Boolean) -> Unit,
    onConfirmImportBackup: () -> Unit,
    onDismissImportPreview: () -> Unit,
    onResetToDefaultBoard: () -> Unit,
    onBrowseSymbols: () -> Unit,
    onStartSymbolPackDownload: (String) -> Unit,
    onCancelSymbolPackDownload: (String) -> Unit,
    onDeleteSymbolPack: (String) -> Unit,
    onApplySymbolPackToBoard: (BatchApplyOptions) -> Unit,
    onUndoBatchSymbolApply: () -> Unit,
    onDismissBatchApplySummary: () -> Unit,
    onPagingModeChange: (PagingMode) -> Unit,
    onLabelPositionChange: (LabelPosition) -> Unit,
    onSpeakOnTapChange: (Boolean) -> Unit,
    onAutoReturnChange: (Boolean) -> Unit,
    onModelingHaloChange: (Boolean) -> Unit,
    onShowStripShareButtonChange: (Boolean) -> Unit = {},
    onDeviceAlertsEnabledChange: (Boolean) -> Unit = {},
    onKeyguardFixedGeometryChange: (Boolean) -> Unit = {},
    onPrivateModeChange: (Boolean) -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onOledTrueBlackChange: (Boolean) -> Unit,
    onFullScreenChange: (Boolean) -> Unit,
    onKeyboardLayoutChange: (GreekKeyboardLayout) -> Unit,
    onKeyboardModeChange: (GreekKeyboardMode) -> Unit,
    onKeyboardSpeakOnSpaceChange: (Boolean) -> Unit,
    onKeyboardUppercaseKeycapsChange: (Boolean) -> Unit,
    onRequireCaregiverLockChange: (Boolean) -> Unit = {},
    onRunSetupWizard: () -> Unit,
    onFolderNavSoundChange: (Boolean) -> Unit,
    onSelectVoice: (String) -> Unit,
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
    showWhatsNewBanner: Boolean = false,
    appUpdateState: AppUpdateState = AppUpdateState(),
    onDismissWhatsNewBanner: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onStartUpdateDownload: () -> Unit = {},
    onCompleteAppUpdate: () -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {}
) {
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    val guardedOpenExternalUrl: (String) -> Unit = { url ->
        if (!settings.requireCaregiverLock) {
            pendingExternalUrl = url
        } else {
            onOpenExternalUrl(url)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        EdgeToEdgeDialogWindowEffect()
        // Restore top status bar inside Caregiver Settings so Wi-Fi & battery stay visible during downloads
        ApplySystemBarsEffect(
            hideStatusBar = false,
            isDarkTheme = LocalIsDarkTheme.current
        )
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                val layoutMetrics = SettingsLayoutPolicy.resolve(
                    widthDp = maxWidth.value,
                    heightDp = maxHeight.value
                )
                val isShortLandscapePhone = layoutMetrics.isShortLandscapePhone
                val useRail = layoutMetrics.useNavigationRail
                val horizontalContentPad = layoutMetrics.horizontalPaddingDp.dp
                val verticalContentPad = layoutMetrics.verticalPaddingDp.dp
                var searchQuery by remember { mutableStateOf("") }
                val searchMatches = remember(searchQuery) { SettingsSearchCatalog.search(searchQuery) }
                val isSearchActive = searchQuery.isNotBlank()

                Column(modifier = Modifier.fillMaxSize()) {
                    if (isShortLandscapePhone) {
                        // Slim top bar for phone landscape so maximum vertical scroll viewport remains visible
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(horizontal = 12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.hermestalk_app_emblem),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = onDismiss,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_close), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    } else {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(id = R.drawable.hermestalk_app_emblem),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.settings_title),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                FilledTonalButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.padding(end = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_close))
                                }
                            }
                        )
                    }
                    HorizontalDivider()

                    // Persistent compact cross-tab bilingual Settings Search bar (F68)
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.settings_search_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.action_clear)
                                    )
                                }
                            }
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = horizontalContentPad,
                                vertical = if (isShortLandscapePhone) 4.dp else 8.dp
                            )
                    )

                    val settingsBanners: @Composable () -> Unit = {
                        if (showWhatsNewBanner) {
                            CaregiverWhatsNewBanner(onDismiss = onDismissWhatsNewBanner)
                        }
                        if (appUpdateState.status == AppUpdateUiStatus.DOWNLOADED) {
                            CaregiverRestartToUpdateBanner(onRestart = onCompleteAppUpdate)
                        } else if (
                            appUpdateState.showPassiveBanner &&
                            appUpdateState.status == AppUpdateUiStatus.UPDATE_AVAILABLE
                        ) {
                            CaregiverPassiveUpdateBanner(onUpdate = onStartUpdateDownload)
                        }
                    }

                    val detailPane: @Composable (Modifier) -> Unit = { paneModifier ->
                        if (isSearchActive) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = paneModifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = horizontalContentPad, vertical = verticalContentPad)
                            ) {
                                SettingsSearchResultsList(
                                    matches = searchMatches,
                                    settings = settings,
                                    isExploreMode = isExploreMode,
                                    isPrivateMode = isPrivateMode,
                                    activeStarterId = activeStarterId,
                                    lastAppliedSymbolPackId = lastAppliedSymbolPackId,
                                    supertonicPackState = supertonicPackState,
                                    pocketPackState = pocketPackState,
                                    isPocketRamEligible = isPocketRamEligible,
                                    cacheSizeBytes = cacheSizeBytes,
                                    symbolPacks = symbolPacks,
                                    batchApplyProgress = batchApplyProgress,
                                    lockdownStatus = lockdownStatus,
                                    isBackupBusy = isBackupBusy,
                                    isPdfExportBusy = isPdfExportBusy,
                                    backupFeedback = backupFeedback,
                                    appUpdateState = appUpdateState,
                                    onJumpToTab = { tab ->
                                        searchQuery = ""
                                        onSelectTab(tab)
                                    },
                                    onOpenFindWord = onOpenFindWord,
                                    onOpenQuickAddWord = onOpenQuickAddWord,
                                    onEnterEditMode = onEnterEditMode,
                                    onExploreModeChange = onExploreModeChange,
                                    onSwitchStarterBoardset = onSwitchStarterBoardset,
                                    onTouchActivationModeChange = onTouchActivationModeChange,
                                    onTouchHoldDurationChange = onTouchHoldDurationChange,
                                    onToggleScreenPinning = onToggleScreenPinning,
                                    onEnableDedicatedHome = onEnableDedicatedHome,
                                    onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
                                    onDisableHomeMode = onDisableHomeMode,
                                    onExportBackup = onExportBackup,
                                    onImportBackup = onImportBackup,
                                    onExportPdf = onExportPdf,
                                    onResetToDefaultBoard = onResetToDefaultBoard,
                                    onBrowseSymbols = onBrowseSymbols,
                                    onStartSymbolPackDownload = onStartSymbolPackDownload,
                                    onCancelSymbolPackDownload = onCancelSymbolPackDownload,
                                    onDeleteSymbolPack = onDeleteSymbolPack,
                                    onPagingModeChange = onPagingModeChange,
                                    onLabelPositionChange = onLabelPositionChange,
                                    onSpeakOnTapChange = onSpeakOnTapChange,
                                    onAutoReturnChange = onAutoReturnChange,
                                    onModelingHaloChange = onModelingHaloChange,
                                    onShowStripShareButtonChange = onShowStripShareButtonChange,
                                    onDeviceAlertsEnabledChange = onDeviceAlertsEnabledChange,
                                    onKeyguardFixedGeometryChange = onKeyguardFixedGeometryChange,
                                    onPrivateModeChange = onPrivateModeChange,
                                    onThemeModeChange = onThemeModeChange,
                                    onOledTrueBlackChange = onOledTrueBlackChange,
                                    onFullScreenChange = onFullScreenChange,
                                    onKeyboardLayoutChange = onKeyboardLayoutChange,
                                    onKeyboardModeChange = onKeyboardModeChange,
                                    onKeyboardSpeakOnSpaceChange = onKeyboardSpeakOnSpaceChange,
                                    onKeyboardUppercaseKeycapsChange = onKeyboardUppercaseKeycapsChange,
                                    onRequireCaregiverLockChange = onRequireCaregiverLockChange,
                                    onRunSetupWizard = onRunSetupWizard,
                                    onFolderNavSoundChange = onFolderNavSoundChange,
                                    onSelectSpeechEngine = onSelectSpeechEngine,
                                    onClearAudioCache = onClearAudioCache,
                                    onSpeechRateChange = onSpeechRateChange,
                                    onSpeechPitchChange = onSpeechPitchChange,
                                    onResetSpeechTuning = onResetSpeechTuning,
                                    onCheckForUpdates = onCheckForUpdates,
                                    onStartUpdateDownload = onStartUpdateDownload,
                                    onCompleteAppUpdate = onCompleteAppUpdate,
                                    onOpenExternalUrl = guardedOpenExternalUrl
                                )
                            }
                        } else if (selectedTab == CaregiverSettingsTab.CHANGELOG) {
                            // Dedicated bounded-height Changelog viewport with pinned header,
                            // LazyColumn scroll body, and pinned Close button (T65).
                            ChangelogTab(
                                horizontalPadding = horizontalContentPad,
                                verticalPadding = verticalContentPad,
                                headerContent = settingsBanners,
                                onClose = onDismiss,
                                modifier = paneModifier
                            )
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = paneModifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = horizontalContentPad, vertical = verticalContentPad)
                            ) {
                                settingsBanners()
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    when (selectedTab) {
                                        CaregiverSettingsTab.BOARD_DISPLAY -> BoardDisplayTab(
                                            settings = settings,
                                            isExploreMode = isExploreMode,
                                            isPrivateMode = isPrivateMode,
                                            activeStarterId = activeStarterId,
                                            lastAppliedSymbolPackId = lastAppliedSymbolPackId,
                                            symbolPacks = symbolPacks,
                                            lockdownStatus = lockdownStatus,
                                            isBackupBusy = isBackupBusy,
                                            isPdfExportBusy = isPdfExportBusy,
                                            backupFeedback = backupFeedback,
                                            onOpenFindWord = onOpenFindWord,
                                            onOpenQuickAddWord = onOpenQuickAddWord,
                                            onEnterEditMode = onEnterEditMode,
                                            onExploreModeChange = onExploreModeChange,
                                            onSwitchStarterBoardset = onSwitchStarterBoardset,
                                            onTouchActivationModeChange = onTouchActivationModeChange,
                                            onTouchHoldDurationChange = onTouchHoldDurationChange,
                                            onToggleScreenPinning = onToggleScreenPinning,
                                            onEnableDedicatedHome = onEnableDedicatedHome,
                                            onSwitchDefaultHomeApp = onSwitchDefaultHomeApp,
                                            onDisableHomeMode = onDisableHomeMode,
                                            onExportBackup = onExportBackup,
                                            onImportBackup = onImportBackup,
                                            onExportPdf = onExportPdf,
                                            onResetToDefaultBoard = onResetToDefaultBoard,
                                            onPagingModeChange = onPagingModeChange,
                                            onLabelPositionChange = onLabelPositionChange,
                                            onSpeakOnTapChange = onSpeakOnTapChange,
                                            onAutoReturnChange = onAutoReturnChange,
                                            onModelingHaloChange = onModelingHaloChange,
                                            onShowStripShareButtonChange = onShowStripShareButtonChange,
                                            onDeviceAlertsEnabledChange = onDeviceAlertsEnabledChange,
                                            onKeyguardFixedGeometryChange = onKeyguardFixedGeometryChange,
                                            onPrivateModeChange = onPrivateModeChange,
                                            onThemeModeChange = onThemeModeChange,
                                            onOledTrueBlackChange = onOledTrueBlackChange,
                                            onFullScreenChange = onFullScreenChange,
                                            onKeyboardLayoutChange = onKeyboardLayoutChange,
                                            onKeyboardModeChange = onKeyboardModeChange,
                                            onKeyboardSpeakOnSpaceChange = onKeyboardSpeakOnSpaceChange,
                                            onKeyboardUppercaseKeycapsChange = onKeyboardUppercaseKeycapsChange,
                                            onRequireCaregiverLockChange = onRequireCaregiverLockChange,
                                            onOpenChangelogTab = { onSelectTab(CaregiverSettingsTab.CHANGELOG) }
                                        )

                                        CaregiverSettingsTab.VOICES_SPEECH -> VoicesSpeechTab(
                                            activeEngineId = settings.speechEngineId,
                                            neuralSpeakerId = settings.neuralSpeakerId,
                                            pocketVoiceId = settings.pocketVoiceId,
                                            voiceStatus = voiceStatus,
                                            availableVoices = availableVoices,
                                            selectedVoiceName = selectedVoiceName,
                                            supertonicPackState = supertonicPackState,
                                            pocketPackState = pocketPackState,
                                            isPocketRamEligible = isPocketRamEligible,
                                            prewarmProgress = prewarmProgress,
                                            cacheSizeBytes = cacheSizeBytes,
                                            lastLatency = lastLatency,
                                            speechRate = settings.speechRate,
                                            speechPitch = settings.speechPitch,
                                            folderNavSoundEnabled = settings.folderNavSoundEnabled,
                                            onSelectVoice = onSelectVoice,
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
                                            onFolderNavSoundChange = onFolderNavSoundChange,
                                            onTestGreekVoice = onTestGreekVoice
                                        )

                                        CaregiverSettingsTab.SYMBOLS -> SymbolsTab(
                                            symbolPacks = symbolPacks,
                                            batchApplyProgress = batchApplyProgress,
                                            batchApplySummary = batchApplySummary,
                                            onBrowseSymbols = onBrowseSymbols,
                                            onStartDownload = onStartSymbolPackDownload,
                                            onCancelDownload = onCancelSymbolPackDownload,
                                            onDeletePack = onDeleteSymbolPack,
                                            onApplyPackToBoard = onApplySymbolPackToBoard,
                                            onUndoBatchApply = onUndoBatchSymbolApply,
                                            onDismissBatchSummary = onDismissBatchApplySummary
                                        )

                                        CaregiverSettingsTab.HELP_GUIDE -> HelpGuideTab(
                                            onRunSetupWizard = onRunSetupWizard
                                        )

                                        CaregiverSettingsTab.CHANGELOG -> Unit

                                        CaregiverSettingsTab.CREDITS_LICENSES -> CreditsLicensesTab(
                                            appUpdateState = appUpdateState,
                                            onCheckForUpdates = onCheckForUpdates,
                                            onStartUpdateDownload = onStartUpdateDownload,
                                            onCompleteAppUpdate = onCompleteAppUpdate,
                                            onOpenExternalUrl = guardedOpenExternalUrl
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (useRail) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(vertical = 8.dp)
                            ) {
                                SETTINGS_NAV_ITEMS.forEach { item ->
                                    val label = stringResource(item.labelRes)
                                    NavigationRailItem(
                                        selected = selectedTab == item.tab,
                                        onClick = { onSelectTab(item.tab) },
                                        icon = { Icon(item.icon, contentDescription = label) },
                                        label = {
                                            Text(
                                                text = label,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            VerticalDivider()
                            detailPane(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            val selectedIndex = SETTINGS_NAV_ITEMS
                                .indexOfFirst { it.tab == selectedTab }
                                .coerceAtLeast(0)
                            ScrollableTabRow(
                                selectedTabIndex = selectedIndex,
                                edgePadding = 12.dp
                            ) {
                                SETTINGS_NAV_ITEMS.forEach { item ->
                                    val label = stringResource(item.labelRes)
                                    Tab(
                                        selected = selectedTab == item.tab,
                                        onClick = { onSelectTab(item.tab) }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(
                                                horizontal = 12.dp,
                                                vertical = if (isShortLandscapePhone) 8.dp else 12.dp
                                            )
                                        ) {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = label,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Visible,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                            }
                            detailPane(
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingImportPreview != null) {
        AlertDialog(
            onDismissRequest = onDismissImportPreview,
            title = { Text(stringResource(R.string.backup_import_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_import_confirm_body,
                        pendingImportPreview.boardCount,
                        pendingImportPreview.tileCount,
                        pendingImportPreview.rootBoardName
                    )
                )
            },
            confirmButton = {
                Button(onClick = onConfirmImportBackup) {
                    Text(stringResource(R.string.backup_import_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissImportPreview) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val gatedUrl = pendingExternalUrl
    if (gatedUrl != null) {
        AlertDialog(
            onDismissRequest = { pendingExternalUrl = null },
            title = { Text(stringResource(R.string.external_link_gate_title)) },
            text = { Text(stringResource(R.string.external_link_gate_body, gatedUrl)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingExternalUrl = null
                        onOpenExternalUrl(gatedUrl)
                    }
                ) {
                    Text(stringResource(R.string.external_link_gate_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExternalUrl = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun CaregiverWhatsNewBanner(onDismiss: () -> Unit) {
    val latest = AppChangelog.entries.firstOrNull() ?: return
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.whats_new_banner_title, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.whats_new_dismiss))
                }
            }
            Text(
                text = stringResource(latest.summaryRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun CaregiverPassiveUpdateBanner(onUpdate: () -> Unit) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.update_passive_banner_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.update_passive_banner_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Button(
                onClick = onUpdate,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.compactActionButtonWidth()
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.update_download_button))
            }
        }
    }
}

@Composable
private fun CaregiverRestartToUpdateBanner(onRestart: () -> Unit) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = stringResource(R.string.update_status_downloaded),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = onRestart,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier.compactActionButtonWidth()
            ) {
                Text(stringResource(R.string.update_restart_button))
            }
        }
    }
}
