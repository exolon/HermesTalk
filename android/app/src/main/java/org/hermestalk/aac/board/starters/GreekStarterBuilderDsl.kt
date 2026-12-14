package org.hermestalk.aac.board.starters

import org.hermestalk.aac.data.model.BoardManifest
import org.hermestalk.aac.data.model.HermesBehavior
import org.hermestalk.aac.data.model.HermesBoardsetMeta
import org.hermestalk.aac.data.model.LayoutGeometry
import org.hermestalk.aac.data.model.LoadBoardRef
import org.hermestalk.aac.data.model.ManifestPaths
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.ObfImage
import org.hermestalk.aac.data.model.StyleCatalog
import org.hermestalk.aac.data.model.TileStyleDef
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.io.File

/**
 * Lightweight, deterministic builder primitives for Greek starter boardsets (Q13).
 * Guarantees identical Pinned Core motor-planning coordinates across all starter levels
 * and consistent Fitzgerald Key style definitions.
 */
internal object GreekStarterBuilderDsl {

    const val CORE_BOARD_ID = "starter-core-el-v1"
    const val CORE_BOARD_PATH = "boards/core.obf"

    // Canonical Pinned Core button IDs (identical across Level 1, Level 2, and Level 3)
    private const val CORE_BTN_WANT = "core-el-01-want"
    private const val CORE_BTN_NO = "core-el-02-no"
    private const val CORE_BTN_YES = "core-el-03-yes"
    private const val CORE_BTN_MORE = "core-el-04-more"
    private const val CORE_BTN_STOP = "core-el-05-stop"
    private const val CORE_BTN_HELP = "core-el-06-help"

    data class StarterTileSpec(
        val id: String,
        val label: String,
        val styleId: String,
        val drawable: String? = null,
        val folderBoardId: String? = null,
        val folderBoardPath: String? = null
    )

    fun defaultStyleCatalog(): StyleCatalog = StyleCatalog(
        schemaVersion = "0.1",
        styles = linkedMapOf(
            FitzgeraldPresets.STYLE_VERB to TileStyleDef(
                label = "Verb (Calm Sage)",
                fitzgeraldRole = "verb",
                lightBorder = "#95C8A3",
                lightAccent = "#3B945E",
                darkBorder = "#3A6E4D",
                darkAccent = "#66BA86"
            ),
            FitzgeraldPresets.STYLE_NOUN to TileStyleDef(
                label = "Noun (Calm Terracotta)",
                fitzgeraldRole = "noun",
                lightBorder = "#E4AF8A",
                lightAccent = "#D97736",
                darkBorder = "#8A5432",
                darkAccent = "#E6965E"
            ),
            FitzgeraldPresets.STYLE_PRONOUN to TileStyleDef(
                label = "Pronoun / People (Calm Amber)",
                fitzgeraldRole = "pronoun",
                lightBorder = "#E2C87A",
                lightAccent = "#D4A72C",
                darkBorder = "#8C7330",
                darkAccent = "#E2BD54"
            ),
            FitzgeraldPresets.STYLE_DESCRIPTOR to TileStyleDef(
                label = "Descriptor (Calm Sky)",
                fitzgeraldRole = "descriptor",
                lightBorder = "#96BCE0",
                lightAccent = "#3B82C4",
                darkBorder = "#3A648C",
                darkAccent = "#6AAAE6"
            ),
            FitzgeraldPresets.STYLE_SOCIAL to TileStyleDef(
                label = "Social / Core Control (Calm Rose)",
                fitzgeraldRole = "social",
                lightBorder = "#DDA2B8",
                lightAccent = "#C45B84",
                darkBorder = "#82455E",
                darkAccent = "#DE80A5"
            ),
            FitzgeraldPresets.STYLE_QUESTION to TileStyleDef(
                label = "Question (Calm Lavender)",
                fitzgeraldRole = "question",
                lightBorder = "#C4B5FD",
                lightAccent = "#7C4DFF",
                darkBorder = "#5B449E",
                darkAccent = "#A78BFA"
            ),
            FitzgeraldPresets.STYLE_FOLDER to TileStyleDef(
                label = "Folder (Calm Teal)",
                fitzgeraldRole = "folder",
                lightBorder = "#99D6D7",
                lightAccent = "#0F8B8D",
                darkBorder = "#2B6E70",
                darkAccent = "#4FBAC0"
            )
        )
    )

