package org.hermestalk.aac.board

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.hermestalk.aac.R
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.DeleteBoardResult
import org.hermestalk.aac.data.repository.MyBoardsStore
import org.hermestalk.aac.data.repository.RoutineSnapshotStore
import org.hermestalk.aac.symbols.TileCustomizations
import org.hermestalk.aac.symbols.TileSymbolOverride
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class BoardsManagerTest {

    @Test
    fun builtInLibraryMapsAllBundledSlugsToCleanBilingualMetadataAndCategories() {
        val slugsToVerify = listOf(
            "starter_el_l1_3x3", "lvl1",
            "starter_el_l2_4x5", "lvl2", "dev-boardset-0001",
            "starter_el_l3_5x6", "lvl3",
            "starter_en_l2_4x5", "English-core+fringe",
            "car-travel-el-v1", "car-travel"
        )
        for (slug in slugsToVerify) {
            val tpl = BuiltInBoardLibrary.findByIdOrSlug(slug)
            assertNotNull("Expected bundled slug '$slug' to resolve cleanly", tpl)
            tpl!!
            assertFalse("Greek title for $slug must not be raw slug", MyBoardsNamingPolicy.isRawSlug(tpl.titleEl))
            assertFalse("English title for $slug must not be raw slug", MyBoardsNamingPolicy.isRawSlug(tpl.titleEn))
            assertTrue(tpl.descriptionEl.isNotBlank())
            assertTrue(tpl.descriptionEn.isNotBlank())
            assertTrue(tpl.tileCount > 0)
            assertTrue(tpl.gridRows > 0 && tpl.gridColumns > 0)
        }

        // Core Vocabularies vs Routines & Places split
        assertEquals(4, BuiltInBoardLibrary.coreVocabularies.size)
        assertEquals(1, BuiltInBoardLibrary.routinesAndPlaces.size)
        assertEquals(GreekStarterCatalog.CAR_TRAVEL_ID, BuiltInBoardLibrary.routinesAndPlaces.first().id)
        assertEquals("en", BuiltInBoardLibrary.findByIdOrSlug("English-core+fringe")?.language)
        assertEquals("el", BuiltInBoardLibrary.findByIdOrSlug("car-travel")?.language)

        // Raw slug resolution never returns a raw slug
        assertEquals(
            "Car & Travel",
            BuiltInBoardLibrary.resolveHumanTitle("car-travel", null, preferGreek = false)
        )
        assertEquals(
            "Αυτοκίνητο & Διαδρομή",
            BuiltInBoardLibrary.resolveHumanTitle("car-travel", null, preferGreek = true)
        )
    }

    @Test
    fun migrationPreservesExistingCustomizedActiveBoardAndLegacyRoutinesWithoutDataLoss() = runTest {
        val tempRoot = Files.createTempDirectory("hermes-boards-migration").toFile()
        try {
            val workspace = File(tempRoot, "workspace")
            val importedImages = File(tempRoot, "imported_images")
            val backups = File(tempRoot, "backups")
            val tileAudio = File(tempRoot, "tile_audio")
            val routinesDir = File(tempRoot, "routines")
            val legacyOverrides = File(workspace, "profiles/${TileSymbolOverrideStore.FILE_NAME}")

            // Simulate a pre-v1.6.2 (v1.6.1) installation with dev-boardset-0001 + custom tile + override + saved routine
            val legacyDir = File(workspace, "boardsets/${MyBoardsStore.LEGACY_ACTIVE_BOARDSET_ID}")
            val profile = UserProfile(id = "profile-legacy", activeStarterId = GreekStarterCatalog.LEVEL_2_ID)
            val baseBoardset = GreekStarterCatalog.buildBoardset(
                starterId = GreekStarterCatalog.LEVEL_2_ID,
                boardsetId = MyBoardsStore.LEGACY_ACTIVE_BOARDSET_ID,
                boardsetDir = legacyDir,
                profile = profile
            )
            // Add a unique user-authored tile to root board
            val rootBoard = baseBoardset.boardsById[baseBoardset.rootBoardId]!!
            val customTile = ObfButton(id = "user-custom-1", label = "παππούς")
            val updatedRoot = rootBoard.copy(
                buttons = rootBoard.buttons + customTile
            )
            val customizedBoardset = baseBoardset.copy(
                boardsById = baseBoardset.boardsById.toMutableMap().apply { put(rootBoard.id, updatedRoot) }
            )
            // Write legacy files manually as v1.6.1 did
            File(legacyDir, "boards").mkdirs()
            for ((boardId, board) in customizedBoardset.boardsById) {
                val rel = customizedBoardset.manifest.paths.boards[boardId] ?: "boards/$boardId.obf"
                File(legacyDir, rel).apply { parentFile?.mkdirs(); writeText(ObfJson.codec.encodeToString(board)) }
            }
            File(legacyDir, "styles.json").writeText(ObfJson.codec.encodeToString(customizedBoardset.styles))
            File(legacyDir, "manifest.json").writeText(ObfJson.codec.encodeToString(customizedBoardset.manifest))

            val legacyCust = TileCustomizations(
                symbolOverrides = mapOf(
                    TileSymbolOverrideStore.keyFor(rootBoard.id, "user-custom-1") to
                        TileSymbolOverride(symbolPackId = "arasaac-el-v1", symbolId = "1234")
                )
            )
            TileSymbolOverrideStore(legacyOverrides).saveCustomizations(legacyCust)

            // Save a legacy routine snapshot in filesDir/routines/
            val routineStore = RoutineSnapshotStore(routinesDir, backups, importedImages, tileAudio)
            val carBoard = GreekStarterCatalog.buildBoardset(
                starterId = GreekStarterCatalog.CAR_TRAVEL_ID,
                boardsetId = "tmp-car",
                boardsetDir = File(tempRoot, "tmp-car"),
                profile = profile
            )
            routineStore.saveCurrentBoardAsRoutine(
                rawName = "Πρωινή Βόλτα",
                boardset = carBoard,
                customizations = TileCustomizations(),
                loadPackBlob = { _, _ -> null }
            )

            // Run migration via MyBoardsStore
            val store = MyBoardsStore(workspace, importedImages, tileAudio, routinesDir, legacyOverrides)
            val index = store.ensureInitialized(profile, preferGreek = false)

            // Active board preserved + legacy routine migrated into My Boards
            assertEquals(2, index.boards.size)
            assertEquals(MyBoardsStore.LEGACY_ACTIVE_BOARDSET_ID, index.activeBoardId)
            val activeRecord = index.boards.first { it.id == index.activeBoardId }
            assertEquals("Core + Fringe — Level 2", activeRecord.name)
            assertFalse(MyBoardsNamingPolicy.isRawSlug(activeRecord.name))
            assertTrue(index.boards.any { it.name == "Πρωινή Βόλτα" })

            // Verify custom tile & symbol override survived intact
            val (loadedActive, loadedCust) = store.loadActiveBoardset(profile)
            val loadedRoot = loadedActive.boardsById[loadedActive.rootBoardId]!!
            assertTrue(loadedRoot.buttons.any { it.id == "user-custom-1" && it.label == "παππούς" })
            assertEquals(
                "1234",
                loadedCust.symbolOverrides[TileSymbolOverrideStore.keyFor(rootBoard.id, "user-custom-1")]?.symbolId
            )
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun cloningBuiltInTemplateDeduplicatesNamesActivatesCopyAndLeavesTemplateImmutable() {
        val tempRoot = Files.createTempDirectory("hermes-boards-clone").toFile()
        try {
            val store = createStore(tempRoot)
            val profile = UserProfile(id = "profile-clone")
            store.ensureInitialized(profile, preferGreek = false)

            val (firstCopy, _, firstRec) = store.addFromBuiltInTemplate(
                templateId = GreekStarterCatalog.CAR_TRAVEL_ID,
                preferredTitle = "Car & Travel",
                profile = profile,
                preferGreek = false
            )
            assertEquals("Car & Travel", firstRec.name)
            assertEquals(firstRec.id, store.activeBoardId(profile))

            // Edit first copy by adding a tile
            val root1 = firstCopy.boardsById[firstCopy.rootBoardId]!!
            val editedFirst = firstCopy.copy(
                boardsById = firstCopy.boardsById.toMutableMap().apply {
                    put(root1.id, root1.copy(buttons = root1.buttons + ObfButton(id = "extra-tile", label = "παγωτό")))
                }
            )
            store.saveBoardset(editedFirst)

            // Clone same template again -> auto-deduplicated title "(2)" & clean unedited template!
            val (secondCopy, _, secondRec) = store.addFromBuiltInTemplate(
                templateId = GreekStarterCatalog.CAR_TRAVEL_ID,
                preferredTitle = "Car & Travel",
                profile = profile,
                preferGreek = false
            )
            assertEquals("Car & Travel (2)", secondRec.name)
            assertNotEquals(firstRec.id, secondRec.id)
            assertEquals(secondRec.id, store.activeBoardId(profile))

            val root2 = secondCopy.boardsById[secondCopy.rootBoardId]!!
            assertFalse("Second template clone must not contain edits made to first copy", root2.buttons.any { it.id == "extra-tile" })

            // Verify edits to first copy remained saved independently
            val reloadedFirst = store.loadBoardsetById(firstRec.id, profile)!!.first
            assertTrue(reloadedFirst.boardsById[reloadedFirst.rootBoardId]!!.buttons.any { it.id == "extra-tile" })
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun createEmptyBoardHasZeroTilesAndDeleteBlocksLastRemainingBoard() = runTest {
        val tempRoot = Files.createTempDirectory("hermes-boards-empty-delete").toFile()
        try {
            val repo = BoardsetRepository(
                workspaceRoot = File(tempRoot, "workspace"),
                importedImagesDir = File(tempRoot, "imported_images"),
                backupsDir = File(tempRoot, "backups"),
                tileAudioDir = File(tempRoot, "tile_audio"),
                routinesDir = File(tempRoot, "routines")
            )
            // Fresh install seeds 1 default board
            val (initialBoards, initialActiveId) = repo.loadMyBoardsSnapshot()
            assertEquals(1, initialBoards.size)
            assertTrue(initialActiveId.isNotBlank())

            // Attempting to delete the sole remaining board is blocked
            val blocked = repo.deleteUserBoard(initialActiveId)
            assertEquals(DeleteBoardResult.BlockedLastBoard, blocked)
            assertEquals(1, repo.loadMyBoardsSnapshot().first.size)

            // Create a zero-populated 3x4 English board
            val (emptyBoardset, _, emptyRecord) = repo.createEmptyUserBoard(
                name = "  School   Board  ",
                gridRows = 3,
                gridColumns = 4,
                language = "en"
            )
            assertEquals("School Board", emptyRecord.name)
            assertEquals("en", emptyRecord.language)
            assertEquals(3, emptyRecord.gridRows)
            assertEquals(4, emptyRecord.gridColumns)
            assertEquals(0, emptyRecord.tileCount)

            val root = emptyBoardset.boardsById[emptyBoardset.rootBoardId]!!
            assertTrue("New empty board must have 0 buttons", root.buttons.isEmpty())
            assertEquals(3, root.grid.rows)
            assertEquals(4, root.grid.columns)
            assertNull("New empty board should not force pinned core tiles", root.extHermesPinnedCoreBoardId)

            // Rename & Duplicate
            val renamed = repo.renameUserBoard(emptyRecord.id, "Therapy Room")
            assertEquals("Therapy Room", renamed.first { it.id == emptyRecord.id }.name)

            val dup = repo.duplicateUserBoard(emptyRecord.id)
            assertNotNull(dup)
            assertEquals("Therapy Room (2)", dup!!.first.name)

            // Export non-active board by ID produces valid non-empty .obz bytes
            val baos = ByteArrayOutputStream()
            val exported = repo.exportBoardByIdToStream(initialActiveId, baos) { _, _ -> null }
            assertTrue(exported)
            assertTrue(baos.size() > 100)

            // Delete active board -> another remaining board becomes active automatically
            val deletedActive = repo.deleteUserBoard(emptyRecord.id)
            assertTrue(deletedActive is DeleteBoardResult.Deleted)
            val deletedResult = deletedActive as DeleteBoardResult.Deleted
            assertEquals(2, deletedResult.boards.size)
            assertNotEquals(emptyRecord.id, deletedResult.activeBoardId)
            assertNotNull("Deleting active board must switch to another remaining board", deletedResult.switchedBoardset)

            // Verify Build 32 changelog entry is present
            val build32 = AppChangelog.entries.first { it.buildNumber == 32 }
            assertEquals("1.6.2", build32.version)
            assertEquals(32, build32.buildNumber)
            assertEquals(R.string.changelog_v162, build32.summaryRes)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    private fun createStore(tempRoot: File): MyBoardsStore = MyBoardsStore(
        workspaceRoot = File(tempRoot, "workspace"),
        importedImagesDir = File(tempRoot, "imported_images"),
        tileAudioDir = File(tempRoot, "tile_audio"),
        routinesDir = File(tempRoot, "routines"),
        legacyOverridesFile = File(tempRoot, "workspace/profiles/${TileSymbolOverrideStore.FILE_NAME}")
    )
}
