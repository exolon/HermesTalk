# Changelog

All notable changes to HermesTalk will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.9.0] - 2026-12-23 (Build 43)

### Added
- **Opt-In Soft Click Feedback for Silent Tile Composition (`F89`, `FolderSoundEffects`, `SoftTapClickPolicy`, `UserProfile`, `TouchAccessTab`, `SettingsSearchCatalog`, `CommunicatorViewModel`, `res/raw/sfx_soft_tap_click.wav`):**
  - Added an opt-in **Soft Click on Silent Tap** / **Απαλό κλικ στο αθόρυβο πάτημα** toggle (default **OFF** for sensory safety, Tier 2) directly beneath **Speak on Tap** in Caregiver Settings and indexed in bilingual Settings Search.
  - Plays a gentle 12 ms `USAGE_MEDIA`-routed soft tick via `SoundPool` (zero Audio Focus, zero delay to Message Strip updates or Hold-Delay/Dwell `F65`, works even when tablet ringer is muted/vibrate) strictly when **Speak on Tap is OFF** and the toggle is **ON**, persisting across restarts and `.obz` backups.
- **Opt-In Greek Article & Determiner Modifiers (`F87`, `GreekPhraseInflector`, `GreekAgreementHelpers`, `GreekDitransitiveFrame`, `GreekWordFormsProvider`, `WordFormsPopover`):**
  - Explicit caregiver-added determiner/article tiles (`ένα`/`έναν`, `το`/`η`/`ο`/`τα`) now agree automatically with the following noun's gender, number, and case (`θέλω ένα μήλο`, `θέλω μία μπάλα`, `θέλω έναν καφέ`, `θέλω το μήλο`, `θέλω τη γάτα`, `θέλω την μπάλα`, `θέλω τον σκύλο`, `η μαμά παίζει`, `θέλω τα μήλα`, `τα παιδιά παίζουν`) while keeping bare singular requests article-free (`θέλω μήλο`), guarding against double articles (`θέλω + το + μαμά` → `θέλω τη μαμά`), and preserving Smart Grammar OFF literal output and all `G01–G47` invariants.
  - Expanded the opt-in Long-Press Word Forms popover (`G45`, still `F65` Hold-Delay guarded) for Greek nouns with compact article choices (`ένα/μία/έναν <noun>`, `το/τη(ν)/τον <noun>`, `τα/τις/τους <noun>`, capped at 6 deduplicated chips for `<600dp` phones).
- **Smart Greek Grammar Helper Pointer (`F90`, `VoicesSpeechTab`, `SettingsSearchResultsList`, `CommunicatorViewModel`):**
  - Added a concise full-width bilingual helper directly under the **Smart Greek Grammar** toggle explaining how turning **Speak on Tap** off avoids raw-then-inflected doubles during multi-word composition and clarifying that Smart Greek Grammar applies only to grid tiles (free-typed keyboard tokens now pass through locked/unmodified).

### Changed
- **Bilingual Pocket TTS Inter-Chunk Cadence (`T112`, `PcmSilenceTrimmer`, `SherpaNeuralSpeechEngine`):**
  - Benchmarked Control (`.`), Variant A (`,`), Variant B (no punctuation), and Variant C (tighter splice margins) on host `sherpa-onnx 2.0.3` across English (`eponine`, `fantine`) and Greek (`athina`) Pocket models. Dropping `.` or substituting `,` triggered 4–5/12 English 40 s runaway EOS hallucinations, so terminal `.` is retained per the zero-regression gate; applied Variant C tight bilingual splice margins (`prepareBilingualPocketSegment`: 15 ms lead/tail, 8 ms edge fade, 8 ms comfort dither, 15 ms handoff pause), cutting nominal inter-chunk dead air from 145 ms to 61 ms with zero runaways.

## [1.8.3] - 2026-12-22 (Build 42)

*(Carries forward all `v1.8.0` / Build 39 Smart Greek Grammar, tile-anchored Word Forms, and `USAGE_MEDIA` audio features, `v1.8.1` / Build 40 English typing stability and `T117` Greek symbol matching fixes, and `v1.8.2` / Build 41 curated Pocket English voices, Routine discoverability, and Auto-Relock clarity for Play Console rollout.)*

