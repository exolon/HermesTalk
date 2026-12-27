package org.hermestalk.aac.data.repository

import kotlinx.coroutines.test.runTest
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.TimeZone

class LocalRollbackStoreTest {

    private lateinit var tempRoot: File

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("hermestalk_rollback_test_").toFile()
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    private fun createSyntheticBoardset(
        boardsetId: String,
        rootName: String,
        tileLabels: List<String>
    ): LoadedBoardset {
        val dir = File(tempRoot, "synthetic/$boardsetId").apply { mkdirs() }
        val buttons = tileLabels.mapIndexed { idx, label ->
            ObfButton(
                id = "btn_$idx",
                label = label,
                extHermesVisibility = ObfButton.Visibility.VISIBLE
            )
        }
        val order = listOf(buttons.map { it.id })
        val rootBoard = ObfBoard(
            id = "home",
            locale = "el-GR",
            name = rootName,
            buttons = buttons,
            grid = ObfGrid(rows = 1, columns = buttons.size.coerceAtLeast(1), order = order)
        )
        return LoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = dir,
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(boards = mapOf("home" to "boards/home.obf"))
            ),
            styles = StyleCatalog(),
            boardsById = mapOf("home" to rootBoard),
            rootBoardId = "home",
            profile = UserProfile(id = "profile-test")
        )
    }

    @Test
    fun t01_evictsOldestBeyondFiveSnapshotCapAndPrunesOrphans() = runTest {
        val rollbackDir = File(tempRoot, "rollback").apply { mkdirs() }
        val importedImagesDir = File(tempRoot, "imported_images").apply { mkdirs() }
        val tileAudioDir = File(tempRoot, "tile_audio").apply { mkdirs() }

        val orphanFile = File(rollbackDir, "snap_stale_orphan.obz").apply {
            writeBytes("orphan-bytes".toByteArray())
        }
        assertTrue(orphanFile.isFile)

        var counter = 0
        val store = LocalRollbackStore(
            rollbackDir = rollbackDir,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir,
            maxSnapshots = 5,
            maxTotalBytes = LocalRollbackStore.DEFAULT_MAX_TOTAL_BYTES,
            idGenerator = { "id_${++counter}" }
        )

        val capturedIds = mutableListOf<String>()
        for (i in 1..7) {
            val boardset = createSyntheticBoardset("board-1", "Πίνακας $i", listOf("Λέξη $i"))
            val entry = store.captureSnapshot(
                reason = RollbackReason.PRE_IMPORT,
                boardId = "board-1",
                boardName = "Πίνακας $i",
                boardset = boardset,
                customizations = TileCustomizations(),
                loadPackBlob = { _, _ -> null },
                nowMs = 1_700_000_000_000L + i * 60_000L
            )
            assertNotNull(entry)
            capturedIds += entry!!.id
        }

        val listed = store.listSnapshots()
        assertEquals(5, listed.size)
        assertEquals(listOf("id_7", "id_6", "id_5", "id_4", "id_3"), listed.map { it.id })

        // Oldest 2 files evicted and orphan pruned
        assertFalse(File(rollbackDir, "snap_id_1.obz").exists())
        assertFalse(File(rollbackDir, "snap_id_2.obz").exists())
        assertFalse(orphanFile.exists())
        assertTrue(File(rollbackDir, "snap_id_7.obz").isFile)
        assertEquals(5, rollbackDir.listFiles { f -> f.name.endsWith(".obz") }?.size)
    }

    @Test
    fun t02_evictsOldestWhenTotalBytesExceedBudget() = runTest {
        val rollbackDir = File(tempRoot, "rollback_bytes").apply { mkdirs() }
        val importedImagesDir = File(tempRoot, "imported_images_bytes").apply { mkdirs() }
        val tileAudioDir = File(tempRoot, "tile_audio_bytes").apply { mkdirs() }

        // Measure a single snapshot size first
        val probeStore = LocalRollbackStore(
            rollbackDir = File(tempRoot, "probe"),
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir
        )
        val boardset = createSyntheticBoardset("board-bytes", "Budget Board", listOf("Νερό", "Φαγητό", "Βοήθεια"))
        val probeEntry = probeStore.captureSnapshot(
            reason = RollbackReason.PRE_RESET,
            boardId = "board-bytes",
            boardName = "Budget Board",
            boardset = boardset,
            customizations = TileCustomizations(),
            loadPackBlob = { _, _ -> null },
            nowMs = 1_700_000_000_000L
        )
        assertNotNull(probeEntry)
        val singleSize = probeEntry!!.sizeBytes
        assertTrue(singleSize > 0L)

        // Allow at most ~2 snapshots by byte budget even though count cap is 5
        val budgetBytes = singleSize * 2L + 32L
        var counter = 0
        val budgetedStore = LocalRollbackStore(
            rollbackDir = rollbackDir,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir,
            maxSnapshots = 5,
            maxTotalBytes = budgetBytes,
            idGenerator = { "b_${++counter}" }
        )

        for (i in 1..4) {
            budgetedStore.captureSnapshot(
                reason = RollbackReason.PRE_SYNC,
                boardId = "board-bytes",
                boardName = "Budget Board",
                boardset = boardset,
                customizations = TileCustomizations(),
                loadPackBlob = { _, _ -> null },
                nowMs = 1_700_000_000_000L + i * 10_000L
            )
        }

        val listed = budgetedStore.listSnapshots()
        assertEquals(2, listed.size)
        assertEquals(listOf("b_4", "b_3"), listed.map { it.id })
        assertTrue(listed.sumOf { it.sizeBytes } <= budgetBytes)
        assertFalse(File(rollbackDir, "snap_b_1.obz").exists())
        assertFalse(File(rollbackDir, "snap_b_2.obz").exists())
    }

    @Test
    fun t03_preEditDeduplicatesOncePerBoardPerLocalCalendarDay() = runTest {
        val rollbackDir = File(tempRoot, "rollback_day").apply { mkdirs() }
        val importedImagesDir = File(tempRoot, "imported_images_day").apply { mkdirs() }
        val tileAudioDir = File(tempRoot, "tile_audio_day").apply { mkdirs() }

        val store = LocalRollbackStore(
            rollbackDir = rollbackDir,
            importedImagesDir = importedImagesDir,
            tileAudioDir = tileAudioDir,
            timeZone = TimeZone.getTimeZone("UTC")
        )

        // 2026-12-27T08:00:00Z, 2026-12-27T22:30:00Z, 2026-12-28T00:05:00Z
        val day1Morning = 1_798_358_400_000L
        val day1Evening = day1Morning + (14 * 60 + 30) * 60_000L
        val day2Early = day1Morning + (16 * 60 + 5) * 60_000L

        assertFalse(store.hasPreEditSnapshotToday("board-a", day1Morning))

        val boardA = createSyntheticBoardset("board-a", "Πίνακας Α", listOf("Ναι"))
        store.captureSnapshot(
            reason = RollbackReason.PRE_EDIT,
            boardId = "board-a",
            boardName = "Πίνακας Α",
            boardset = boardA,
            customizations = TileCustomizations(),
            loadPackBlob = { _, _ -> null },
            nowMs = day1Morning
        )

        assertTrue(store.hasPreEditSnapshotToday("board-a", day1Evening))
        assertFalse(store.hasPreEditSnapshotToday("board-b", day1Evening))
        assertFalse(store.hasPreEditSnapshotToday("board-a", day2Early))
    }

    @Test
    fun t04_deleteUserBoardCapturesPreDeleteSnapshotAndRestoresAsRecreatedBoard() = runTest {
        val repo = BoardsetRepository(
            workspaceRoot = File(tempRoot, "workspace"),
            importedImagesDir = File(tempRoot, "imported_images"),
            backupsDir = File(tempRoot, "backups"),
            tileAudioDir = File(tempRoot, "tile_audio"),
            routinesDir = File(tempRoot, "routines"),
            rollbackDir = File(tempRoot, "rollback")
        )
        repo.loadActiveBoardset()

        val (createdBoardset, _, createdRecord) = repo.createEmptyUserBoard(
            name = "Κοινωνικές φράσεις",
            gridRows = 3,
            gridColumns = 3,
            language = "el"
        )
        val added = BoardsetEditorEngine.addTileAtSlot(
            boardset = createdBoardset,
            boardId = createdBoardset.rootBoardId,
            row = 0,
            col = 0,
            displayLabel = "Καλημέρα",
            spokenTextOverride = null,
            styleId = null,
            isFolder = false
        )
        val createdBtnId = added.createdButtonId!!
        val photoFile = File(repo.importedImagesDir, "photo_morning.webp").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x10, 0x20, 0x30, 0x40))
        }
        val withPhoto = BoardsetEditorEngine.assignLocalPhotoToTile(
            boardset = added.boardset,
            boardId = createdBoardset.rootBoardId,
            buttonId = createdBtnId,
            relativeImagePath = "${ObzArchiveManager.IMPORTED_IMAGES_SUBDIR}/${photoFile.name}"
        )
        repo.saveBoardset(withPhoto)
        val overrideKey = TileSymbolOverrideStore.keyFor(createdBoardset.rootBoardId, createdBtnId)
        val customizations = TileCustomizations(
            symbolOverrides = mapOf(overrideKey to TileSymbolOverride("arasaac", "777"))
        )
        repo.saveTileCustomizations(customizations)

        // Delete the board; remove photo from shared dir to prove rollback archive embedded it
        val deleteResult = repo.deleteUserBoard(createdRecord.id)
        assertTrue(deleteResult is DeleteBoardResult.Deleted)
        photoFile.delete()
        assertFalse(photoFile.exists())

        val snapshots = repo.listRollbackSnapshots()
        val preDelete = snapshots.firstOrNull {
            it.reason == RollbackReason.PRE_DELETE_BOARD && it.boardId == createdRecord.id
        }
        assertNotNull(preDelete)
        assertEquals("Κοινωνικές φράσεις", preDelete!!.boardName)

        // Restore the deleted board
        val restoreResult = repo.restoreRollbackSnapshot(preDelete.id) { _, _ -> null }
        assertNotNull(restoreResult)
        assertTrue(restoreResult!!.recreatedDeletedBoard)

        val (boardsAfter, activeAfter) = repo.loadMyBoardsSnapshot()
        assertEquals(restoreResult.restoredBoardId, activeAfter)
        assertTrue(boardsAfter.any { it.id == restoreResult.restoredBoardId && it.name == "Κοινωνικές φράσεις" })
        val restoredRoot = restoreResult.boardset.boardsById[restoreResult.boardset.rootBoardId]!!
        assertTrue(restoredRoot.buttons.any { it.label == "Καλημέρα" })
        assertEquals(
            TileSymbolOverride("arasaac", "777"),
            restoreResult.customizations.symbolOverrides[overrideKey]
        )
        assertTrue(photoFile.isFile)
        // Deleting then restoring a deleted board should not overwrite any board, so no PRE_RESTORE created
        assertFalse(repo.listRollbackSnapshots().any { it.reason == RollbackReason.PRE_RESTORE })
    }

    @Test
    fun t05_inPlaceRestoreSnapshotsTargetBoardEvenWhenAnotherBoardIsActive() = runTest {
        val repo = BoardsetRepository(
            workspaceRoot = File(tempRoot, "workspace_inplace"),
            importedImagesDir = File(tempRoot, "imported_images_inplace"),
            backupsDir = File(tempRoot, "backups_inplace"),
            tileAudioDir = File(tempRoot, "tile_audio_inplace"),
            routinesDir = File(tempRoot, "routines_inplace"),
            rollbackDir = File(tempRoot, "rollback_inplace")
        )
        val boardAInitial = repo.loadActiveBoardset()
        val boardAId = boardAInitial.boardsetId

        // Customize Board A with a custom tile, local photo, and symbol override
        val addWater = BoardsetEditorEngine.addTileAtSlot(
            boardset = boardAInitial,
            boardId = boardAInitial.rootBoardId,
            row = 0,
            col = 0,
            displayLabel = "Νερό Α",
            spokenTextOverride = null,
            styleId = null,
            isFolder = false
        )
        val waterBtnId = addWater.createdButtonId!!
        val waterPhoto = File(repo.importedImagesDir, "photo_water_a.webp").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05))
        }
        val boardAV1 = BoardsetEditorEngine.assignLocalPhotoToTile(
            boardset = addWater.boardset,
            boardId = boardAInitial.rootBoardId,
            buttonId = waterBtnId,
            relativeImagePath = "${ObzArchiveManager.IMPORTED_IMAGES_SUBDIR}/${waterPhoto.name}"
        )
        repo.saveBoardset(boardAV1)
        val overrideKey = TileSymbolOverrideStore.keyFor(boardAInitial.rootBoardId, waterBtnId)
        val custV1 = TileCustomizations(
            symbolOverrides = mapOf(overrideKey to TileSymbolOverride("arasaac", "123"))
        )
        repo.saveTileCustomizations(custV1)

        // Capture a rollback snapshot of Board A (V1)
        val snapV1 = repo.capturePreEditRollbackIfNeeded(
            boardset = boardAV1,
            customizations = custV1,
            loadPackBlob = { _, _ -> null }
        )
        assertNotNull(snapV1)

        // Mutate Board A to V2 ("Χυμός Α2") and remove photo from disk
        val boardAV2 = BoardsetEditorEngine.updateTile(
            boardset = boardAV1,
            boardId = boardAInitial.rootBoardId,
            buttonId = waterBtnId,
            displayLabel = "Χυμός Α2",
            spokenTextOverride = null,
            styleId = null
        )
        repo.saveBoardset(boardAV2)
        repo.saveTileCustomizations(TileCustomizations())
        waterPhoto.delete()

        // Create and activate Board B so a DIFFERENT board is currently active
        val (_, _, boardBRecord) = repo.createEmptyUserBoard(
            name = "Δεύτερος Πίνακας",
            gridRows = 2,
            gridColumns = 2,
            language = "el"
        )
        assertEquals(boardBRecord.id, repo.loadMyBoardsSnapshot().second)

        // Restore V1 of Board A while Board B is active
        val restored = repo.restoreRollbackSnapshot(snapV1!!.id) { _, _ -> null }
        assertNotNull(restored)
        assertFalse(restored!!.recreatedDeletedBoard)
        assertEquals(boardAId, restored.restoredBoardId)

        // Board A is active again with V1 tile, symbol override, and restored photo
        assertEquals(boardAId, repo.loadMyBoardsSnapshot().second)
        val restoredRoot = restored.boardset.boardsById[restored.boardset.rootBoardId]!!
        assertTrue(restoredRoot.buttons.any { it.label == "Νερό Α" })
        assertFalse(restoredRoot.buttons.any { it.label == "Χυμός Α2" })
        assertEquals(
            TileSymbolOverride("arasaac", "123"),
            restored.customizations.symbolOverrides[overrideKey]
        )
        assertTrue(waterPhoto.isFile)

        // PRE_RESTORE must have snapshotted Board A's V2 state — NOT Board B!
        val preRestore = repo.listRollbackSnapshots().firstOrNull { it.reason == RollbackReason.PRE_RESTORE }
        assertNotNull(preRestore)
        assertEquals(boardAId, preRestore!!.boardId)
        val (_, preRestorePreview) = repo.rollbackStore.inspectSnapshot(preRestore.id)!!
        val preRestoreRoot = preRestorePreview.payload.boardsById[preRestorePreview.payload.rootBoardId]!!
        assertTrue(preRestoreRoot.buttons.any { it.label == "Χυμός Α2" })
    }

    @Test
    fun t06_settingsSearchAndTierIncludeRollbackHistory() {
        assertEquals(
            CaregiverTierPolicy.requiredTierFor(SettingCardId.BACKUP_EXPORT_IMPORT),
            CaregiverTierPolicy.requiredTierFor(SettingCardId.ROLLBACK_HISTORY)
        )
        assertTrue(
            CaregiverTierPolicy.isVisibleInTier(
                SettingCardId.ROLLBACK_HISTORY,
                CaregiverExperienceTier.SOME_EXPERIENCE
            )
        )
        assertTrue(SettingsSearchCatalog.entries.any { it.id == SettingCardId.ROLLBACK_HISTORY })
    }
}
