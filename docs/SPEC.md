# HermesTalk — Product & Technical Specification

> **Status:** Locked Baseline (ADR-001 Active)  
> **Working Name:** HermesTalk  
> **Audience:** Free, Greek-first Augmentative and Alternative Communication (AAC) for young and emerging symbol communicators.

This document is the single source of truth for HermesTalk's locked architectural and product decisions. Contributors and AI agents must read this file before planning or writing code and must **never** invent, assume, or build items listed under [Open Items](#2-open-items-do-not-assume-or-build-yet).

---

## 1. Locked Baseline Decisions

### 1.1 Architecture
- **Android Communicator (`android/`):** Pure native Android application written in **Kotlin + Jetpack Compose**, optimized for budget Android tablets and fully functional offline at runtime. Budget tablets set the **performance floor, not the feature ceiling**—optional local SQLite symbol packs and neural voices scale up cleanly on higher-spec tablets.
- **Web Editor (`web-editor/`):** €0 static client-side web application hosted on **GitHub Pages** or **Cloudflare Pages**, with **zero backend servers**. See [WEB_EDITOR_SPEC.md](WEB_EDITOR_SPEC.md) for the Phase 0 local `.obf`/`.obz` editor specification.
- **Lexicon Builder (`lexicon-builder/`):** Offline compile-time data pipeline that builds the Greek morphology SQLite lookup database from open datasets.
- **Vocabularies (`vocabularies/`):** Storage for Greek AAC board sets and vocabulary packages once clinically finalized.
- **Architecture Decision Records (`docs/adr/`):** Historical log of significant architectural decisions.

### 1.2 Navigation & Motor Planning
- **Default Layout:** **Pinned Core** vocabulary strip/region on the **left** paired with **Vertical Snap-Page Fringe** boards on the **right** (avoiding Android edge-back gestures and keeping core vocabulary undisturbed).
- **Scroll Behavior:** Vertical snap-paging is the default for fringe pages. **Continuous vertical scrolling** is strictly **opt-in per folder or profile** for rapid visual/eidetic scanners.
- **Auto-Return:** **Per-folder Auto-Return to Home** after selection, with a per-folder toggle to **stay** on the current folder for multi-item lists.
- **Orientation:** Default **landscape orientation lock** on tablets (**portrait opt-in** for phones).
- **Motor-Planning Integrity (Fixed-Slot Progressive Disclosure Masking):** Spatial coordinates of buttons/cells are sacred; hiding cells must preserve their grid coordinates and never shift neighboring cells.

### 1.3 Data Format & Vocabulary Hierarchy
- **English Terminology:**
  - **Boardset:** A single vocabulary set.
  - **Talkbook:** An optional overarching collection of Boardsets.
  - **User Profile:** Cleanly separated from vocabulary content (stores TTS voice, touch accommodations, and access settings).
- **Launch Behavior:** Default launch auto-starts straight into the active **Boardset** (<1s to voice), with an optional clinic **Hub** screen toggle.
- **Primary Format:** Native **unpacked Open Board Format (`.obf`)** files on disk and in sync storage.
- **Greek Extensions:** All HermesTalk-specific and Greek linguistic metadata must use the `ext_hermes_*` namespace inside OBF JSON payloads.
- **Import / Export:** Bundled **`.obz`** archives are used for **import and export only**, not as the live working format.
- **Normative Data Contract:** See [ADR-001](adr/001-obf-data-model.md) for the full unpacked OBF directory layout, JSON schema contract, and sync/conflict rules.
- **Day-1 Schema Hooks (Zero-Migration Phase 2 Expansion):** Reserve the following five schema hook groups from Day 1:
  1. `board_type` (`grid` | `vsd`) + optional hotspots
  2. Per-folder `auto_return` + tile action flags (`stem_no_speak`, `grammar_modifier`, `sequence_list`)
  3. `tile_style_id` + `text_position` (`above` | `below` | `hidden`) + `symbol_visibility`
  4. `layout_geometry` (`orientation_lock`, `cell_gap_dp`, `grid_padding_dp`)
  5. `profile_access` flags + stable tile UUIDs + reserved `logs/` folder for opt-in `.obl` Web Editor analytics

### 1.4 Sync & Persistence
- **Cloud Sync (User-Owned):** Client-side **Google Identity Services** using the narrow **`drive.file`** scope plus **Google Picker**, syncing unpacked `.obf` files directly to the user's own Google Drive. No HermesTalk-operated cloud storage or backend server.
- **Web Editor Persistence:** Immediate browser **IndexedDB autosave** on every edit to prevent data loss offline or across sessions.
- **Local Sync Fallback:** Local **Wi-Fi Direct HTTP fallback** served from the Android device for direct device-to-editor transfer without internet access.
- **Web Editor Converters & Print Export:** Multi-format converters (`.gridset`, `.spb`, `.touchChat`, `.obz` via `@willwade/aac-processors`) and printable PDF board exports live in the static **Web Editor**, not the Android APK.

### 1.5 Greek Morphology
- **Runtime Engine:** Offline local **SQLite lookup table** bundled with the app and built at compile time from open datasets (`lexicon-builder/`).
- **Behavior:**
  - **Invisible background agreement** (automatic grammatical agreement in the message bar without forcing cognitive load on the communicator).
  - **Opt-in long-press forms** allowing communicators or partners to explicitly select inflected word forms when enabled.

