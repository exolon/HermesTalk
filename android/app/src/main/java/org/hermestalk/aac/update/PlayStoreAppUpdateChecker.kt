package org.hermestalk.aac.update

import android.app.Activity
import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Google Play In-App Updates (`AppUpdateType.FLEXIBLE`) implementation behind [AppUpdateChecker] (F60).
 * Strictly caregiver-gated: only invoked from Caregiver Settings, never from the communicator board.
 */
class PlayStoreAppUpdateChecker(
    context: Context
) : AppUpdateChecker {

    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(context.applicationContext)

    private val _updateState = MutableStateFlow(AppUpdateState())
    override val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    @Volatile
    private var latestUpdateInfo: AppUpdateInfo? = null

    @Volatile
    private var released: Boolean = false

    private val installStateListener = InstallStateUpdatedListener { state ->
        if (released) return@InstallStateUpdatedListener
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                val total = state.totalBytesToDownload()
                val downloaded = state.bytesDownloaded()
                val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                _updateState.value = _updateState.value.copy(
                    status = AppUpdateUiStatus.DOWNLOADING,
                    downloadProgressFraction = progress
                )
            }

            InstallStatus.DOWNLOADED -> {
                _updateState.value = _updateState.value.copy(
                    status = AppUpdateUiStatus.DOWNLOADED,
                    downloadProgressFraction = 1f,
                    showPassiveBanner = true
                )
            }

            InstallStatus.INSTALLED -> {
                _updateState.value = AppUpdateState(status = AppUpdateUiStatus.UP_TO_DATE)
            }

            InstallStatus.FAILED,
            InstallStatus.CANCELED -> {
                val hadManual = _updateState.value.lastCheckedManually
                _updateState.value = _updateState.value.copy(
                    status = if (latestUpdateInfo != null) {
                        AppUpdateUiStatus.UPDATE_AVAILABLE
                    } else if (hadManual) {
                        AppUpdateUiStatus.UNAVAILABLE_OFFLINE_OR_SIDELOADED
                    } else {
                        AppUpdateUiStatus.IDLE
                    },
                    downloadProgressFraction = null
                )
            }

            else -> Unit
        }
    }

    init {
        runCatching { appUpdateManager.registerListener(installStateListener) }
    }

    override fun checkForUpdates(manual: Boolean) {
        if (released) return
        if (manual) {
            _updateState.value = _updateState.value.copy(
                status = AppUpdateUiStatus.CHECKING,
                lastCheckedManually = true
            )
        }

        runCatching {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { info ->
                    if (released) return@addOnSuccessListener
                    handleUpdateInfo(info, manual = manual)
                }
                .addOnFailureListener {
                    if (released) return@addOnFailureListener
                    latestUpdateInfo = null
                    if (manual) {
                        _updateState.value = AppUpdateState(
                            status = AppUpdateUiStatus.UNAVAILABLE_OFFLINE_OR_SIDELOADED,
                            lastCheckedManually = true
                        )
                    }
                    // On passive checks when offline or sideloaded, fail silently and leave state undisturbed.
                }
        }.onFailure {
            if (manual) {
                _updateState.value = AppUpdateState(
                    status = AppUpdateUiStatus.UNAVAILABLE_OFFLINE_OR_SIDELOADED,
                    lastCheckedManually = true
                )
            }
        }
    }

    private fun handleUpdateInfo(info: AppUpdateInfo, manual: Boolean) {
        if (info.installStatus() == InstallStatus.DOWNLOADED) {
            latestUpdateInfo = info
            _updateState.value = AppUpdateState(
                status = AppUpdateUiStatus.DOWNLOADED,
                availableVersionCode = info.availableVersionCode(),
                stalenessDays = info.clientVersionStalenessDays(),
                downloadProgressFraction = 1f,
                showPassiveBanner = true,
                lastCheckedManually = manual
            )
            return
        }

        val isAvailable = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
        val isFlexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
        val staleness = info.clientVersionStalenessDays()

        if (isAvailable && isFlexibleAllowed) {
            latestUpdateInfo = info
            val passiveAllowed = AppUpdatePolicy.shouldShowPassiveBanner(
                updateAvailable = true,
                flexibleAllowed = true,
                stalenessDays = staleness
            )
            if (manual || passiveAllowed) {
                _updateState.value = AppUpdateState(
                    status = AppUpdateUiStatus.UPDATE_AVAILABLE,
                    availableVersionCode = info.availableVersionCode(),
                    stalenessDays = staleness,
                    showPassiveBanner = passiveAllowed,
                    lastCheckedManually = manual
                )
            } else {
                // Available but < 14 days stale on a passive check: keep banner hidden until manual tap or >= 14 days
                _updateState.value = AppUpdateState(
                    status = AppUpdateUiStatus.IDLE,
                    availableVersionCode = info.availableVersionCode(),
                    stalenessDays = staleness,
                    showPassiveBanner = false,
                    lastCheckedManually = false
                )
            }
        } else {
            latestUpdateInfo = null
            _updateState.value = AppUpdateState(
                status = if (manual) AppUpdateUiStatus.UP_TO_DATE else AppUpdateUiStatus.IDLE,
                showPassiveBanner = false,
                lastCheckedManually = manual
            )
        }
    }

    override fun startFlexibleUpdate(activity: Activity): Boolean {
        val info = latestUpdateInfo ?: return false
        return runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info,
                activity,
                AppUpdateOptions.defaultOptions(AppUpdateType.FLEXIBLE),
                REQUEST_CODE_FLEXIBLE_UPDATE
            )
        }.getOrDefault(false)
    }

    override fun completeUpdate() {
        runCatching { appUpdateManager.completeUpdate() }
    }

    override fun release() {
        if (released) return
        released = true
        runCatching { appUpdateManager.unregisterListener(installStateListener) }
    }

    companion object {
        const val REQUEST_CODE_FLEXIBLE_UPDATE: Int = 9098
    }
}
