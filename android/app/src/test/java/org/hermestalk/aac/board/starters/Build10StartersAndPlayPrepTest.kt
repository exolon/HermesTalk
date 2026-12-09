package org.hermestalk.aac.board.starters

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.symbols.TileCustomizations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

class Build10StartersAndPlayPrepTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun allThreeStartersShareIdenticalPinnedCoreAndValidStructure() {
        val dummyDir = tempFolder.newFolder("probe")
        val profile = UserProfile(id = "test-profile")
        val expectedCoreLabels = listOf("θέλω", "όχι", "ναι", "κι άλλο", "σταμάτα", "βοήθεια")

        val levelIds = listOf(
            GreekStarterCatalog.LEVEL_1_ID,
            GreekStarterCatalog.LEVEL_2_ID,
            GreekStarterCatalog.LEVEL_3_ID
        )

        var referenceCoreOrder: List<List<String?>>? = null
        var referenceCoreLabels: List<String>? = null

        for (levelId in levelIds) {
            val boardset = GreekStarterCatalog.buildBoardset(
                starterId = levelId,
                boardsetId = "test-bs",
                boardsetDir = dummyDir,
                profile = profile
            )

            val rootBoard = boardset.boardsById[boardset.rootBoardId]
            assertNotNull("Root board must exist for $levelId", rootBoard)
            val coreBoardId = rootBoard!!.extHermesPinnedCoreBoardId
            assertEquals(GreekStarterBuilderDsl.CORE_BOARD_ID, coreBoardId)

            val coreBoard = boardset.boardsById[coreBoardId]
            assertNotNull("Pinned core board must exist for $levelId", coreBoard)
            assertEquals(3, coreBoard!!.grid.rows)
            assertEquals(2, coreBoard.grid.columns)

            val flattenedCoreIds = coreBoard.grid.order.flatten().filterNotNull()
            val flattenedCoreLabels = flattenedCoreIds.map { id -> coreBoard.buttonMap()[id]!!.label }
            assertEquals(expectedCoreLabels, flattenedCoreLabels)

            if (referenceCoreOrder == null) {
                referenceCoreOrder = coreBoard.grid.order
                referenceCoreLabels = flattenedCoreLabels
            } else {
                assertEquals("Pinned core IDs/slots must match across levels ($levelId)", referenceCoreOrder, coreBoard.grid.order)
                assertEquals("Pinned core labels must match across levels ($levelId)", referenceCoreLabels, flattenedCoreLabels)
            }

            // Validate every board in this starter level
            for ((boardId, board) in boardset.boardsById) {
                assertTrue("Board '$boardId' in $levelId must be in manifest paths", boardset.manifest.paths.boards.containsKey(boardId))
                assertEquals("Grid row count mismatch in $levelId/$boardId", board.grid.rows, board.grid.order.size)

                val seenButtonIdsInGrid = mutableSetOf<String>()
                val seenCoords = mutableSetOf<Pair<Int, Int>>()

                board.grid.order.forEachIndexed { r, row ->
                    assertEquals("Grid column count mismatch at row $r in $levelId/$boardId", board.grid.columns, row.size)
                    row.forEachIndexed { c, cellId ->
                        assertTrue("Duplicate coordinate ($r,$c)", seenCoords.add(r to c))
                        if (cellId != null) {
                            assertTrue("Duplicate button ID '$cellId' in grid $levelId/$boardId", seenButtonIdsInGrid.add(cellId))
                            assertNotNull("Missing button '$cellId' in $levelId/$boardId", board.buttonMap()[cellId])
                        }
                    }
                }

                // Every button must have a non-blank label and appear in grid.order; every folder must resolve
                assertEquals(
                    "Button list size must match unique grid cell count in $levelId/$boardId",
                    board.buttons.size,
                    seenButtonIdsInGrid.size
                )
                for (btn in board.buttons) {
                    assertFalse("Blank button label in $levelId/$boardId/${btn.id}", btn.label.isBlank())
                    if (btn.isFolder) {
                        val targetId = btn.loadBoard?.id
                        assertNotNull("Folder '${btn.label}' missing loadBoard.id in $levelId/$boardId", targetId)
                        assertTrue(
                            "Folder '${btn.label}' target '$targetId' missing from boardsById in $levelId",
                            boardset.boardsById.containsKey(targetId)
                        )
                        assertTrue(
                            "Folder '${btn.label}' target '$targetId' missing from manifest in $levelId",
                            boardset.manifest.paths.boards.containsKey(targetId)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun allThreeStartersRoundTripCleanlyThroughObzExportAndImport() = runTest {
        val dummyDir = tempFolder.newFolder("obz-roundtrip")
        val importedImagesDir = tempFolder.newFolder("obz-imported-images")
        val profile = UserProfile(id = "rt-profile")

        for (levelId in listOf(
            GreekStarterCatalog.LEVEL_1_ID,
            GreekStarterCatalog.LEVEL_2_ID,
            GreekStarterCatalog.LEVEL_3_ID
        )) {
            val starter = GreekStarterCatalog.buildBoardset(levelId, "bs-$levelId", dummyDir, profile)
            val baos = ByteArrayOutputStream()
            ObzArchiveManager.exportObz(
                boardset = starter,
                customizations = TileCustomizations(),
                outputStream = baos,
                importedImagesDir = importedImagesDir,
                loadPackBlob = { _, _ -> null }
            )

            val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(baos.toByteArray()))
            assertEquals(starter.boardsById.size, preview.boardCount)
            assertEquals(starter.boardsById.values.sumOf { it.buttons.size }, preview.tileCount)

            val (materialized, _) = ObzArchiveManager.materializeImport(
                preview = preview,
                boardsetId = "restored-$levelId",
                boardsetDir = dummyDir,
                importedImagesDir = importedImagesDir,
                profile = profile
            )

            assertEquals(starter.boardsById.size, materialized.boardsById.size)
            for ((boardId, origBoard) in starter.boardsById) {
                val restoredBoard = materialized.boardsById[boardId]
                assertNotNull("Board $boardId missing after OBZ round-trip ($levelId)", restoredBoard)
                assertEquals(origBoard.buttons.map { it.label }, restoredBoard!!.buttons.map { it.label })
            }
        }
    }

    @Test
    fun freshInstallDefaultsToLevel2WhileExistingCustomBoardsetIsPreservedOnUpgrade() = runTest {
        val workspaceRoot = tempFolder.newFolder("workspace")
        val importedImagesDir = tempFolder.newFolder("imported_images")
        val backupsDir = tempFolder.newFolder("backups")

        val repo = BoardsetRepository(workspaceRoot, importedImagesDir, backupsDir)

        // 1. Fresh install seeds Level 2 (4x5)
        val freshLoaded = repo.loadActiveBoardset()
        assertEquals(GreekStarterCatalog.LEVEL_2_ID, freshLoaded.profile.activeStarterId)
        val freshRoot = freshLoaded.boardsById[freshLoaded.rootBoardId]!!
        assertEquals(5, freshRoot.grid.columns)
        assertEquals(4, freshRoot.extHermesPageRows)

        // 2. Simulate an existing user's customized boardset saved before an app upgrade
        val customizedRoot = freshRoot.copy(
            buttons = freshRoot.buttons.mapIndexed { idx, btn ->
                if (idx == 0) btn.copy(label = "προσαρμοσμένο-νερό") else btn
            }
        )
        val customizedBoardset = freshLoaded.copy(
            boardsById = freshLoaded.boardsById + (freshRoot.id to customizedRoot)
        )
        repo.saveBoardset(customizedBoardset)

        // 3. Re-instantiate repository (simulating app upgrade restart): custom boardset MUST remain untouched
        val upgradedRepo = BoardsetRepository(workspaceRoot, importedImagesDir, backupsDir)
        val reloaded = upgradedRepo.loadActiveBoardset()
        val reloadedFirstLabel = reloaded.boardsById[reloaded.rootBoardId]!!.buttons.first().label
        assertEquals("προσαρμοσμένο-νερό", reloadedFirstLabel)
    }

    @Test
    fun switchingStarterSavesPreSwitchObzBackupBeforeSwapping() = runTest {
        val workspaceRoot = tempFolder.newFolder("ws-switch")
        val importedImagesDir = tempFolder.newFolder("img-switch")
        val backupsDir = tempFolder.newFolder("bak-switch")
        val repo = BoardsetRepository(workspaceRoot, importedImagesDir, backupsDir)

        val initial = repo.loadActiveBoardset()
        val initialRoot = initial.boardsById[initial.rootBoardId]!!
        val editedRoot = initialRoot.copy(
            buttons = initialRoot.buttons.mapIndexed { idx, btn ->
                if (idx == 0) btn.copy(label = "ειδικό-κουμπί") else btn
            }
        )
        val editedBoardset = initial.copy(boardsById = initial.boardsById + (initialRoot.id to editedRoot))
        repo.saveBoardset(editedBoardset)

        val (switched, _) = repo.switchToStarterBoardset(
            starterId = GreekStarterCatalog.LEVEL_3_ID,
            currentBoardset = editedBoardset,
            currentCustomizations = TileCustomizations(),
            loadPackBlob = { _, _ -> null }
        )

        // Verify pre-switch backup was written and contains the user's pre-switch custom tile
        val backupFile = File(backupsDir, BoardsetRepository.PRE_STARTER_SWITCH_BACKUP_FILE)
        assertTrue("pre_starter_switch.obz must exist after starter switch", backupFile.isFile)
        val backupPreview = backupFile.inputStream().use { ObzArchiveManager.inspectImportStream(it) }
        val backupLabels = backupPreview.payload.boardsById.values.flatMap { it.buttons }.map { it.label }
        assertTrue("Backup must preserve custom label before swap", "ειδικό-κουμπί" in backupLabels)

        // Verify active boardset is now Level 3 (5x6) and persisted on disk
        assertEquals(GreekStarterCatalog.LEVEL_3_ID, switched.profile.activeStarterId)
        val switchedRoot = switched.boardsById[switched.rootBoardId]!!
        assertEquals(6, switchedRoot.grid.columns)
        assertEquals(5, switchedRoot.extHermesPageRows)

        val reloaded = repo.loadActiveBoardset()
        assertEquals(GreekStarterCatalog.LEVEL_3_ID, reloaded.profile.activeStarterId)
        assertEquals(switched.boardsById.size, reloaded.boardsById.size)
    }

    @Test
    fun userProfileSerializesStarterAndLastPackFieldsAndDefaultsLegacyJson() {
        val legacyJson = """{"id":"legacy-1","name":"Legacy"}"""
        val decodedLegacy = ObfJson.codec.decodeFromString<UserProfile>(legacyJson)
        assertEquals(GreekStarterCatalog.LEVEL_2_ID, decodedLegacy.activeStarterId)
        assertEquals(null, decodedLegacy.lastAppliedSymbolPackId)

        val updated = decodedLegacy.copy(
            activeStarterId = GreekStarterCatalog.LEVEL_1_ID,
            lastAppliedSymbolPackId = "arasaac-el-v1"
        )
        val roundTrip = ObfJson.codec.decodeFromString<UserProfile>(ObfJson.codec.encodeToString(updated))
        assertEquals(GreekStarterCatalog.LEVEL_1_ID, roundTrip.activeStarterId)
        assertEquals("arasaac-el-v1", roundTrip.lastAppliedSymbolPackId)
    }
}
