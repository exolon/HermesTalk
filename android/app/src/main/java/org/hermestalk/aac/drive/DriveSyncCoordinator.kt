package org.hermestalk.aac.drive

import org.hermestalk.aac.board.MyBoardsNamingPolicy
import org.hermestalk.aac.data.repository.BoardDriveSyncLink
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.data.repository.ObzImportException
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.hermestalk.aac.symbols.SymbolBlobPayload
import org.hermestalk.aac.symbols.SymbolSearchHit
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Pure-JVM coordinator for single-`.obz` Google Drive pick/link, push, pull, and version-history
 * restore with optimistic `headRevisionId` conflict detection and `PRE_SYNC` rollback capture.
 */
class DriveSyncCoordinator(
    private val restClient: DriveRestClient,
    private val repository: BoardsetRepository,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    suspend fun processPickedFile(
        token: String,
        fileId: String,
        preferredLinkBoardId: String? = null,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?,
        autoSymbolPackId: String? = null,
        searchSinglePack: (suspend (packId: String, query: String) -> List<SymbolSearchHit>)? = null
    ): DrivePickOutcome {
        val meta = restClient.getFileMetadata(token, fileId)
        if (meta.trashed) throw DriveSyncError.NotFound()
        if (!isSupportedObzName(meta.name)) {
            return DrivePickOutcome.SkippedNonObz(meta.name.ifBlank { fileId })
        }

        val alreadyLinked = repository.findBoardByDriveFileId(meta.id)
        if (alreadyLinked != null) {
            return when (val pulled = pullBoardFromDrive(token, alreadyLinked.id, false, loadPackBlob)) {
                is DrivePullOutcome.Pulled -> DrivePickOutcome.UpdatedExisting(
                    boardset = pulled.boardset,
                    customizations = pulled.customizations,
                    boardId = pulled.boardId,
                    metadata = pulled.metadata
                )
                is DrivePullOutcome.AlreadyUpToDate -> DrivePickOutcome.AlreadyUpToDate(
                    boardId = pulled.boardId,
                    metadata = pulled.metadata
                )
                is DrivePullOutcome.NeedsConflictResolution ->
                    DrivePickOutcome.NeedsConflictResolution(pulled.conflict)
            }
        }

        val (localBoards, _) = repository.loadMyBoardsSnapshot()
        val unlinkedBoards = localBoards.filter { it.driveSync == null }
        val explicitTarget = preferredLinkBoardId?.let { targetId ->
            unlinkedBoards.firstOrNull { it.id == targetId }
        }
        val matchedTarget = explicitTarget ?: findMatchingUnlinkedBoard(meta.name, unlinkedBoards)
        if (matchedTarget != null) {
            return DrivePickOutcome.NeedsLinkConfirmation(
                DrivePendingLinkMatch(file = meta, localBoard = matchedTarget)
            )
        }

        return importPickedFileAsNew(token, meta, autoSymbolPackId, searchSinglePack)
    }

    suspend fun confirmLinkAndPull(
        token: String,
        file: DriveFileMetadata,
        localBoardId: String,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): DrivePullOutcome {
        val rawBytes = restClient.downloadFileBytes(token, file.id, file.sizeBytes)
        val preview = inspectObzBytes(rawBytes)
        val link = buildSyncLink(file, hasLocalChanges = false)
        val (boardset, customizations) = repository.applyDrivePullToBoard(
            boardId = localBoardId,
            preview = preview,
            updatedDriveSync = link,
            loadPackBlob = loadPackBlob
        ) ?: throw DriveSyncError.NotFound("Local board '$localBoardId' was not found.")
        return DrivePullOutcome.Pulled(boardset, customizations, localBoardId, file)
    }

    suspend fun importPickedFileAsNew(
        token: String,
        file: DriveFileMetadata,
        autoSymbolPackId: String? = null,
        searchSinglePack: (suspend (packId: String, query: String) -> List<SymbolSearchHit>)? = null
    ): DrivePickOutcome.ImportedNew {
        val rawBytes = restClient.downloadFileBytes(token, file.id, file.sizeBytes)
        val preview = inspectObzBytes(rawBytes)
        val link = buildSyncLink(file, hasLocalChanges = false)
        val (boardset, cust, record) = repository.importBoardFromDrive(
            preview = preview,
            driveSync = link,
            autoSymbolPackId = autoSymbolPackId,
            searchSinglePack = searchSinglePack
        )
        return DrivePickOutcome.ImportedNew(boardset, cust, record)
    }

    suspend fun pushBoardToDrive(
        token: String,
        boardId: String,
        forceOverwrite: Boolean = false,
        saveAsNewCopy: Boolean = false,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): DrivePushOutcome {
        val (record, boardset, customizations) = repository.loadBoardsetForDriveSync(boardId)
            ?: throw DriveSyncError.NotFound("Local board '$boardId' was not found.")

        val existingLink = record.driveSync
        if (existingLink != null && !saveAsNewCopy && !forceOverwrite) {
            val remoteMeta = restClient.getFileMetadata(token, existingLink.fileId)
            if (remoteMeta.trashed) {
                throw DriveSyncError.NotFound("The linked Google Drive file is in the trash.")
            }
            val remoteChanged = existingLink.headRevisionId != null &&
                remoteMeta.headRevisionId != null &&
                remoteMeta.headRevisionId != existingLink.headRevisionId
            if (remoteChanged) {
                return DrivePushOutcome.NeedsConflictResolution(
                    DrivePendingConflict(
                        origin = DriveConflictOrigin.PUSH,
                        boardId = boardId,
                        boardName = record.name,
                        remoteFile = remoteMeta
                    )
                )
            }
        }

        val obzBytes = ByteArrayOutputStream().use { out ->
            ObzArchiveManager.exportObz(
                boardset = boardset,
                customizations = customizations,
                outputStream = out,
                importedImagesDir = repository.importedImagesDir,
                tileAudioDir = repository.tileAudioDir,
                loadPackBlob = loadPackBlob
            )
            out.toByteArray()
        }

        val uploadedMeta = if (existingLink == null || saveAsNewCopy) {
            val exportName = MyBoardsNamingPolicy.buildExportFileName(record.name)
            restClient.createObzFile(token, exportName, obzBytes)
        } else {
            val fileName = existingLink.fileName.ifBlank { MyBoardsNamingPolicy.buildExportFileName(record.name) }
            restClient.updateObzFile(token, existingLink.fileId, fileName, obzBytes)
        }

        val updatedLink = buildSyncLink(uploadedMeta, hasLocalChanges = false)
        val updatedBoards = repository.updateBoardDriveSync(boardId, updatedLink)
        return DrivePushOutcome.Uploaded(
            boardId = boardId,
            metadata = uploadedMeta,
            updatedBoards = updatedBoards
        )
    }

    suspend fun pullBoardFromDrive(
        token: String,
        boardId: String,
        forceOverwriteLocal: Boolean = false,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): DrivePullOutcome {
        val (record, _, _) = repository.loadBoardsetForDriveSync(boardId)
            ?: throw DriveSyncError.NotFound("Local board '$boardId' was not found.")
        val existingLink = record.driveSync
            ?: throw DriveSyncError.NotFound("Board '${record.name}' is not linked to Google Drive.")

        val remoteMeta = restClient.getFileMetadata(token, existingLink.fileId)
        if (remoteMeta.trashed) {
            throw DriveSyncError.NotFound("The linked Google Drive file is in the trash.")
        }

        val remoteChanged = existingLink.headRevisionId == null ||
            remoteMeta.headRevisionId == null ||
            remoteMeta.headRevisionId != existingLink.headRevisionId

        if (!forceOverwriteLocal && existingLink.hasLocalChanges && remoteChanged) {
            return DrivePullOutcome.NeedsConflictResolution(
                DrivePendingConflict(
                    origin = DriveConflictOrigin.PULL,
                    boardId = boardId,
                    boardName = record.name,
                    remoteFile = remoteMeta
                )
            )
        }

        if (!forceOverwriteLocal && !remoteChanged && !existingLink.hasLocalChanges) {
            val refreshedLink = buildSyncLink(remoteMeta, hasLocalChanges = false)
            repository.updateBoardDriveSync(boardId, refreshedLink)
            return DrivePullOutcome.AlreadyUpToDate(boardId, remoteMeta)
        }

        val rawBytes = restClient.downloadFileBytes(token, remoteMeta.id, remoteMeta.sizeBytes)
        val preview = inspectObzBytes(rawBytes)
        val updatedLink = buildSyncLink(remoteMeta, hasLocalChanges = false)
        val (boardset, customizations) = repository.applyDrivePullToBoard(
            boardId = boardId,
            preview = preview,
            updatedDriveSync = updatedLink,
            loadPackBlob = loadPackBlob
        ) ?: throw DriveSyncError.NotFound("Local board '$boardId' was not found.")

        return DrivePullOutcome.Pulled(boardset, customizations, boardId, remoteMeta)
    }

    suspend fun listBoardRevisions(
        token: String,
        boardId: String
    ): DriveBoardRevisionsResult {
        val (record, _, _) = repository.loadBoardsetForDriveSync(boardId)
            ?: throw DriveSyncError.NotFound("Local board '$boardId' was not found.")
        val link = record.driveSync
            ?: throw DriveSyncError.NotFound("Board '${record.name}' is not linked to Google Drive.")

        val liveMeta = restClient.getFileMetadata(token, link.fileId)
        if (liveMeta.trashed) {
            throw DriveSyncError.NotFound("The linked Google Drive file is in the trash.")
        }
        val revisions = restClient.listFileRevisions(token, link.fileId)
        return DriveBoardRevisionsResult(
            boardId = boardId,
            fileId = link.fileId,
            liveHeadRevisionId = liveMeta.headRevisionId,
            revisions = revisions
        )
    }

    suspend fun restoreDriveRevision(
        token: String,
        boardId: String,
        revisionId: String,
        loadPackBlob: suspend (packId: String, symbolId: String) -> SymbolBlobPayload?
    ): DriveRevisionRestoreOutcome {
        val (record, _, _) = repository.loadBoardsetForDriveSync(boardId)
            ?: throw DriveSyncError.NotFound("Local board '$boardId' was not found.")
        val link = record.driveSync
            ?: throw DriveSyncError.NotFound("Board '${record.name}' is not linked to Google Drive.")

        val liveMeta = restClient.getFileMetadata(token, link.fileId)
        if (liveMeta.trashed) {
            throw DriveSyncError.NotFound("The linked Google Drive file is in the trash.")
        }

        val isCurrentHead = !liveMeta.headRevisionId.isNullOrBlank() && revisionId == liveMeta.headRevisionId
        val rawBytes = if (isCurrentHead) {
            restClient.downloadFileBytes(token, liveMeta.id, liveMeta.sizeBytes)
        } else {
            try {
                restClient.pinRevisionKeepForever(token, liveMeta.id, revisionId)
            } catch (pinErr: DriveSyncError.Forbidden) {
                // Non-owner editors may fail keepForever PATCH; still attempt revision download.
            } catch (pinErr: DriveSyncError.BadRequest) {
                // Some shared/non-pinnable revisions reject keepForever; still attempt download.
            }
            try {
                restClient.downloadRevisionBytes(token, liveMeta.id, revisionId)
            } catch (dlErr: DriveSyncError.Forbidden) {
                throw DriveSyncError.OwnerRequiredForOldRevision(cause = dlErr)
            } catch (dlErr: DriveSyncError.NotFound) {
                throw DriveSyncError.OwnerRequiredForOldRevision(cause = dlErr)
            }
        }

        val preview = inspectObzBytes(rawBytes)
        val restoredOlder = !isCurrentHead
        val updatedLink = buildSyncLink(
            meta = liveMeta,
            hasLocalChanges = restoredOlder,
            syncedRevisionId = revisionId
        )
        val (boardset, customizations) = repository.applyDrivePullToBoard(
            boardId = boardId,
            preview = preview,
            updatedDriveSync = updatedLink,
            loadPackBlob = loadPackBlob
        ) ?: throw DriveSyncError.NotFound("Local board '$boardId' was not found.")

        return DriveRevisionRestoreOutcome(
            boardset = boardset,
            customizations = customizations,
            boardId = boardId,
            liveMetadata = liveMeta,
            restoredRevisionId = revisionId,
            restoredOlderRevision = restoredOlder
        )
    }

    private fun inspectObzBytes(bytes: ByteArray) = try {
        ObzArchiveManager.inspectImportStream(ByteArrayInputStream(bytes))
    } catch (exc: ObzImportException) {
        throw DriveSyncError.InvalidArchive(exc.message ?: "Invalid .obz archive.", exc)
    }

    private fun buildSyncLink(
        meta: DriveFileMetadata,
        hasLocalChanges: Boolean,
        syncedRevisionId: String? = meta.headRevisionId
    ): BoardDriveSyncLink =
        BoardDriveSyncLink(
            fileId = meta.id,
            fileName = meta.name.ifBlank { "${meta.id}.obz" },
            headRevisionId = meta.headRevisionId,
            syncedRevisionId = syncedRevisionId,
            modifiedTime = meta.modifiedTime,
            md5Checksum = meta.md5Checksum,
            lastSyncedAtMs = clock(),
            hasLocalChanges = hasLocalChanges
        )

    companion object {
        fun isSupportedObzName(rawName: String): Boolean {
            val lower = rawName.trim().lowercase(Locale.ROOT)
            return lower.endsWith(".obz") || lower.endsWith(".obz.zip")
        }

        fun stripObzExtension(rawName: String): String {
            val trimmed = rawName.trim()
            val lower = trimmed.lowercase(Locale.ROOT)
            return when {
                lower.endsWith(".obz.zip") -> trimmed.dropLast(8)
                lower.endsWith(".obz") -> trimmed.dropLast(4)
                else -> trimmed
            }.trim()
        }

        internal fun findMatchingUnlinkedBoard(
            driveFileName: String,
            unlinkedBoards: List<UserBoardRecord>
        ): UserBoardRecord? {
            val cleanDriveBase = normalizeTitleForMatch(stripObzExtension(driveFileName))
            if (cleanDriveBase.isEmpty()) return null
            return unlinkedBoards.firstOrNull { board ->
                val boardNorm = normalizeTitleForMatch(board.name)
                val exportNorm = normalizeTitleForMatch(stripObzExtension(MyBoardsNamingPolicy.buildExportFileName(board.name)))
                boardNorm == cleanDriveBase || exportNorm == cleanDriveBase
            }
        }

        private fun normalizeTitleForMatch(raw: String): String =
            raw.trim()
                .lowercase(Locale.ROOT)
                .replace(Regex("[_\\-]+"), " ")
                .replace(Regex("\\s+"), " ")
    }
}
