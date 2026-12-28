package org.hermestalk.aac.drive

import kotlinx.serialization.Serializable
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.symbols.TileCustomizations

object DriveConstants {
    const val DRIVE_FILE_SCOPE: String = "https://www.googleapis.com/auth/drive.file"
    const val MAX_DRIVE_FILE_BYTES: Long = 250L * 1024L * 1024L
    // Match Web Editor's Drive upload/Picker MIME type ("application/zip") so files pushed from
    // Android remain visible in Web Editor's Google Picker across round-trips.
    const val OBZ_MIME_TYPE: String = "application/zip"
    const val DRIVE_API_BASE: String = "https://www.googleapis.com/drive/v3"
    const val DRIVE_UPLOAD_BASE: String = "https://www.googleapis.com/upload/drive/v3"
    const val OAUTH_REVOKE_URL: String = "https://oauth2.googleapis.com/revoke"
}

@Serializable
data class DriveFileMetadata(
    val id: String,
    val name: String = "",
    val mimeType: String? = null,
    val headRevisionId: String? = null,
    val modifiedTime: String? = null,
    val md5Checksum: String? = null,
    val size: String? = null,
    val trashed: Boolean = false
) {
    val sizeBytes: Long?
        get() = size?.toLongOrNull()
}

@Serializable
data class DriveRevisionUser(
    val displayName: String? = null,
    val emailAddress: String? = null
)

@Serializable
data class DriveRevisionMetadata(
    val id: String,
    val modifiedTime: String? = null,
    val keepForever: Boolean = false,
    val size: String? = null,
    val lastModifyingUser: DriveRevisionUser? = null
) {
    val sizeBytes: Long?
        get() = size?.toLongOrNull()
}

@Serializable
internal data class DriveRevisionsListResponse(
    val revisions: List<DriveRevisionMetadata> = emptyList()
)

sealed class DriveSyncError(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause) {
    class NotAuthorized(message: String = "Google Drive is not authorized.", cause: Throwable? = null) :
        DriveSyncError(message, cause)

    class TokenExpired(message: String = "Google Drive access token expired.", cause: Throwable? = null) :
        DriveSyncError(message, cause)

    class BadRequest(message: String = "Google Drive rejected the request.", cause: Throwable? = null) :
        DriveSyncError(message, cause)

    class Forbidden(message: String = "Access to this Google Drive file was denied.", cause: Throwable? = null) :
        DriveSyncError(message, cause)

    class NotFound(message: String = "The linked Google Drive file was not found or was trashed.", cause: Throwable? = null) :
        DriveSyncError(message, cause)

    class OwnerRequiredForOldRevision(
        message: String = "Only the Google Drive file owner can restore older non-pinned versions.",
        cause: Throwable? = null
    ) : DriveSyncError(message, cause)

    class Conflict(message: String = "The Google Drive file changed since the last sync.", cause: Throwable? = null) :
        DriveSyncError(message, cause)

    class NetworkError(message: String = "Google Drive network request failed.", cause: Throwable? = null) :
        DriveSyncError(message, cause)

    class FileTooLarge(message: String = "File exceeds the Drive safety size limit.", cause: Throwable? = null) :
        DriveSyncError(message, cause)

    class InvalidArchive(message: String = "The Drive file is not a valid .obz boardset.", cause: Throwable? = null) :
        DriveSyncError(message, cause)
}

data class DriveRemoteUpdateInfo(
    val boardId: String,
    val fileId: String,
    val remoteHeadRevisionId: String?,
    val remoteModifiedTime: String?,
    val isTrashed: Boolean,
    val hasNewerRemoteVersion: Boolean
)

data class DriveVersionHistoryState(
    val boardId: String,
    val boardName: String,
    val fileId: String,
    val isLoading: Boolean = false,
    val isRestoring: Boolean = false,
    val liveHeadRevisionId: String? = null,
    val localRevisionId: String? = null,
    val localHasChanges: Boolean = false,
    val isRestoredOlderRevision: Boolean = false,
    val revisions: List<DriveRevisionMetadata> = emptyList(),
    val errorKind: DriveFeedbackKind? = null
)

data class DrivePendingLinkMatch(
    val file: DriveFileMetadata,
    val localBoard: UserBoardRecord
)

enum class DriveConflictOrigin {
    PUSH,
    PULL
}

data class DrivePendingConflict(
    val origin: DriveConflictOrigin,
    val boardId: String,
    val boardName: String,
    val remoteFile: DriveFileMetadata
)

