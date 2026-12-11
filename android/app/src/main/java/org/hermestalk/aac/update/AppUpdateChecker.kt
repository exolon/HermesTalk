package org.hermestalk.aac.update

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppUpdateUiStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    DOWNLOADED,
    UNAVAILABLE_OFFLINE_OR_SIDELOADED
}

data class AppUpdateState(
    val status: AppUpdateUiStatus = AppUpdateUiStatus.IDLE,
    val availableVersionCode: Int? = null,
    val stalenessDays: Int? = null,
    val downloadProgressFraction: Float? = null,
    val showPassiveBanner: Boolean = false,
    val lastCheckedManually: Boolean = false
)

/**
 * Pure JVM policy governing passive Caregiver update banners (14-day staleness threshold)
 * and offline post-update "What's New" visibility (F60).
 */
object AppUpdatePolicy {
    const val PASSIVE_STALENESS_THRESHOLD_DAYS: Int = 14

    /**
     * Passive Caregiver Settings banner only appears when a Flexible Play update is available
     * AND the installed version has been stale for at least 14 days.
     */
    fun shouldShowPassiveBanner(
        updateAvailable: Boolean,
        flexibleAllowed: Boolean,
        stalenessDays: Int?
    ): Boolean = updateAvailable &&
        flexibleAllowed &&
        (stalenessDays ?: 0) >= PASSIVE_STALENESS_THRESHOLD_DAYS

    /**
     * Offline "What's New" card is shown inside Caregiver Settings only when an existing user
     * upgrades to a newer [currentVersionCode] than their persisted [lastSeenVersionCode].
     * Fresh installs initialize `lastSeenVersionCode = currentVersionCode` so new users are never interrupted.
     */
    fun shouldShowWhatsNewBanner(
        currentVersionCode: Int,
        lastSeenVersionCode: Int
    ): Boolean = currentVersionCode > lastSeenVersionCode
}

/**
 * Play-isolated update checker contract (F60).
 * Pure FOSS / sideloaded builds use [NoOpAppUpdateChecker] with zero Play dependencies or network calls.
 */
interface AppUpdateChecker {
    val updateState: StateFlow<AppUpdateState>

    fun checkForUpdates(manual: Boolean)

    fun startFlexibleUpdate(activity: Activity): Boolean

    fun completeUpdate()

    fun release()
}

/**
 * Offline/FOSS no-op fallback implementation: zero network calls, zero Play dependencies.
 * Silent on passive checks; reports offline/sideloaded status cleanly on explicit manual checks.
 */
class NoOpAppUpdateChecker : AppUpdateChecker {
    private val _updateState = MutableStateFlow(AppUpdateState())
    override val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    override fun checkForUpdates(manual: Boolean) {
        if (manual) {
            _updateState.value = AppUpdateState(
                status = AppUpdateUiStatus.UNAVAILABLE_OFFLINE_OR_SIDELOADED,
                lastCheckedManually = true
            )
        }
    }

    override fun startFlexibleUpdate(activity: Activity): Boolean = false

    override fun completeUpdate() = Unit

    override fun release() = Unit
}
