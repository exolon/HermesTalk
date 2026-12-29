package org.hermestalk.aac.ui.state

import org.hermestalk.aac.symbols.GreekQueryNormalizer

/**
 * Stable identifiers for every individual Caregiver Settings card across all tabs (F68).
 */
object SettingCardId {
    // General
    const val CAREGIVER_LANGUAGE = "caregiver_language"
    const val APPEARANCE_THEME = "appearance_theme"
    const val OLED_TRUE_BLACK = "oled_true_black"
    const val FITZGERALD_COLOR_MODE = "fitzgerald_color_mode"
    const val CAREGIVER_PRESET = "caregiver_preset"
    const val SETUP_WIZARD = "setup_wizard"
    const val HANDBOOK_GUIDE = "handbook_guide"
    const val VERSION_CHANGELOG = "version_changelog"

    // Boards & Display
    const val ROUTINE_SWITCHER = "routine_switcher"
    const val SAVE_CUSTOM_ROUTINE = "save_custom_routine"
    const val EDIT_MODE = "edit_mode"
    const val EXPLORE_MODE = "explore_mode"
    const val FIND_WORD = "find_word"
    const val QUICK_ADD_WORD = "quick_add_word"
    const val STARTER_BOARDSET = "starter_boardset"
    const val SYMBOL_LIBRARIES = "symbol_libraries"
    const val BROWSE_SYMBOLS = "browse_symbols"
    const val SYMBOL_PACK_ARASAAC = "symbol_pack_arasaac"
    const val SYMBOL_PACK_MULBERRY = "symbol_pack_mulberry"
    const val SYMBOL_PACK_PICOM_REALISTIC = "symbol_pack_picom_realistic"
    const val SYMBOL_PACK_PICOM_CARTOON = "symbol_pack_picom_cartoon"
    const val SYMBOL_PACK_PICOM_CUTE = "symbol_pack_picom_cute"
    const val KEYGUARD_FIXED_GEOMETRY = "keyguard_fixed_geometry"
    const val LABEL_POSITION = "label_position"
    const val MESSAGE_STRIP_HEIGHT = "message_strip_height"
    const val FOLDER_BACK_NAVIGATION = "folder_back_navigation"
    const val GRID_NAVIGATION = "grid_navigation"
    const val SCROLL_SENSITIVITY = "scroll_sensitivity"
    const val AUTO_RETURN = "auto_return"
    const val MODELING_HALO = "modeling_halo"
    const val KEYBOARD_LAYOUT = "keyboard_layout"
    const val KEYBOARD_MODE = "keyboard_mode"
    const val KEYBOARD_SPEAK_SPACE = "keyboard_speak_space"
    const val KEYBOARD_UPPERCASE = "keyboard_uppercase"

    // Voices & Speech
    const val SPEECH_ENGINE = "speech_engine"
    const val SMART_GREEK_GRAMMAR = "smart_greek_grammar"
    const val LONG_PRESS_WORD_FORMS = "long_press_word_forms"
    const val DUAL_CHANNEL_AUDIO_PREVIEW = "dual_channel_audio_preview"
    const val SPEECH_RATE_PITCH = "speech_rate_pitch"
    const val AUDIO_CACHE = "audio_cache"
    const val PRONUNCIATION_CUSTOM_SPEECH = "pronunciation_custom_speech"
    const val FOLDER_NAV_SOUND = "folder_nav_sound"
    const val DEVICE_ALERTS = "device_alerts"

    // Touch & Access
    const val TOUCH_ACTIVATION = "touch_activation"
    const val SPEAK_ON_TAP = "speak_on_tap"
    const val SOFT_TAP_CLICK = "soft_tap_click"
    const val HOVER_GAZE_POINTER = "hover_gaze_pointer"
    const val FULLSCREEN_STATUS_BAR = "fullscreen_status_bar"

    // Lock & Kiosk Security
    const val REQUIRE_CAREGIVER_LOCK = "require_caregiver_lock"
    const val CAREGIVER_AUTO_RELOCK = "caregiver_auto_relock"
    const val SCREEN_PINNING = "screen_pinning"
    const val DEDICATED_HOME = "dedicated_home"

    // Backups, Export & Sharing
    const val BACKUP_EXPORT_IMPORT = "backup_export_import"
    const val ROLLBACK_HISTORY = "rollback_history"
    const val DRIVE_SYNC = "drive_sync"
    const val PRINTABLE_PDF = "printable_pdf"
    const val RESET_BOARD = "reset_board"
    const val SHOW_STRIP_SHARE = "show_strip_share"
    const val SENTENCE_HISTORY = "sentence_history"
    const val PRIVATE_MODE = "private_mode"

    // Credits & Licenses
    const val APP_UPDATES = "app_updates"
    const val CONTRIBUTORS_TEAM = "contributors_team"
    const val QUOKKA_AUDIT = "quokka_audit"
    const val LICENSES_CREDITS = "licenses_credits"
}

data class SettingsSearchEntry(
    val id: String,
    val tab: CaregiverSettingsTab,
    val titleEn: String,
    val titleEl: String,
    val descEn: String,
    val descEl: String,
    val keywords: List<String>
)

/**
 * Pure JVM cross-tab bilingual registry powering instant accent-insensitive Caregiver Settings search (F68).
 */
object SettingsSearchCatalog {

