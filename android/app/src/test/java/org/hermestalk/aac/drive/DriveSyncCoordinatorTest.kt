package org.hermestalk.aac.drive

import kotlinx.coroutines.test.runTest
import org.hermestalk.aac.data.repository.BoardDriveSyncLink
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.data.repository.RollbackReason
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class DriveSyncCoordinatorTest {

    private lateinit var tempRoot: File

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("hermestalk_drive_sync_test_").toFile()
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    private fun createRepo(name: String): BoardsetRepository = BoardsetRepository(
        workspaceRoot = File(tempRoot, "$name/workspace"),
        importedImagesDir = File(tempRoot, "$name/imported_images"),
        backupsDir = File(tempRoot, "$name/backups"),
        tileAudioDir = File(tempRoot, "$name/tile_audio"),
        routinesDir = File(tempRoot, "$name/routines"),
        rollbackDir = File(tempRoot, "$name/rollback")
    )

    private suspend fun buildValidObzBytes(repo: BoardsetRepository, label: String): ByteArray {
        val (emptyBoardset, cust, _) = repo.createEmptyUserBoard(
            name = "Temp Export",
            gridRows = 2,
            gridColumns = 2,
            language = "el"
        )
        val added = BoardsetEditorEngine.addTileAtSlot(
            boardset = emptyBoardset,
            boardId = emptyBoardset.rootBoardId,
            row = 0,
            col = 0,
            displayLabel = label,
            spokenTextOverride = null,
            styleId = null,
            isFolder = false
        )
        return ByteArrayOutputStream().use { out ->
            ObzArchiveManager.exportObz(
                boardset = added.boardset,
                customizations = cust,
                outputStream = out,
                importedImagesDir = repo.importedImagesDir,
                tileAudioDir = repo.tileAudioDir
            )
            out.toByteArray()
        }
    }

    @Test
    fun t01_saveBoardsetPreservesLinkAndMarksLocalChanges_duplicateClears_andUniqueFileIdEnforced() = runTest {
        val repo = createRepo("meta")
        val initial = repo.loadActiveBoardset()
        val boardAId = initial.boardsetId

        val initialLink = BoardDriveSyncLink(
            fileId = "drive-file-1",
            fileName = "BoardA.obz",
            headRevisionId = "rev-1",
            modifiedTime = "2026-12-27T08:00:00Z",
            lastSyncedAtMs = 1_700_000_000_000L,
            hasLocalChanges = false
        )
        repo.updateBoardDriveSync(boardAId, initialLink)

        // Saving a local edit preserves driveSync and marks hasLocalChanges = true
        val edited = BoardsetEditorEngine.addTileAtSlot(
            boardset = initial,
            boardId = initial.rootBoardId,
            row = 0,
            col = 0,
            displayLabel = "Νέα λέξη",
            spokenTextOverride = null,
            styleId = null,
            isFolder = false
        ).boardset
        repo.saveBoardset(edited)

        val recordAfterEdit = repo.loadMyBoardsSnapshot().first.first { it.id == boardAId }
        assertNotNull(recordAfterEdit.driveSync)
        assertEquals("drive-file-1", recordAfterEdit.driveSync!!.fileId)
        assertTrue(recordAfterEdit.driveSync!!.hasLocalChanges)

        // Duplicating a linked board intentionally clears driveSync on the duplicate
        val (duplicateRecord, _) = repo.duplicateUserBoard(boardAId)!!
        assertNull(duplicateRecord.driveSync)

        // Linking the duplicate to the same fileId enforces 1-to-1 uniqueness by clearing Board A
        repo.updateBoardDriveSync(duplicateRecord.id, initialLink)
        val boardsAfterRelink = repo.loadMyBoardsSnapshot().first
        assertNull(boardsAfterRelink.first { it.id == boardAId }.driveSync)
        assertEquals("drive-file-1", boardsAfterRelink.first { it.id == duplicateRecord.id }.driveSync?.fileId)
    }

    @Test
    fun t02_pushDetectsHeadRevisionConflictAndSupportsSaveAsNewCopy() = runTest {
        val repo = createRepo("push")
        val initial = repo.loadActiveBoardset()
        val boardId = initial.boardsetId

        var remoteHeadRev = "rev-1"
        var createCount = 0
        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse {
                return when {
                    request.method == "POST" && request.headers["X-HTTP-Method-Override"] == null -> {
                        createCount += 1
                        val newId = "file-created-$createCount"
                        DriveHttpResponse(
                            200,
                            """{"id":"$newId","name":"Board.obz","headRevisionId":"rev-$createCount","modifiedTime":"2026-12-27T10:00:00Z"}"""
                                .toByteArray(Charsets.UTF_8)
                        )
                    }
                    request.method == "GET" && request.url.contains("/files/file-created-1?") -> {
                        DriveHttpResponse(
                            200,
                            """{"id":"file-created-1","name":"Board.obz","headRevisionId":"$remoteHeadRev","modifiedTime":"2026-12-27T11:00:00Z","trashed":false}"""
                                .toByteArray(Charsets.UTF_8)
                        )
                    }
                    else -> DriveHttpResponse(
                        200,
                        """{"id":"file-created-1","name":"Board.obz","headRevisionId":"rev-updated"}""".toByteArray(Charsets.UTF_8)
                    )
                }
            }
        }
        val coordinator = DriveSyncCoordinator(DriveRestClient(transport), repo, clock = { 1_700_000_000_000L })

        // First push creates file-created-1 and links board
        val firstPush = coordinator.pushBoardToDrive("tok", boardId) { _, _ -> null }
        assertTrue(firstPush is DrivePushOutcome.Uploaded)
        assertEquals("file-created-1", (firstPush as DrivePushOutcome.Uploaded).metadata.id)

        // Remote changes to rev-2 -> push must stop with conflict
        remoteHeadRev = "rev-2"
        val conflictPush = coordinator.pushBoardToDrive("tok", boardId, forceOverwrite = false) { _, _ -> null }
        assertTrue(conflictPush is DrivePushOutcome.NeedsConflictResolution)
        val conflict = (conflictPush as DrivePushOutcome.NeedsConflictResolution).conflict
        assertEquals(DriveConflictOrigin.PUSH, conflict.origin)
        assertEquals("rev-2", conflict.remoteFile.headRevisionId)

        // Resolving via Save as new copy creates file-created-2 and relinks cleanly
        val copyPush = coordinator.pushBoardToDrive(
            token = "tok",
            boardId = boardId,
            forceOverwrite = true,
            saveAsNewCopy = true
        ) { _, _ -> null }
        assertTrue(copyPush is DrivePushOutcome.Uploaded)
        assertEquals("file-created-2", (copyPush as DrivePushOutcome.Uploaded).metadata.id)
        val linked = repo.loadMyBoardsSnapshot().first.first { it.id == boardId }.driveSync
        assertEquals("file-created-2", linked?.fileId)
        assertFalse(linked!!.hasLocalChanges)
    }

    @Test
    fun t03_pullDetectsLocalConflictAndCapturesPreSyncRollbackBeforeOverwriting() = runTest {
        val helperRepo = createRepo("obz_builder")
        helperRepo.loadActiveBoardset()
        val remoteObzBytes = buildValidObzBytes(helperRepo, "Καινούργιο από Drive")

        val repo = createRepo("pull")
        val initial = repo.loadActiveBoardset()
        val boardId = initial.boardsetId
        val localEdited = BoardsetEditorEngine.addTileAtSlot(
            boardset = initial,
            boardId = initial.rootBoardId,
            row = 0,
            col = 0,
            displayLabel = "Παλιό τοπικό",
            spokenTextOverride = null,
            styleId = null,
            isFolder = false
        ).boardset
        repo.saveBoardset(localEdited)
        repo.updateBoardDriveSync(
            boardId,
            BoardDriveSyncLink(
                fileId = "file-pull-1",
                fileName = "Home.obz",
                headRevisionId = "rev-1",
                hasLocalChanges = true
            )
        )

        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse = when {
                request.url.contains("alt=media") -> DriveHttpResponse(200, remoteObzBytes)
                else -> DriveHttpResponse(
                    200,
                    """{"id":"file-pull-1","name":"Home.obz","headRevisionId":"rev-2","modifiedTime":"2026-12-27T12:00:00Z","size":"${remoteObzBytes.size}","trashed":false}"""
                        .toByteArray(Charsets.UTF_8)
                )
            }
        }
        val coordinator = DriveSyncCoordinator(DriveRestClient(transport), repo, clock = { 1_700_000_005_000L })

        // Because local changes exist AND remote headRevisionId changed, pull stops with conflict
        val conflictRes = coordinator.pullBoardFromDrive("tok", boardId, forceOverwriteLocal = false) { _, _ -> null }
        assertTrue(conflictRes is DrivePullOutcome.NeedsConflictResolution)
        assertEquals(DriveConflictOrigin.PULL, (conflictRes as DrivePullOutcome.NeedsConflictResolution).conflict.origin)

        // Forcing pull captures PRE_SYNC rollback of old local board BEFORE overwriting
        val pulledRes = coordinator.pullBoardFromDrive("tok", boardId, forceOverwriteLocal = true) { _, _ -> null }
        assertTrue(pulledRes is DrivePullOutcome.Pulled)
        val pulled = pulledRes as DrivePullOutcome.Pulled
        val newRoot = pulled.boardset.boardsById[pulled.boardset.rootBoardId]!!
        assertTrue(newRoot.buttons.any { it.label == "Καινούργιο από Drive" })

        val updatedRecord = repo.loadMyBoardsSnapshot().first.first { it.id == boardId }
        assertEquals("rev-2", updatedRecord.driveSync?.headRevisionId)
        assertFalse(updatedRecord.driveSync!!.hasLocalChanges)

        val preSyncSnapshot = repo.listRollbackSnapshots().firstOrNull { it.reason == RollbackReason.PRE_SYNC }
        assertNotNull(preSyncSnapshot)
        val (_, snapshotPreview) = repo.rollbackStore.inspectSnapshot(preSyncSnapshot!!.id)!!
        val snapshotRoot = snapshotPreview.payload.boardsById[snapshotPreview.payload.rootBoardId]!!
        assertTrue(snapshotRoot.buttons.any { it.label == "Παλιό τοπικό" })
    }

    @Test
    fun t04_pickRejectsNonObzMatchesLocalBoardByNameAndImportsNew() = runTest {
        val helperRepo = createRepo("obz_builder_pick")
        helperRepo.loadActiveBoardset()
        val remoteObzBytes = buildValidObzBytes(helperRepo, "Σχολείο")

        val repo = createRepo("pick")
        repo.loadActiveBoardset()
        val (_, _, schoolRecord) = repo.createEmptyUserBoard("Σχολείο", 2, 2, "el")

        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse = when {
                request.url.contains("/files/file-obf?") -> DriveHttpResponse(
                    200,
                    """{"id":"file-obf","name":"single.obf","headRevisionId":"r1","trashed":false}""".toByteArray()
                )
                request.url.contains("/files/file-match?") -> DriveHttpResponse(
                    200,
                    """{"id":"file-match","name":"Σχολείο.obz","headRevisionId":"r1","trashed":false}""".toByteArray(Charsets.UTF_8)
                )
                request.url.contains("/files/file-brand-new?alt=media") -> DriveHttpResponse(200, remoteObzBytes)
                request.url.contains("/files/file-brand-new?") -> DriveHttpResponse(
                    200,
                    """{"id":"file-brand-new","name":"Ταξίδι.obz","headRevisionId":"r1","size":"${remoteObzBytes.size}","trashed":false}"""
                        .toByteArray(Charsets.UTF_8)
                )
                else -> DriveHttpResponse(404, ByteArray(0))
            }
        }
        val coordinator = DriveSyncCoordinator(DriveRestClient(transport), repo)

        val skipped = coordinator.processPickedFile("tok", "file-obf", loadPackBlob = { _, _ -> null })
        assertTrue(skipped is DrivePickOutcome.SkippedNonObz)

        val match = coordinator.processPickedFile("tok", "file-match", loadPackBlob = { _, _ -> null })
        assertTrue(match is DrivePickOutcome.NeedsLinkConfirmation)
        assertEquals(schoolRecord.id, (match as DrivePickOutcome.NeedsLinkConfirmation).match.localBoard.id)

        val imported = coordinator.processPickedFile("tok", "file-brand-new", loadPackBlob = { _, _ -> null })
        assertTrue(imported is DrivePickOutcome.ImportedNew)
        val record = (imported as DrivePickOutcome.ImportedNew).record
        assertEquals("file-brand-new", record.driveSync?.fileId)
        assertFalse(record.driveSync!!.hasLocalChanges)
    }

    @Test
    fun t05_settingsSearchAndTierIncludeDriveSync() {
        assertEquals(
            CaregiverExperienceTier.SOME_EXPERIENCE,
            CaregiverTierPolicy.requiredTierFor(SettingCardId.DRIVE_SYNC)
        )
        assertTrue(
            CaregiverTierPolicy.isVisibleInTier(SettingCardId.DRIVE_SYNC, CaregiverExperienceTier.SOME_EXPERIENCE)
        )
        assertTrue(SettingsSearchCatalog.entries.any { it.id == SettingCardId.DRIVE_SYNC })
    }
}