enum class DriveFeedbackKind {
    PUSH_SUCCESS,
    PULL_SUCCESS,
    IMPORT_SUCCESS,
    RESTORE_REVISION_SUCCESS,
    UP_TO_DATE,
    UPDATES_CHECK_UP_TO_DATE,
    UPDATES_CHECK_FOUND,
    UNLINKED,
    DISCONNECTED,
    SKIPPED_NON_OBZ,
    ERROR_AUTH,
    ERROR_FORBIDDEN,
    ERROR_OWNER_REQUIRED_FOR_OLD_REVISION,
    ERROR_NOT_FOUND,
    ERROR_NETWORK,
    ERROR_TOO_LARGE,
    ERROR_INVALID_ARCHIVE
}

data class DriveFeedbackNotice(
    val kind: DriveFeedbackKind,
    val detail: String? = null,
    val isError: Boolean = false
)

data class DriveSyncUiState(
    val isAvailable: Boolean = false,
    val isConnected: Boolean = false,
    val isBusy: Boolean = false,
    val isCheckingUpdates: Boolean = false,
    val remoteUpdatesByBoardId: Map<String, DriveRemoteUpdateInfo> = emptyMap(),
    val versionHistory: DriveVersionHistoryState? = null,
    val feedback: DriveFeedbackNotice? = null,
    val pendingLinkMatch: DrivePendingLinkMatch? = null,
    val pendingConflict: DrivePendingConflict? = null
) {
    val hasDriveUpdatesAvailable: Boolean
        get() = remoteUpdatesByBoardId.values.any { it.hasNewerRemoteVersion }
}

data class DriveSyncCallbacks(
    val onOpenOrLinkFromDrive: () -> Unit = {},
    val onSaveActiveBoardToDrive: () -> Unit = {},
    val onCheckForUpdates: () -> Unit = {},
    val onDriveAutoCheckWifiOnlyChange: (Boolean) -> Unit = {},
    val onPullBoard: (String) -> Unit = {},
    val onPushBoard: (String) -> Unit = {},
    val onOpenBoardVersions: (String) -> Unit = {},
    val onRetryLoadVersions: () -> Unit = {},
    val onRestoreDriveRevision: (boardId: String, revisionId: String) -> Unit = { _, _ -> },
    val onDismissVersions: () -> Unit = {},
    val onUnlinkBoard: (String) -> Unit = {},
    val onDisconnectDrive: () -> Unit = {},
    val onConfirmLinkMatch: () -> Unit = {},
    val onImportLinkMatchAsNew: () -> Unit = {},
    val onDismissLinkMatch: () -> Unit = {},
    val onResolveConflictPull: () -> Unit = {},
    val onResolveConflictSaveCopy: () -> Unit = {},
    val onResolveConflictOverwrite: () -> Unit = {},
    val onDismissConflict: () -> Unit = {}
)

sealed class DrivePickOutcome {
    data class ImportedNew(
        val boardset: LoadedBoardset,
        val customizations: TileCustomizations,
        val record: UserBoardRecord
    ) : DrivePickOutcome()

    data class UpdatedExisting(
        val boardset: LoadedBoardset,
        val customizations: TileCustomizations,
        val boardId: String,
        val metadata: DriveFileMetadata
    ) : DrivePickOutcome()

    data class AlreadyUpToDate(
        val boardId: String,
        val metadata: DriveFileMetadata
    ) : DrivePickOutcome()

    data class NeedsLinkConfirmation(val match: DrivePendingLinkMatch) : DrivePickOutcome()
    data class NeedsConflictResolution(val conflict: DrivePendingConflict) : DrivePickOutcome()
    data class SkippedNonObz(val fileName: String) : DrivePickOutcome()
}

sealed class DrivePushOutcome {
    data class Uploaded(
        val boardId: String,
        val metadata: DriveFileMetadata,
        val updatedBoards: List<UserBoardRecord>
    ) : DrivePushOutcome()

    data class NeedsConflictResolution(val conflict: DrivePendingConflict) : DrivePushOutcome()
}

sealed class DrivePullOutcome {
    data class Pulled(
        val boardset: LoadedBoardset,
        val customizations: TileCustomizations,
        val boardId: String,
        val metadata: DriveFileMetadata
    ) : DrivePullOutcome()

    data class AlreadyUpToDate(
        val boardId: String,
        val metadata: DriveFileMetadata
    ) : DrivePullOutcome()

    data class NeedsConflictResolution(val conflict: DrivePendingConflict) : DrivePullOutcome()
}

data class DriveBoardRevisionsResult(
    val boardId: String,
    val fileId: String,
    val liveHeadRevisionId: String?,
    val revisions: List<DriveRevisionMetadata>
)

data class DriveRevisionRestoreOutcome(
    val boardset: LoadedBoardset,
    val customizations: TileCustomizations,
    val boardId: String,
    val liveMetadata: DriveFileMetadata,
    val restoredRevisionId: String,
    val restoredOlderRevision: Boolean
)
