package org.hermestalk.aac.board.starters

import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.CORE_BOARD_PATH
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.assembleLoadedBoardset
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.buildGridBoard
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.buildPinnedCoreBoard
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.folder
import org.hermestalk.aac.board.starters.GreekStarterBuilderDsl.word
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.UserProfile
import org.hermestalk.aac.data.repository.LoadedBoardset
import org.hermestalk.aac.ui.theme.FitzgeraldPresets
import java.io.File

/**
 * Level 2 — Core + Fringe (`starter_el_l2_4x5`, DEFAULT for fresh installs):
 * Preserves Level 1 Pinned Core and top-row motor anchors while expanding core verbs,
 * descriptors, social phrases, and 7 themed child folders.
 */
internal object StarterLevel2CoreFringe {

    private const val ROOT_ID = "l2-home"
    private const val FOOD_ID = "l2-food"
    private const val PLAY_ID = "l2-play"
    private const val PEOPLE_ID = "l2-people"
    private const val FEELINGS_ID = "l2-feelings"
    private const val BODY_ID = "l2-body"
    private const val SCHOOL_ID = "l2-school"
    private const val PLACES_ID = "l2-places"

    fun build(boardsetId: String, boardsetDir: File, profile: UserProfile): LoadedBoardset {
        val core = buildPinnedCoreBoard()
        val home = buildGridBoard(
            id = ROOT_ID,
            name = "Αρχική — Βασικό & Περιφερειακό",
            columns = 5,
            pageRows = 4,
            autoReturn = "never",
            contextTags = listOf("home", "starter_l2"),
            cells = listOf(
                // Page 1 — Row 0: Preserved top-row motor anchors
                listOf(
                    word("l2-h-water", "νερό", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                    folder("l2-h-food", "Φαγητό & Ποτό", FOOD_ID, "food.obf", "sym_folder_food"),
                    folder("l2-h-play", "Παιχνίδι", PLAY_ID, "play.obf", "sym_folder_play"),
                    folder("l2-h-people", "Άνθρωποι", PEOPLE_ID, "people.obf", "sym_person_mom"),
                    folder("l2-h-feelings", "Συναισθήματα", FEELINGS_ID, "feelings.obf", "sym_want")
                ),
                // Page 1 — Row 1: Core Verbs
                listOf(
                    word("l2-h-eat", "τρώω", FitzgeraldPresets.STYLE_VERB, "sym_bowl"),
                    word("l2-h-drink", "πίνω", FitzgeraldPresets.STYLE_VERB, "sym_water"),
                    word("l2-h-playv", "παίζω", FitzgeraldPresets.STYLE_VERB, "sym_ball"),
                    word("l2-h-go", "πάω", FitzgeraldPresets.STYLE_VERB, "sym_outside"),
                    word("l2-h-see", "βλέπω", FitzgeraldPresets.STYLE_VERB)
                ),
                // Page 1 — Row 2: Verbs + Social Phrases
                listOf(
                    word("l2-h-hear", "ακούω", FitzgeraldPresets.STYLE_VERB, "sym_music"),
                    word("l2-h-give", "δίνω", FitzgeraldPresets.STYLE_VERB),
                    word("l2-h-do", "κάνω", FitzgeraldPresets.STYLE_VERB),
                    word("l2-h-hello", "γεια", FitzgeraldPresets.STYLE_SOCIAL),
                    word("l2-h-thanks", "ευχαριστώ", FitzgeraldPresets.STYLE_SOCIAL)
                ),
                // Page 1 — Row 3: Additional Folders + Daily Essentials
                listOf(
                    folder("l2-h-body", "Σώμα & Υγεία", BODY_ID, "body.obf"),
                    folder("l2-h-school", "Σχολείο", SCHOOL_ID, "school.obf", "sym_book"),
                    folder("l2-h-places", "Μέρη", PLACES_ID, "places.obf", "sym_outside"),
                    word("l2-h-toilet", "τουαλέτα", FitzgeraldPresets.STYLE_NOUN),
                    word("l2-h-sleep", "ύπνος", FitzgeraldPresets.STYLE_NOUN, "sym_sleep")
                ),
                // Page 2 — Row 4: Descriptors
                listOf(
                    word("l2-h-big", "μεγάλο", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l2-h-small", "μικρό", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l2-h-hot", "ζεστό", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l2-h-cold", "κρύο", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l2-h-good", "καλό", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_yes")
                ),
                // Page 2 — Row 5: Descriptors + Social + Everyday
                listOf(
                    word("l2-h-again", "πάλι", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_more"),
                    word("l2-h-please", "παρακαλώ", FitzgeraldPresets.STYLE_SOCIAL),
                    word("l2-h-sorry", "συγγνώμη", FitzgeraldPresets.STYLE_SOCIAL),
                    word("l2-h-outside", "έξω", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_outside"),
                    word("l2-h-music", "μουσική", FitzgeraldPresets.STYLE_NOUN, "sym_music")
                ),
                // Page 2 — Row 6: Practical Core Actions
                listOf(
                    word("l2-h-open", "άνοιξε", FitzgeraldPresets.STYLE_VERB, "sym_open"),
                    word("l2-h-close", "κλείσε", FitzgeraldPresets.STYLE_VERB),
                    word("l2-h-finished", "τελείωσε", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_finished"),
                    word("l2-h-wait", "περίμενε", FitzgeraldPresets.STYLE_VERB, "sym_stop"),
                    word("l2-h-come", "έλα", FitzgeraldPresets.STYLE_VERB)
                ),
                // Page 2 — Row 7: Open caregiver personalization slots
                listOf(null, null, null, null, null)
            )
        )

        val boards = listOf(
            CORE_BOARD_PATH to core,
            "boards/home.obf" to home,
            "boards/food.obf" to buildFoodBoard(),
            "boards/play.obf" to buildPlayBoard(),
            "boards/people.obf" to buildPeopleBoard(),
            "boards/feelings.obf" to buildFeelingsBoard(),
            "boards/body.obf" to buildBodyBoard(),
            "boards/school.obf" to buildSchoolBoard(),
            "boards/places.obf" to buildPlacesBoard()
        )
        return assembleLoadedBoardset(
            boardsetId = boardsetId,
            boardsetDir = boardsetDir,
            rootBoardFile = "boards/home.obf",
            rootBoardId = ROOT_ID,
            boardsWithPaths = boards,
            profile = profile
        )
    }

    private fun buildFoodBoard(): ObfBoard = buildGridBoard(
        id = FOOD_ID,
        name = "Φαγητό & Ποτό",
        columns = 4,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l2-f-apple", "μήλο", FitzgeraldPresets.STYLE_NOUN, "sym_apple"),
                word("l2-f-bread", "ψωμί", FitzgeraldPresets.STYLE_NOUN, "sym_bread"),
                word("l2-f-milk", "γάλα", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                word("l2-f-banana", "μπανάνα", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("l2-f-cheese", "τυρί", FitzgeraldPresets.STYLE_NOUN),
                word("l2-f-yogurt", "γιαούρτι", FitzgeraldPresets.STYLE_NOUN, "sym_bowl"),
                word("l2-f-pasta", "ζυμαρικά", FitzgeraldPresets.STYLE_NOUN, "sym_bowl"),
                word("l2-f-chicken", "κοτόπουλο", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("l2-f-soup", "σούπα", FitzgeraldPresets.STYLE_NOUN, "sym_bowl"),
                word("l2-f-juice", "χυμός", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                word("l2-f-icecream", "παγωτό", FitzgeraldPresets.STYLE_NOUN),
                word("l2-f-cookie", "μπισκότο", FitzgeraldPresets.STYLE_NOUN)
            )
        )
    )

    private fun buildPlayBoard(): ObfBoard = buildGridBoard(
        id = PLAY_ID,
        name = "Παιχνίδι",
        columns = 4,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l2-p-ball", "μπάλα", FitzgeraldPresets.STYLE_NOUN, "sym_ball"),
                word("l2-p-book", "βιβλίο", FitzgeraldPresets.STYLE_NOUN, "sym_book"),
                word("l2-p-blocks", "τουβλάκια", FitzgeraldPresets.STYLE_NOUN, "sym_toy_blocks"),
                word("l2-p-car", "αυτοκίνητο", FitzgeraldPresets.STYLE_NOUN, "sym_car")
            ),
            listOf(
                word("l2-p-draw", "ζωγραφική", FitzgeraldPresets.STYLE_NOUN),
                word("l2-p-puzzle", "παζλ", FitzgeraldPresets.STYLE_NOUN, "sym_toy_blocks"),
                word("l2-p-doll", "κούκλα", FitzgeraldPresets.STYLE_NOUN),
                word("l2-p-slide", "τσουλήθρα", FitzgeraldPresets.STYLE_NOUN, "sym_outside")
            ),
            listOf(
                word("l2-p-swing", "κούνια", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("l2-p-bike", "ποδήλατο", FitzgeraldPresets.STYLE_NOUN),
                word("l2-p-tablet", "τάμπλετ", FitzgeraldPresets.STYLE_NOUN),
                word("l2-p-video", "βίντεο", FitzgeraldPresets.STYLE_NOUN)
            )
        )
    )

    private fun buildPeopleBoard(): ObfBoard = buildGridBoard(
        id = PEOPLE_ID,
        name = "Άνθρωποι",
        columns = 4,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l2-pe-mom", "μαμά", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_mom"),
                word("l2-pe-dad", "μπαμπάς", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_dad"),
                word("l2-pe-brother", "αδερφός", FitzgeraldPresets.STYLE_PRONOUN),
                word("l2-pe-sister", "αδερφή", FitzgeraldPresets.STYLE_PRONOUN)
            ),
            listOf(
                word("l2-pe-grandma", "γιαγιά", FitzgeraldPresets.STYLE_PRONOUN),
                word("l2-pe-grandpa", "παππούς", FitzgeraldPresets.STYLE_PRONOUN),
                word("l2-pe-teacherf", "δασκάλα", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_mom"),
                word("l2-pe-teacherm", "δάσκαλος", FitzgeraldPresets.STYLE_PRONOUN, "sym_person_dad")
            ),
            listOf(
                word("l2-pe-friendm", "φίλος", FitzgeraldPresets.STYLE_PRONOUN),
                word("l2-pe-friendf", "φίλη", FitzgeraldPresets.STYLE_PRONOUN),
                word("l2-pe-doctor", "γιατρός", FitzgeraldPresets.STYLE_PRONOUN),
                word("l2-pe-therapist", "θεραπεύτρια", FitzgeraldPresets.STYLE_PRONOUN)
            )
        )
    )

    private fun buildFeelingsBoard(): ObfBoard = buildGridBoard(
        id = FEELINGS_ID,
        name = "Συναισθήματα",
        columns = 4,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l2-fe-happy", "χαρούμενος", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("l2-fe-sad", "λυπημένος", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("l2-fe-angry", "θυμωμένος", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("l2-fe-scared", "φοβάμαι", FitzgeraldPresets.STYLE_VERB)
            ),
            listOf(
                word("l2-fe-hurt", "πονάω", FitzgeraldPresets.STYLE_VERB),
                word("l2-fe-tired", "κουράστηκα", FitzgeraldPresets.STYLE_VERB, "sym_sleep"),
                word("l2-fe-hungry", "πεινάω", FitzgeraldPresets.STYLE_VERB, "sym_folder_food"),
                word("l2-fe-thirsty", "διψάω", FitzgeraldPresets.STYLE_VERB, "sym_water")
            ),
            listOf(
                word("l2-fe-bored", "βαριέμαι", FitzgeraldPresets.STYLE_VERB),
                word("l2-fe-excited", "ενθουσιασμένος", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("l2-fe-calm", "ήρεμος", FitzgeraldPresets.STYLE_DESCRIPTOR),
                word("l2-fe-ok", "εντάξει", FitzgeraldPresets.STYLE_SOCIAL, "sym_yes")
            )
        )
    )

    private fun buildBodyBoard(): ObfBoard = buildGridBoard(
        id = BODY_ID,
        name = "Σώμα & Υγεία",
        columns = 4,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l2-b-head", "κεφάλι", FitzgeraldPresets.STYLE_NOUN),
                word("l2-b-tummy", "κοιλιά", FitzgeraldPresets.STYLE_NOUN),
                word("l2-b-tooth", "δόντι", FitzgeraldPresets.STYLE_NOUN),
                word("l2-b-ear", "αυτί", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("l2-b-throat", "λαιμός", FitzgeraldPresets.STYLE_NOUN),
                word("l2-b-hand", "χέρι", FitzgeraldPresets.STYLE_NOUN),
                word("l2-b-foot", "πόδι", FitzgeraldPresets.STYLE_NOUN),
                word("l2-b-eye", "μάτι", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("l2-b-nose", "μύτη", FitzgeraldPresets.STYLE_NOUN),
                word("l2-b-medicine", "φάρμακο", FitzgeraldPresets.STYLE_NOUN),
                word("l2-b-cold", "κρυώνω", FitzgeraldPresets.STYLE_VERB),
                word("l2-b-hot", "ζεσταίνομαι", FitzgeraldPresets.STYLE_VERB)
            )
        )
    )

    private fun buildSchoolBoard(): ObfBoard = buildGridBoard(
        id = SCHOOL_ID,
        name = "Σχολείο",
        columns = 4,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l2-s-class", "τάξη", FitzgeraldPresets.STYLE_NOUN),
                word("l2-s-break", "διάλειμμα", FitzgeraldPresets.STYLE_NOUN),
                word("l2-s-bag", "τσάντα", FitzgeraldPresets.STYLE_NOUN),
                word("l2-s-pencil", "μολύβι", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("l2-s-notebook", "τετράδιο", FitzgeraldPresets.STYLE_NOUN, "sym_book"),
                word("l2-s-scissors", "ψαλίδι", FitzgeraldPresets.STYLE_NOUN),
                word("l2-s-glue", "κόλλα", FitzgeraldPresets.STYLE_NOUN),
                word("l2-s-board", "πίνακας", FitzgeraldPresets.STYLE_NOUN)
            ),
            listOf(
                word("l2-s-yard", "αυλή", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("l2-s-bus", "λεωφορείο", FitzgeraldPresets.STYLE_NOUN, "sym_car"),
                word("l2-s-homework", "ασκήσεις", FitzgeraldPresets.STYLE_NOUN),
                word("l2-s-reading", "διάβασμα", FitzgeraldPresets.STYLE_NOUN, "sym_book")
            )
        )
    )

    private fun buildPlacesBoard(): ObfBoard = buildGridBoard(
        id = PLACES_ID,
        name = "Μέρη",
        columns = 4,
        pageRows = 3,
        cells = listOf(
            listOf(
                word("l2-pl-home", "σπίτι", FitzgeraldPresets.STYLE_NOUN),
                word("l2-pl-park", "πάρκο", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("l2-pl-sea", "θάλασσα", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                word("l2-pl-car", "αυτοκίνητο", FitzgeraldPresets.STYLE_NOUN, "sym_car")
            ),
            listOf(
                word("l2-pl-market", "σούπερ μάρκετ", FitzgeraldPresets.STYLE_NOUN),
                word("l2-pl-playground", "παιδική χαρά", FitzgeraldPresets.STYLE_NOUN, "sym_folder_play"),
                word("l2-pl-room", "δωμάτιο", FitzgeraldPresets.STYLE_NOUN),
                word("l2-pl-kitchen", "κουζίνα", FitzgeraldPresets.STYLE_NOUN, "sym_folder_food")
            ),
            listOf(
                word("l2-pl-bath", "μπάνιο", FitzgeraldPresets.STYLE_NOUN),
                word("l2-pl-garden", "κήπος", FitzgeraldPresets.STYLE_NOUN, "sym_outside"),
                word("l2-pl-square", "πλατεία", FitzgeraldPresets.STYLE_NOUN),
                word("l2-pl-pool", "πισίνα", FitzgeraldPresets.STYLE_NOUN, "sym_water")
            )
        )
    )
}
