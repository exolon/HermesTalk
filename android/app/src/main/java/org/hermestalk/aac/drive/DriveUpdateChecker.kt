package org.hermestalk.aac.drive

import org.hermestalk.aac.data.repository.UserBoardRecord

sealed class DriveUpdateCheckResult {
    data object Skipped : DriveUpdateCheckResult()
    data class Completed(val updatesByBoardId: Map<String, DriveRemoteUpdateInfo>) : DriveUpdateCheckResult()
    data class Failed(val error: Throwable) : DriveUpdateCheckResult()
}

/**
 * Lightweight, metadata-only Google Drive update detector (~1 KB JSON per linked board).
 * Never downloads `.obz` bytes automatically, never triggers interactive OAuth prompts on
 * automatic checks, respects a 15-minute throttle window, and optionally gates auto checks
 * to unmetered Wi-Fi.
 */
class DriveUpdateChecker(
    private val restClient: DriveRestClient,
    private val authProvider: DriveAuthProvider,
    private val connectivityChecker: NetworkConnectivityChecker,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val throttleIntervalMs: Long = DEFAULT_THROTTLE_MS
) {
    @Volatile
    private var lastAutoCheckAtMs: Long = Long.MIN_VALUE

    suspend fun checkForUpdates(
        boards: List<UserBoardRecord>,
        manual: Boolean,
        wifiOnly: Boolean,
        explicitToken: String? = null
    ): DriveUpdateCheckResult {
        val linkedBoards = boards.filter { it.driveSync != null }
        if (linkedBoards.isEmpty()) return DriveUpdateCheckResult.Skipped

        val now = clock()
        if (!manual) {
            if (lastAutoCheckAtMs != Long.MIN_VALUE && (now - lastAutoCheckAtMs) < throttleIntervalMs) {
                return DriveUpdateCheckResult.Skipped
            }
            if (wifiOnly) {
                if (!connectivityChecker.isUnmeteredWifi()) return DriveUpdateCheckResult.Skipped
            } else {
                if (!connectivityChecker.isOnline()) return DriveUpdateCheckResult.Skipped
            }
        }

        val initialToken = explicitToken?.takeIf { it.isNotBlank() }
            ?: runCatching { authProvider.getSilentAccessTokenOrNull() }.getOrNull()
        if (initialToken.isNullOrBlank()) {
            return if (manual) {
                DriveUpdateCheckResult.Failed(DriveSyncError.NotAuthorized())
            } else {
                DriveUpdateCheckResult.Skipped
            }
        }

        var token: String = initialToken
        var refreshedAfter401 = false
        val results = linkedMapOf<String, DriveRemoteUpdateInfo>()

        for (board in linkedBoards) {
            val link = board.driveSync ?: continue
            val meta = try {
                restClient.getFileMetadata(token, link.fileId)
            } catch (_: DriveSyncError.TokenExpired) {
                if (refreshedAfter401) {
                    return if (manual) {
                        DriveUpdateCheckResult.Failed(DriveSyncError.TokenExpired())
                    } else {
                        DriveUpdateCheckResult.Skipped
                    }
                }
                refreshedAfter401 = true
                runCatching { authProvider.clearCachedToken() }
                val freshToken = runCatching { authProvider.getSilentAccessTokenOrNull() }.getOrNull()
                if (freshToken.isNullOrBlank()) {
                    return if (manual) {
                        DriveUpdateCheckResult.Failed(DriveSyncError.TokenExpired())
                    } else {
                        DriveUpdateCheckResult.Skipped
                    }
                }
                token = freshToken
                try {
                    restClient.getFileMetadata(token, link.fileId)
                } catch (retryErr: Throwable) {
                    if (retryErr is DriveSyncError.NotFound) {
                        results[board.id] = DriveRemoteUpdateInfo(
                            boardId = board.id,
                            fileId = link.fileId,
                            remoteHeadRevisionId = null,
                            remoteModifiedTime = null,
                            isTrashed = true,
                            hasNewerRemoteVersion = false
                        )
                        continue
                    }
                    return if (manual) DriveUpdateCheckResult.Failed(retryErr) else DriveUpdateCheckResult.Skipped
                }
            } catch (_: DriveSyncError.NotFound) {
                results[board.id] = DriveRemoteUpdateInfo(
                    boardId = board.id,
                    fileId = link.fileId,
                    remoteHeadRevisionId = null,
                    remoteModifiedTime = null,
                    isTrashed = true,
                    hasNewerRemoteVersion = false
                )
                continue
            } catch (err: Throwable) {
                return if (manual) DriveUpdateCheckResult.Failed(err) else DriveUpdateCheckResult.Skipped
            }

            val hasNewer = !meta.trashed &&
                !meta.headRevisionId.isNullOrBlank() &&
                meta.headRevisionId != link.headRevisionId

            results[board.id] = DriveRemoteUpdateInfo(
                boardId = board.id,
                fileId = link.fileId,
                remoteHeadRevisionId = meta.headRevisionId,
                remoteModifiedTime = meta.modifiedTime,
                isTrashed = meta.trashed,
                hasNewerRemoteVersion = hasNewer
            )
        }

        lastAutoCheckAtMs = clock()
        return DriveUpdateCheckResult.Completed(results)
    }

    fun resetThrottle() {
        lastAutoCheckAtMs = Long.MIN_VALUE
    }

    companion object {
        const val DEFAULT_THROTTLE_MS: Long = 15L * 60L * 1000L
    }
}
