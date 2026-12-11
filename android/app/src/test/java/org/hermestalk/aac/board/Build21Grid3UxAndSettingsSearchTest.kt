package org.hermestalk.aac.board

import kotlinx.coroutines.runBlocking
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.LoadBoardRef
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetRepository
import org.hermestalk.aac.data.repository.QuickAddWordEngine
import org.hermestalk.aac.symbols.TileSymbolOverrideStore
import org.hermestalk.aac.ui.components.TouchActivationConfig
import org.hermestalk.aac.ui.components.TouchActivationMode
import org.hermestalk.aac.ui.components.TouchActivationStateMachine
import org.hermestalk.aac.ui.state.AutoReturnPolicy
import org.hermestalk.aac.ui.state.SettingCardId
import org.hermestalk.aac.ui.state.SettingsSearchCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class Build21Grid3UxAndSettingsSearchTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun boardWordFinderMatchesGreekAccentInsensitivelyExtractsNestedPathAndExcludesHidden() {
        val waterBtn = ObfButton(id = "btn_water", label = "Νερό", vocalization = "νερό")
        val secretBtn = ObfButton(id = "btn_secret", label = "Νεράκι", extHermestalkHidden = true)
        val drinksBoard = ObfBoard(
            id = "drinks",
            name = "Ποτά",
            buttons = listOf(waterBtn, secretBtn),
            grid = ObfGrid(rows = 2, columns = 2, order = listOf(listOf("btn_water", "btn_secret"), listOf(null, null))),
            extHermesPageRows = 2
        )
        val drinksFolderBtn = ObfButton(
            id = "fld_drinks",
            label = "Ποτά",
            loadBoard = LoadBoardRef(id = "drinks", path = "boards/drinks.obf")
        )
        val foodBoard = ObfBoard(
            id = "food",
            name = "Φαγητό",
            buttons = listOf(drinksFolderBtn),
            grid = ObfGrid(rows = 2, columns = 2, order = listOf(listOf("fld_drinks", null), listOf(null, null))),
            extHermesPageRows = 2
        )
        val foodFolderBtn = ObfButton(
            id = "fld_food",
            label = "Φαγητό",
            loadBoard = LoadBoardRef(id = "food", path = "boards/food.obf")
        )
        val homeBoard = ObfBoard(
            id = "home",
            name = "Αρχική",
            buttons = listOf(foodFolderBtn),
            grid = ObfGrid(rows = 2, columns = 2, order = listOf(listOf("fld_food", null), listOf(null, null))),
            extHermesPageRows = 2
        )
        val boardset = org.hermestalk.aac.data.repository.LoadedBoardset(
            boardsetId = "test",
            boardsetDir = tempFolder.root,
            manifest = BoardManifest(
                root = "boards/home.obf",
                paths = ManifestPaths(
                    boards = mapOf(
                        "home" to "boards/home.obf",
                        "food" to "boards/food.obf",
                        "drinks" to "boards/drinks.obf"
                    )
                )
            ),
            styles = org.hermestalk.aac.data.model.StyleCatalog(),
            boardsById = mapOf("home" to homeBoard, "food" to foodBoard, "drinks" to drinksBoard),
            rootBoardId = "home",
            profile = UserProfile(id = "p1")
        )

        val index = BoardWordFinder.indexBoardset(boardset, includeHidden = false)
        // Hidden tile excluded in communicator mode
        assertTrue(index.none { it.buttonId == "btn_secret" })

        // Unaccented lowercase "νερο" matches accented "Νερό" across nested folders
        val matches = BoardWordFinder.search("νερο", index)
        assertEquals(1, matches.size)
        val waterMatch = matches.single()
        assertEquals("btn_water", waterMatch.buttonId)
        assertEquals("Αρχική › Φαγητό › Ποτά", waterMatch.breadcrumbLabel)
        assertEquals(listOf("fld_food", "fld_drinks"), waterMatch.pathSteps.map { it.folderButtonId })

        val pathway = BoardWordFinder.toGuidedPathway(waterMatch)
        assertEquals("fld_food", pathway.highlightedFringeButtonId("home"))
        assertEquals("fld_drinks", pathway.highlightedFringeButtonId("food"))
        assertEquals("btn_water", pathway.highlightedFringeButtonId("drinks"))
    }

    @Test
    fun touchActivationStateMachineHandlesHoldFirstItemAndReleaseModesCleanly() {
        // 1. TOUCH_AND_HOLD: early lift cancels cleanly; full hold fires once
        val holdConfig = TouchActivationConfig(mode = TouchActivationMode.TOUCH_AND_HOLD, holdDurationMs = 400, debounceMs = 150)
        val holdMachine = TouchActivationStateMachine()
        assertNull(holdMachine.onPointerDown("t1", 1000L, holdConfig).activatedTileId)
        val halfway = holdMachine.onHoldTick(200, 1200L, holdConfig)
        assertNull(halfway.activatedTileId)
        assertEquals(0.5f, halfway.holdProgress, 0.01f)
        // Lift early -> does NOT activate
        assertNull(holdMachine.onPointerUp("t1", 1250L, holdConfig).activatedTileId)

        // Full hold completes at 400ms -> activates t1 once
        holdMachine.onPointerDown("t1", 2000L, holdConfig)
        val completed = holdMachine.onHoldTick(400, 2400L, holdConfig)
        assertEquals("t1", completed.activatedTileId)
        assertEquals(1f, completed.holdProgress, 0.01f)
        // Subsequent lift after already firing does not double-fire
        assertNull(holdMachine.onPointerUp("t1", 2450L, holdConfig).activatedTileId)

        // 2. FIRST_ITEM_TOUCHED: locks onto initial tile and ignores drift onto neighbor
        val firstConfig = TouchActivationConfig(mode = TouchActivationMode.FIRST_ITEM_TOUCHED, debounceMs = 150)
        val firstMachine = TouchActivationStateMachine()
        assertNull(firstMachine.onPointerDown("t_initial", 3000L, firstConfig).activatedTileId)
        val drift = firstMachine.onPointerMove("t_neighbor", firstConfig)
        assertEquals("t_initial", drift.hoveredTileId)
        val lifted = firstMachine.onPointerUp("t_neighbor", 3200L, firstConfig)
        assertEquals("t_initial", lifted.activatedTileId)

        // 3. ON_RELEASE: tracks slide hover across neighbors and fires whichever tile pointer lifts off
        val releaseConfig = TouchActivationConfig(mode = TouchActivationMode.ON_RELEASE, debounceMs = 150)
        val releaseMachine = TouchActivationStateMachine()
        assertNull(releaseMachine.onPointerDown("t_a", 4000L, releaseConfig).activatedTileId)
        val slide = releaseMachine.onPointerMove("t_b", releaseConfig)
        assertEquals("t_b", slide.hoveredTileId)
        val releaseFire = releaseMachine.onPointerUp("t_b", 4180L, releaseConfig)
        assertEquals("t_b", releaseFire.activatedTileId)
    }

    @Test
    fun quickAddWordAppendsWithoutMutatingExistingTileCoordinates() = runBlocking {
        val repo = BoardsetRepository(
            workspaceRoot = tempFolder.newFolder("ws_qa"),
            importedImagesDir = tempFolder.newFolder("img_qa"),
            backupsDir = tempFolder.newFolder("bak_qa")
        )
        val loaded = repo.loadActiveBoardset()
        val folders = QuickAddWordEngine.listTargetFolders(loaded)
        val targetFolder = folders.first { !it.isHome }
        val beforeBoard = loaded.boardsById[targetFolder.boardId]!!
        val existingPositions = mutableMapOf<String, Pair<Int, Int>>()
        beforeBoard.grid.order.forEachIndexed { r, row ->
            row.forEachIndexed { c, id ->
                if (id != null) existingPositions[id] = r to c
            }
        }

        val mutation = QuickAddWordEngine.appendWordToFolder(
            boardset = loaded,
            targetBoardId = targetFolder.boardId,
            displayLabel = "Μπανάνα",
            styleId = targetFolder.suggestedStyleId
        )
        val createdId = mutation.createdButtonId
        assertTrue("Quick Add must create a new button ID", !createdId.isNullOrBlank())

        val afterBoard = mutation.boardset.boardsById[targetFolder.boardId]!!
        assertEquals(beforeBoard.buttons.size + 1, afterBoard.buttons.size)
        assertTrue(afterBoard.buttons.any { it.id == createdId && it.label == "Μπανάνα" })

        // Every pre-existing tile stays at its exact original (row, col) coordinate!
        for ((existingId, expectedCoords) in existingPositions) {
            val (r, c) = expectedCoords
            assertEquals(
                "Existing tile $existingId must stay fixed at ($r, $c)",
                existingId,
                afterBoard.grid.order.getOrNull(r)?.getOrNull(c)
            )
        }
    }

    @Test
    fun stayInFolderSuppressesAutoReturnAndRoundTripsThroughObfJson() {
        val folderBoard = ObfBoard(
            id = "folder_food",
            name = "Φαγητό",
            extHermesAutoReturn = "always"
        )
        val normalTile = ObfButton(id = "b_normal", label = "μήλο", extHermestalkStayInFolder = false)
        val stayTile = ObfButton(id = "b_stay", label = "κι άλλο", extHermestalkStayInFolder = true)

        assertTrue(
            "Normal sibling tile inside auto-return folder must still auto-return",
            AutoReturnPolicy.shouldAutoReturn(
                currentBoard = folderBoard,
                isRootBoard = false,
                isFromCorePane = false,
                button = normalTile,
                globalAutoReturnEnabled = true
            )
        )
        assertFalse(
            "Tile with stayInFolder=true must suppress Auto-Return",
            AutoReturnPolicy.shouldAutoReturn(
                currentBoard = folderBoard,
                isRootBoard = false,
                isFromCorePane = false,
                button = stayTile,
                globalAutoReturnEnabled = true
            )
        )

        // OBF JSON serialization round-trip preserves ext_hermestalk_stay_in_folder
        val encoded = ObfJson.codec.encodeToString(ObfButton.serializer(), stayTile)
        assertTrue(encoded.contains("ext_hermestalk_stay_in_folder"))
        val decoded = ObfJson.codec.decodeFromString(ObfButton.serializer(), encoded)
        assertTrue(decoded.stayInFolder)

        // Legacy button JSON without field defaults safely to false
        val legacy = ObfJson.codec.decodeFromString(ObfButton.serializer(), """{"id":"legacy1","label":"νερό"}""")
        assertFalse(legacy.stayInFolder)
    }

    @Test
    fun settingsSearchCatalogMatchesGreekAccentInsensitiveAndEnglishSynonymsAcrossTabs() {
        assertTrue(SettingCardId.OLED_TRUE_BLACK in SettingsSearchCatalog.search("oled").map { it.id })
        assertTrue(SettingCardId.OLED_TRUE_BLACK in SettingsSearchCatalog.search("μαυρο").map { it.id })
        assertTrue(SettingCardId.SPEECH_ENGINE in SettingsSearchCatalog.search("φωνη").map { it.id })
        assertTrue(SettingCardId.FOLDER_NAV_SOUND in SettingsSearchCatalog.search("ηχος").map { it.id })
        assertTrue(SettingCardId.SCREEN_PINNING in SettingsSearchCatalog.search("kiosk").map { it.id })
        assertTrue(SettingCardId.SCREEN_PINNING in SettingsSearchCatalog.search("κλειδωμα").map { it.id })
        assertTrue(SettingCardId.PRINTABLE_PDF in SettingsSearchCatalog.search("pdf").map { it.id })
        assertTrue(SettingCardId.QUOKKA_AUDIT in SettingsSearchCatalog.search("quokka").map { it.id })
        assertTrue(SettingCardId.APP_UPDATES in SettingsSearchCatalog.search("update").map { it.id })
        assertTrue(SettingCardId.TOUCH_ACTIVATION in SettingsSearchCatalog.search("dwell").map { it.id })
        assertTrue(SettingCardId.TOUCH_ACTIVATION in SettingsSearchCatalog.search("αφη").map { it.id })
        assertTrue(SettingCardId.FIND_WORD in SettingsSearchCatalog.search("ευρεση").map { it.id })
        assertTrue(SettingCardId.QUICK_ADD_WORD in SettingsSearchCatalog.search("προσθηκη").map { it.id })
        assertTrue(SettingsSearchCatalog.search("   ").isEmpty())
    }

    @Test
    fun appChangelogContainsBuild21V0910WithGreekAndEnglishStrings() {
        val entry = AppChangelog.entries.firstOrNull { it.buildNumber == 21 }
        assertNotNull(entry)
        assertEquals("0.9.10", entry?.version)

        val resDir = listOf(
            File("src/main/res"),
            File("app/src/main/res"),
            File("android/app/src/main/res")
        ).first { it.isDirectory }
        val enStrings = File(resDir, "values/strings.xml").readText(Charsets.UTF_8)
        val elStrings = File(resDir, "values-el/strings.xml").readText(Charsets.UTF_8)
        assertTrue(enStrings.contains("""name="changelog_v0910""""))
        assertTrue(elStrings.contains("""name="changelog_v0910""""))
    }
}