    val entries: List<SettingsSearchEntry> = listOf(
        SettingsSearchEntry(
            id = SettingCardId.ROUTINE_SWITCHER,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Boards (My Boards & Built-in Library)",
            titleEl = "Πίνακες (Οι Πίνακές μου & Έτοιμοι Πίνακες)",
            descEn = "Manage your boards, create a new empty board, save custom routines, or add from built-in templates.",
            descEl = "Διαχειριστείτε τους πίνακές σας, δημιουργήστε νέο κενό πίνακα, αποθηκεύστε ρουτίνες ή προσθέστε από έτοιμους.",
            keywords = listOf("board", "boards", "my boards", "library", "template", "empty", "new", "switch", "routine", "routines", "save routine", "custom routine", "context", "car", "travel", "english", "πινακες", "πινακας", "ετοιμοι", "κενος", "νεος", "ρουτίνα", "ρουτινα", "ρουτινες", "αποθήκευση ρουτίνας", "αποθηκευση ρουτινας", "πρόγραμμα", "προγραμμα", "εναλλαγη", "ταξιδι")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SAVE_CUSTOM_ROUTINE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Save Current Board as Routine",
            titleEl = "Αποθήκευση Τρέχοντος Πίνακα ως Ρουτίνα",
            descEn = "Save a reusable custom routine snapshot of your current board with automatic safety backup on switch.",
            descEl = "Αποθηκεύστε τον τρέχοντα πίνακα ως προσαρμοσμένη ρουτίνα με αυτόματο αντίγραφο ασφαλείας κατά την εναλλαγή.",
            keywords = listOf("routine", "routines", "save routine", "custom routine", "save current board", "snapshot", "schedule", "ρουτίνα", "ρουτινα", "ρουτινες", "αποθήκευση ρουτίνας", "αποθηκευση ρουτινας", "πρόγραμμα", "προγραμμα", "αποθηκευση πινακα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SYMBOL_LIBRARIES,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Symbol Libraries",
            titleEl = "Βιβλιοθήκες Συμβόλων",
            descEn = "Download offline picture packs (ARASAAC, Mulberry, PiCom AI) and apply them to your board.",
            descEl = "Λήψη βιβλιοθηκών εικόνων εκτός σύνδεσης (ARASAAC, Mulberry, PiCom AI) και εφαρμογή στον πίνακα.",
            keywords = listOf("symbol", "symbols", "libraries", "library", "pictures", "packs", "arasaac", "mulberry", "picom", "βιβλιοθηκες", "συμβολα", "εικονες", "πακετα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.FIND_WORD,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Find Word",
            titleEl = "Εύρεση Λέξης",
            descEn = "Locate any word across folders with a guided visual pathway spotlight.",
            descEl = "Εντοπίστε οποιαδήποτε λέξη στους φακέλους με οπτική καθοδήγηση διαδρομής.",
            keywords = listOf("find", "search", "word", "locator", "spotlight", "pathway", "ευρεση", "αναζητηση", "λεξη", "φακελος")
        ),
        SettingsSearchEntry(
            id = SettingCardId.QUICK_ADD_WORD,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Quick Add Word",
            titleEl = "Γρήγορη Προσθήκη Λέξης",
            descEn = "Add a word and auto-matched symbol to any folder without entering Edit Mode.",
            descEl = "Προσθέστε μια λέξη και σύμβολο σε οποιονδήποτε φάκελο χωρίς Λειτουργία Επεξεργασίας.",
            keywords = listOf("quick", "add", "word", "new", "tile", "folder", "γρηγορη", "προσθηκη", "νεα", "λεξη", "πλακιδιο")
        ),
        SettingsSearchEntry(
            id = SettingCardId.EDIT_MODE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Board & Tile Editor",
            titleEl = "Επεξεργασία Πίνακα & Πλακιδίων",
            descEn = "Edit labels, custom voices, photos, folders, colors, hide or delete tiles.",
            descEl = "Επεξεργαστείτε ετικέτες, ηχογραφήσεις, φωτογραφίες, φακέλους, χρώματα και πλακίδια.",
            keywords = listOf("edit", "editor", "tile", "folder", "hide", "delete", "photo", "camera", "επεξεργασια", "πλακιδιο", "αποκρυψη")
        ),
        SettingsSearchEntry(
            id = SettingCardId.EXPLORE_MODE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Caregiver Explore Mode",
            titleEl = "Λειτουργία Εξερεύνησης Φροντιστή",
            descEn = "Temporarily reveal and speak hidden tiles for aided language modeling.",
            descEl = "Εμφανίστε προσωρινά κρυφά πλακίδια για μοντελοποίηση χωρίς αλλαγή θέσεων.",
            keywords = listOf("explore", "hidden", "progressive", "disclosure", "modeling", "εξερευνηση", "κρυφα", "μοντελοποιηση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.TOUCH_ACTIVATION,
            tab = CaregiverSettingsTab.TOUCH_ACCESS,
            titleEn = "Touch Activation Mode",
            titleEl = "Τρόπος Ενεργοποίησης Αφής",
            descEn = "Choose On Tap, On Release, First Item Touched, or Hold time before tap.",
            descEl = "Επιλέξτε Άγγιγμα, Απελευθέρωση, Πρώτο Πλακίδιο ή Χρόνο αναμονής πατήματος.",
            keywords = listOf("touch", "access", "motor", "tremor", "dwell", "hold", "hold time", "release", "tap", "αφη", "κινητικο", "παρατεταμενο", "κρατημα", "χρονος αναμονης", "απελευθερωση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.HOVER_GAZE_POINTER,
            tab = CaregiverSettingsTab.TOUCH_ACCESS,
            titleEn = "Eye-Tracker & Head-Mouse Hover / Dwell",
            titleEl = "Ιχνηλάτηση Βλέμματος & Δείκτης Κεφαλής (Αιώρηση)",
            descEn = "Show high-contrast hover focus rings for USB-C IR eye-trackers or head-mice and opt-in radial dwell activation.",
            descEl = "Εμφάνιση δακτυλίου εστίασης αιώρησης για eye-tracker ή ποντίκι κεφαλής και προαιρετική ενεργοποίηση με παραμονή βλέμματος.",
            keywords = listOf("eye tracking", "eye tracker", "gaze", "hover", "dwell", "head mouse", "skyle", "hiru", "pointer", "mouse", "βλεμμα", "ματια", "αιωρηση", "ποντικι", "παραμονη")
        ),
        SettingsSearchEntry(
            id = SettingCardId.STARTER_BOARDSET,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Built-in Board Library (Greek & English)",
            titleEl = "Έτοιμοι Πίνακες (Ελληνικά & Αγγλικά)",
            descEn = "Add editable copies of Greek Levels 1–3, Car & Travel, or English Core + Fringe.",
            descEl = "Προσθέστε επεξεργάσιμα αντίγραφα των Ελληνικών Επιπέδων 1–3, Αυτοκίνητο & Διαδρομή ή Αγγλικού Core + Fringe.",
            keywords = listOf("starter", "library", "template", "level", "grid", "size", "3x3", "4x5", "5x6", "boardset", "car", "travel", "english", "επιπεδο", "πινακας", "ετοιμοι", "εκκινηση", "πλεγμα", "αυτοκινητο", "διαδρομη", "αγγλικος", "αγγλικα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.CAREGIVER_LANGUAGE,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "Caregiver Settings Language",
            titleEl = "Γλώσσα Ρυθμίσεων Φροντιστή",
            descEn = "Switch caregiver menus between System Default, Greek, and English.",
            descEl = "Αλλαγή γλώσσας μενού φροντιστή σε Σύστημα, Ελληνικά ή Αγγλικά.",
            keywords = listOf("language", "locale", "greek", "english", "γλωσσα", "ελληνικα", "αγγλικα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.APPEARANCE_THEME,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Screen Feel & Appearance Theme",
            titleEl = "Αίσθηση Οθόνης & Θέμα Εμφάνισης",
            descEn = "Choose Auto, Crisp White, Soft Off-White, Dark, or True Black OLED.",
            descEl = "Επιλέξτε Αυτόματο, Καθαρό Λευκό, Απαλό Υπόλευκο, Σκοτεινό ή Απόλυτο Μαύρο OLED.",
            keywords = listOf("theme", "appearance", "screen feel", "dark", "light", "white", "off-white", "soft", "cream", "auto", "θεμα", "σκοτεινο", "φωτεινο", "λευκο", "υπολευκο", "κρεμ", "εμφανιση", "αισθηση οθονης")
        ),
        SettingsSearchEntry(
            id = SettingCardId.OLED_TRUE_BLACK,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "True Black (OLED)",
            titleEl = "Απόλυτο Μαύρο (OLED)",
            descEn = "Use pure #000000 black background in Dark theme for high contrast.",
            descEl = "Χρήση απόλυτου μαύρου φόντου στο Σκοτεινό θέμα για υψηλή αντίθεση.",
            keywords = listOf("oled", "black", "true black", "dark", "contrast", "cvi", "μαυρο", "αντιθεση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.FITZGERALD_COLOR_MODE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Word Color Coding (Fitzgerald)",
            titleEl = "Χρωματική κωδικοποίηση λέξεων (Fitzgerald)",
            descEn = "Choose Accent Band, Full Tint, or Off for Fitzgerald grammatical tile colors without shifting tile positions.",
            descEl = "Επιλέξτε Χρωματιστή γραμμή, Πλήρες χρώμα ή Χωρίς χρώμα για την κωδικοποίηση Fitzgerald χωρίς αλλαγή θέσεων.",
            keywords = listOf("fitzgerald", "color", "colors", "colour", "coding", "accent", "band", "tint", "full tint", "minimal", "clean white", "grammar colors", "χρωμα", "χρωματα", "χρωματικη", "κωδικοποιηση", "γραμμη", "λωριδα", "πληρες", "χωρις χρωμα", "ειδος λεξης")
        ),
        SettingsSearchEntry(
            id = SettingCardId.CAREGIVER_PRESET,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "Caregiver Experience Level",
            titleEl = "Επίπεδο Εμπειρίας Φροντιστή",
            descEn = "Switch between First-Time User, Some AAC Experience, and Experienced / Professional without resetting your settings.",
            descEl = "Εναλλαγή μεταξύ Πρώτη φορά, Κάποια εμπειρία και Έμπειρος / Επαγγελματίας χωρίς απώλεια ρυθμίσεων.",
            keywords = listOf("tier", "level", "experience", "preset", "first-time", "beginner", "growing", "experienced", "professional", "therapist", "slp", "profile", "advanced", "clinical", "επιπεδο", "εμπειρια", "πρωτη φορα", "καποια εμπειρια", "εμπειρος", "επαγγελματιας", "προφιλ", "αρχαριος", "θεραπευτης", "λογοθεραπευτης")
        ),
        SettingsSearchEntry(
            id = SettingCardId.FULLSCREEN_STATUS_BAR,
            tab = CaregiverSettingsTab.LOCK_KIOSK,
            titleEn = "Full Screen (Hide Status Bar)",
            titleEl = "Πλήρης Οθόνη (Απόκρυψη Γραμμής Κατάστασης)",
            descEn = "Hide the top status bar on the board while keeping navigation visible.",
            descEl = "Απόκρυψη της επάνω γραμμής κατάστασης για λιγότερους περισπασμούς.",
            keywords = listOf("fullscreen", "full screen", "status", "bar", "immersive", "πληρης", "οθονη", "γραμμη", "καταστασης")
        ),
        SettingsSearchEntry(
            id = SettingCardId.LABEL_POSITION,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Tile Label Position",
            titleEl = "Θέση Ετικέτας Πλακιδίου",
            descEn = "Show word labels below or above each symbol picture.",
            descEl = "Εμφάνιση των λέξεων κάτω ή πάνω από κάθε εικόνα συμβόλου.",
            keywords = listOf("label", "text", "position", "above", "below", "ετικετα", "κειμενο", "πανω", "κατω")
        ),
        SettingsSearchEntry(
            id = SettingCardId.MESSAGE_STRIP_HEIGHT,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Message Strip Height",
            titleEl = "Ύψος Μπάρας Φράσης",
            descEn = "Choose Compact, Standard, or Tall Message Strip height presets.",
            descEl = "Επιλέξτε Συμπαγή, Κανονική ή Ψηλή μπάρα φράσης.",
            keywords = listOf("message strip", "strip", "height", "compact", "standard", "tall", "size", "bar", "μπαρα", "φραση", "υψος", "συμπαγης", "κανονικη", "ψηλη", "μεγεθος")
        ),
        SettingsSearchEntry(
            id = SettingCardId.FOLDER_BACK_NAVIGATION,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Large Back Tile in Folders",
            titleEl = "Μεγάλο πλακίδιο «Πίσω» στους φακέλους",
            descEn = "Pin a tile-sized Back button at the top-left corner on every page inside folders, with optional top-bar Back pill.",
            descEl = "Καρφιτσώνει ένα μεγάλο πλακίδιο «Πίσω» στην επάνω αριστερή γωνία σε κάθε σελίδα φακέλου, με προαιρετικό επάνω κουμπί επιστροφής.",
            keywords = listOf("back", "folder", "back button", "back tile", "home", "navigation", "pinned", "πισω", "φακελος", "φακελοι", "επιστροφη", "πλακιδιο", "πλοηγηση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.GRID_NAVIGATION,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Grid Page Navigation",
            titleEl = "Πλοήγηση Σελίδων Πλέγματος",
            descEn = "Choose Snap Pages, Continuous Vertical Scroll, or Off (Lock to Page 1).",
            descEl = "Επιλέξτε Διακριτές Σελίδες, Συνεχή Κάθετη Κύλιση ή Απενεργοποίηση (Κλείδωμα στη Σελίδα 1).",
            keywords = listOf("paging", "scroll", "snap", "pages", "off", "lock page", "disable swipe", "grid", "σελιδες", "κυλιση", "απενεργοποιηση", "κλειδωμα σελιδας", "πλεγμα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SCROLL_SENSITIVITY,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Swipe & Scroll Sensitivity",
            titleEl = "Ευαισθησία Κύλισης & Αλλαγής Σελίδας",
            descEn = "Choose Low / Deliberate, Standard, or High / Light swipe sensitivity for page changes.",
            descEl = "Επιλέξτε Χαμηλή / Εσκεμμένη, Κανονική ή Υψηλή / Ελαφριά ευαισθησία κύλισης.",
            keywords = listOf("sensitivity", "swipe", "scroll", "deliberate", "light", "accidental", "threshold", "paging", "ευαισθησια", "κυλιση", "συρσιμο", "τυχαίο", "σελιδα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SPEAK_ON_TAP,
            tab = CaregiverSettingsTab.TOUCH_ACCESS,
            titleEn = "Speak Word on Tap",
            titleEl = "Εκφώνηση Λέξης στο Πάτημα",
            descEn = "Speak each tile immediately when tapped in addition to building the strip.",
            descEl = "Εκφώνηση κάθε πλακιδίου αμέσως μόλις πατηθεί.",
            keywords = listOf("speak", "tap", "voice", "immediate", "εκφωνηση", "πατημα", "ομιλια")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SOFT_TAP_CLICK,
            tab = CaregiverSettingsTab.TOUCH_ACCESS,
            titleEn = "Soft Click on Silent Tap",
            titleEl = "Απαλό κλικ στο αθόρυβο πάτημα",
            descEn = "Play a gentle click on tile taps while Speak on Tap is turned off.",
            descEl = "Απαλό ακουστικό κλικ στο πάτημα πλακιδίων όταν η Εκφώνηση στο Πάτημα είναι κλειστή.",
            keywords = listOf("soft click", "click", "tick", "tap", "silent", "feedback", "sound", "audio", "κλικ", "απαλο", "αθορυβο", "ηχος", "πατημα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.AUTO_RETURN,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Auto-Return to Home",
            titleEl = "Αυτόματη Επιστροφή στην Αρχική",
            descEn = "Return to the Home board automatically after choosing a word inside a folder.",
            descEl = "Επιστροφή στην Αρχική οθόνη αυτόματα μετά την επιλογή λέξης από φάκελο.",
            keywords = listOf("auto", "return", "home", "folder", "stay", "αυτοματη", "επιστροφη", "αρχικη", "φακελος")
        ),
        SettingsSearchEntry(
            id = SettingCardId.MODELING_HALO,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Modeling Halo Highlight",
            titleEl = "Φωτοστέφανο Μοντελοποίησης",
            descEn = "Show a gentle high-contrast pulse ring around tapped tiles during coaching.",
            descEl = "Απαλή επισήμανση γύρω από το πατημένο πλακίδιο κατά τη μοντελοποίηση.",
            keywords = listOf("halo", "modeling", "pulse", "partner", "coaching", "φωτοστεφανο", "μοντελοποιηση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SHOW_STRIP_SHARE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Show Share Button on Message Strip",
            titleEl = "Εμφάνιση κουμπιού Κοινοποίησης στη Μπάρα",
            descEn = "Allow sharing composed messages as plain text or a symbol picture card (PNG).",
            descEl = "Επιτρέπει την κοινοποίηση φράσεων ως κείμενο ή κάρτα εικόνων (PNG).",
            keywords = listOf("share", "export", "card", "png", "message", "strip", "κοινοποιηση", "καρτα", "φραση", "μπαρα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.DEVICE_ALERTS,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "Muted Volume & Low Battery Alerts",
            titleEl = "Ειδοποιήσεις Σίγασης & Χαμηλής Μπαταρίας",
            descEn = "Show top-bar warning pills when media volume is muted or battery drops to 15% or lower.",
            descEl = "Εμφάνιση ειδοποιήσεων όταν ο ήχος είναι στο 0 ή η μπαταρία πέσει κάτω από 15%.",
            keywords = listOf("mute", "volume", "battery", "alert", "warning", "sound", "σιγαση", "ενταση", "μπαταρια", "ειδοποιηση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SENTENCE_HISTORY,
            tab = CaregiverSettingsTab.BACKUP_PRINT,
            titleEn = "Sentence History (“Say Again”)",
            titleEl = "Ιστορικό Φράσεων («Πες το ξανά»)",
            descEn = "Save recently spoken phrases on this device for 1-tap “Say Again” replay. Off by default for conversational privacy; Starred Favorites always stay available.",
            descEl = "Αποθηκεύει τοπικά τις πρόσφατες φράσεις για επανάληψη με ένα πάτημα («Πες το ξανά»). Ανενεργό από προεπιλογή για ιδιωτικότητα συνομιλίας· τα Αγαπημένα παραμένουν πάντα διαθέσιμα.",
            keywords = listOf("sentence history", "history", "say again", "replay", "privacy", "spoken", "recent", "ιστορικο", "ιστορικο φρασεων", "φρασεις", "πες το ξανα", "επαναληψη", "απορρητο", "ιδιωτικοτητα", "προσφατες")
        ),
        SettingsSearchEntry(
            id = SettingCardId.PRIVATE_MODE,
            tab = CaregiverSettingsTab.BACKUP_PRINT,
            titleEn = "Private Mode (Pause History)",
            titleEl = "Ιδιωτική Λειτουργία (Παύση Ιστορικού)",
            descEn = "Temporarily pause automatic saving of spoken phrases in Sentence History (also accessible directly inside the Sentence History sheet).",
            descEl = "Προσωρινή παύση καταγραφής φράσεων στο Ιστορικό (διαθέσιμο και απευθείας στο Ιστορικό Φράσεων).",
            keywords = listOf("private", "privacy", "history", "pause", "incognito", "ιδιωτικη", "απορρητο", "ιστορικο", "παυση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.KEYGUARD_FIXED_GEOMETRY,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Fixed Grid for Keyguard Overlay",
            titleEl = "Σταθερό Πλέγμα για Προστατευτικό Κάλυμμα",
            descEn = "Lock cell spacing and outer padding across boards for physical acrylic or 3D-printed keyguard overlays.",
            descEl = "Κλειδώνει σταθερά κενά και περιθώρια για φυσικά ακρυλικά ή 3D προστατευτικά καλύμματα.",
            keywords = listOf("keyguard", "overlay", "acrylic", "geometry", "spacing", "padding", "fixed", "πλεγμα", "σταθερο", "σταθερη", "γεωμετρια", "προστατευτικο", "καλυμμα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.KEYBOARD_LAYOUT,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Greek Keyboard Layout",
            titleEl = "Διάταξη Ελληνικού Πληκτρολογίου",
            descEn = "Choose Greek QWERTY or alphabetical ABC (ΑΒΓ) layout.",
            descEl = "Επιλέξτε διάταξη QWERTY ή αλφαβητική ΑΒΓ.",
            keywords = listOf("keyboard", "qwerty", "abc", "layout", "πληκτρολογιο", "αβγ", "διαταξη")
        ),
        SettingsSearchEntry(
            id = SettingCardId.KEYBOARD_MODE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Keyboard Mode (Typing / Learning)",
            titleEl = "Λειτουργία Πληκτρολογίου (Πληκτρολόγηση / Εκμάθηση)",
            descEn = "Switch between Stage 1 Learning Spotlight and Stage 2 Typing composition.",
            descEl = "Εναλλαγή μεταξύ Εκμάθησης Γραμμάτων και Πληκτρολόγησης φράσεων.",
            keywords = listOf("keyboard", "typing", "learning", "spotlight", "letters", "πληκτρολογιο", "εκμαθηση", "γραμματα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.KEYBOARD_SPEAK_SPACE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Speak Typed Word on Space",
            titleEl = "Εκφώνηση Λέξης στο Διάστημα",
            descEn = "Read each completed typed word aloud when pressing Space.",
            descEl = "Εκφώνηση κάθε λέξης που γράφεται μόλις πατηθεί το Διάστημα.",
            keywords = listOf("keyboard", "space", "speak", "typing", "διαστημα", "πληκτρολογιο", "εκφωνηση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.KEYBOARD_UPPERCASE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Uppercase Keycaps",
            titleEl = "Κεφαλαία Πλήκτρα",
            descEn = "Display large uppercase Greek letters on keyboard keys.",
            descEl = "Εμφάνιση μεγάλων κεφαλαίων γραμμάτων στα πλήκτρα.",
            keywords = listOf("keyboard", "uppercase", "caps", "keycaps", "κεφαλαια", "πληκτρα", "πληκτρολογιο")
        ),
        SettingsSearchEntry(
            id = SettingCardId.REQUIRE_CAREGIVER_LOCK,
            tab = CaregiverSettingsTab.LOCK_KIOSK,
            titleEn = "Require 2-second Caregiver Lock",
            titleEl = "Απαίτηση κλειδώματος φροντιστή (2 δευτ.)",
            descEn = "Keep ON for children to guard settings behind a 2-second hold. Turn OFF for independent adult users.",
            descEl = "Κρατήστε το ενεργό για παιδιά. Απενεργοποιήστε το για ανεξάρτητους ενήλικες χρήστες.",
            keywords = listOf("lock", "adult", "unlock", "parent", "child", "caregiver", "κλειδωμα", "ενηλικ", "ενηλικες", "ξεκλειδωμα", "φροντιστης")
        ),
        SettingsSearchEntry(
            id = SettingCardId.CAREGIVER_AUTO_RELOCK,
            tab = CaregiverSettingsTab.LOCK_KIOSK,
            titleEn = "Auto-Relock After Inactivity",
            titleEl = "Αυτόματο Επανακλείδωμα μετά από Αδράνεια",
            descEn = "Automatically re-lock an unlocked caregiver session after 2, 5, or 10 minutes of board inactivity.",
            descEl = "Επανακλειδώνει αυτόματα τη συνεδρία φροντιστή μετά από 2, 5 ή 10 λεπτά αδράνειας.",
            keywords = listOf("auto-relock", "relock", "timeout", "inactivity", "timer", "lock", "αυτοματο", "κλειδωμα", "επανακλειδωμα", "αδρανεια", "χρονομετρο")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SCREEN_PINNING,
            tab = CaregiverSettingsTab.LOCK_KIOSK,
            titleEn = "Screen Pinning (Single-App Lock)",
            titleEl = "Καρφίτσωμα Οθόνης (Κλείδωμα Εφαρμογής)",
            descEn = "Pin HermesTalk on screen to prevent accidental exits.",
            descEl = "Καρφιτσώστε το HermesTalk στην οθόνη για αποφυγή τυχαίας εξόδου.",
            keywords = listOf("pin", "pinning", "kiosk", "lock", "lockdown", "καρφιτσωμα", "κλειδωμα", "ασφαλεια")
        ),
        SettingsSearchEntry(
            id = SettingCardId.DEDICATED_HOME,
            tab = CaregiverSettingsTab.LOCK_KIOSK,
            titleEn = "Dedicated AAC Home / Launcher Mode",
            titleEl = "Αποκλειστική Αρχική Οθόνη ΕΕΕ",
            descEn = "Use HermesTalk as the device’s default Home launcher with safe exit controls.",
            descEl = "Χρήση του HermesTalk ως προεπιλεγμένη αρχική οθόνη της συσκευής.",
            keywords = listOf("home", "launcher", "kiosk", "dedicated", "lockdown", "αρχικη", "κλειδωμα", "device", "tablet", "συσκευη")
        ),
        SettingsSearchEntry(
            id = SettingCardId.BACKUP_EXPORT_IMPORT,
            tab = CaregiverSettingsTab.BACKUP_PRINT,
            titleEn = "Backup & Restore (.obz)",
            titleEl = "Αντίγραφο Ασφαλείας & Επαναφορά (.obz)",
            descEn = "Export or import your full communication board, custom photos, and voice recordings.",
            descEl = "Εξαγωγή ή εισαγωγή του πίνακα επικοινωνίας, φωτογραφιών και ηχογραφήσεων.",
            keywords = listOf("backup", "restore", "export", "import", "obz", "obf", "boardset", "communication board", "αντιγραφο", "επαναφορα", "εξαγωγη", "εισαγωγη", "πινακας επικοινωνιας")
        ),
        SettingsSearchEntry(
            id = SettingCardId.ROLLBACK_HISTORY,
            tab = CaregiverSettingsTab.BACKUP_PRINT,
            titleEn = "Restore Previous Version",
            titleEl = "Επαναφορά προηγούμενης έκδοσης",
            descEn = "Automatic safety copies before imports, deletions, or edits (up to 5 versions).",
            descEl = "Αυτόματα αντίγραφα ασφαλείας πριν από εισαγωγές, διαγραφές ή αλλαγές (έως 5 εκδόσεις).",
            keywords = listOf("rollback", "history", "version", "versions", "previous", "snapshot", "undo", "restore", "backup", "deleted", "εκδοση", "εκδοσεις", "προηγουμενη", "ιστορικο", "επαναφορα", "αντιγραφο", "διαγραφη")
        ),
        SettingsSearchEntry(
            id = SettingCardId.DRIVE_SYNC,
            tab = CaregiverSettingsTab.BACKUP_PRINT,
            titleEn = "Google Drive Sync",
            titleEl = "Συγχρονισμός Google Drive",
            descEn = "Open, link, push, or pull .obz boards with your own Google Drive.",
            descEl = "Άνοιγμα, σύνδεση, αποστολή ή λήψη πινάκων .obz από το δικό σας Google Drive.",
            keywords = listOf("google", "drive", "sync", "cloud", "obz", "push", "pull", "link", "picker", "συγχρονισμος", "συνδεση", "ληψη", "αποστολη", "συννεφο")
        ),
        SettingsSearchEntry(
            id = SettingCardId.PRINTABLE_PDF,
            tab = CaregiverSettingsTab.BACKUP_PRINT,
            titleEn = "Printable PDF Export",
            titleEl = "Εκτύπωση / Εξαγωγή PDF",
            descEn = "Generate offline A4 full-board sheets or 24-card cut-out pages.",
            descEl = "Δημιουργία σελίδων A4 εκτός σύνδεσης ή καρτών κοπής 24 συμβόλων.",
            keywords = listOf("pdf", "print", "paper", "a4", "cards", "cutout", "εκτυπωση", "χαρτι", "καρτες")
        ),
        SettingsSearchEntry(
            id = SettingCardId.RESET_BOARD,
            tab = CaregiverSettingsTab.BACKUP_PRINT,
            titleEn = "Reset Board to Default",
            titleEl = "Επαναφορά Πίνακα στις Προεπιλογές",
            descEn = "Restore the starter vocabulary while saving an automatic safety backup first.",
            descEl = "Επαναφορά του αρχικού λεξιλογίου με αυτόματο αντίγραφο ασφαλείας.",
            keywords = listOf("reset", "default", "factory", "restore", "επαναφορα", "αρχικος", "προεπιλογες")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SPEECH_ENGINE,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "Greek & English Voice Engine",
            titleEl = "Μηχανή Ελληνικής & Αγγλικής Φωνής",
            descEn = "Select Android System TTS, Supertonic 3, Pocket TTS Greek, or Pocket TTS English with automatic bilingual routing.",
            descEl = "Επιλέξτε Φωνή Συστήματος, Supertonic 3, Pocket TTS Ελληνικά ή Pocket TTS Αγγλικά με αυτόματη δίγλωσση εκφώνηση.",
            keywords = listOf("voice", "tts", "speech", "supertonic", "pocket", "athina", "kostas", "alba", "kyutai", "english", "bilingual", "φωνη", "ομιλια", "αθηνα", "κωστας", "αγγλικη", "αγγλικα", "διγλωσση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SMART_GREEK_GRAMMAR,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "Smart Greek Grammar",
            titleEl = "Έξυπνη ελληνική γραμματική",
            descEn = "Automatically adjust spoken Greek sentences naturally (e.g., θέλω να παίξω, δύο αυτοκίνητα), or turn OFF for literal word-for-word speech.",
            descEl = "Προσαρμόζει φυσικά τις ελληνικές φράσεις κατά την εκφώνηση (π.χ. θέλω να παίξω, δύο αυτοκίνητα) ή απενεργοποιήστε το για κατά λέξη ομιλία.",
            keywords = listOf("grammar", "inflection", "morphology", "literal", "verbs", "greek", "smart", "conjugation", "plural", "γραμματικη", "κλιση", "ρηματα", "μορφολογια", "κατα λεξη", "πληθυντικος", "ελληνικη")
        ),
        SettingsSearchEntry(
            id = SettingCardId.LONG_PRESS_WORD_FORMS,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "Long-Press Word Forms",
            titleEl = "Μορφές λέξης με παρατεταμένο πάτημα",
            descEn = "Press and hold a Greek verb or noun tile to pick past, future, or plural forms directly (paused while Hold-Delay touch mode is active).",
            descEl = "Πατήστε παρατεταμένα ένα ελληνικό ρήμα ή ουσιαστικό για να επιλέξετε παρελθόντα, μέλλοντα ή πληθυντικό (σε παύση όταν είναι ενεργό το παρατεταμένο κράτημα αφής).",
            keywords = listOf("long press", "word forms", "popover", "inflection", "grammar", "tense", "past", "future", "plural", "diminutive", "μορφες", "λεξης", "παρατεταμενο", "πατημα", "κλιση", "γραμματικη", "πληθυντικος", "χρονοι")
        ),
        SettingsSearchEntry(
            id = SettingCardId.DUAL_CHANNEL_AUDIO_PREVIEW,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "Dual-Channel Audio Preview",
            titleEl = "Διπλό Κανάλι Ήχου (Προεπισκόπηση σε Ακουστικά)",
            descEn = "Play private tile-tap cues to a connected headset while routing Message Strip Speak to the main speaker.",
            descEl = "Αναπαραγωγή ιδιωτικής προεπισκόπησης πλακιδίων στα ακουστικά και εκφώνηση της φράσης από το κύριο ηχείο.",
            keywords = listOf("dual channel", "dual", "headphone", "headset", "earpiece", "preview", "auditory", "speaker", "ακουστικα", "προεπισκοπηση", "διπλο καναλι", "ηχειο")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SPEECH_RATE_PITCH,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "Speech Speed & Pitch",
            titleEl = "Ταχύτητα & Τόνος Ομιλίας",
            descEn = "Adjust voice playback rate and pitch with instant preview.",
            descEl = "Ρυθμίστε την ταχύτητα και τον τόνο της φωνής.",
            keywords = listOf("rate", "speed", "pitch", "tone", "voice", "ταχυτητα", "τονος", "φωνη", "ομιλια")
        ),
        SettingsSearchEntry(
            id = SettingCardId.PRONUNCIATION_CUSTOM_SPEECH,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "How It Sounds & Recorded Voice",
            titleEl = "Πώς Προφέρεται & Ηχογράφηση Φωνής",
            descEn = "Customize how any tile sounds or record your own voice inside Edit Mode.",
            descEl = "Προσαρμόστε πώς προφέρεται ή ηχογραφήστε τη δική σας φωνή για κάθε πλακίδιο από τη Λειτουργία Επεξεργασίας.",
            keywords = listOf("pronunciation", "how it sounds", "phonetic", "vocalization", "spoken", "record", "recording", "microphone", "custom voice", "προφορα", "πως προφερεται", "ηχογραφηση", "μικροφωνο", "προσωπικη φωνη")
        ),
        SettingsSearchEntry(
            id = SettingCardId.FOLDER_NAV_SOUND,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "Folder Navigation Sound",
            titleEl = "Ήχος Πλοήγησης Φακέλων",
            descEn = "Play a soft acoustic wood-pop cue when opening or leaving folders.",
            descEl = "Απαλός ακουστικός ήχος κατά το άνοιγμα ή κλείσιμο φακέλων.",
            keywords = listOf("sound", "audio", "folder", "click", "chime", "ηχος", "φακελος", "πλοηγηση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.AUDIO_CACHE,
            tab = CaregiverSettingsTab.VOICE_AUDIO,
            titleEn = "Speech Audio Cache",
            titleEl = "Προσωρινή Μνήμη Ήχου Ομιλίας",
            descEn = "View or clear cached neural voice phrases stored on the device.",
            descEl = "Δείτε ή καθαρίστε τις αποθηκευμένες φράσεις νευρωνικής φωνής.",
            keywords = listOf("cache", "storage", "clear", "audio", "μνημη", "καθαρισμος", "ηχος")
        ),
        SettingsSearchEntry(
            id = SettingCardId.BROWSE_SYMBOLS,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Browse & Search Symbols",
            titleEl = "Περιήγηση & Αναζήτηση Συμβόλων",
            descEn = "Preview and search downloaded offline Greek & English symbol libraries.",
            descEl = "Προεπισκόπηση και αναζήτηση στις εγκατεστημένες βιβλιοθήκες συμβόλων.",
            keywords = listOf("symbols", "pictures", "icons", "browse", "search", "συμβολα", "εικονες", "αναζητηση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SYMBOL_PACK_ARASAAC,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "ARASAAC Greek Symbol Pack",
            titleEl = "Πακέτο Συμβόλων ARASAAC Ελληνικά",
            descEn = "Download, apply to board, or remove the offline ARASAAC pictogram library.",
            descEl = "Λήψη, εφαρμογή στον πίνακα ή διαγραφή των εικονογραμμάτων ARASAAC.",
            keywords = listOf("arasaac", "symbols", "pictograms", "pack", "download", "συμβολα", "εικονες", "ληψη")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SYMBOL_PACK_MULBERRY,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "Mulberry Symbol Pack",
            titleEl = "Πακέτο Συμβόλων Mulberry",
            descEn = "Download, apply to board, or remove the compact Mulberry SVG library.",
            descEl = "Λήψη, εφαρμογή στον πίνακα ή διαγραφή των συμβόλων Mulberry.",
            keywords = listOf("mulberry", "symbols", "svg", "pack", "download", "συμβολα", "εικονες")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SYMBOL_PACK_PICOM_REALISTIC,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "PiCom AI Realistic Symbols",
            titleEl = "Σύμβολα PiCom AI Ρεαλιστικά",
            descEn = "Download, apply to board, or remove the realistic PiCom AI picture pack.",
            descEl = "Λήψη, εφαρμογή ή διαγραφή των ρεαλιστικών εικόνων PiCom AI.",
            keywords = listOf("picom", "realistic", "ai", "symbols", "photos", "ρεαλιστικα", "συμβολα", "εικονες")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SYMBOL_PACK_PICOM_CARTOON,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "PiCom AI Cartoon Symbols",
            titleEl = "Σύμβολα PiCom AI Καρτούν",
            descEn = "Download, apply to board, or remove the cartoon PiCom AI picture pack.",
            descEl = "Λήψη, εφαρμογή ή διαγραφή των εικόνων καρτούν PiCom AI.",
            keywords = listOf("picom", "cartoon", "ai", "symbols", "καρτουν", "συμβολα", "εικονες")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SYMBOL_PACK_PICOM_CUTE,
            tab = CaregiverSettingsTab.BOARDS_DISPLAY,
            titleEn = "PiCom AI Cute Symbols",
            titleEl = "Σύμβολα PiCom AI Χαριτωμένα",
            descEn = "Download, apply to board, or remove the cute PiCom AI picture pack.",
            descEl = "Λήψη, εφαρμογή ή διαγραφή των χαριτωμένων εικόνων PiCom AI.",
            keywords = listOf("picom", "cute", "ai", "symbols", "χαριτωμενα", "συμβολα", "εικονες")
        ),
        SettingsSearchEntry(
            id = SettingCardId.SETUP_WIZARD,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "Run Setup Wizard",
            titleEl = "Οδηγός Αρχικής Ρύθμισης",
            descEn = "Re-open the 4-step guided setup walkthrough anytime.",
            descEl = "Ανοίξτε ξανά τον οδηγό αρχικής ρύθμισης 4 βημάτων.",
            keywords = listOf("setup", "wizard", "onboarding", "start", "help", "οδηγος", "ρυθμιση", "βοηθεια")
        ),
        SettingsSearchEntry(
            id = SettingCardId.HANDBOOK_GUIDE,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "What is an AAC? & Caregiver Handbook",
            titleEl = "Τι είναι μια εφαρμογή ΕΕΕ; & Εγχειρίδιο Φροντιστή",
            descEn = "Learn how AAC works, core vs. fringe words, modeling without quizzing, and editing tips.",
            descEl = "Μάθετε πώς λειτουργεί η ΕΕΕ, βασικές και προσωπικές λέξεις, μοντελοποίηση και συμβουλές.",
            keywords = listOf("aac", "eee", "help", "guide", "handbook", "coaching", "partner", "tips", "what is", "εεε", "βοηθεια", "οδηγος", "συμβουλες", "καθοδηγηση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.VERSION_CHANGELOG,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "Version History & Changelog",
            titleEl = "Ιστορικό Εκδόσεων & Αλλαγές",
            descEn = "See what is new in each HermesTalk release.",
            descEl = "Δείτε τι νέο προστέθηκε σε κάθε έκδοση του HermesTalk.",
            keywords = listOf("changelog", "whats new", "version", "release", "history", "αλλαγες", "εκδοση", "νεα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.APP_UPDATES,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "App Updates",
            titleEl = "Ενημερώσεις Εφαρμογής",
            descEn = "Check Google Play for a newer version of HermesTalk.",
            descEl = "Ελέγξτε στο Google Play για νεότερη έκδοση του HermesTalk.",
            keywords = listOf("update", "updates", "check", "play", "version", "ενημερωση", "ενημερωσεις", "ελεγχος", "εκδοση")
        ),
        SettingsSearchEntry(
            id = SettingCardId.CONTRIBUTORS_TEAM,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "Contributors & Team",
            titleEl = "Συντελεστές & Ομάδα",
            descEn = "Themistocles Papassilekas, Athena Kakoyianni, SLP, Dr. Nikos Kiourtis, Maritina Dimopoulou and closed-testing families & therapists.",
            descEl = "Θεμιστοκλής Παπασιλέκας, Αθηνά Κακογιάννη, Λογοθεραπεύτρια, Δρ. Νίκος Κιούρτης, Μαριτίνα Δημοπούλου και οι οικογένειες & λογοθεραπευτές της κλειστής δοκιμής.",
            keywords = listOf("credits", "contributors", "team", "author", "clinical", "slp", "kakoyianni", "security", "beta", "συντελεστες", "ομαδα", "αθηνα", "λογοθεραπευτρια", "νικος", "θεμιστοκλης", "μαριτινα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.QUOKKA_AUDIT,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "Independent Security Audit (Quokka)",
            titleEl = "Ανεξάρτητος Έλεγχος Ασφάλειας (Quokka)",
            descEn = "Static, dynamic, and SBOM mobile application security audit by Quokka.",
            descEl = "Στατική, δυναμική ανάλυση και έλεγχος εξαρτήσεων (SBOM) από την Quokka.",
            keywords = listOf("quokka", "security", "audit", "sbom", "privacy", "ασφαλεια", "ελεγχος", "ιδιωτικοτητα")
        ),
        SettingsSearchEntry(
            id = SettingCardId.LICENSES_CREDITS,
            tab = CaregiverSettingsTab.APP_GUIDE,
            titleEn = "Credits & Licenses",
            titleEl = "Άδειες & Μνεία",
            descEn = "Attributions for ARASAAC, Mulberry, PiCom AI, Supertonic, Pocket TTS, and open-source libraries.",
            descEl = "Αναφορές και άδειες χρήσης για όλες τις βιβλιοθήκες εικόνων, φωνών και κώδικα.",
            keywords = listOf("credits", "licenses", "about", "attribution", "open source", "αδειες", "μνεια", "πληροφοριες")
        )
    )

    fun search(rawQuery: String): List<SettingsSearchEntry> {
        val tokens = GreekQueryNormalizer.tokenize(rawQuery)
        if (tokens.isEmpty()) return emptyList()

        val scored = mutableListOf<Pair<Int, SettingsSearchEntry>>()
        for (entry in entries) {
            val titleNorm = GreekQueryNormalizer.normalize("${entry.titleEn} ${entry.titleEl}")
            val keywordsNorm = GreekQueryNormalizer.normalize(entry.keywords.joinToString(" "))
            val descNorm = GreekQueryNormalizer.normalize("${entry.descEn} ${entry.descEl}")
            val fullNorm = "$titleNorm $keywordsNorm $descNorm"

            if (!tokens.all { token -> fullNorm.contains(token) }) continue

            val score = when {
                tokens.all { titleNorm.contains(it) } -> 0
                tokens.all { keywordsNorm.contains(it) } -> 1
                else -> 2
            }
            scored += score to entry
        }
        return scored.sortedBy { it.first }.map { it.second }
    }
}