### Fixed
- **Real CC0/PD Expressive Sound Effects, Feminine Greek Current Time & Pocket Greek Cutoff (`T103`, `F11`, `ExpressiveSoundSynthesizer`, `SpeechCoordinator`, `TileActionModels`, `CreditsLicensesTab`, `res/raw/sfx_*.wav`):**
  - Replaced procedural synthesizer clips for **Laugh**, **Cheer / Applause**, and **Sigh / Oops** with trimmed, loudness-matched (~1.1–1.8 s, 24 kHz mono PCM-16) verified **CC0 1.0 / Public Domain** audio recordings (`sfx_laugh.wav` by `lmbubec` / Freesound #119450 CC0 1.0, `sfx_cheer.wav` by `Sandermotions` / Freesound #277021 CC0 1.0, `sfx_sigh_oops.wav` by `ezwa` / PDSounds #640 Public Domain), decoded directly via pure-JVM `WavPcm16Parser` onto `USAGE_MEDIA` `AudioTrack` while preserving **Drumroll** and **Attention Chime** untouched, and added bilingual attributions in **Credits & Licenses**.
  - Updated Greek `SystemMacroFormatter.formatCurrentTimeSpeech` to spell out feminine Greek hour words (`μία`, `δύο`, `τρεις`, `τέσσερις`, ..., `δώδεκα`) and natural spoken neuter minutes (`:00` → `ακριβώς`, `:15` → `και τέταρτο`, `:30` → `και μισή`, `:01`–`:59` → `και ένα`..`και πενηνταεννέα`, e.g., `"Η ώρα είναι τρεις και σαρανταπέντε"`).
  - Diagnosed and resolved the Pocket TTS Greek `"Η ώρα είναι τρει-"` mid-phrase cutoff via host `sherpa-onnx` synthesis: raw ASCII digits in `"Η ώρα είναι 3 και 34."` triggered premature EOS at 1.12 s right after `"3"`; spelled-out Greek time words synthesize completely (~2.0–2.5 s) with zero truncation across Pocket Greek, Supertonic 3, and Android System TTS.
- **One-Pass Add Tile Special Actions & Symmetrical Edit Mode `Swap / Shift` Pill (`T103`, `T109`, `F81`, `AddTileDialog`, `BoardsetEditorEngine`, `TileEditorHandler`, `CommunicatorViewModel`, `MainActivityScreenBindings`, `CommunicatorScreen`):**
  - Embedded the collapsed **More Options** accordion (with bilingual subtitle mentioning sound effects & macros, `Special Tile Action` for Sound Effect / System Macro / Open App + live previews, `How it sounds`, Fitzgerald colors, and Countdown Timer) directly inside `AddTileDialog` and threaded `tileActionType`, `actionPayload`, and `countdownSeconds` into `BoardsetEditorEngine.addTileAtSlot`.
  - Fixed `EditModeBannerBar` `Swap / Shift` segmented pill alignment and height (`40.dp` matching `Undo` and `Done`, symmetrical `3.dp` inset inside a `1.25.dp`-bordered capsule, `FlowRow(itemVerticalAlignment = Alignment.CenterVertically)`, and clickable `Box` segments avoiding hidden Material 3 interactive padding offsets).
- **Tile Editor Unsaved-Edit Discard Guard on System Back & Scrim Tap (`T110`, `TileEditSheet`, `TileEditFormState`):**
  - Fixed stale `hasUnsavedChanges` capture inside `rememberModalBottomSheetState.confirmValueChange` via `rememberUpdatedState`, set `ModalBottomSheetProperties(shouldDismissOnBackPress = false)`, and moved `BackHandler` inside `ModalBottomSheet`'s dialog window so Android system Back gestures, swipe-down, outside scrim taps, and Cancel all trigger `"Discard unsaved changes?"` when dirty and dismiss immediately when clean.
- **Starter Boardset `spokenText` Audit & `T98` Helper Copy (`strings.xml`, `Build42SfxTimeEditorAuditTest`):**
  - Audited all 5 bundled starter boardsets (`GreekStarterCatalog.ALL`) and `assets/dev_boardset/boards/*.obf` for stray `spokenText`/`vocalization` overrides (confirmed zero stray multi-word overrides or `"θέλω αν πάω σπίτι"` exist in repo; added regression test).
  - Updated `lock_auto_relock_screen_on_note` in English to `"Applies while the screen stays awake on the communicator board."`.

## [1.8.2] - 2026-12-21 (Build 41)

*(Carries forward all `v1.8.0` / Build 39 Smart Greek Grammar, tile-anchored Word Forms, and `USAGE_MEDIA` audio features plus `v1.8.1` / Build 40 English typing stability and `T117` Greek symbol matching fixes for Play Console rollout.)*

### Fixed
- **Pocket TTS English Acoustic Voice Audit, Gender Mapping & Startup Pop/Distortion (`T95`, `T112`, `SpeechEngine`, `OnboardingPolicy`, `PcmSilenceTrimmer`, `SherpaJniModelHolder`, `SherpaNeuralSpeechEngine`, `AudioTrackPcmPlayer`, `UtteranceAudioCache`, `VoicesSpeechTab`):**
  - Acoustically audited all 8 Kyutai reference WAVs and `sherpa-onnx 2.0.3` syntheses on host: confirmed `alba` (`alba-mackenna/casual.wav`) is a **male-register voice** (131.7 Hz ref / 94.5–114.3 Hz synth) with severe sample-0 onset clipping (`pk40 = 0.604`), `azelma` hits 40 s runaway EOS on short `"Yes."` + `pk40 = 0.716` startup spike, and `cosette` / `jean` are `CC BY-NC 4.0` (with `jean` near-silent on `"YouTube."`).
  - Re-labeled `alba` accurately as Male, switched the default Female English voice to verified clean `eponine` (`vctk/p262`, CC BY 4.0, 5/5 zero runaways, `pk40 = 0.008–0.066`), and curated `PocketEnglishVoicePresets.pickerPresets` to 4 verified CC BY 4.0 voices (`eponine`, `fantine`, `javert`, `marius` — 2F / 2M) with automatic upgrade migration from legacy `"alba"` via `sanitizeVoiceId`.
  - Added `PcmSilenceTrimmer.sanitizePocketFloatSamples` (NaN/Inf sanitization, DC offset removal, and runaway-EOS duration capping) and `PcmSilenceTrimmer.applyEdgeFade` (8 ms fade-in/out applied before comfort dither and on bilingual `prepareAudioForRun` segments with 20 ms handoff dither), bypassed `AudioTrack.playbackParams` when rate/pitch are nominal `1.0x`, and bumped the Pocket utterance cache namespace to `pocket_v5:`.
- **Routine Quick-Switcher Discoverability & Phone (`<600dp`) Layout Cropping (`T101`, `F32`, `BoardDisplayTab`, `BoardsManagerScreen`, `BoardQuickSwitcherDialog`, `RoutineSwitcherDialog`, `SettingsSearchCatalog`, `CaregiverExperienceTier`, `SettingsSearchResultsList`, `CaregiverSettingsScreen`, `CommunicatorScreen`):**
  - Exposed a clearly labeled **"Save Current Board as Routine"** / **"Αποθήκευση Τρέχοντος Πίνακα ως Ρουτίνα"** action in Caregiver Settings (`Boards & Display`), inside `BoardsManagerScreen`'s `Routines & Places` section (alongside Saved Custom Routines list with Switch/Delete), and inside the unlocked `BoardQuickSwitcherDialog`.
  - Indexed `SettingCardId.SAVE_CUSTOM_ROUTINE` (accessible from Tier 1) and expanded `ROUTINE_SWITCHER` in bilingual `F68` Settings Search (`routine`, `save routine`, `custom routine`, `ρουτίνα`, `ρουτινα`, `αποθήκευση ρουτίνας`, `πρόγραμμα`).
  - Replaced rigid horizontal rows with responsive `FlowRow` layouts across `BoardsManagerScreen`, `BoardQuickSwitcherDialog`, and `RoutineSwitcherDialog` so narrow `<600dp` phone screens never crop Greek or English buttons/badges off-screen while preserving picker-free `pre_routine_switch.obz` automatic backups and zero location permissions.
- **Auto-Relock Screen-On Clarity Note (`T98`, `BoardDisplayTab`, `strings.xml`, `values-el/strings.xml`):** Added a concise bilingual helper line under **Auto-Relock Timer** (`Applies while the screen stays on on the communicator board.` / `Ισχύει όσο η οθόνη μένει ανοιχτή στον πίνακα επικοινωνίας.`) without altering the working timer logic.

## [1.8.1] - 2026-12-21 (Build 40)

*(Carries forward all `v1.8.0` / Build 39 Smart Greek Grammar, tile-anchored Word Forms, and `USAGE_MEDIA` audio features for Play Console rollout.)*

### Fixed
- **Pocket TTS English Short-Text Distortion, Voice Genders & Typing Mode Latency (`T95`, `T96`, `G42`, `PocketTextNormalizer`, `SherpaNeuralSpeechEngine`, `AudioTrackPcmPlayer`, `SpeechEngine`, `OnboardingPolicy`, `SettingsPreferencesHandler`, `UtteranceAudioCache`, `KeyboardSessionHandler`):**
  - Added `PocketTextNormalizer` (matching upstream `sherpa-onnx` PR #4292) so every Pocket TTS chunk is trimmed, starts capitalized (preserving internal camelCase/acronyms like `YouTube` / `TV` / `AAC`), and ends with terminal punctuation (`.` if lacking `.`, `?`, `!`, `;`, `…`, `;`), eliminating short-word runaway distortion, and bumped the Pocket audio cache prefix to `pocket_v4:`.
  - Fixed canonical Kyutai Pocket English voice gender mapping (`alba`, `fantine`, `cosette`, `eponine`, `azelma` = Female; `marius`, `javert`, `jean` = Male), aligned default female English `alba` with default female Greek `athina` (and auto-aligned default gender pairing in Settings & Onboarding), and recorded per-voice dataset & SPDX license metadata (flagging `cosette` / `jean` as `CC BY-NC 4.0`).
  - Added monotonic playback-generation short-circuiting on the serialized JNI thread so interrupting/rapid typing immediately stops prior `AudioTrack` playback and skips superseded synthesis jobs, scaled `AudioTrackPcmPlayer` tail drain timeout by active speech rate, and added non-blocking `warmUpLanguageEngine` pre-loading on EL/EN keyboard switch to reduce first-word Typing Mode latency.
- **Greek Word-to-Image Symbol Pairing (`T117`, `GreekSymbolMatcherRules`, `BatchSymbolApplier`, `SymbolRepository`, `QuickAddHandler`, `CommunicatorUiState`):**
  - Tightened `GreekSymbolMatcherRules.matchTier` so exact accent-insensitive Greek primary lemmas (`TIER_EXACT_PRIMARY_EL`) strictly outrank English-only, keyword, whole-word, and prefix/MT matches, and added `isHighConfidenceAutoMatch` rejecting noisy multi-word `mt` and unrelated `omw` compound fallbacks in batch apply so unmatched tiles stay unchanged instead of receiving bad icons.
  - Added curated disambiguation rules for school and everyday Greek homonyms (`σχολείο`, `πίνακας`, `τάξη`, `διάλειμμα`, `αυλή`, `κεφάλι`, `εντάξει`, `διαβάζω`, `κάνω`) applied in both `BatchSymbolApplier` and `SymbolRepository.search` (with `MIN_RANKING_FETCH_LIMIT` raised to `96`).
  - Fixed `QuickAddHandler` stale prefix auto-selection so typing a word progressively (e.g. `σ` → `σχολείο`) refreshes the auto-picked high-confidence symbol instead of locking onto the first 1-letter prefix hit, while still preserving explicit user symbol taps.
- **Repository Hygiene (`.gitignore`):** Ignored local screen recordings (`*.mp4`) and generated QA `.obz` bundles (`tools/qa/*.obz`) while keeping `tools/qa/build_q06_test_board.py` tracked.

## [1.8.0] - 2026-12-21 (Build 39)

### Added
- **Offline Greek Morphology SQLite Lexicon & Build Pipeline (`Q06`, `tools/build_greek_lexicon.py`, `tools/greek_aac_overrides.json`, `android/app/src/main/assets/greek_morphology.db`, `SqliteGreekLexicon`, `GreekFallbackRules`):** Built a reproducible compile-time pipeline compiling 18,000 everyday Modern Greek lemmas (11,935 nouns, 1,837 verbs, 4,194 adjectives, 11 pronouns, 23 numerals, plus 14,461 lookup aliases; ~4.02 MB raw / ~0.68 MB APK ZIP compressed) from Kaikki.org Modern Greek Wiktionary (`CC BY-SA 4.0`, with automatic UniMorph fallback) ranked via `hermitdave/FrequencyWords` Greek (`MIT`), force-including 100% of built-in starter board vocabulary plus kinship/animate flags and irregular AAC verb paradigms. Paired with conservative deterministic fallback rules for unlisted regular Modern Greek words while leaving unknown tokens, foreign words, and proper names untouched.
- **Silent Phrase-Level Greek Background Inflector (`D03`, `G47`, `GreekPhraseInflector`, `GreekDitransitiveFrame`, `GreekAgreementHelpers`, `CommunicatorViewModel`):** Automatically inflects spoken Greek Message Strip and 180° Partner Flip phrases without ever altering grid tile labels — keeping bare singular requests article-free (`θέλω μήλο`, `θέλω σκύλο`), adding natural articles and case to animate kinship/person roles (`η μαμά παίζει`, `θέλω τη μαμά`, `βλέπω τον μπαμπά`), inflecting ditransitive transfer frames (`δίνω`, `φέρνω`, `δείχνω`, `στέλνω`, `λέω`, `πετάω`, `αγοράζω`, `διαβάζω`) with definite accusative objects and contracted `σε` + accusative recipients (`δίνω την μπάλα στη μαμά`, `δίνω το νερό στον μπαμπά`, `φέρνω το μήλο στη γιαγιά`, `δίνω δύο μήλα στη μαμά`, `χθες έδωσα την μπάλα στη μαμά`), inserting syntactic `να` + subjunctive after control verbs (`θέλω να παίξω`, `θέλω να φάω`, `πάω να κοιμηθώ`) without inventing missing verbs (`θέλω σπίτι`), shifting verb person/number/tense from pronouns and temporal context words (`εμείς πάμε`, `χθες έπαιξα`, `αύριο θα πάω`, `χθες η μαμά ήρθε`), agreeing numbers/quantifiers with plurals and genders (`δύο αυτοκίνητα`, `τρία μήλα`, `μία μπάλα`, `ένας σκύλος`), preserving English/Latin tokens (`θέλω YouTube τώρα`), custom `F01` voice clips, and locked forms, and maintaining exact `tokenToSourceTileIndex` word-highlight mapping (`T04`, `T92`).
- **Smart Greek Grammar & Opt-In Long-Press Word Forms (`D03`, `G45`, `VoicesSpeechTab`, `WordFormsPopover`, `WordFormsPopoverPositioner`, `GreekWordFormsProvider`, `SettingsSearchCatalog`, `CaregiverTierPolicy`):** Added **Smart Greek Grammar** (Tier 2, default ON, with literal word-for-word OFF mode for SLPs) and **Long-Press Word Forms** (Tier 3, default OFF) under Voices & Speech with cross-tab bilingual Settings Search keywords and a hard `F65` safety guard automatically suppressing long-press word forms (with an inline pause notice) whenever Hold-Delay (`TOUCH_AND_HOLD`) touch activation is active.
- **Linguistic Data Attribution (`F74`, `CreditsLicensesTab`, `README.md`):** Added mandatory CC BY-SA 4.0 attribution for Wiktionary contributors / Kaikki.org and MIT attribution for `hermitdave/FrequencyWords` to in-app Credits & Licenses and repository license notes.

### Fixed
- **Block Greek Invariables from Suffix Guessing & Long-Press Popover (`Q06`, `GreekInvariables`, `GreekFallbackRules`, `GreekWordFormsProvider`, `GreekPhraseInflector`):** Added an explicit invariables guard covering Greek adverbs, temporal cues (`τώρα`, `χθες`, `αύριο`, `μετά`, `πριν`, `σήμερα`, `εδώ`, `εκεί`, `πολύ`, `λίγο`, `πάλι`, `μαζί`, `έξω`, `μέσα`, `πάνω`, `κάτω`), particles, conjunctions, prepositions, interjections (`ναι`, `όχι`, `γεια`, `ευχαριστώ`, `παρακαλώ`, `συγγνώμη`), and multi-word/non-Greek tokens, and restricted the Long-Press Word Forms popover strictly to inflectable nouns/verbs resolved in the bundled SQLite lexicon (suppressing fallback guesses and invariables cleanly).
- **Tile-Anchored Long-Press Word Forms Popup (`G45`, `WordFormsPopover`, `WordFormsPopoverPositioner`, `AacTile`, `CommunicatorScreen`):** Replaced the screen-centered `Dialog` with a viewport-clamped Compose `Popup` anchored directly adjacent to the long-pressed tile's window bounds (preferring immediately above with an 8 dp gap, flipping below near the top/Message Strip, and shifting horizontally near left/right edges) while keeping the `F65` Hold-Delay suppression guard intact.
- **Android Screen Recorder Device Audio Capture (`AndroidAudioFocusHelper`, `AndroidSystemSpeechEngine`, `SherpaNeuralSpeechEngine`, `TileAudioClipPlayer`, `ExpressiveSoundSynthesizer`, `FolderSoundEffects`, `AndroidManifest.xml`):** Switched shared speech and clip playback attributes from `USAGE_ASSISTANCE_ACCESSIBILITY` / `USAGE_ASSISTANCE_SONIFICATION` to `AudioAttributes.USAGE_MEDIA` (`CONTENT_TYPE_SPEECH` for speech/clips, `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK` for focus requests) and explicitly declared `android:allowAudioPlaybackCapture="true"` so Android's built-in Screen Recorder captures HermesTalk audio instead of silence.

## [1.7.2] - 2026-12-19 (Build 37)

### Added
- **Three Caregiver Experience Tiers & Search-Through Discovery (`Q23`, `F84`, `U17`, `CaregiverExperienceTier`, `CaregiverTierPolicy`, `CaregiverTierSwitcherBar`, `CaregiverSettingsScreen`, `SettingsSearchResultsList`):** Replaced legacy presets with three explicit Caregiver Experience Tiers (`First-Time User` / `Πρώτη φορά`, `Some AAC Experience` / `Κάποια εμπειρία`, `Experienced / Professional` / `Έμπειρος / Επαγγελματίας`), completely decoupled from board grid size, controlled via a persistent top-of-Settings switcher on both tablet two-pane and phone single-pane layouts with zero side effects on active user features. Cross-tab bilingual Settings Search (`F68`) continues indexing every setting across all tiers and surfaces a 1-tap upgrade pill (`Available in Some Experience / Experienced — Switch`) that switches tiers non-destructively and navigates directly to the target setting.
- **Soft Off-White Low-Glare Surface (`D09` prep, `Color`, `Theme`, `BoardDisplayTab`, `SettingsSectionComponents`, `OnboardingStep3BoardAndTheme`):** Added a calm **Soft Off-White / Warm Cream** light surface (`#F7F4EC` canvas, `#EFECE3` elevated surface, dark charcoal text) alongside Crisp White, Dark, and True Black OLED, mirrored 1:1 between Caregiver Settings and the Setup Wizard.
- **Athena's Paging Controls, Scroll Sensitivity & Upgraded Snap-Paging Indicator (`D02`, `PagingGesturePolicy`, `FringePageIndicatorRail`, `FringeGridPane`, `BoardDisplayTab`, `UserProfile`):** Upgraded fringe-grid paging to 3 persisted modes (**Snap-Paging**, **Continuous Vertical Scroll**, and **Off / Lock to Page 1**, which disables swiping on the live board without deleting Page 2+ tiles while keeping all pages editable in Edit Mode), added a 3-step **Swipe & Scroll Sensitivity** control (**Low / Deliberate**, **Standard**, **High / Light**) wired into both Snap-Paging thresholds and Continuous Scroll touch slop/resistance, and upgraded multi-page Snap-Paging with a high-contrast `1 / N` counter pill, distinct active/inactive dots, and a calm Reduced-Motion-aware page-change pulse.

### Changed
- **Refreshed 4-Step First-Run Setup Wizard (`F38`, `U01`, `U08`, `OnboardingPolicy`, `OnboardingWizardDialog`, `OnboardingStep1LanguageTier`, `OnboardingStep2VoiceCheck`, `OnboardingStep3BoardAndTheme`):** Updated onboarding into 4 fast, skippable steps mirrored 1:1 in Settings (1. Language, Caregiver Experience Tier, and Child vs. Independent Adult lock mode; 2. Live voice check + conditional offline TTS installer + non-blocking background neural voice download with Female/Male choice, exact pack size, and `F82` soft RAM warning; 3. Visual starter grid picker `3×3`/`4×5`/`5×6` + `.obz` restore + Screen Feel chips; 4. Optional 3-tile personalization), while preserving automatic onboarding skip on upgrades (`T53`).

### Fixed
- **180° Partner Flip Control Orientation & Placement (`T115`, `F24`, `F54`, `FlippedBannerOverlay`, `CommunicatorScreen`):** Fixed the 180° partner banner so ONLY the large partner-facing message card (including live spoken-word highlight) rotates 180°, keeping **Stop**, **Speak**, and **Rotate Back** upright (`0°`) anchored along the user's bottom edge with `navigationBarsPadding` and `displayCutoutPadding` across both Typing Mode and the main Message Strip while keeping the keyboard and typed + symbol buffer intact on return.

## [1.7.1] - 2026-12-18 (Build 36)

### Added
- **Phone-Optimized Board Layout & Compact Ergonomics (`F85`, `CommunicatorLayoutPolicy`, `PhoneCommunicatorTopBar`, `CommunicatorScreen`, `MessageStrip`, `PinnedCorePane`, `AacTile`):** Introduced a dedicated responsive layout policy keyed off `smallestScreenWidthDp < 600` while preserving tablet (`>=600dp`) layouts and Keyguard Fixed Geometry (`F20`) untouched. In **Phone Portrait**, the 6 Pinned Core tiles anchor to a fixed bottom thumb-zone 1×6 dock (`>=340dp` width; 2×3 fallback below `340dp`), freeing 100% width and maximum vertical height for the fringe grid alongside a compact `60dp` Message Strip, `48dp`-target utility strip, tightened `6dp` outer / `4dp` cell gaps (when Keyguard mode is OFF), and compact Greek tile auto-sizing without mid-word breaks. In **Phone Landscape**, a single-row `54dp` top chrome pairs with a slim `0.26f` left Pinned Core rail respecting display cutouts.
- **Typing Mode 180° Partner Flip (`F24` + `F54`, `GreekKeyboardPane`, `FlippedBannerOverlay`, `CommunicatorViewModel`, `CommunicatorLayoutPolicy`):** Added a direct **180° Flip** action inside Stage 2 Typing Mode (kept out of Stage 1 Learning Mode per `F63`) and enabled the Message Strip Flip action whenever either finalized chips OR the live in-progress typed word is non-empty. The fullscreen 180°-rotated partner banner speaks the full combined phrase non-destructively and restores Typing Mode with the keyboard open and the exact typed + symbol buffer intact on **Rotate Back** or system Back.

### Fixed
- **Phone Dialog & Sheet Bottom Inset Clearance (`U16`, `FindWordDialog`, `QuickAddWordSheet`, `GreekKeyboardPane`):** Applied host-Activity fallback bottom navigation/IME scroll clearance on phone portrait and landscape dialogs and tightened phone landscape keyboard bar heights so 4 keyboard rows never clip on compact viewports.

## [1.7.0] - 2026-12-16 (Build 35)

### Added
- **Streamlined 3-Field Tile Editor with Progressive Disclosure & Unsaved-Edit Guard (`U03`, `U04`, `U10`, `U15`, `TileEditSheet`, `TileEditFormState`, `TileEditMoreOptionsAccordion`, `TileEditorHandler`):** Reduced the top of the Tile Editor to 3 primary fields — **Word / Label** (with debounced live accent-insensitive Greek/English inline symbol suggestions), **Picture** (square preview + 3 prominent 1-tap actions: Symbols, Camera, Gallery preserving 1:1 square crop & 1024px downscaling), and optional **Voice Recording** — tucked advanced tile options (How It Sounds override, Fitzgerald color, Stay in Folder, Special Tile Actions, Countdown Timer) into a collapsible **More Options** accordion with active customization badge, kept distinct Hide vs. Delete controls, and added a Back / scrim-dismiss unsaved-changes confirmation dialog.
- **Streamlined 3-Step First-Run Setup Wizard & 30-Second Personalization (`U01`, `U08`, `U17`, `OnboardingWizardDialog`, `OnboardingPersonalizeStep`, `OnboardingPersonalizer`, `OnboardingPolicy`, `LockSecurityTab`):** Compressed onboarding to 3 plain-language steps (1. Language & Live Voice with conditional 1-tap `ACTION_INSTALL_TTS_DATA` offline voice installer, 2. Board Size visual cards + Restore `.obz` backup link, 3. Optional 3-tile personalization for Child's Name, Favorite Food/Drink, and Favorite Toy/Activity with live symbol auto-match or 1-tap photo cropper and prominent "Skip & Start Talking" CTA), and tucked Dedicated AAC Home / Launcher Mode into an `AdvancedSectionAccordion` controlled by Caregiver Preset Tier.
- **Pipelined Bilingual Message Strip Speech (`T92`, `BilingualSpeechPipeline`, `LookaheadSpeechRunner`, `MixedRunPlaybackHelper`, `AndroidSystemSpeechEngine`):** Extracted a dedicated `BilingualSpeechPipeline` that splits mixed Greek/English phrases into contiguous `el`/`en` runs, begins segment `0` with zero contention, and asynchronously pre-synthesizes/pre-buffers segment `i + 1` on `Dispatchers.IO` (supporting both neural and System TTS lookahead) while segment `i` plays, preserving exact per-token highlighting (`F22`) and immediate cancellation of playback and in-flight prefetch jobs on Stop (`F25`).

### Changed
- **Plain-Language Caregiver Copy & Actionable Empty States (`U13`, `U14`, `strings.xml`, `values-el/strings.xml`, `SettingsSearchCatalog`, `EmptyBoardStateOverlay`, `HistoryFavoritesSheet`, `TileSymbolPickerDialog`):** Replaced parent-facing jargon (`Boardset` → `Communication Board`, `Dwell` → `Hold time before tap`, `Phonetic / Vocalization` → `How it sounds`, `Keyguard geometry` → `Fixed grid for keyguard overlay`) while preserving both clinical and plain-language search keywords, standardized `Cancel` / `Save` labels, and upgraded empty boards ("Add First Word"), empty Sentence History ("Back to Board"), and zero-result Symbol Browser ("Clear Search" + "Download More Symbol Packs") with clear 1-tap CTAs.

### Fixed
- **First-Run Caregiver Lock Padlock Discoverability (`U02`, `CaregiverLockOverlayControl`, `CaregiverLockPolicy`, `CommunicatorScreen`, `CommunicatorUiState`, `CommunicatorViewModel`):** Fixed phone (`<600dp`) suppression of the first-run padlock coachmark, upgraded the coachmark to a high-contrast Material 3 bubble with directional arrow and explicit `"Got it / Το κατάλαβα"` dismiss button that stays active after skipping setup until the first actual Caregiver unlock, and added a scale + expanding ring pulse with inline `"Hold 2s for Settings"` hint on short taps.
- **Phone (`<600dp`) Caregiver Settings Bottom Scroll & Inset Clearance (`U16`, `CaregiverSettingsScreen`, `ChangelogTab`, `DialogWindowInsetsHelper`, `SettingsLayoutPolicy`):** Migrated `CaregiverSettingsScreen` to Material 3 `Scaffold` with safe top/horizontal insets, added host-Activity fallback bottom `navigationBars` + `ime` inset resolution inside full-screen dialogs with `SOFT_INPUT_ADJUST_RESIZE`, and guaranteed `>= 32dp` extra bottom scroll clearance across every scrollable settings screen and search results view so bottom cards and text never clip behind the system navigation bar.

## [1.6.4] - 2026-12-16 (Build 34)

### Fixed
- **English TTS Audio Pipeline Regression (`ReferenceAudioWavLoader`, `SherpaModelConfigFactory`, `SherpaNeuralSpeechEngine`, `PcmSilenceTrimmer`, `AudioTrackPcmPlayer`, `UtteranceAudioCache`, `VoicePackCatalog`, `SpeechEngine`):** Restored the unmerged Build 31 Pocket TTS English audio fixes (`ReferenceAudioWavLoader` RIFF PCM16/Float32 parser + 24 kHz resampler + 220 ms trailing reference silence, `numSteps = 5` / `temperature = 0.7`, clean VCTK studio clips for `marius` and `javert`, verified gender labels, 280 ms/80 ms `-72 dBFS` comfort dither, `AudioTrack` pre-`play()` priming, and `pocket_v3:` cache prefix), hardened `floatSamplesToPcm16` against non-finite floats, and widened mixed-language Pocket onset guard bands (`30 ms`) in `prepareAudioForRun`.
- **Pocket TTS Low-RAM Download Dialog Placeholders (`T104`, `VoiceEnginePanels`, `VoicesSpeechTab`):** Passed the selected pack's human-readable title and formatted download size (`~207 MB` / `~195 MB`) into `stringResource(R.string.voice_pack_soft_ram_dialog_body, title, approxSizeLabel)` so no raw `%1$s (%2$s)` tokens render in English or Greek.

### Removed
- **Sequential Story / Joke / Counting Tiles (`T99`):** Removed `SequenceTileState`, the multiline sequence-lines input in `TileEditSheet`, tile step badges in `AacTile` / `FringeGridPane` / `PinnedCorePane`, state/handlers in `CommunicatorViewModel` / `TileEditorHandler` / `BoardsetEditorEngine`, and orphaned EN/EL string resources while preserving backward-compatible deserialization of legacy `.obf` files via `ignoreUnknownKeys = true`.

## [1.6.3] - 2026-12-15 (Build 33)

### Changed
- **Caregiver Settings UX Redesign & 6-Category Structure (`CaregiverSettingsScreen`, `SettingsQuickActionsCard`, `SettingsSectionComponents`, `SettingsNavigationPane`, `SymbolLibrariesScreen`):** Pinned daily Quick Actions (`Edit Board`, `Switch Board`, `Quick Add`, `Find Word`, `Explore Mode`) at the top of Caregiver Settings, streamlined navigation into 6 categories (`Boards & Display`, `Voice & Audio`, `Touch & Access`, `Lock & Kiosk`, `Backup & Print`, `App & Guide`) with live status subtitles, introduced grouped bordered section cards and collapsible `Advanced / Clinical` accordions controlled by Caregiver Preset Tier (`Therapist` expanded, `Beginner`/`Growing` collapsed), moved `Symbol Libraries` to a dedicated sub-screen with compact 5-pack rows, relocated `Full Screen` to `Lock & Kiosk` and `Appearance + OLED` to `Boards & Display`, and removed duplicate `Private Mode` from Settings (retained in the Sentence History sheet header).

### Fixed
- **Finger-Safe 2-Second Caregiver Lock (`CaregiverLockOverlayControl`, `CaregiverLockPolicy`, `UserProfile`):** Replaced fingertip-occluded progress with a high-contrast offset live progress pill below the padlock, subtle press/unlock haptic feedback, a 2.5-second short-tap hint pill, and a one-time post-onboarding pointer callout (`has_unlocked_settings_once`).

## [1.6.2] - 2026-12-15 (Build 32)

### Added
- **Boards Manager, My Boards vs. Built-in Library & New Empty Board (`MyBoardsStore`, `BuiltInBoardLibrary`, `BoardsManagerScreen`, `BoardQuickSwitcherDialog`):** Separated user-editable **My Boards** from read-only **Built-in Library** templates (with automatic clone-on-add and name deduplication), added a **New Empty Board** creation wizard (`rows × columns`, Greek/English) with a calm empty-board prompt, upgraded the main quick switcher to pull exclusively from **My Boards**, and preserved 100% of existing customized boards and saved routines on upgrade.

## [1.6.1] - 2026-12-15 (Build 31)

### Fixed
- **Pocket TTS English Voice Tone, Gender Mapping & Repetition (`ReferenceAudioWavLoader`, `SherpaModelConfigFactory`, `VoicePackCatalog`, `SpeechEngine`):** Replaced the hardcoded 44-byte WAV header assumption with a full RIFF chunk parser supporting PCM-16, IEEE Float32, stereo-to-mono downmixing, true sample-rate detection, 24 kHz resampling, DC removal, and RMS normalization; aligned Pocket English flow steps (`numSteps = 5`, `temperature = 0.7`, `silenceScale = 1.0f`), corrected voice gender labels (`Alba` as Male, `4M / 4F`), and pinned clean VCTK studio male reference clips for `marius` and `javert`.
- **Pocket TTS Start-of-Word Clipping (`ReferenceAudioWavLoader`, `PcmSilenceTrimmer`, `SherpaNeuralSpeechEngine`, `AudioTrackPcmPlayer`, `UtteranceAudioCache`):** Appended 220 ms of low-level trailing silence to in-memory reference prompt buffers (`max_reference_audio_len = 8.5`), wrapped synthesized Pocket PCM with 280 ms leading + 80 ms trailing `-72 dBFS` non-zero comfort dither to defeat Android HAL / Bluetooth zero-gating, pre-primed `AudioTrack` buffers before `play()`, and bumped the Pocket utterance cache key namespace to `pocket_v3:` so pre-fix cached clips regenerate cleanly.

## [1.6.0] - 2026-12-15 (Build 30)

### Changed
- **Pocket TTS Soft RAM Gate & Automatic Runtime Fallback (`F82`, `DeviceRamGate`, `SpeechEngine`, `SpeechLanguageRouter`, `SherpaNeuralSpeechEngine`, `SpeechCoordinator`, `VoiceEnginePanels`, `VoicesSpeechTab`):** Lowered the recommended Pocket TTS memory tier from `5.5 GB` to `4,800 MiB` (`4,800 MB`, matching Android Vitals' 6 GB usable-RAM tier after kernel/GPU/modem carve-outs), replaced the hard download lockout on lower-RAM devices with a soft warning banner + 1-tap confirmation dialog, and added automatic runtime recovery that catches `OutOfMemoryError` or native init/synthesis failures, switches safely to Supertonic 3 (if installed) or Android System TTS, speaks the utterance immediately, and surfaces a dismissible caregiver notice inside **Caregiver Settings → Voices & Speech**.
- **Caregiver Settings 7-Tab Information Architecture & Tinted Section Headers (`F84`, `CaregiverSettingsTab`, `SettingsNavigationPane`, `SettingsCard`, `CaregiverSettingsScreen`, `GeneralSettingsTab`, `BoardsVocabularyTab`, `VoicesSpeechTab`, `TouchAccessTab`, `LockSecurityTab`, `BackupsExportTab`, `CreditsLicensesTab`, `SettingsSearchCatalog`):** Reorganized Caregiver Settings into 7 balanced categories (**General**, **Boards & Vocabulary**, **Voices & Speech**, **Touch & Access**, **Lock & Kiosk Security**, **Backups, Export & Sharing**, **Credits & Licenses**) across both `>=600dp` tablet two-pane and `<600dp` phone drill-down layouts, added distinct tinted section headers with icons and 1-line helper subtitles inside every tab, exposed the persisted Caregiver Preset tier (`Beginner` / `Growing` / `Therapist`), and updated cross-tab bilingual Settings Search to index every relocated setting.

### Added
- **"What is an AAC?" Handbook Chapter & Find Word Zero-Result Quick-Add Bridge (`F83`, `InAppDocumentation`, `FindWordDialog`, `QuickAddHandler`, `CommunicatorViewModel`):** Prepended a prominent beginner-friendly **"What is an AAC? / Τι είναι μια εφαρμογή ΕΕΕ;"** chapter at the top of Help & Guide with 4 scannable Greek & English cards (Why Starter Boards Start Small, Core Words vs. Personal/Fringe Words, Two Ways to Add Your Own Words, Modeling Without Quizzing), and added a zero-result empty-state card inside **Find Word (`F64`)** with a 1-tap **"Add with Quick Add"** CTA that opens `QuickAddWordSheet` (`F66`) pre-populated with the searched word and live auto-matched symbol suggestions.

## [1.5.0] - 2026-12-14 (Build 29)

### Added
- **Shared Radial Progress Ring (`RadialProgressOverlay`):** Added a lightweight, reusable Compose canvas overlay rendering a high-contrast circular progress sweep adapted for Light, Dark, and OLED True Black themes while respecting system Reduced Motion, shared across hover-dwell (`F79`) and single-tile countdown timers (`F12`).
- **Drag-to-Reposition Tiles in Edit Mode (`F81`, `GridReorderEngine`, `EditModeDragOverlay`, `CommunicatorScreen`):** Added long-press drag repositioning strictly inside Caregiver Edit Mode (`F44`) with lifted ghost elevation, target drop outlines, Pinned Core vs. Fringe boundary enforcement, a compact **Swap** (default) vs. **Shift** ("Insert & Shift / Push Down" with automatic overflow page growth) toolbar toggle, ~600 ms multi-page edge hover auto-flip, 1-tap **Undo**, and immediate `.obf` persistence.
- **External USB-C IR Eye-Tracker & Head-Mouse Hover/Dwell Visuals (`F79`, `HoverDwellController`, `HoverGazeSettingsCard`):** Added zero-permission pointer hover focus rings (`PointerEventType.Enter` / `Move` / `Exit`, default ON), opt-in built-in radial hover-dwell activation (`400–2000 ms`, default OFF to avoid double-firing with native tracker click drivers), `<120 ms` micro-saccade exit hysteresis pause, post-fire cooldown, `+400 ms` destructive confirmation dwell guardrails on Message Strip **Delete** / **Clear**, gaze-accessible **Back** and multi-page arrows, strict isolation from `F65` touch activation, and bilingual Settings Search indexing.
- **Single-Tile Visual Countdown Ring (`F12`, `TileCountdownController`, `ObfButton`, `TileEditSheet`, `AacTile`):** Added lossless `ext_hermes_timer_seconds` serialization on `ObfButton` (`.obf`/`.obz` round-trip safe), preset (`Off`, `30s`, `1m`, `2m`, `5m`, `10m`) and custom seconds configuration in the Tile Editor, quiet in-cell radial countdown with `mm:ss` badge (tap to start/pause/resume, long-press to reset), and gentle chime + spoken label on completion.

## [1.4.0] - 2026-12-14 (Build 28)

### Fixed
- **Play Console Edge-to-Edge Advisories (`MainActivity`, `DialogWindowInsetsHelper`, `libs.versions.toml`):** Called `enableEdgeToEdge(...)` explicitly with transparent `SystemBarStyle.auto` before `super.onCreate()`, upgraded `androidx.activity:activity-compose` to `1.10.1` (`EdgeToEdgeApi35`), and replaced deprecated `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` on API 30+ dialog windows with `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` (leaving API 35+ native enforcement untouched) while preserving Full Screen Mode (`F59`) and safe cutout/gesture insets (`T42`).

### Added
- **Caregiver Routine / Context Quick-Switcher (`F32`, `RoutineSwitcherPolicy`, `RoutineSnapshotStore`, `RoutineSwitcherDialog`):** Added a 1-tap **Switch Routine / Context** control inside the unlocked Caregiver top-bar pill and **Caregiver Settings → Board & Display**, listing built-in presets (Home Core, Car / Travel, English Core + Fringe), caregiver-saved local `.obz` routine snapshots (`filesDir/routines/`), an inline "Save current board as Routine" action, automatic `pre_routine_switch.obz` safety backups before every swap (no system file picker), and a local-clock `Morning` / `Afternoon` / `Evening` suggestion badge (`LocalTime.now()`, zero GPS/location permissions).
- **Dual-Channel Audio Preview (`F70b`, `DualChannelAudioRouter`, `AudioTrackPcmPlayer`, `TileAudioClipPlayer`, `SpeechCoordinator`):** Added persisted `dualChannelAudioPreviewEnabled` (`dual_channel_audio_preview`, default `false`) in **Caregiver Settings → Voices & Speech** (bilingual search indexed). When enabled and a wired or Bluetooth headset is connected (detected permission-free via `AudioManager.getDevices`), grid tile taps route private auditory cues to the headset while Message Strip **Speak** routes composed sentences to the built-in main speaker, falling back cleanly to normal single-channel playback whenever no headset is connected.
- **Expressive Sound Effects & System Macros (`F11`, `TileActionModels`, `ExpressiveSoundSynthesizer`, `TileEditSheet`, `AacTile`):** Added 5 offline synthesized/bundled sound effects (**Laugh**, **Cheer / Applause**, **Sigh / Oops**, **Drumroll**, **Attention Chime**) and 2 spoken system macros (**Battery Level** via `BatteryManager`, **Current Time** in active board locale), configurable via a new **Tile Action Type** selector (`Speak Text`, `Sound Effect`, `System Macro`, `Open App`) in the Tile Editor with live Preview and lossless `.obf`/`.obz` persistence (`ext_hermes_tile_action` / `ext_hermes_action_payload`).

## [1.3.0] - 2026-12-14 (Build 27)

### Fixed
- **Mixed Greek/English Message Strip Playback Cadence (`T92`, `LookaheadSpeechRunner`, `PcmSilenceTrimmer`, `SpeechCoordinator`):** Eliminated the ~0.7–1.2 s inter-word gap on mixed-language sentences (e.g. `"Θέλω YouTube"`) by resolving per-language routes upfront, overlapping async synthesis/cache-fetch of run `i + 1` while run `i` plays, trimming conservative leading/trailing neural silence (`-43 dBFS` floor with `15 ms` / `20 ms` guard bands), inserting a natural ~45 ms inter-run breath pause, and keeping `F22` word highlighting and `F25` instant Stop tightly synced.

### Added
- **Optional Offline Pocket TTS English Pack (`F53b`, `VoicePackCatalog`, `SherpaModelConfigFactory`, `SpeechLanguageRouter`, `VoicesSpeechTab`):** Added downloadable **Pocket TTS English** (`pocket-en-int8`, ~194 MB across 15 SHA-256-verified files from pinned Hugging Face commits — 7 `sherpa-onnx` INT8 model/tokenizer files + 8 Kyutai CC BY 4.0 English voices: Alba, Marius, Javert, Jean, Fantine, Cosette, Eponine, Azelma) reusing the existing `sherpa-onnx 2.0.3` runtime (`0` new `.so` libraries), gated to `>= 6 GB` RAM tablets, with automatic English routing (`Pocket EN -> Supertonic EN -> System EN`) while never routing Greek text to Pocket EN.
- **In-App Keyboard `ΕΛ / EN` Latin QWERTY Toggle (`F53b`, `GreekKeyboardEngine`, `KeyboardSessionHandler`, `GreekKeyboardPane`, `LearningSpotlightCard`):** Added a 1-tap `ΕΛ / EN` language toggle switching between Greek (QWERTY/ABC) and 26-letter Latin QWERTY, auto-defaulting from the active board's `locale`, supporting both Typing Mode (with English quick phrases and clean Greek tonos/autocomplete bypass) and Learning Mode (`"A a"` giant letter spotlight + spoken English letter names).
- **Built-In English Core + Fringe Starter Boardset (`F53b`, `StarterEnglishCoreFringe`, `GreekStarterCatalog`):** Added `starter_en_l2_4x5` (`4×5` grid + `2×3` Pinned Core + 7 child-friendly folders using bundled offline `sym_*` drawables) selectable in **Caregiver Settings → Board & Display → Starter Boardsets** with automatic pre-switch backup, while keeping First-Run Onboarding focused on Greek Levels 1–3 (`Q13`).
- **Caregiver Inactivity Auto-Relock Timer (`Q30`, `CaregiverLockPolicy`, `BoardDisplayTab`, `CommunicatorScreen`):** Added persisted `caregiverAutoRelockMinutes` (`Off` [default], `2m`, `5m`, `10m`) that automatically re-locks an unlocked Caregiver session after `N` minutes of board inactivity (resetting on any touch and pausing while Caregiver Settings or Edit Mode is open), indexed in bilingual Settings Search.
- **Sequential "Story / Joke / Counting" Tiles (`F31`, `ObfButton`, `SequenceTileState`, `TileEditSheet`, `AacTile`):** Added `@SerialName("ext_hermes_sequence_lines")` on `ObfButton` (preserved across `.obf`/`.obz` backup/restore), a multiline sequence-line editor in `TileEditSheet`, sequential tap-to-speak cycling with wrap-around back to line `1`, and a subtle `1/N` step badge on `AacTile`.

## [1.2.1] - 2026-12-13 (Build 26)

### Fixed
- **Hugging Face Multi-Level CDN & Xet Redirects (`SafeDownloadPolicy`):** Allowed HTTPS downloads and redirects to exact `huggingface.co`, exact `hf.co`, and validated multi-level subdomains ending in `.huggingface.co` or `.hf.co` (such as `us.aws.cdn.hf.co`, `us.gcp.cdn.hf.co`, `cas-server.xethub.hf.co`, `transfer.xethub.hf.co`, `xethub-eu.hf.co`, and `cdn-lfs-*.hf.co`) while strictly rejecting lookalike/suffix-spoofed hosts (`evil-hf.co`, `not-huggingface.co`, `hf.co.attacker.com`) and all non-HTTPS redirects, keeping SHA-256 verification and redirect hop limits intact.
- **Mobile Portrait Caregiver Settings Scrolling & Gesture-Bar Clearance (`CaregiverSettingsScreen`, `DialogWindowInsetsHelper`, `ChangelogTab`):** Added explicit `ViewCompat.requestApplyInsets` inside `EdgeToEdgeDialogWindowEffect`, keyed each category's `rememberScrollState()` per `selectedTab`, removed the intermediate `Box` wrapper, and applied `navigationBarsPadding()` plus `32.dp` bottom content clearance across scrollable settings panes so the bottom action button (`Delete Cute Pack` in **Symbols** and final actions in all other tabs) scrolls cleanly into view above the Android navigation bar.

### Changed
- **Voices & Speech Bilingual Copy Cleanup (`strings.xml`, `values-el/strings.xml`):** Updated the Voices & Speech intro text, section header (`Voice Engine` / `Μηχανή φωνής`), Supertonic 3 title/picker labels, and OpenRAIL-M notice to reflect Build 25's bilingual Greek & English capability.

## [1.2.0] - 2026-12-12 (Build 25)

### Added
- **Automatic Bilingual Greek/English Speech Routing (`F53a`):** Added pure-JVM `SpeechLanguageRouter` detecting Greek (`el`) vs. Latin (`en`) scripts, resolving mixed-script Message Strip sentences (e.g. `"Θέλω YouTube"`) into ordered per-language runs with preserved word-by-word highlighting (`F22`), and falling back to board/boardset locale for digits and punctuation.
- **Safe Pocket Greek Fallback & Bilingual Supertonic 3 (`F53a`):** Updated `SherpaNeuralSpeechEngine` so Supertonic 3 INT8 synthesizes with dynamic `lang = "el"` or `"en"`, while Greek-only Pocket TTS never receives English text—falling back automatically to Supertonic `"en"` when installed, or Android System English TTS otherwise.
- **Language-Isolated Utterance Cache & Pre-Warming (`F53a`):** Added resolved language (`el` / `en`) into `UtteranceAudioCache` SHA-256 keys (`$engineId|$voiceKey|$lang|$normalizedText`) and updated `HomePrewarmWorker` / `SpeechCoordinator` so Greek and English Home boards pre-warm in their respective languages without collisions.
- **Android System Offline English Voice Selector (`F53a`):** Added `ttsEnglishVoiceName` (`tts_english_voice_name`) to `UserProfile`, offline English voice catalog discovery in `GreekVoiceCatalog` & `AndroidSystemSpeechEngine`, an **English Voice (for English boards & words)** selector + **Test English voice** button inside Caregiver Settings → Voices & Speech, concise bilingual routing notes in the Supertonic 3 and Pocket TTS Greek panels, and bilingual search keywords in `SettingsSearchCatalog`.

## [1.1.0] - 2026-12-12 (Build 24)

### Added
- **Material 3 Expressive Adaptive Two-Pane & Segmented Caregiver Settings (`F77`):** Upgraded `SettingsLayoutPolicy`, `SettingsCard` (`SettingsSegmentedGroup`, `SegmentedCardPosition`, `SettingsOledPalette`), `SettingsNavigationPane`, `CaregiverSettingsScreen`, and all category tabs to render an adaptive 35%/65% two-pane layout on `>= 600dp` tablets (hiding circular pastel category icon badges whenever left-pane width `< 260dp` so Greek labels never clip), single-pane category drill-down with `BackHandler` interception on `< 600dp` phones, grouped segmented cards (`20dp` outer / `4dp` inner corners, `2dp` sibling gaps, `12dp` group spacing), pill cross-tab search in both layouts, and calibrated OLED True Black surfaces (`#000000` canvas, `#121214` containers, `#1C1C1F` selected pill & search fill).
- **Hold Delete to Clear Phrase (`F78`):** Added `MessageStripHoldPolicy` (`650 ms` standard, `max(800 ms, dwell + 450 ms)` when `Touch & Hold` dwell is active) and `HoldToClearBackspaceButton` on `MessageStrip` with a bottom-to-top fill indicator (honoring Reduced Motion), long-press haptic feedback, TalkBack click/long-click semantics, and preserved 1-tap `Undo` (`F25`).
- **Share Composed Message as Text or PNG Picture Card (`F27`):** Added caregiver opt-in `showStripShareButton` (default `false` for Families Policy safety), `MessageCardRenderer` rendering symbol+Greek word PNG cards into `cacheDir/shared_cards/` (auto-pruning past 5 files), and `ShareMessageSheet` using `FileProvider` + `Intent.createChooser`.
- **Muted-Volume & Low-Battery Top-Bar Alerts (`F34`):** Added `DeviceStatusMonitor` (`ContextCompat.RECEIVER_NOT_EXPORTED`, `rememberDeviceAlertStatus`, `DeviceStatusAlertPills`) with a 1-tap **Muted** pill raising media volume to 50% (only on explicit user tap) and a low-battery (`<= 15%`) pill.
- **Session Private Mode (`F70a`):** Added ephemeral `isPrivateMode` (always resets `false` on cold launch) pausing `SentenceHistoryReducer.recordSpoken` writes while active, toggled from `HistoryFavoritesSheet` or Caregiver Settings with a subtle History-button dot indicator.
- **Keyguard-Ready Fixed Geometry (`F20`):** Added `GridGeometryPolicy` (`8.dp` cell gap, `12.dp` outer padding) pinning coordinates across root boards, sub-folders, and pinned core panes for physical keyguards.
- **Car / Travel Context Board Preset (`F76`):** Added `"car-travel-el-v1"` (`Αυτοκίνητο / Διαδρομή`) 3×3 board preset (`StarterCarTravel`) with bundled offline icons, selectable from Caregiver Settings behind the backup-reminder confirmation dialog.

## [0.9.12] - 2026-12-12 (Build 23)

### Security
- **Data-at-Rest Encryption (`SecureStorageCipher`, `SentenceHistoryStore` — `F75`):** Added hardware/OS-backed AES-256-GCM encryption via native `AndroidKeyStore`, `KeyGenerator`, and `SecureRandom` 12-byte IVs (zero third-party crypto dependencies) for `files/workspace/history/say_again.json`, using atomic `.tmp` writes, automatic one-time migration of existing plaintext history on first read, and graceful empty-history recovery on `AEADBadTagException` / `KeyStoreException`.
- **Download Integrity, Immutable Model Commit & Redirect Domain Pinning (`SafeDownloadPolicy`, `VoicePackCatalog`, `VoicePackManager`, `SymbolPackManager` — `F75`):** Pinned Supertonic 3 INT8 downloads to immutable Hugging Face commit `cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4` (replacing `/resolve/main`), added exact per-file SHA-256 verification before promoting any `.part` file into active storage (deleting mismatched staged files immediately), and hardened HTTP redirects (max 6 hops) against `http://` downgrades and hosts outside the explicit GitHub / Hugging Face allowlist.
- **Parameterized Symbol Search SQL & Canonical `.obz` ZIP Guards (`SymbolSearchSql`, `ZipSecurityGuard`, `ObzArchiveManager`, `ObzSoundAssetHelper` — `F75`):** Removed dynamic SQL clause concatenation from `SymbolRepository` in favor of fixed constant SQL statements (`FTS5` & `LIKE ... ESCAPE '\'`) with `selectionArgs` binding; enforced canonical-path (`targetDir.canonicalPath + File.separator`) checks on all `.obz` ZIP entries and extraction targets alongside `2,000`-entry and `250 MB` uncompressed limits.
- **Privacy, Backup Exclusions, Sensitive Clipboard & Log Hygiene (`F75`):** Added `res/xml/data_extraction_rules.xml` and `res/xml/backup_rules.xml` (keeping `android:allowBackup="false"`) to exclude `workspace/`, `profiles/`, `history/`, `tile_audio/`, `imported_images/`, and `backups/`; added API 33+ `ClipDescription.EXTRA_IS_SENSITIVE` phrase copying (`SensitiveClipboardHelper`) in History & Favorites; added post-share cleanup and 24-hour startup pruning of cached export PDFs (`BoardPdfExporter`); added `-assumenosideeffects` `Log.v/d/i` stripping in `proguard-rules.pro`; and documented the native SBOM and Quokka audit dispositions in `docs/SECURITY_SBOM.md`.

### Changed
- **Clinical Supervision Credit (`F74`):** Updated the clinical supervision credit in Caregiver Settings → **Credits & Licenses** (`strings.xml`, `values-el/strings.xml`, and `SettingsSearchCatalog.kt`) to **Αθηνά Κακογιάννη, Λογοθεραπεύτρια** / **Athena Kakoyianni, SLP**.

## [0.9.11] - 2026-12-11 (Build 22)

### Added
- **High-Visibility "Find Word" Spotlight Glow & Dimmed Scrim (`F71`):** Upgraded `FindWordSpotlightVisualPolicy` (`BoardWordFinder.kt`) and `AacTile` / `PinnedCorePane` / `FringeGridPane` so an active Find Word spotlight smoothly dims non-target tiles to `0.30f` alpha while rendering a layered gold/cyan radiant halo, `4.dp` high-contrast border, and a 1.5-second 2-cycle attention pulse (`1.0f -> 1.07f -> 1.0f`) that settles into a steady spotlight until the target is tapped or dismissed (honoring system Reduced Motion with no scale animation).
- **Persistent Caregiver Unlock Session & Adult Lock-Off Mode (`F72`, `Q30`):** Added `CaregiverLockPolicy` and persisted `require_lock` (`requireCaregiverLock`, defaulting to `true` on fresh installs) in `UserProfile.lock`. Once unlocked with a 2-second hold, caregivers remain unlocked across Caregiver Settings, Edit Mode, Quick Add, Find Word, and the Communicator Board with a distinct amber **Unlocked** top-bar control offering 1-tap **Settings** and 1-tap **Lock** (re-locking immediately, and resetting to locked on cold start). Adult / independent communicators can toggle **Require 2-second Caregiver Lock** off in Caregiver Settings (searchable under `lock`, `adult`, `unlock`, `κλειδωμα`, `ενηλικ`, `ξεκλειδωμα`) for 1-tap Settings access across restarts while keeping an explicit confirmation gate on outbound external links (`quokka.io`).
- **Responsive Compact Action Buttons in Caregiver Settings (`F73`):** Added `ActionSettingsCard` and `compactActionButtonWidth` in `SettingsCard.kt` (`>= 520.dp` horizontal row with title/description on left and bounded `148..280.dp` right-aligned button; `< 520.dp` left-aligned compact stacked button) and audited single-action cards across Board & Display, Voices & Speech, Symbols, Help & Guide, Changelog, and Credits & Licenses so buttons never stretch edge-to-edge on wide tablets.
- **Bilingual Contributors & Credits Roster (`F74`):** Added a structured **Contributors / Συντελεστές** card inside Caregiver Settings → **Credits & Licenses** crediting app design & development, clinical supervision, security advisory, and beta testing & feedback in both Greek and English, indexed in `SettingsSearchCatalog`.

## [0.9.10] - 2026-12-11 (Build 21)

### Added
- **"Find Word" Vocabulary Finder with Visual Pathway Highlight (`F64`):** Added `BoardWordFinder` (accent-insensitive Greek/English indexing across Home, Pinned Core, and all nested folders, excluding hidden tiles in communicator mode) and `FindWordDialog` accessible from Caregiver Settings. Tapping **Show me / Δείξε μου** launches a guided spotlight pulsing around each ancestor folder tile (honoring Reduced Motion with a steady high-contrast ring), auto-scrolling pages when opened, and shifting to the exact target word tile until tapped or dismissed.
- **Motor-Friendly Touch Activation Modes (`F65`):** Added `TouchActivationMode` (`ON_TAP`, `ON_RELEASE`, `FIRST_ITEM_TOUCHED`, `TOUCH_AND_HOLD` with `250ms` / `400ms` / `600ms` / `900ms` presets), encapsulated in `TouchActivationModifier.kt` (`TouchActivationStateMachine` + `GridTouchReleaseCoordinator` + `aacTileTouchActivation`), persisted in `UserProfile.touch`, and surfaced in its own Caregiver Settings card.
- **Rapid "Quick Add to Folder" Sheet (`F66`):** Added `QuickAddWordEngine`, `QuickAddHandler`, and `QuickAddWordSheet` (accessible from Caregiver Settings and folder headers during caregiver Edit/Explore modes) with live offline FTS5 symbol suggestions, 1-tap Camera/Gallery photo fallback, target folder picker (defaulting to current folder/Home), and automatic Fitzgerald style defaults, appending cleanly without disturbing existing fixed grid positions.
- **Per-Tile "Stay in Folder" Override (`F67`):** Added `ext_hermestalk_stay_in_folder` on `ObfButton` (lossless in `.obf`/`.obz`, safe default `false`), a **Stay in folder after tap** toggle in `TileEditSheet` for non-folder tiles inside folders, and Auto-Return suppression in `AutoReturnPolicy`.
- **Caregiver Settings One-Setting-Per-Card Layout & Bilingual Search (`F68`):** Refactored every Caregiver Settings tab onto self-contained `SettingsCard` rows with compact `8dp` rhythm and added a persistent **Search settings... / Αναζήτηση ρυθμίσεων...** bar backed by `SettingsSearchCatalog` (Greek accent-insensitive + English synonym index) rendering live interactive matching cards with parent-tab badges across all tabs.

## [0.9.9] - 2026-12-11 (Build 20)

### Fixed
- **Phone Landscape Settings Overflow & Bounded Changelog Viewport (`T65`):** Added `EdgeToEdgeDialogWindowEffect` (`MATCH_PARENT`, `setDecorFitsSystemWindows(false)`, `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES`) and `SettingsLayoutPolicy` across `CaregiverSettingsScreen` and sub-dialogs (`TileEditSheet`, `TileSymbolPickerDialog`, `AddTileDialog`, `SaveSharedPhotoDialog`, `AppPickerDialog`, `OnboardingWizardDialog`) so camera cutouts and landscape navigation bars never push content off-screen. Replaced rigid horizontal button/header rows with responsive `FlowRow` wrapping and `Modifier.weight(1f)` + 2-line wrapping segmented controls across Settings tabs, and rebuilt `ChangelogTab` with a pinned header, bounded `LazyColumn` body (`Modifier.weight(1f)`), and pinned Close bar so cumulative `v0.9.x` notes never push past the viewport edge.

### Security
- **OS-Enforced HTTPS-Only Transport (`network_security_config.xml`):** Added `res/xml/network_security_config.xml` (`cleartextTrafficPermitted="false"`) wired via `AndroidManifest.xml`, keeping `android.permission.INTERNET` strictly scoped to caregiver-initiated HTTPS downloads of optional voice (`VoicePackManager`) and symbol (`SymbolPackManager`) packs with zero cleartext traffic and zero background/analytics connections.
- **Release NDK Debug Symbols Note:** Documented in `android/app/build.gradle.kts` that `debugSymbolLevel = "SYMBOL_TABLE"` is retained while upstream pre-stripped third-party `.so` AARs (`androidx.graphics.path`, `onnxruntime`, `sherpa-onnx`) make Play Console's native debug symbols advisory expected and non-blocking.

## [0.9.8] - 2026-12-10 (Build 19)

### Added
- **Caregiver-Gated In-App Update Checker & Offline "What's New" (`F60`):** Added a Play-isolated `AppUpdateChecker` architecture (`NoOpAppUpdateChecker` offline/FOSS fallback + `PlayStoreAppUpdateChecker` using `com.google.android.play:app-update-ktx` `AppUpdateType.FLEXIBLE`) surfaced strictly inside **Caregiver Settings** with zero child-screen distractions. Passive checks on opening Caregiver Settings gate automatic update prompts behind `>= 14` staleness days and fail silently when offline or sideloaded; a manual **Check for Updates** card in **Credits & Licenses** runs an immediate check and supports flexible background download + **Restart to finish updating** (`completeUpdate()`). Persisted `lastSeenVersionCode` in `UserProfile` (`BoardsetRepository` initializes fresh installs to `BuildConfig.VERSION_CODE`) so upgrading caregivers see a 100% offline dismissible **"What's New"** card populated from `AppChangelog`.
- **Quokka Independent Security Audit Credit (`F61`):** Bundled the official monochrome Quokka PNG emblem in `drawable-nodpi/ic_quokka_logo.png` (tinted with `onSurface` across Light, Dark, and True Black themes) inside a dedicated **Independent Security Audit** card in Caregiver Settings → **Credits & Licenses** (behind the 2-second Caregiver Lock, linking to `https://quokka.io`), plus a matching bilingual privacy & audit note in `InAppDocumentation.kt`.
- **Selective Per-Word Deletion on the Message Strip (`F62`):** Added two-step chip selection (`selectedTokenIndex`) on the Message Strip so tapping a word highlights it with a high-contrast outline and an inline `×` remove badge (preventing accidental 1-tap erasure). Tapping `×` or pressing Backspace while selected removes only that token, keeps remaining order and custom recorded-voice (`soundPath`) metadata intact, clears selection, and pushes the prior phrase onto the Undo stack.
- **Clean Learning Mode Viewport & Typing Mode Buffer Preservation (`F63`):** Hid the Message Strip completely in Stage 1 Keyboard **Learning Mode**, replacing it with a minimal top utility bar (**Board**, **Typing Mode**, and **Caregiver Lock**). Learning Mode key taps speak letter names and pulse the Giant Letter Spotlight without appending to or modifying the AAC sentence buffer; switching to **Typing Mode** or returning to the **Symbol Board** preserves all prior symbol tokens for hybrid symbol + typed-word sentences.

### Fixed
- **Play Console 12-Device Hardware Filtering Warning:** Explicitly declared `<uses-feature>` entries with `android:required="false"` for `android.hardware.camera`, `android.hardware.camera.autofocus`, and `android.hardware.microphone` in `AndroidManifest.xml` so tablets, Chromebooks, and dedicated AAC devices without a camera or microphone remain fully eligible on Google Play.

## [0.9.7] - 2026-12-10 (Build 18)

### Fixed
- **Custom Voice Replay in Sentence History & Favorites (`T59`):** Upgraded `HistoryPhraseEntry` (`SentenceHistoryStore.kt`) to persist structured `SpokenToken(label, spokenText, customAudioPath)` lists alongside display text while keeping 100% backward-compatible deserialization for `v0.9.6` plain-text JSON records. Replaying any History or Favorite entry now routes through `TtsSpeaker.speakMixedSequence` so recorded parent audio clips play in exact order alongside TTS tokens, falling back seamlessly to TTS if an audio clip was deleted.
- **Compact Phone Caregiver Settings & Message Strip Layout:** Made Caregiver Settings and modal sheets/dialogs (`TileEditSheet`, `AddTileDialog`, `HistoryFavoritesSheet`, `TileSymbolPickerDialog`) fully viewport-safe across compact phone portrait & landscape (`screenWidthDp < 600` or `screenHeightDp < 500`) with slim phone-landscape header bar, `imePadding()`, `navigationBarsPadding()`, and wrapping `FlowRow` actions; split the compact phone (`< 600dp`) top bar into a wide full-width Message Strip (phrase + Speak + Backspace) above a slim 40dp Utility Strip (Clear/Undo, History, Attention Chime, 180° Flip, Keyboard toggle, Explore indicator, Caregiver Lock).

### Added
- **Hidden-Slot Progressive Disclosure & Caregiver Explore Mode (`F06`):** Added Caregiver **Explore Mode** in Board & Display plus a 1-tap active indicator chip on the board. While active, hidden tiles appear dimmed with dashed borders and eye-off badges and speak aloud on tap for SLP/parent modeling without opening Edit Mode or shifting surrounding grid coordinates.
- **Native Offline Printable PDF Export (`F08`):** Added `BoardPdfLayoutMath` and `BoardPdfExporter` using Android's native `PdfDocument` (zero external libraries) supporting **Full-Board Grid (A4 Landscape)** (with optional linked sub-folders) and **24-Card Cut-Out Sheets (A4 Portrait, 4×6)** with dashed cut guides, Fitzgerald borders, symbols/photos, and Greek labels, shared via `FileProvider` from `cacheDir/exports/`.
- **Expanded Bilingual Handbook, Partner Coaching & Modeling Halo (`F28`, `F45`):** Extracted structured 6-section bilingual documentation (`InAppDocumentation.kt`) with category filter chips and collapsible cards in `HelpGuideTab`, including Aided Language Stimulation **Partner Coaching** tips and an opt-in **Modeling Halo** (450 ms soft high-contrast outer tile pulse, default OFF, persisted in `UserProfile`).

## [0.9.6] - 2026-12-10 (Build 17)

### Added
- **Per-Tile Custom Voice Recording & Room-Attention Chime (`F01`):** Added a **Custom Voice** recorder card (`TileVoiceRecorderCard` / `TileVoiceRecorder`, mono AAC `.m4a` at 44.1 kHz / 64 kbps in `filesDir/tile_audio/`) inside the Tile Editor with lazy `RECORD_AUDIO` permission request (only on Record tap), Play Preview, Delete Recording with orphan file cleanup, custom-audio playback priority over TTS on tile tap, non-overlapping sequential mixed-strip playback (`MixedSpeechSequencer` + `TileAudioClipPlayer`), `.obz` backup export/import round-trip for custom tile audio (`ObzSoundAssetHelper`), and a warm acoustic bell **Attention Chime** (`res/raw/sfx_attention_chime.wav` via `SoundPool` `USAGE_ASSISTANCE_SONIFICATION`) on the Message Strip.
- **Sentence History ("Say Again"), Favorite Phrases & Plain-Text Export (`F05`):** Added a child-accessible **History & Favorites** sheet (`HistoryFavoritesSheet` / `SentenceHistoryStore` persisted to `history/say_again.json`) that automatically captures spoken Message Strip sentences (capped at 30 with consecutive deduplication), supports 1-tap speak-and-load replay, starring/unstarring Favorites (including the live Message Strip), Clear History, and UTF-8 plain-text export via Android `Intent.ACTION_SEND` (`text/plain`).
- **Reusable Fitzgerald Key Style Presets & OLED True Black Palette (`F07`):** Upgraded the Tile Editor preset picker with one-tap semantic classes (**Core / Verb**, **Noun / Object**, **Person**, **Social / Feeling**, **Descriptor**, **Folder**, and **Custom** with manual high-contrast color swatches) and added `TrueBlackFitzgeraldPalette` for crisp high-contrast borders and accents across Light, Dark, and True Black (OLED) themes.

## [0.9.5] - 2026-12-10 (Build 16)

### Fixed
- **Offline Greek Dictionary, Autocomplete, Autocorrect & Tonos Auto-Restore (`T56`):** Replaced the `.tsv.gz` asset (whose `.gz` suffix was silently stripped by Android AAPT2 at APK packaging time, causing a runtime `FileNotFoundException` swallowed to an empty dictionary) with a plain UTF-8 NFC `assets/greek_freq_dict.tsv` (20,000 accented Greek words, automatically compressed inside APK/AAB ZIPs). Added fail-fast loader logging and an embedded 500-word Greek fallback lexicon (`GreekFallbackLexicon`), explicit Unicode NFC + `el-GR` lowercase + `ς -> σ` + tonos-stripping normalization, live `composingWord` preview in `MessageStrip`, top-1 exact accent-insensitive ranking (`θελω` → `θέλω`, `νερο` → `νερό`), and >5x homograph-safe tonos auto-restore on Space (`νερο` → `νερό`, `λιγο` → `λίγο`, leaving ambiguous `ποτε` untouched).
- **Learning Mode Giant Letter Spotlight Card & Tap-to-Replay (`T57`):** Upgraded `LearningSpotlightCard` to display huge bold paired letters (`110–144sp` on tablets, adaptive non-clipping on phones), an always-visible `Α α` / `"Πάτα ένα γράμμα"` initial placeholder card, natural spoken Greek letter names (`γιώτα`, `κάπα`, `ρο`, etc.), a subtle scale & highlight pulse on every key press or replay tap, a prominent speaker badge making the full card tappable to replay without appending duplicate letters, and a ~32% width landscape left panel while keeping prediction chips hidden in Learning Mode.

## [0.9.4] - 2026-12-10 (Build 15)

### Fixed
- **Camera Capture State Persistence Across Activity Recreation (`T52` / `F55`):** Moved `isEditMode`, active board/page coordinates, target tile ID / add-slot coordinates, `pendingCameraUriString`, and `pendingCropUriString` into `SavedStateHandle` (`EditPhotoSavedState` / `PhotoSessionHandler`), prevented `MainActivity.onStop()` from exiting Edit Mode while waiting on an external camera/gallery capture, bound explicit crop target coordinates in `SquareImageCropperDialog`, updated `TileEditSheet` to stay open in Edit Mode with a live photo thumbnail preview on confirmation, and deferred temporary `cacheDir/camera_captures/` cleanup strictly until after persistent WebP write succeeds.

### Added
- **Offline Greek Autocomplete, Spell Correction & Tonos Auto-Restore (`F54`):** Bundled a compact 110.6 KB gzipped 20,000-word offline Greek frequency dictionary (`assets/lexicon/el_freq_20k.tsv.gz`, generated via `tools/build_greek_freq_dict.py`), accent-insensitive prefix autocomplete chips (`θελ` → `θέλω`, `θέλει`, `θέλουμε`), Greek QWERTY adjacency-weighted 1–2 edit-distance spell correction (`θςλω` → `θέλω`, `νρρο` → `νερό`, `βοηθια` → `βοήθεια`), safe unambiguous tonos auto-restore on Space (leaving ambiguous homographs like `ποτε` and unknown proper names untouched unless tapped), 6 one-tap emergency Quick Phrases when the typing buffer is empty, and device-local personal word frequency boosting (`PersonalWordFrequencyStore`).
- **Large Uppercase Keycaps (`F54`):** Rendered Greek keycaps in bold uppercase (`Α..Ω`, `34sp` tablets / `24sp` phones, keeping final sigma `ς` distinct) by default while outputting properly accented lowercase Greek to the Message Strip, with a persisted **Uppercase Keycaps (`Α / α`)** toggle in Caregiver Settings → Board & Display.
- **Learning Mode Giant Letter Spotlight (`F54`):** Added `LearningSpotlightCard` displaying the uppercase/lowercase pair (`Α α`), Greek letter name (`άλφα`), and tap-to-replay audio cue in both portrait upper zone and landscape left 30% panel (hiding autocomplete chips in Learning Mode).

### Changed
- **Ergonomic Portrait & Landscape Keyboard Layouts (`F54`):** Bottom-docked the portrait keyboard with bounded row heights (`54–62dp` phone, `64–74dp` tablet, capped at `<= 46%` viewport height via `KeyboardLayoutMetrics`) below an enlarged Composing & Suggestions / Quick Phrases card (or Spotlight card in Learning Mode); expanded Landscape Typing Mode to 100% screen width (removing the left Pinned Core sidebar); removed duplicate Symbols and Speak controls from the keyboard header bar.

## [0.9.3] - 2026-12-10 (Build 14)

### Added
- **In-App Large-Key Greek Keyboard (`F54`):** One-tap keyboard toggle beside the Message Strip keeping the Message Strip and 6-word Pinned Core anchored while replacing only the fringe grid; 100% offline Greek **QWERTY** (default) and **ABC** (`ΑΒΓ`) layouts with dedicated `΄` tonos dead-key vowel composition (`ά έ ή ί ό ύ ώ`) and final sigma (`ς`); **Typing Mode** (with persisted Speak-word-on-Space toggle, default ON) and **Learning Mode** (speaking explicit Greek letter names via the modular `KeyAudioProvider` interface).
- **Share-to-HermesTalk, Camera Capture, 1:1 Square Cropper & 1024px Auto-Downscaling (`F55` / `F04`):** Registered `ACTION_SEND` (`image/*`) share target and `FileProvider` for permission-free camera capture (`TakePicture`) inside the Tile Editor, built-in pan-and-zoom 1:1 Compose square cropper (`SquareImageCropperDialog`), OOM-safe `inSampleSize` + EXIF rotation correction + <= 1024px WebP storage (`ImageImportMath` / `LocalPhotoStore`) round-tripping cleanly in `.obz`, and a **"Save Photo to Tile"** dialog with Cancel protection.
- **First-Run Setup & Onboarding Wizard (`F38`):** 4-step bilingual onboarding wizard (Caregiver Language, Starter Grid Level, Voice Check, Caregiver Lock & Screen Pinning) with **Skip** on every step, displayed only on fresh installs (never interrupting upgrades from Builds 1–13) and re-launchable anytime from Caregiver Settings → Help & Guide.

## [0.9.2] - 2026-12-10 (Build 13)

### Added
- Automatic virtual trailing blank `+` page in Caregiver Edit Mode whenever the last page of Home or any folder has zero open slots, automatic pruning of completely empty trailing pages on Edit Mode exit (without ever shifting existing `(page, row, col)` coordinates), and a compact **`+ Add Tile`** / **`+ Προσθήκη`** shortcut in the Edit Mode banner when the current page is full.
- Curated Greek core-word disambiguation rules (`GreekSymbolMatcherRules`) and compound folder fallback (`&`, `/`, `,`) for `BatchSymbolApplier` and `SymbolRepository`, eliminating exact-vs-prefix collisions (`πού` ≠ bird) and English homonym traps (`βλέπω` ≠ wristwatch) while matching folders such as `Φαγητό & Ποτό`, `Παιχνίδι & Χόμπι`, and `Σώμα & Υγεία`.

### Changed
- Updated portrait fringe row sizing to fill the viewport cleanly while clamping maximum tile `height / width` at `1.35f` on narrow `20:9` phones (keeping `(row, col)` strictly fixed across orientations), and gave the portrait Pinned Core strip proportional vertical breathing room on tablets and phones.
- Added word-safe auto-shrinking tile labels in `AacTile` so long Greek words (`Συναισθήματα`, `ευχαριστώ`) shrink smoothly without breaking mid-syllable on narrow phone tiles, and fixed portrait Caregiver Settings `ScrollableTabRow` tabs so tab titles never clip mid-word.

## [0.9.1] - 2026-12-10 (Build 12)

### Added
- 3-option **Appearance** selector (`Auto (System)` / `Light` / `Dark`) plus an optional **True Black (OLED)** dark-mode switch (`#000000` background/surfaces with crisp Fitzgerald borders and high-contrast text), persisted cleanly in `UserProfile` with legacy preference migration.
- **Full Screen (Hide Status Bar)** mode (default ON) using `WindowInsetsControllerCompat` (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`) that hides only the top status bar on the communicator screen, keeps the bottom navigation bar and display-cutout safe padding intact, and automatically restores the status bar while Caregiver Settings is open.
- **Folder Navigation Sound** toggle in Voices & Speech (default ON) powered by a zero-audio-focus `SoundPool` playing subtle ~50 ms muted marimba wood-pops (`sfx_folder_open.wav`, `sfx_folder_back.wav`) at `-14 dB` relative gain on manual folder open and manual Back only.
- Tinted **Folder Header Strip** colored softly with each folder's Fitzgerald Key accent + clear `← Αρχική` back pill, `160 ms` directional `AnimatedContent` fringe-grid transitions (keeping Message Strip and Pinned Core stationary, honoring system Reduced Motion `ANIMATOR_DURATION_SCALE == 0`), and a cancellable **250 ms Auto-Return dwell** that highlights the tapped tile before smoothly returning Home.
- Embedded native debug symbol tables (`ndk.debugSymbolLevel = "SYMBOL_TABLE"`) in Release `.aab` builds for Google Play Console.

## [0.9.0] - 2026-12-09 (Build 11)

### Added
- Custom HermesTalk winged speech-bubble launcher icon (`F51`) generated reproducibly via `tools/generate_launcher_icons.py`:
  - Full-bleed 512×512 24-bit Play Store icon (`assets/branding/play_store_icon_512.png`, 144.5 KB, zero alpha).
  - Android Adaptive Icon (`mipmap-anydpi-v26/ic_launcher*.xml`, diagonal royal-blue gradient `drawable/ic_launcher_background.xml`, safe-zone-fitted `mipmap-{mdpi..xxxhdpi}/ic_launcher_foreground.png`, Android 13+ themed `drawable/ic_launcher_monochrome.xml`, and legacy `ic_launcher.png` / `ic_launcher_round.png`).
  - Official HermesTalk emblem displayed in the Caregiver Settings TopAppBar and About / Credits & Licenses header (`drawable-nodpi/hermestalk_app_emblem.webp`).
- Self-contained static bilingual (Greek & English) Privacy Policy page (`docs/privacy.html`, `F52`) ready for GitHub Pages (`https://exolon.github.io/HermesTalk/privacy.html`) with zero external fonts, scripts, cookies, or trackers.

## [0.8.0] - 2026-12-09 (Build 10)

### Added
- Three graded Greek starter boardsets (`Q13`) under `board/starters/` with identical Pinned Core motor-planning coordinates (`θέλω`, `όχι`, `ναι`, `κι άλλο`, `σταμάτα`, `βοήθεια`) and Fitzgerald Key styling across all levels:
  - **Level 1 — Early Starter (`starter_el_l1_3x3`):** 3×3 root board + 4 everyday folders (`Φαγητό`, `Παιχνίδι`, `Άνθρωποι`, `Συναισθήματα`).
  - **Level 2 — Core + Fringe (`starter_el_l2_4x5`, fresh-install default):** 4×5 root grid preserving Level 1 anchors + core verbs, descriptors, social phrases, and 7 themed folders.
  - **Level 3 — Expanding Greek (`starter_el_l3_5x6`):** 5×6 root grid preserving Level 1–2 anchors + pronouns, location, question words, time markers, adjectives, and 9 complete folders.
- Caregiver **Greek Starter Boardset** switcher in Caregiver Settings → Board & Display with automatic pre-switch backup (`filesDir/backups/pre_starter_switch.obz`) and optional automatic picture matching from any installed offline symbol pack (`BatchSymbolApplier`).
- Zero-dependency 16 KB ELF & ZIP alignment audit script (`tools/check_16kb_alignment.py`) for inspecting `.aab` and `.apk` native shared libraries.

### Changed
- Fresh installs now seed Level 2 (`starter_el_l2_4x5`) while existing saved user boardsets remain untouched on upgrade; Reset to Default Board resets cleanly to the active starter level after saving a safety snapshot.
- Upgraded Android compile/target SDK to **Android 16 (API 36)** with AGP `8.9.2` / Gradle `8.11.1`, `packaging.jniLibs.useLegacyPackaging = false`, `.safeDrawingPadding()` inside full-screen Caregiver Settings, and automatic ABI-split guarding so `:app:bundleRelease` builds a signed Google Play `.aab` alongside split Release APKs.

## [0.7.0] - 2026-12-09 (Build 9)

### Added
- Pre-download symbol library style preview thumbnails (`F49`) exported from the shared concept `apple` / `μήλο` across all 5 packs (`pack_preview_*.webp`, 19.55 KB combined) via `tools/symbol-packs/export_pack_previews.py` and rendered beside each pack in Caregiver Settings → Symbols.
- One-tap **"Apply to Board"** batch symbol switcher (`F50`) on every installed symbol pack card with disclaimer, custom/imported photo protection (default ON), optional broader MT fallback toggle (default ON), automatic pre-apply `.obz` snapshot (`filesDir/backups/pre_batch_apply.obz`), live progress indicator, exact post-apply summary counts, and 1-tap **Undo**.
- Third-party **"Open App"** tile actions (`F47`) using only a targeted `MAIN`/`LAUNCHER` `<queries>` manifest entry, searchable installed-app picker (`AppPickerDialog`), launch-arrow tile badge, `.obz` lossless serialization (`ext_hermestalk_launch_package`), speak-then-launch behavior, and safe missing-app toast fallback.
- Optional **Dedicated AAC Home / Launcher Mode & 1-Tap Screen Pinning** (`F48`) via disabled-by-default `.HomeLauncherAlias`, `startLockTask()`/`stopLockTask()`, `RoleManager.ROLE_HOME` / `Settings.ACTION_HOME_SETTINGS`, and an always-visible Exit Dedicated Home Mode path when enabled.
- New 6th Caregiver Settings tab (**Help & Guide** / **Οδηγός & Βοήθεια**, `F45`) with 6 plain-language newcomer guide cards in English and Greek.

## [0.6.0] - 2026-12-09 (Build 8)

### Added
- Wired the three published `CC BY-SA 4.0` PiCom AI offline symbol libraries (`picom-ai-realistic-v1` ~210.3 MB, `picom-ai-cartoon-v1` ~54.1 MB, `picom-ai-cute-v1` ~39.6 MB) into `SymbolPackManager`, `SymbolRepository`, horizontally scrollable Symbol Picker filter chips, and localized Credits & Licenses.
- Added a pre-flight `expectedBytes + 50 MB` free-storage guard (`SymbolStorageGuard`) in `SymbolPackManager` with localized low-storage feedback.
- Upgraded Caregiver-gated Edit Mode into a full on-device Tile & Folder Editor (`F02` + `F44`): edit Display Label, optional Spoken Text Override (`vocalization`), 8 accessible Fitzgerald Key color presets (Light + Dark), Open Folder to Edit Inside, dashed `+` empty slots to add new Word Tiles or Folders with linked child sub-boards, and slot-preserving Delete Tile confirmation.
- Added full Open Board Format 0.1 `.obz` / `.obf` Backup & Restore (`Q11`) via Storage Access Framework (`CreateDocument` / `OpenDocument`) with lossless `ext_hermestalk_*` metadata, embedded custom WebP/SVG artwork, Zip Slip / 50 MB / 2,000-entry security guards, confirmation preview dialog, automatic pre-import / pre-reset safety snapshots, and Reset to Default Board.

## [0.5.0] - 2026-12-09 (Build 7)

### Added
- Full-screen Caregiver Settings (`F42`) with a 5-section `NavigationRail` on landscape tablets and a compact `ScrollableTabRow` in portrait (`Board & Display`, `Voices & Speech`, `Symbols`, `Changelog`, `Credits & Licenses`).
- Single-language Caregiver UI localization (`F41`) in English (`res/values/strings.xml`) and Greek (`res/values-el/strings.xml`) via AndroidX Per-App Language APIs (`AppCompatActivity` + `AppCompatDelegate.setApplicationLocales`), strictly decoupled from Greek board vocabulary and speech.
- On-device **Tile Edit Sheet** in Caregiver Edit Mode (`F44`/`T24`) supporting **Change Picture**, **Hide Tile (Keep Blank Slot)** / **Reveal Tile** persisted alongside symbol overrides without shifting grid coordinates, and **Reset to Default Icon**.
- Release APK pipeline with `applicationIdSuffix = ".debug"` coexistence, `arm64-v8a` / `armeabi-v7a` ABI splits, optional `android/keystore.properties` signing with debug fallback, R8 minification + resource shrinking, and explicit keep rules for `sherpa-onnx`, `kotlinx.serialization`, and `AndroidSVG`.

### Changed
- Voices & Speech tab (`T15`) now renders only the currently selected engine's panel (`Android System` | `Supertonic 3` | `Pocket TTS Greek`), preventing unselected pack download/test controls from stacking on screen.
- Communicator UI ergonomics polish (`F43`): larger at-a-glance folder corner badges, taller Message Strip with larger word chips and touch targets, and balanced vertical padding between tile artwork and Greek labels.

### Fixed
- Fixed `T23` where tapping or long-pressing tiles in Caregiver Edit Mode did nothing due to disabled clickable `Surface` swallowing pointer events before `combinedClickable`.

## [0.4.0] - 2026-12-09 (Build 6)

### Added
- Downloadable single-file offline SQLite FTS5 symbol libraries (`arasaac-el-v1` ~134 MB CC BY-NC-SA 4.0 and `mulberry-v1` ~16 MB CC BY-SA 4.0) with streaming SHA-256 verification, free storage checks, progress/Cancel, and 1-tap Delete (`SymbolPackManager`).
- Offline read-only Greek and English FTS5 symbol search (`SymbolRepository`) with accent/sigma-insensitive Greek normalization, provenance-tier sorting (`upstream` → `override` → `omw` → `mt`), safe `LIKE` fallback, and bounded `LruCache` WebP/PNG + gzipped SVG rasterization (`SymbolBitmapLoader` via `androidsvg-aar:1.4`).
- Caregiver-gated on-device Edit Mode & Tile Symbol Swapper (`F44`) with an unmistakable amber top banner, automatic lock-off on Done and Activity `ON_STOP`, pack filter chips (`All` / `ARASAAC` / `Mulberry`), Reset to Default Icon, local tile-override persistence (`tile_symbol_overrides.json`), and clean built-in vector fallback if a pack is deleted.

### Fixed
- Pointed Pack 2 (Pocket TTS Greek) plain per-file downloads to the public `exolon/hermestalk-assets` GitHub Releases mirror using canonical `lm_main.int8.onnx`.

## [0.3.0] - 2026-12-08 (Build 5)

### Added
- Optional Pocket TTS Greek (6L) Mixed-Precision neural voice pack (Pack 2) behind `SherpaNeuralSpeechEngine`, shipping 7 curated Greek voices (`Athina`, `Kostas`, `Eleni`, `Katerina`, `Nikos`, `Sophia`, `Spyros`) via plain per-file GitHub Releases HTTPS downloads with CC BY 4.0 attribution and `>= 6 GB` RAM device gating (`ActivityManager.MemoryInfo.totalMem >= 5.5 GB`).
- Reproducible release staging script (`tools/tts-eval/pocket-export/prepare_release_assets.py`) producing the 15-file `release-v1/` asset directory and `manifest.json` excluding `giorgos.wav`.
- `pocket_voice_id` persistence in `UserProfile` (default `"athina"`) with clean fallback to Android System TTS when a neural pack is missing or deleted.

### Changed
- Clarified Caregiver Quick Sheet download buttons (`T15`) as `"Download Extra Neural Pack (~139 MB)"` and `"Download Extra Neural Pack (~207 MB)"` with a helper note confirming Android System TTS works offline out of the box.
- Generalized `UtteranceAudioCache` and `HomePrewarmWorker` keys to `$engineId|$voiceKey|${normalizeText(text)}` so Supertonic speakers and Pocket Greek voices never collide.

## [0.2.0] - 2026-12-08 (Build 4)

### Added
- Offline neural Greek multi-voice TTS via `sherpa-onnx` 2.0.3 (Supertonic 3 INT8) behind a unified `SpeechEngine` / `SpeechCoordinator` architecture alongside Android System TTS.
- Plain per-file HTTPS Supertonic 3 INT8 pack downloader (`VoicePackManager`) with OpenRAIL-M license & AI speech notice, free storage check, Wi-Fi recommendation, live progress, Cancel, and 1-tap Delete with safe native release.
- Capped 75 MB device-local LRU utterance WAV cache (`UtteranceAudioCache` with `.nomedia`) and foreground-yielding idle Home board pre-warming (`HomePrewarmWorker`).
- Playback-time Speech Rate and Pitch via `AudioTrack` `PlaybackParams`, proportional word highlighting on neural sentences, and inline synthesis/cache latency readout in Caregiver Quick Sheet.

## [0.1.1] - 2026-12-08 (Build 3)

### Added
- Portrait layout ergonomics: compact horizontal Pinned Core strip above a full-width fringe grid with aspect-capped tile heights (`<= 1.15x` tile width).
- Speech Rate (`0.6x`–`1.4x`) and Pitch (`0.75x`–`1.25x`) sliders with quick Reset in Caregiver Quick Sheet, persisted in `UserProfile`.
- `BuildConfig.GIT_SHA` version stamp footer in Caregiver Quick Sheet and in-app Changelog dialog (`AppChangelog`).

### Changed
- Upgraded 180° Flip Banner with larger auto-sizing partner-facing typography, automatic phrase replay on flip, tap-to-replay surface, and explicit Close/Unflip button.
- Cleaned up Greek TTS voice catalog to include only installed offline Greek voices, deduplicate legacy `*-language` aliases when concrete `*-local` voices exist, format human-readable labels, and collapse to a single status row when only one offline voice is installed.

## [0.1.0] - 2026-12-07 (Builds 1–2)

### Added
- Initial Kotlin + Jetpack Compose Android AAC vertical slice (`org.hermestalk.aac`), ADR-001 unpacked `.obf` dev boardset, Pinned Core + Vertical Snap-Paging / Continuous Vertical Scroll, and offline Greek TTS.

### Fixed
- Requested `AUDIOFOCUS_GAIN_TRANSIENT` so background media pauses cleanly during speech and releases reliably across utterance callbacks and `stop()`/`shutdown()`.
- Fixed Continuous Vertical Scroll row height calculation to match Vertical Snap page heights.
- Persisted Greek TTS voice selection in `UserProfile` and hardened rotation state retention across Android 16+ large screens.
