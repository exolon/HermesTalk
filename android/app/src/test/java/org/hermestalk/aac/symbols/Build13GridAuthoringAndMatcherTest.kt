package org.hermestalk.aac.symbols

import kotlinx.coroutines.test.runTest
import org.hermestalk.aac.board.starters.GreekStarterCatalog
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.BoardsetEditorEngine
import org.hermestalk.aac.data.repository.GridPagerSlicer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Build13GridAuthoringAndMatcherTest {

    @Test
    fun editModeAppendsVirtualTrailingBlankPageOnFullBoardAndPrunesEmptyPagesWithoutShiftingCoords() {
        // Level 1 Home board is a completely full 3x3 single page (zero open slots)
        val boardset = GreekStarterCatalog.buildBoardset(
            starterId = GreekStarterCatalog.LEVEL_1_ID,
            boardsetId = "b13-l1",
            boardsetDir = File("."),
            profile = UserProfile(id = "p13")
        )
        val homeBoard = boardset.boardsById[boardset.rootBoardId]!!

        // Normal mode: 1 page, zero open slots
        val normalPages = GridPagerSlicer.sliceGridIntoPages(
            grid = homeBoard.grid,
            pageRows = homeBoard.extHermesPageRows,
            appendVirtualTrailingPageIfFull = false
        )
        assertEquals(1, normalPages.size)
        assertFalse(GridPagerSlicer.pageHasOpenSlot(normalPages, 0))

        // Edit Mode: automatically appends 1 virtual trailing blank page filled with open '+' slots
        val editPages = GridPagerSlicer.sliceGridIntoPages(
            grid = homeBoard.grid,
            pageRows = homeBoard.extHermesPageRows,
            appendVirtualTrailingPageIfFull = true
        )
        assertEquals(2, editPages.size)
        assertFalse(editPages[0].isVirtualTrailingPage)
        assertTrue(editPages[1].isVirtualTrailingPage)
        assertTrue(editPages[1].isCompletelyEmpty())
        assertEquals(1, GridPagerSlicer.findFirstPageWithOpenSlot(editPages))

        // Snapshot original tile coordinates before adding on the virtual page
        val originalPage0Order = homeBoard.grid.order

        // Add a new tile at (row = 3, col = 1) on virtual page 1
        val mutation = BoardsetEditorEngine.addTileAtSlot(
            boardset = boardset,
            boardId = homeBoard.id,
            row = 3,
            col = 1,
            displayLabel = "ποδήλατο",
            spokenTextOverride = null,
            styleId = null,
            isFolder = false
        )
        val afterAddBoard = mutation.boardset.boardsById[homeBoard.id]!!
        // Page 0 coordinates MUST remain 100% identical
        assertEquals(originalPage0Order, afterAddBoard.grid.order.take(3))
        assertEquals(6, afterAddBoard.grid.rows)
        assertEquals(mutation.createdButtonId, afterAddBoard.grid.order[3][1])

        // Pruning while page 1 contains the new tile MUST keep page 1 intact
        val prunedWithTile = BoardsetEditorEngine.pruneTrailingEmptyPages(mutation.boardset)
        assertEquals(6, prunedWithTile.boardsById[homeBoard.id]!!.grid.rows)

        // Delete that tile so page 1 becomes completely empty -> pruning on Edit Mode exit removes page 1 cleanly
        val afterDelete = BoardsetEditorEngine.deleteTile(prunedWithTile, homeBoard.id, mutation.createdButtonId!!)
        val prunedAfterDelete = BoardsetEditorEngine.pruneTrailingEmptyPages(afterDelete.boardset)
        val finalHome = prunedAfterDelete.boardsById[homeBoard.id]!!
        assertEquals(3, finalHome.grid.rows)
        assertEquals(originalPage0Order, finalHome.grid.order)
    }

    @Test
    fun batchMatcherBlocksPrefixCollisionsDisambiguatesCoreHomonymsAndSplitsCompoundFolders() = runTest {
        val packId = SymbolPackId.ARASAAC_EL

        // 1. Exact-vs-prefix collision: `πού` MUST NOT match `πουλί` (bird)
        val birdHit = SymbolSearchHit(
            packId = packId,
            symbolId = "ar_bird",
            primaryLabelEl = "πουλί",
            primaryLabelEn = "bird",
            mimeType = "image/webp",
            elSource = "upstream"
        )
        val whereHit = SymbolSearchHit(
            packId = packId,
            symbolId = "ar_where",
            primaryLabelEl = "πού",
            primaryLabelEn = "where",
            mimeType = "image/webp",
            elSource = "override"
        )
        val pouResultOnlyBird = BatchSymbolApplier.resolveBestHitForLabel(
            rawLabel = "πού",
            packId = packId,
            includeFallbackMatches = true,
            searchSinglePack = { _, _ -> listOf(birdHit) }
        )
        assertNull("Prefix-only bird hit must be rejected for 'πού'", pouResultOnlyBird)

        val pouResultWithWhere = BatchSymbolApplier.resolveBestHitForLabel(
            rawLabel = "πού",
            packId = packId,
            includeFallbackMatches = true,
            searchSinglePack = { _, _ -> listOf(birdHit, whereHit) }
        )
        assertNotNull(pouResultWithWhere)
        assertEquals("ar_where", pouResultWithWhere!!.symbolId)

        // 2. Core-word homonym disambiguation: `βλέπω` MUST NOT match wristwatch ("watch"); picks eye/see
        val wristwatchHit = SymbolSearchHit(
            packId = packId,
            symbolId = "ar_watch",
            primaryLabelEl = "βλέπω",
            primaryLabelEn = "wristwatch",
            mimeType = "image/webp",
            elSource = "upstream"
        )
        val seeEyeHit = SymbolSearchHit(
            packId = packId,
            symbolId = "ar_see",
            primaryLabelEl = "βλέπω",
            primaryLabelEn = "see",
            mimeType = "image/webp",
            elSource = "omw"
        )
        val blepoHit = BatchSymbolApplier.resolveBestHitForLabel(
            rawLabel = "βλέπω",
            packId = packId,
            includeFallbackMatches = true,
            searchSinglePack = { _, _ -> listOf(wristwatchHit, seeEyeHit) }
        )
        assertNotNull(blepoHit)
        assertEquals("ar_see", blepoHit!!.symbolId)

        // 3. Compound folder fallback (`&`, `/`, `,`): `Φαγητό & Ποτό` falls back to `Φαγητό`
        val foodHit = SymbolSearchHit(
            packId = packId,
            symbolId = "ar_food",
            primaryLabelEl = "φαγητό",
            primaryLabelEn = "food",
            mimeType = "image/webp",
            elSource = "upstream"
        )
        val searchedQueries = mutableListOf<String>()
        val compoundHit = BatchSymbolApplier.resolveBestHitForLabel(
            rawLabel = "Φαγητό & Ποτό",
            packId = packId,
            includeFallbackMatches = true,
            searchSinglePack = { _, q ->
                searchedQueries.add(q)
                if (GreekQueryNormalizer.normalize(q) == "φαγητο") listOf(foodHit) else emptyList()
            }
        )
        assertNotNull(compoundHit)
        assertEquals("ar_food", compoundHit!!.symbolId)
        assertEquals(listOf("Φαγητό & Ποτό", "Φαγητό"), searchedQueries)
    }

    @Test
    fun portraitViewportSizingFillsTabletAndClampsNarrowPhoneAtOnePointThirtyFiveRatio() {
        // Level 3 5x6 grid (5 rows per page, 6 columns)
        val l3Grid = ObfGrid(
            rows = 10,
            columns = 6,
            order = List(10) { r -> List(6) { c -> "t_${r}_${c}" } }
        )

        // Portrait tablet viewport: 780dp wide x 820dp tall, 8dp gap
        // tileWidth = (780 - 40) / 6 = 123.33dp -> max ratio 1.35 => 166.5dp
        // naturalRowHeight = (820 - 32) / 5 = 157.6dp (<= 166.5dp -> NOT clamped, fills 100% of viewport!)
        val tabletMetrics = GridPagerSlicer.calculateContinuousScrollMetrics(
            viewportHeightDp = 820f,
            grid = l3Grid,
            pageRows = 5,
            cellGapDp = 8f,
            isPortrait = true,
            viewportWidthDp = 780f
        )
        assertFalse("Portrait tablet 5x6 should fill viewport without bottom slab", tabletMetrics.isAspectRatioClamped)
        assertEquals(157.6f, tabletMetrics.rowHeightDp, 0.1f)

        // Narrow 20:9 portrait phone: 376dp wide x 640dp tall, 8dp gap
        // tileWidth = (376 - 40) / 6 = 56dp -> max ratio 1.35 => 75.6dp
        // naturalRowHeight = (640 - 32) / 5 = 121.6dp -> MUST clamp to 75.6dp so tiles aren't skinny strips
        val phoneMetrics = GridPagerSlicer.calculateContinuousScrollMetrics(
            viewportHeightDp = 640f,
            grid = l3Grid,
            pageRows = 5,
            cellGapDp = 8f,
            isPortrait = true,
            viewportWidthDp = 376f
        )
        assertTrue("Narrow portrait phone 5x6 must clamp at 1.35x tile width", phoneMetrics.isAspectRatioClamped)
        assertEquals(75.6f, phoneMetrics.rowHeightDp, 0.1f)
    }
}
