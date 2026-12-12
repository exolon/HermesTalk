package org.hermestalk.aac.board.starters

import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.CORE_BOARD_PATH
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.assembleLoadedBoardset
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.buildGridBoard
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.buildPinnedCoreBoard
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.word
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.io.File

/**
 * Car / Travel Context Board Preset (`car-travel-el-v1`, F76):
 * High-contrast 3×3 fringe board + Pinned Core focused on car rides & trips,
 * with every tile mapped cleanly to bundled offline starter icons.
 */
internal object StarterCarTravel {

    private const val ROOT_ID = "car-travel-home"

    fun build(boardsetId: String, boardsetDir: File, profile: UserProfile): LoadedBoardset {
        val core = buildPinnedCoreBoard()
        val home = buildGridBoard(
            id = ROOT_ID,
            name = "Αυτοκίνητο / Διαδρομή",
            columns = 3,
            pageRows = 3,
            autoReturn = "never",
            contextTags = listOf("car", "travel", "car_travel_v1"),
            cells = listOf(
                listOf(
                    word("car-stop-wc", "Στάση / Τουαλέτα", FitzgeraldPresets.STYLE_VERB, "sym_stop"),
                    word("car-water", "Νερό", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                    word("car-hungry", "Πεινάω", FitzgeraldPresets.STYLE_VERB, "sym_folder_food")
                ),
                listOf(
                    word("car-hot", "Ζεσταίνομαι", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_outside"),
                    word("car-cold", "Κρυώνω", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_sleep"),
                    word("car-hurt", "Πονάω", FitzgeraldPresets.STYLE_VERB, "sym_no")
                ),
                listOf(
                    word("car-music", "Μουσική", FitzgeraldPresets.STYLE_NOUN, "sym_music"),
                    word("car-how-long", "Πόση ώρα ακόμα;", FitzgeraldPresets.STYLE_QUESTION, "sym_car"),
                    word("car-help", "Βοήθεια", FitzgeraldPresets.STYLE_SOCIAL, "sym_help")
                )
            )
        )

        return assembleLoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = boardsetDir,
            rootBoardFile = "boards/home.obf",
            rootBoardId = ROOT_ID,
            boardsWithPaths = listOf(
                CORE_BOARD_PATH to core,
                "boards/home.obf" to home
            ),
            profile = profile
        )
    }
}