### 1.6 Symbols, Media & Speech Assets
- **Symbol Sets & Images:**
  - **Camera / device photos** for personalized vocabulary, **auto-downscaled to `<=1024px`** on import.
  - **Per-tile custom voice/sound recordings** + **attention chime**.
  - Final **default symbol pack(s)** are pending **Q09 visual and bulk-archive review** (shortlist: **PiCom AI Realistic/Cartoon/Cute**, **OpenMoji**, **ARASAAC** fallback). Phase 2 opt-in local SQLite symbol packs (**F37**) remain device-local only.
- **Speech Output (TTS):**
  - Offline **Android system TTS** by default.
  - Optional local **Piper Greek voice** for high-quality offline Greek synthesis, with live Greek offline TTS test and 1-tap voice installer via the Onboarding Wizard (**F38**) and Settings.

### 1.7 Privacy, Accessibility & Compliance
- **Offline-First & Zero-Backend Guarantee:** Zero runtime network dependency for core communication on Android; zero HermesTalk-hosted backend servers or third-party cloud storage services.
- **Zero Geolocation:** Explicit ban on **GPS/geolocation permissions** (Google Play Families Policy & GDPR Art. 8).
- **Zero Tracking/Analytics SDKs:** No external analytics, telemetry, or crash-reporting SDKs. Phase 2 usage stats are strictly **opt-in `.obl` files** analyzed inside the **Web Editor** only.
- **Accessibility Target:** Alignment with **ETSI EN 301 549 V4.1.1 (WCAG 2.2 AA)** for the caregiver UI and Web Editor.

### 1.8 Visual Design, Simplicity & Confirmed Scope
- **Visual Language:** Modern, fresh **Material 3** UI with Greek-legible typography and high figure-ground symbol contrast that never adds cognitive or sensory clutter.
- **Color Coding:** Calm **border/accent Fitzgerald Key cues** on small 12–16 cell grids (avoid full colored tile fills on small beginner grids).
- **Strict Progressive Disclosure of Settings:** The child screen shows only **Message Strip**, **Pinned Core**, **Grid Tiles**, and **subtle page dots**. Advanced toggles sit behind PIN-locked **Caregiver Presets** (`Beginner`, `Growing`, `Therapist`).
- **Confirmed v1 Core Features:**
  - Per-tile voice/sound recording + attention chime
  - Separate display label vs. spoken text + pronunciation dictionary
  - Speak-on-tap toggle + allow duplicate taps
  - `<=1024px` photo downscaling on import
  - Sentence history ("Say Again") + favorites + text export
  - Explore Mode for hidden tiles
  - Reusable button style presets
  - Web Editor printable PDF boards
  - Calm Fitzgerald border cues
  - Per-folder Auto-Return
  - Word-by-word spoken strip highlighting
  - Flexible text/symbol layout (`text above` vs. `below`)
  - 180-degree flip / fullscreen banner
  - Undo Clear + Stop Speech
  - Android core survival plumbing (gesture exclusion + Audio Focus)
  - Locked Greek Partner Coaching guide
  - **F38:** First-Run Setup & Onboarding Wizard (5-step caregiver flow with live Greek offline TTS test + 1-tap voice installer; skippable, re-launchable anytime, and 100% mirrored in Settings with zero wizard-only state)
- **Confirmed Phase 2 (Do Not Build in v1):**
  - **F37:** Opt-in single-file SQLite 256px WebP + keyword-index offline symbol packs via GitHub Releases (device-local only, with size/free-space/Wi-Fi UI)
  - Message banking
  - Expressive sound-effect macros
  - Single-tile visual countdown ring
  - Global ARASAAC diversity tinting
  - Web Editor `.obl` usage heatmaps
  - WhatsApp / Viber share
  - CVI preset + auditory preview
  - Caregiver-drawer manual Context Switcher (zero GPS)
- **Explicitly Rejected (Never Build):**
  - Shake-to-clear strip
  - Wear OS / IoT controls
  - GPS / geofencing auto-switch

---

## 2. Open Items (Do Not Assume or Build Yet)

The following items are intentionally undecided. **Do not assume answers, hardcode placeholders as final truth, or build features depending on these until explicitly resolved and moved to Section 1:**

1. **Starter Greek Vocabularies & Grid Levels:** Core/fringe word selection and progression levels (pending Athena, D01).
2. **Default Symbol Library Selection & Bulk Archive Verification:** Visual and bulk-archive review of shortlist candidates (Q09, D04).
3. **Greek UI Label for "Boardset":** English terminology is locked as **Boardset** / **Talkbook**; Greek UI label is pending Athena (D04).
4. **Clinical Toggles Pending SLP Review (Athena, D03/D08/D09):** Constant Time Delay audio, opt-in T2L expanding Greek text, GLP multi-scale stem tiles & next-word grammar modifiers, `<=15s` audio-slice tiles, VSD photo hotspot priority, and Greek auto-inflection defaults.
5. **Open-Source Code License & Procurement Criteria:** MIT / Apache 2.0 vs. GPLv3 / AGPLv3 and institutional/ministry procurement criteria (Q11, D07).
6. **Hands-on Benchmark of `milato.gr/app`:** Direct evaluation of existing Greek AAC workflow/UX patterns (Q15, D05).