    fun buildPinnedCoreBoard(): ObfBoard = buildGridBoard(
        id = CORE_BOARD_ID,
        name = "Βασικές Λέξεις",
        columns = 2,
        pageRows = 3,
        pinnedCoreBoardId = null,
        autoReturn = "never",
        contextTags = listOf("core"),
        cells = listOf(
            listOf(
                word(CORE_BTN_WANT, "θέλω", FitzgeraldPresets.STYLE_VERB, "sym_want"),
                word(CORE_BTN_NO, "όχι", FitzgeraldPresets.STYLE_SOCIAL, "sym_no")
            ),
            listOf(
                word(CORE_BTN_YES, "ναι", FitzgeraldPresets.STYLE_SOCIAL, "sym_yes"),
                word(CORE_BTN_MORE, "κι άλλο", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_more")
            ),
            listOf(
                word(CORE_BTN_STOP, "σταμάτα", FitzgeraldPresets.STYLE_VERB, "sym_stop"),
                word(CORE_BTN_HELP, "βοήθεια", FitzgeraldPresets.STYLE_SOCIAL, "sym_help")
            )
        )
    )

    fun word(
        id: String,
        label: String,
        styleId: String,
        drawable: String? = null
    ): StarterTileSpec = StarterTileSpec(
        id = id,
        label = label,
        styleId = styleId,
        drawable = drawable
    )

    fun folder(
        id: String,
        label: String,
        targetBoardId: String,
        targetBoardFile: String,
        drawable: String? = null
    ): StarterTileSpec = StarterTileSpec(
        id = id,
        label = label,
        styleId = FitzgeraldPresets.STYLE_FOLDER,
        drawable = drawable,
        folderBoardId = targetBoardId,
        folderBoardPath = "boards/$targetBoardFile"
    )

    fun buildGridBoard(
        id: String,
        name: String,
        columns: Int,
        pageRows: Int,
        pinnedCoreBoardId: String? = CORE_BOARD_ID,
        autoReturn: String = "always",
        contextTags: List<String> = emptyList(),
        locale: String = "el",
        cells: List<List<StarterTileSpec?>>
    ): ObfBoard {
        val buttons = mutableListOf<ObfButton>()
        val imagesById = linkedMapOf<String, ObfImage>()
        val order = cells.map { row ->
            List(columns) { colIdx ->
                val spec = row.getOrNull(colIdx)
                if (spec == null) {
                    null
                } else {
                    val imgId = spec.drawable?.let { drawableName ->
                        val resolvedId = "img_$drawableName"
                        imagesById.putIfAbsent(
                            resolvedId,
                            ObfImage(
                                id = resolvedId,
                                path = "drawable/$drawableName",
                                contentType = "image/xml+vector"
                            )
                        )
                        resolvedId
                    }
                    val (bg, border) = FitzgeraldPresets.obfColorsFor(spec.styleId)
                    val isFolderTile = spec.folderBoardId != null
                    buttons.add(
                        ObfButton(
                            id = spec.id,
                            label = spec.label,
                            imageId = imgId,
                            loadBoard = if (isFolderTile) {
                                LoadBoardRef(
                                    id = spec.folderBoardId,
                                    path = spec.folderBoardPath,
                                    name = spec.label
                                )
                            } else {
                                null
                            },
                            backgroundColor = bg,
                            borderColor = border,
                            extHermesStyleId = spec.styleId,
                            extHermesVisibility = ObfButton.Visibility.VISIBLE,
                            extHermesTextPosition = ObfButton.TextPosition.INHERIT,
                            extHermesBehavior = HermesBehavior(
                                kind = if (isFolderTile) ObfButton.BehaviorKind.FOLDER else ObfButton.BehaviorKind.WORD,
                                speakOnTap = !isFolderTile
                            )
                        )
                    )
                    spec.id
                }
            }
        }

        return ObfBoard(
            id = id,
            locale = locale,
            name = name,
            buttons = buttons,
            grid = ObfGrid(
                rows = order.size,
                columns = columns,
                order = order
            ),
            images = imagesById.values.toList(),
            extHermesBoardType = "grid",
            extHermesPinnedCoreBoardId = pinnedCoreBoardId,
            extHermesPagingMode = "vertical_snap",
            extHermesPageRows = pageRows,
            extHermesAutoReturn = autoReturn,
            extHermesContextTags = contextTags,
            extHermesLayoutGeometry = LayoutGeometry(cellGapDp = 8, gridPaddingDp = 10)
        )
    }

    fun assembleLoadedBoardset(
        boardsetId: String,
        boardsetDir: File,
        rootBoardFile: String,
        rootBoardId: String,
        boardsWithPaths: List<Pair<String, ObfBoard>>,
        profile: UserProfile,
        defaultLocale: String = "el"
    ): LoadedBoardset {
        val boardPaths = linkedMapOf<String, String>()
        val boardsById = linkedMapOf<String, ObfBoard>()
        for ((relPath, board) in boardsWithPaths) {
            boardPaths[board.id] = relPath
            boardsById[board.id] = board
        }
        val manifest = BoardManifest(
            root = rootBoardFile,
            paths = ManifestPaths(boards = boardPaths),
            extHermesBoardset = HermesBoardsetMeta(
                schemaVersion = "0.1",
                revision = 1,
                defaultLocale = defaultLocale
            )
        )
        return LoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = boardsetDir,
            manifest = manifest,
            styles = defaultStyleCatalog(),
            boardsById = boardsById,
            rootBoardId = rootBoardId,
            profile = profile
        )
    }
}
