package org.hermestalk.aac.data.model

data class DocTopic(
    val headingEn: String,
    val headingEl: String,
    val bodyEn: String,
    val bodyEl: String
)

data class DocSection(
    val id: String,
    val titleEn: String,
    val titleEl: String,
    val chipEn: String,
    val chipEl: String,
    val topics: List<DocTopic>
)

/**
 * Structured, 100% offline bilingual (Greek & English) Caregiver Handbook & Partner Coaching
 * reference covering every shipped v0.9.7 capability (F28 / F45).
 */
object InAppDocumentation {

    val sections: List<DocSection> = listOf(
        DocSection(
            id = "what_is_aac",
            titleEn = "What is an AAC?",
            titleEl = "Τι είναι μια εφαρμογή ΕΕΕ;",
            chipEn = "What is AAC?",
            chipEl = "Τι είναι ΕΕΕ;",
            topics = listOf(
                DocTopic(
                    headingEn = "Why Starter Boards Start Small",
                    headingEl = "Γιατί οι πίνακες εκκίνησης ξεκινούν μικροί",
                    bodyEn = "Starter boards (3×3, 4×5, 5×6) begin with 9 to 30 high-frequency words like θέλω, όχι, ναι, κι άλλο, and βοήθεια so children can build automatic muscle memory without visual overload—not because HermesTalk has a small fixed dictionary.",
                    bodyEl = "Οι πίνακες εκκίνησης (3×3, 4×5, 5×6) ξεκινούν με 9 έως 30 πολύ συχνές λέξεις (θέλω, όχι, ναι, κι άλλο, βοήθεια) ώστε το παιδί να χτίσει φυσικά κινητική μνήμη χωρίς οπτική υπερφόρτωση — όχι επειδή η εφαρμογή έχει περιορισμένο λεξιλόγιο."
                ),
                DocTopic(
                    headingEn = "Core Words vs. Personal (Fringe) Words",
                    headingEl = "Βασικές Λέξεις έναντι Προσωπικού Λεξιλογίου",
                    bodyEn = "Core words stay anchored in the exact same spots across every screen because we use them in almost every sentence. Personal words—names of family members, places like «σχολείο» (school), favorite foods, toys, and hobbies—live inside topic folders or are added by caregivers as life grows.",
                    bodyEl = "Οι βασικές λέξεις μένουν σταθερά στις ίδιες θέσεις σε κάθε οθόνη γιατί τις χρησιμοποιούμε σχεδόν σε κάθε πρόταση. Οι προσωπικές λέξεις — ονόματα δικών σας ανθρώπων, μέρη όπως «σχολείο», αγαπημένα φαγητά, παιχνίδια και δραστηριότητες — μπαίνουν στους θεματικούς φακέλους ή προστίθενται από εσάς."
                ),
                DocTopic(
                    headingEn = "Two Ways to Add Your Own Words",
                    headingEl = "Δύο τρόποι να προσθέσετε δικές σας λέξεις",
                    bodyEn = "Use Quick Add to add a new word with an offline symbol or camera photo in seconds without shifting any existing tile. Use Edit Mode when you want to rearrange tiles (Swap or Shift), record a parent’s voice clip, hide/reveal slots, or change colors and folders.",
                    bodyEl = "Χρησιμοποιήστε τη Γρήγορη Προσθήκη για να βάλετε μια νέα λέξη με σύμβολο ή φωτογραφία μέσα σε λίγα δευτερόλεπτα, χωρίς να μετακινηθεί κανένα υπάρχον πλακίδιο. Μπείτε στη Λειτουργία Επεξεργασίας όταν θέλετε να αλλάξετε θέσεις πλακιδίων, να ηχογραφήσετε τη φωνή σας, να κρύψετε θέσεις ή να αλλάξετε χρώματα και φακέλους."
                ),
                DocTopic(
                    headingEn = "Modeling Without Quizzing (Aided Language Stimulation)",
                    headingEl = "Μοντελοποίηση χωρίς εξέταση (Υποβοηθούμενη Γλωσσική Διέγερση)",
                    bodyEn = "1. Speak naturally during everyday routines (meals, play, car rides) and tap 1–2 matching words on the tablet as you talk.\n2. Pause and wait calmly—never test the child (“Show me apple!”) or grab their hand to press a tile.\n3. Respond to every tap as meaningful communication so the tablet feels like a welcoming voice, never a quiz.",
                    bodyEl = "1. Μιλήστε φυσικά στις καθημερινές στιγμές (φαγητό, παιχνίδι, βόλτα) και πατήστε 1–2 αντίστοιχες λέξεις στο tablet καθώς μιλάτε.\n2. Κάντε μια ήρεμη παύση και περιμένετε — μην εξετάζετε το παιδί («Δείξε μου το μήλο!») και μην πιάνετε το χέρι του για να πατήσει πλακίδιο.\n3. Ανταποκριθείτε σε κάθε πάτημα σαν πραγματική επικοινωνία, ώστε το tablet να γίνει η δική του φιλόξενη φωνή και όχι άσκηση."
                )
            )
        ),
        DocSection(
            id = "getting_started",
            titleEn = "Getting Started & 3 Starter Levels",
            titleEl = "Πρώτα Βήματα & 3 Επίπεδα Εκκίνησης",
            chipEn = "Getting Started",
            chipEl = "Εκκίνηση",
            topics = listOf(
                DocTopic(
                    headingEn = "Motor Planning & Pinned Core",
                    headingEl = "Κινητικός Σχεδιασμός & Σταθερό Βασικό Λεξιλόγιο",
                    bodyEn = "The 6 core words (θέλω, όχι, ναι, κι άλλο, σταμάτα, βοήθεια) stay anchored in the exact same positions across all three starter levels and every folder so muscle memory grows automatically.",
                    bodyEl = "Οι 6 βασικές λέξεις (θέλω, όχι, ναι, κι άλλο, σταμάτα, βοήθεια) παραμένουν στις ίδιες ακριβώς θέσεις σε όλα τα επίπεδα και σε κάθε φάκελο, ώστε η κινητική μνήμη να χτίζεται φυσικά."
                ),
                DocTopic(
                    headingEn = "3 Graded Greek Starter Levels",
                    headingEl = "3 Διαβαθμισμένα Ελληνικά Επίπεδα",
                    bodyEn = "Choose Level 1 (3×3 Early Starter), Level 2 (4×5 Core + Fringe, default), or Level 3 (5×6 Expanding Greek) in Board & Display. Switching levels automatically saves a backup first.",
                    bodyEl = "Επιλέξτε Επίπεδο 1 (3×3 Πρώτα Βήματα), Επίπεδο 2 (4×5 Βασικό & Περιφερειακό) ή Επίπεδο 3 (5×6 Διευρυμένα Ελληνικά) στην καρτέλα Πίνακας & Εμφάνιση. Πριν την αλλαγή αποθηκεύεται αυτόματα αντίγραφο ασφαλείας."
                ),
                DocTopic(
                    headingEn = "Hidden-Slot Progressive Disclosure & Paging",
                    headingEl = "Σταδιακή Αποκάλυψη Θέσεων & Πλοήγηση",
                    bodyEn = "Hide advanced words without shifting neighboring tiles (blank spaces preserve coordinates). Choose Vertical Snap Pages or Continuous Scroll, and re-run the Setup Wizard anytime.",
                    bodyEl = "Κρύψτε προχωρημένες λέξεις χωρίς να μετακινηθούν τα γειτονικά πλακίδια (οι κενές θέσεις διατηρούν τις συντεταγμένες). Επιλέξτε κάθετες σελίδες ή συνεχή κύλιση και επαναλάβετε τον Οδηγό Ρύθμισης όποτε θέλετε."
                )
            )
        ),
        DocSection(
            id = "voices_audio",
            titleEn = "Speaking, Voices & Custom Audio",
            titleEl = "Ομιλία, Φωνές & Προσωπικές Ηχογραφήσεις",
            chipEn = "Voices & Audio",
            chipEl = "Φωνές & Ήχος",
            topics = listOf(
                DocTopic(
                    headingEn = "17 Offline Greek Neural Voices + Android TTS",
                    headingEl = "17 Ελληνικές Φωνές Εκτός Σύνδεσης + Android TTS",
                    bodyEn = "Start speaking immediately with offline Android Greek TTS, or download optional offline neural packs (10 Supertonic 3 voices and 7 natural Pocket TTS Greek voices on 6 GB+ devices) with speed & pitch sliders.",
                    bodyEl = "Μιλήστε άμεσα με την ενσωματωμένη ελληνική φωνή Android ή κατεβάστε προαιρετικά πακέτα εκτός σύνδεσης (10 φωνές Supertonic 3 και 7 φυσικές ελληνικές φωνές Pocket TTS σε συσκευές 6 GB+) με ρυθμιστικά ταχύτητας και τόνου."
                ),
                DocTopic(
                    headingEn = "Per-Tile Custom Voice Recordings",
                    headingEl = "Προσωπική Ηχογράφηση ανά Πλακίδιο",
                    bodyEn = "Open Edit Mode, tap any tile, and record a parent's or familiar voice clip. Recorded clips take priority over TTS, play seamlessly in order inside mixed sentences, and round-trip inside .obz backups.",
                    bodyEl = "Ανοίξτε τη Λειτουργία Επεξεργασίας, πατήστε ένα πλακίδιο και ηχογραφήστε φωνή γονέα ή οικείου προσώπου. Οι ηχογραφήσεις έχουν προτεραιότητα, παίζουν διαδοχικά μέσα σε μικτές προτάσεις και περιλαμβάνονται στα αντίγραφα .obz."
                ),
                DocTopic(
                    headingEn = "Message Strip Tools: Chime, 180° Flip & Say Again",
                    headingEl = "Εργαλεία Μπάρας: Κουδουνάκι, Περιστροφή 180° & Πες το Ξανά",
                    bodyEn = "Watch synchronized word highlighting while speaking. Tap the Bell button to sound a warm room-attention chime, tap 180° Flip for face-to-face reading, and open History & Favorites for 1-tap replay or plain-text sharing (Sentence History is off by default on new installs and can be enabled anytime in Backup, Sync & Privacy; Starred Favorites stay available).",
                    bodyEl = "Παρακολουθήστε τη συγχρονισμένη επισήμανση λέξεων κατά την ομιλία. Χρησιμοποιήστε το κουδουνάκι προσοχής, την περιστροφή 180° για πρόσωπο με πρόσωπο ανάγνωση και το Ιστορικό & Αγαπημένα για άμεση επανάληψη ή κοινοποίηση κειμένου (το Ιστορικό Φράσεων είναι ανενεργό από προεπιλογή σε νέες εγκαταστάσεις και ενεργοποιείται από τα Αντίγραφα, Συγχρονισμός & Απόρρητο, ενώ τα Αγαπημένα μένουν πάντα διαθέσιμα)."
                )
            )
        ),
        DocSection(
            id = "editing_symbols",
            titleEn = "Editing Boards, Symbols & Photos",
            titleEl = "Επεξεργασία Πινάκων, Συμβόλων & Φωτογραφιών",
            chipEn = "Editing & Symbols",
            chipEl = "Επεξεργασία",
            topics = listOf(
                DocTopic(
                    headingEn = "Locked Caregiver Edit Mode & Fitzgerald Presets",
                    headingEl = "Λειτουργία Επεξεργασίας & Πρότυπα Fitzgerald Key",
                    bodyEn = "Tap Edit Board in the Caregiver Settings top bar to rename tiles, set custom spoken text overrides, create softly tinted folders (marked with an inline › chevron) or App Launcher tiles, hide/reveal slots, and customize colors. In Boards & Display, choose your preferred Fitzgerald Word Color Coding style (Accent Band, Full Tint, or Off).",
                    bodyEl = "Πατήστε «Επεξεργασία Πίνακα» στην επάνω μπάρα των Ρυθμίσεων Φροντιστή για να αλλάξετε ετικέτες, κείμενο εκφώνησης, απαλά χρωματισμένους φακέλους (με το διακριτικό βέλος ›), πλακίδια ανοίγματος εφαρμογών, απόκρυψη θέσεων και χρώματα. Στην ενότητα Πίνακες & Εμφάνιση επιλέξτε στυλ χρωματικής κωδικοποίησης Fitzgerald (Χρωματιστή γραμμή, Πλήρες χρώμα ή Χωρίς χρώμα)."
                ),
                DocTopic(
                    headingEn = "5 Offline Symbol Libraries & 1-Tap Bulk Swap",
                    headingEl = "5 Βιβλιοθήκες Συμβόλων & Μαζική Αλλαγή με 1 Πάτημα",
                    bodyEn = "Download ARASAAC Greek, Mulberry, or PiCom AI (Realistic, Cartoon, Cute) in the Symbols tab. Use 'Apply to Board' to restyle your whole vocabulary at once while protecting custom photos and saving an instant Undo snapshot.",
                    bodyEl = "Κατεβάστε ARASAAC Ελληνικά, Mulberry ή PiCom AI (Ρεαλιστικές, Καρτούν, Χαριτωμένες) στην καρτέλα Σύμβολα. Η «Εφαρμογή στον πίνακα» ανανεώνει όλο το λεξιλόγιο με προστασία προσωπικών φωτογραφιών και άμεση Αναίρεση."
                ),
                DocTopic(
                    headingEn = "Camera Capture, Share-to-HermesTalk & Labels",
                    headingEl = "Κάμερα, Κοινοποίηση Φωτογραφιών & Ετικέτες",
                    bodyEn = "Snap real-life photos directly inside the Tile Editor or share any picture from Gallery/Chrome into HermesTalk's 1:1 square cropper (auto-sized <=1024px). Switch labels Above or Below in Board & Display.",
                    bodyEl = "Τραβήξτε πραγματικές φωτογραφίες μέσα από την επεξεργασία πλακιδίου ή κοινοποιήστε εικόνες από τη Συλλογή/Chrome στον κόφτη 1:1 (αυτόματη προσαρμογή <=1024px). Ρυθμίστε τις ετικέτες Επάνω ή Κάτω από Πίνακας & Εμφάνιση."
                )
            )
        ),
        DocSection(
            id = "greek_keyboard",
            titleEn = "Greek Keyboard & Learning Mode",
            titleEl = "Ελληνικό Πληκτρολόγιο & Λειτουργία Εκμάθησης",
            chipEn = "Keyboard",
            chipEl = "Πληκτρολόγιο",
            topics = listOf(
                DocTopic(
                    headingEn = "QWERTY / ABC, Uppercase Keycaps & Offline Predictions",
                    headingEl = "QWERTY / ΑΒΓ, Κεφαλαία Πλήκτρα & Προτάσεις Εκτός Σύνδεσης",
                    bodyEn = "Switch between Symbols and the offline Greek Keyboard in one tap. Type in QWERTY or ABC with large uppercase keycaps, live 20,000-word Greek autocomplete, typo correction, automatic tonos restoration on Space, and emergency Quick Phrases.",
                    bodyEl = "Εναλλάξτε Σύμβολα και Ελληνικό Πληκτρολόγιο με ένα πάτημα. Διαθέτει QWERTY και ΑΒΓ, μεγάλα κεφαλαία πλήκτρα, προτάσεις 20.000 ελληνικών λέξεων εκτός σύνδεσης, διόρθωση λαθών, αυτόματο τονισμό στο Διάστημα και Γρήγορες Φράσεις."
                ),
                DocTopic(
                    headingEn = "Learning Mode & Giant Letter Spotlight",
                    headingEl = "Λειτουργία Εκμάθησης & Μεγάλη Κάρτα Γράμματος",
                    bodyEn = "Switch the keyboard pill to Learning to hide predictions and display the Giant Letter Spotlight card (e.g., Α α + 'άλφα'). Every tap speaks the Greek letter name; tap the spotlight card anytime to hear it again.",
                    bodyEl = "Αλλάξτε το πληκτρολόγιο σε Εκμάθηση για απόκρυψη προτάσεων και εμφάνιση της μεγάλης κάρτας Γράμματος (π.χ. Α α + «άλφα»). Κάθε πλήκτρο εκφωνεί το όνομα του γράμματος και η κάρτα το επαναλαμβάνει με άγγιγμα."
                )
            )
        ),
        DocSection(
            id = "safety_classroom",
            titleEn = "Safety, Display, Backups & Printing",
            titleEl = "Ασφάλεια, Εμφάνιση, Αντίγραφα & Εκτύπωση",
            chipEn = "Safety & Print",
            chipEl = "Ασφάλεια & Εκτύπωση",
            topics = listOf(
                DocTopic(
                    headingEn = "Themes, Full Screen & Child-Safe Lock",
                    headingEl = "Θέματα, Πλήρης Οθόνη & Κλείδωμα Φροντιστή",
                    bodyEn = "Choose Auto, Crisp White, Soft Off-White, Dark, or True Black (OLED) themes (with crisp symbol silhouette halos in Dark/OLED) and Full Screen status-bar hiding. Caregiver Settings stay behind a 2-second hold lock, and Android Screen Pinning or Dedicated Home Mode keep learners safely inside HermesTalk.",
                    bodyEl = "Επιλέξτε Αυτόματο, Καθαρό Λευκό, Απαλό Υπόλευκο, Σκοτεινό ή Απόλυτο Μαύρο (OLED) θέμα (με καθαρό φωτοστέφανο περιγράμματος συμβόλων σε Σκοτεινό/OLED) και Πλήρη Οθόνη. Οι ρυθμίσεις προστατεύονται από κράτημα 2 δευτερολέπτων, ενώ το Καρφίτσωμα Οθόνης και η Λειτουργία Αρχικής Οθόνης αποτρέπουν τυχαίες εξόδους."
                ),
                DocTopic(
                    headingEn = "Offline .obz Backups, Google Drive Sync, Rollback & Printable PDFs",
                    headingEl = "Αντίγραφα .obz, Συγχρονισμός Drive, Επαναφορά & Εκτυπώσιμα PDF",
                    bodyEn = "Export complete .obz backups (including custom photos and voice recordings) to share across devices or edit on a computer at editor.hermes-talk.gr. In Backup, Sync & Privacy, caregivers can also optionally link boards to their own Google Drive (narrow drive.file scope) for Push/Pull, quiet Wi-Fi update badges, and Drive Version History restore, or roll back instantly using automatic Local Safety Copies (up to 5 on-device .obz snapshots). Generate offline Printable PDFs as an A4 Landscape Full Board or A4 Portrait 24-Card laminated cut-out sheets.",
                    bodyEl = "Εξαγάγετε πλήρη αντίγραφα .obz (μαζί με φωτογραφίες και ηχογραφήσεις) για μεταφορά σε άλλη συσκευή ή επεξεργασία από υπολογιστή στο editor.hermes-talk.gr. Στα Αντίγραφα, Συγχρονισμός & Απόρρητο, ο φροντιστής μπορεί προαιρετικά να συνδέσει πίνακες με το δικό του Google Drive (περιορισμένη άδεια drive.file) για αποστολή/λήψη, διακριτικές ενδείξεις ενημερώσεων σε Wi-Fi και επαναφορά από το Ιστορικό Εκδόσεων Drive, ή να επαναφέρει άμεσα από τα αυτόματα Τοπικά Αντίγραφα Ασφαλείας (έως 5 στιγμιότυπα .obz στη συσκευή). Δημιουργήστε εκτυπώσιμα PDF εκτός σύνδεσης ως πλήρη πίνακα A4 ή φύλλα 24 καρτών κοπής για πλαστικοποίηση."
                ),
                DocTopic(
                    headingEn = "Privacy & Independent Security Audit (Quokka)",
                    headingEl = "Ιδιωτικότητα & Ανεξάρτητος Έλεγχος Ασφάλειας (Quokka)",
                    bodyEn = "HermesTalk collects zero personal data, analytics, crash telemetry, or location, and keeps spoken-phrase Sentence History off by default on new installs (stored locally and encrypted on-device if enabled in Backup, Sync & Privacy). An independent mobile application security audit by Quokka (quokka.io) verified static, dynamic, and supply-chain (SBOM) safety with zero data leakage.",
                    bodyEl = "Το HermesTalk δεν συλλέγει προσωπικά δεδομένα, αναλυτικά στοιχεία ή τοποθεσία, ενώ το Ιστορικό Φράσεων είναι ανενεργό από προεπιλογή σε νέες εγκαταστάσεις (και αποθηκεύεται κρυπτογραφημένα μόνο στη συσκευή αν ενεργοποιηθεί στα Αντίγραφα, Συγχρονισμός & Απόρρητο). Ανεξάρτητος έλεγχος ασφάλειας εφαρμογής από την Quokka (quokka.io) επιβεβαίωσε μέσω στατικής, δυναμικής ανάλυσης και ελέγχου εξαρτήσεων (SBOM) την πλήρη προστασία δεδομένων."
                )
            )
        ),
        DocSection(
            id = "partner_coaching",
            titleEn = "Partner Coaching (Aided Language Stimulation)",
            titleEl = "Καθοδήγηση Συνομιλητή (Υποβοηθούμενη Γλώσσα)",
            chipEn = "Partner Coaching",
            chipEl = "Καθοδήγηση",
            topics = listOf(
                DocTopic(
                    headingEn = "Model Without Demanding",
                    headingEl = "Μοντελοποιήστε Χωρίς να Απαιτείτε",
                    bodyEn = "Tap 1–2 key symbols on HermesTalk while you speak naturally ('θέλω νερό', 'άλλο μουσική'). Turn on Modeling Halo in Board & Display so a gentle pulse highlights each tile you touch without testing or hand-over-hand forcing.",
                    bodyEl = "Πατήστε 1–2 βασικά σύμβολα στο HermesTalk καθώς μιλάτε φυσικά («θέλω νερό», «κι άλλο μουσική»). Ενεργοποιήστε το Φωτοστέφανο Μοντελοποίησης ώστε μια απαλή λάμψη να βοηθά το παιδί να παρακολουθεί τα πατήματά σας χωρίς πίεση."
                ),
                DocTopic(
                    headingEn = "Pause & Wait 5–10 Seconds",
                    headingEl = "Δώστε Χρόνο Αναμονής 5–10 Δευτερόλεπτα",
                    bodyEn = "After asking a question or modeling a phrase, look expectantly and count silently to 10. Motor planning and symbol scanning take extra seconds—quiet waiting invites independent communication.",
                    bodyEl = "Αφού κάνετε μια ερώτηση ή δείξετε μια φράση, περιμένετε ήρεμα μετρώντας σιωπηλά έως το 10. Ο κινητικός σχεδιασμός χρειάζεται λίγα επιπλέον δευτερόλεπτα — η σιωπηλή αναμονή ενθαρρύνει την αυθόρμητη επικοινωνία."
                ),
                DocTopic(
                    headingEn = "Use Explore Mode & Honor Every Communication Mode",
                    headingEl = "Χρησιμοποιήστε τη Λειτουργία Εξερεύνησης & Σεβαστείτε Κάθε Τρόπο",
                    bodyEn = "Enable Explore Mode briefly to model hidden future words in their permanent slots without changing levels. Always honor gestures, vocalizations, eye gaze, and symbols equally, and keep core word locations fixed.",
                    bodyEl = "Ενεργοποιήστε προσωρινά τη Λειτουργία Εξερεύνησης για να δείξετε κρυμμένες μελλοντικές λέξεις στις μόνιμες θέσεις τους. Αποδεχτείτε ισότιμα χειρονομίες, φωνήματα, βλέμμα και σύμβολα, κρατώντας σταθερές τις βασικές θέσεις."
                )
            )
        )
    )
}
