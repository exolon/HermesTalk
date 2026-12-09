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
 * Level 3 — Expanding Greek (`starter_el_l3_5x6`):
 * Preserves Pinned Core and Level 1–2 anchor placements while adding pronouns & location,
 * question words, sequence/time markers, common adjectives, and 9 rich themed folders.
 */
internal object StarterLevel3Expanding {

    private const val ROOT_ID = "l3-home"
    private const val FOOD_ID = "l3-food"
    private const val PLAY_ID = "l3-play"
    private const val PEOPLE_ID = "l3-people"
    private const val FEELINGS_ID = "l3-feelings"
    private const val BODY_ID = "l3-body"
    private const val SCHOOL_ID = "l3-school"
    private const val PLACES_ID = "l3-places"
    private const val CLOTHES_ID = "l3-clothes"
    private const val ACTIONS_ID = "l3-actions"

    fun build(boardsetId: String, boardsetDir: File, profile: UserProfile): LoadedBoardset {
        val core = buildPinnedCoreBoard()
        val home = buildGridBoard(
            id = ROOT_ID,
            name = "Αρχική — Διευρυμένα Ελληνικά",
            columns = 6,
            pageRows = 5,
            autoReturn = "never",
            contextTags = listOf("home", "starter_l3"),
            cells = listOf(
                // Page 1 — Row 0: Preserved top-row motor anchors + Body folder
                listOf(
                    word("l3-h-water", "νερό", FitzgeraldPresets.STYLE_NOUN, "sym_water"),
                    folder("l3-h-food", "Φαγητό & Ποτό", FOOD_ID, "food.obf", "sym_folder_food"),
                    folder("l3-h-play", "Παιχνίδι & Χόμπι", PLAY_ID, "play.obf", "sym_folder_play"),
                    folder("l3-h-people", "Άνθρωποι", PEOPLE_ID, "people.obf", "sym_person_mom"),
                    folder("l3-h-feelings", "Συναισθήματα", FEELINGS_ID, "feelings.obf", "sym_want"),
                    folder("l3-h-body", "Σώμα & Υγεία", BODY_ID, "body.obf")
                ),
                // Page 1 — Row 1: Core Verbs (matching L2 order)
                listOf(
                    word("l3-h-eat", "τρώω", FitzgeraldPresets.STYLE_VERB, "sym_bowl"),
                    word("l3-h-drink", "πίνω", FitzgeraldPresets.STYLE_VERB, "sym_water"),
                    word("l3-h-playv", "παίζω", FitzgeraldPresets.STYLE_VERB, "sym_ball"),
                    word("l3-h-go", "πάω", FitzgeraldPresets.STYLE_VERB, "sym_outside"),
                    word("l3-h-see", "βλέπω", FitzgeraldPresets.STYLE_VERB),
                    word("l3-h-hear", "ακούω", FitzgeraldPresets.STYLE_VERB, "sym_music")
                ),
                // Page 1 — Row 2: Pronouns & Location + Social
                listOf(
                    word("l3-h-i", "εγώ", FitzgeraldPresets.STYLE_PRONOUN),
                    word("l3-h-you", "εσύ", FitzgeraldPresets.STYLE_PRONOUN),
                    word("l3-h-this", "αυτό", FitzgeraldPresets.STYLE_PRONOUN),
                    word("l3-h-here", "εδώ", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-there", "εκεί", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-hello", "γεια", FitzgeraldPresets.STYLE_SOCIAL)
                ),
                // Page 1 — Row 3: Question Words + Social
                listOf(
                    word("l3-h-what", "τι", FitzgeraldPresets.STYLE_QUESTION),
                    word("l3-h-where", "πού", FitzgeraldPresets.STYLE_QUESTION),
                    word("l3-h-who", "ποιος", FitzgeraldPresets.STYLE_QUESTION),
                    word("l3-h-when", "πότε", FitzgeraldPresets.STYLE_QUESTION),
                    word("l3-h-why", "γιατί", FitzgeraldPresets.STYLE_QUESTION),
                    word("l3-h-thanks", "ευχαριστώ", FitzgeraldPresets.STYLE_SOCIAL)
                ),
                // Page 1 — Row 4: Remaining Folders + Daily Essentials
                listOf(
                    folder("l3-h-school", "Σχολείο", SCHOOL_ID, "school.obf", "sym_book"),
                    folder("l3-h-places", "Μέρη", PLACES_ID, "places.obf", "sym_outside"),
                    folder("l3-h-clothes", "Ρούχα", CLOTHES_ID, "clothes.obf"),
                    folder("l3-h-actions", "Δράσεις", ACTIONS_ID, "actions.obf"),
                    word("l3-h-toilet", "τουαλέτα", FitzgeraldPresets.STYLE_NOUN),
                    word("l3-h-sleep", "ύπνος", FitzgeraldPresets.STYLE_NOUN, "sym_sleep")
                ),
                // Page 2 — Row 5: Sequence / Time + Core Verbs
                listOf(
                    word("l3-h-now", "τώρα", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-after", "μετά", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-before", "πριν", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-finished", "τελείωσε", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_finished"),
                    word("l3-h-give", "δίνω", FitzgeraldPresets.STYLE_VERB),
                    word("l3-h-do", "κάνω", FitzgeraldPresets.STYLE_VERB)
                ),
                // Page 2 — Row 6: Expanding Adjectives
                listOf(
                    word("l3-h-fast", "γρήγορα", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-slow", "αργά", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-loud", "δυνατά", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-quiet", "σιγά", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-new", "καινούριο", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-same", "ίδιο", FitzgeraldPresets.STYLE_DESCRIPTOR)
                ),
                // Page 2 — Row 7: Core Descriptors
                listOf(
                    word("l3-h-big", "μεγάλο", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-small", "μικρό", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-hot", "ζεστό", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-cold", "κρύο", FitzgeraldPresets.STYLE_DESCRIPTOR),
                    word("l3-h-good", "καλό", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_yes"),
                    word("l3-h-again", "πάλι", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_more")
                ),
                // Page 2 — Row 8: Social + Everyday
                listOf(
                    word("l3-h-please", "παρακαλώ", FitzgeraldPresets.STYLE_SOCIAL),
                    word("l3-h-sorry", "συγγνώμη", FitzgeraldPresets.STYLE_SOCIAL),
                    word("l3-h-outside", "έξω", FitzgeraldPresets.STYLE_DESCRIPTOR, "sym_outside"),
                    word("l3-h-music", "μουσική", FitzgeraldPresets.STYLE_NOUN, "sym_music"),
                    word("l3-h-open", "άνοιξε", FitzgeraldPresets.STYLE_VERB, "sym_open"),
                    word("l3-h-wait", "περίμενε", FitzgeraldPresets.STYLE_VERB, "sym_stop")
                ),
                // Page 2 — Row 9: Open caregiver personalization slots
                listOf(null, null, null, null, null, null)
            )
        )

        val boards = listOf(
            CORE_BOARD_PATH to core,
            "boards/home.obf" to home,
            "boards/food.obf" to buildSubBoard(FOOD_ID, "Φαγητό & Ποτό", "l3-f", FitzgeraldPresets.STYLE_NOUN, listOf(
                "μήλο" to "sym_apple", "ψωμί" to "sym_bread", "γάλα" to "sym_water", "μπανάνα" to null, "τυρί" to null,
                "γιαούρτι" to "sym_bowl", "ζυμαρικά" to "sym_bowl", "κοτόπουλο" to null, "σούπα" to "sym_bowl", "ρύζι" to null,
                "σαλάτα" to null, "πατάτες" to null, "χυμός" to "sym_water", "παγωτό" to null, "μπισκότο" to null
            )),
            "boards/play.obf" to buildSubBoard(PLAY_ID, "Παιχνίδι & Χόμπι", "l3-p", FitzgeraldPresets.STYLE_NOUN, listOf(
                "μπάλα" to "sym_ball", "βιβλίο" to "sym_book", "τουβλάκια" to "sym_toy_blocks", "αυτοκίνητο" to "sym_car", "ζωγραφική" to null,
                "παζλ" to "sym_toy_blocks", "κούκλα" to null, "τσουλήθρα" to "sym_outside", "κούνια" to "sym_outside", "ποδήλατο" to null,
                "τάμπλετ" to null, "βίντεο" to null, "επιτραπέζιο" to null, "μουσικά όργανα" to "sym_music", "κολύμπι" to "sym_water"
            )),
            "boards/people.obf" to buildSubBoard(PEOPLE_ID, "Άνθρωποι", "l3-pe", FitzgeraldPresets.STYLE_PRONOUN, listOf(
                "μαμά" to "sym_person_mom", "μπαμπάς" to "sym_person_dad", "αδερφός" to null, "αδερφή" to null, "γιαγιά" to null,
                "παππούς" to null, "δασκάλα" to "sym_person_mom", "δάσκαλος" to "sym_person_dad", "φίλος" to null, "φίλη" to null,
                "θείος" to null, "θεία" to null, "ξάδερφος" to null, "γιατρός" to null, "θεραπεύτρια" to null
            )),
            "boards/feelings.obf" to buildSubBoard(FEELINGS_ID, "Συναισθήματα", "l3-fe", FitzgeraldPresets.STYLE_DESCRIPTOR, listOf(
                "χαρούμενος" to null, "λυπημένος" to null, "θυμωμένος" to null, "φοβάμαι" to null, "πονάω" to null,
                "κουράστηκα" to "sym_sleep", "πεινάω" to "sym_folder_food", "διψάω" to "sym_water", "βαριέμαι" to null, "ενθουσιασμένος" to null,
                "ήρεμος" to null, "ντρέπομαι" to null, "ανησυχώ" to null, "περήφανος" to null, "εντάξει" to "sym_yes"
            )),
            "boards/body.obf" to buildSubBoard(BODY_ID, "Σώμα & Υγεία", "l3-b", FitzgeraldPresets.STYLE_NOUN, listOf(
                "κεφάλι" to null, "κοιλιά" to null, "δόντι" to null, "αυτί" to null, "λαιμός" to null,
                "χέρι" to null, "πόδι" to null, "μάτι" to null, "μύτη" to null, "πλάτη" to null,
                "φάρμακο" to null, "πυρετός" to null, "βήχας" to null, "κρυώνω" to null, "ζεσταίνομαι" to null
            )),
            "boards/school.obf" to buildSubBoard(SCHOOL_ID, "Σχολείο", "l3-s", FitzgeraldPresets.STYLE_NOUN, listOf(
                "τάξη" to null, "διάλειμμα" to null, "τσάντα" to null, "μολύβι" to null, "τετράδιο" to "sym_book",
                "ψαλίδι" to null, "κόλλα" to null, "πίνακας" to null, "αυλή" to "sym_outside", "λεωφορείο" to "sym_car",
                "ασκήσεις" to null, "διάβασμα" to "sym_book", "μαθηματικά" to null, "γυμναστική" to "sym_ball", "υπολογιστής" to null
            )),
            "boards/places.obf" to buildSubBoard(PLACES_ID, "Μέρη", "l3-pl", FitzgeraldPresets.STYLE_NOUN, listOf(
                "σπίτι" to null, "πάρκο" to "sym_outside", "θάλασσα" to "sym_water", "αυτοκίνητο" to "sym_car", "σούπερ μάρκετ" to null,
                "παιδική χαρά" to "sym_folder_play", "δωμάτιο" to null, "κουζίνα" to "sym_folder_food", "μπάνιο" to null, "κήπος" to "sym_outside",
                "πλατεία" to null, "πισίνα" to "sym_water", "εστιατόριο" to "sym_folder_food", "βιβλιοθήκη" to "sym_book", "διακοπές" to null
            )),
            "boards/clothes.obf" to buildSubBoard(CLOTHES_ID, "Ρούχα", "l3-cl", FitzgeraldPresets.STYLE_NOUN, listOf(
                "μπλούζα" to null, "παντελόνι" to null, "παπούτσια" to null, "κάλτσες" to null, "μπουφάν" to null,
                "καπέλο" to null, "φόρεμα" to null, "πιτζάμες" to "sym_sleep", "μαγιό" to "sym_water", "γυαλιά" to null,
                "ζακέτα" to null, "γάντια" to null, "κασκόλ" to null, "σακίδιο" to null, "παντόφλες" to null
            )),
            "boards/actions.obf" to buildSubBoard(ACTIONS_ID, "Δράσεις", "l3-ac", FitzgeraldPresets.STYLE_VERB, listOf(
                "τρέχω" to null, "περπατάω" to null, "κάθομαι" to null, "σηκώνομαι" to null, "χορεύω" to "sym_music",
                "τραγουδάω" to "sym_music", "διαβάζω" to "sym_book", "γράφω" to null, "ζωγραφίζω" to null, "μαγειρεύω" to "sym_folder_food",
                "πλένω" to "sym_water", "ντύνομαι" to null, "αγκαλιάζω" to null, "γελάω" to null, "κλαίω" to null
            ))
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

    private fun buildSubBoard(
        boardId: String,
        boardName: String,
        idPrefix: String,
        styleId: String,
        entries: List<Pair<String, String?>>
    ): ObfBoard {
        val rows = entries.mapIndexed { idx, (label, drawable) ->
            word("$idPrefix-${idx + 1}", label, styleId, drawable)
        }.chunked(5)
        return buildGridBoard(
            id = boardId,
            name = boardName,
            columns = 5,
            pageRows = 3,
            cells = rows
        )
    }
}
