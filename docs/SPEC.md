# HermesTalk — Product & Technical Specification

> **Status:** Locked Baseline (Bootstrap)  
> **Working Name:** HermesTalk  
> **Audience:** Free, Greek-first Augmentative and Alternative Communication (AAC) for young and emerging symbol communicators.

This document is the single source of truth for HermesTalk's locked architectural and product decisions. Contributors and AI agents must read this file before planning or writing code and must **never** invent, assume, or build items listed under [Open Items](#open-items-do-not-assume-or-build-yet).

---

## 1. Locked Baseline Decisions

### 1.1 Architecture
- **Android Communicator (`android/`):** Pure native Android application written in **Kotlin + Jetpack Compose**, optimized for budget Android tablets and fully functional offline at runtime.
- **Web Editor (`web-editor/`):** €0 static client-side web application hosted on **GitHub Pages** or **Cloudflare Pages**, with **zero backend servers**.
- **Lexicon Builder (`lexicon-builder/`):** Offline compile-time data pipeline that builds the Greek morphology SQLite lookup database from open datasets.
- **Vocabularies (`vocabularies/`):** Storage for Greek AAC board sets and vocabulary packages once clinically finalized.
- **Architecture Decision Records (`docs/adr/`):** Historical log of significant architectural decisions.

### 1.2 Navigation & Motor Planning
- **Default Layout:** **Pinned Core** vocabulary strip/region paired with **Horizontal Snap-Page** fringe boards.
- **Scroll Behavior:** Horizontal snap-paging is the default for fringe pages. **Vertical continuous scroll** is strictly **opt-in per folder only**.
- **Motor-Planning Integrity:** Spatial coordinates of buttons/cells are sacred; hiding cells must preserve their grid coordinates and never shift neighboring cells.

### 1.3 Data Format
- **Primary Format:** Native **unpacked Open Board Format (`.obf`)** files on disk and in sync storage.
- **Greek Extensions:** All HermesTalk-specific and Greek linguistic metadata must use the `ext_hermes_*` namespace inside OBF JSON payloads.
- **Import / Export:** Bundled **`.obz`** archives are used for **import and export only**, not as the live working format.

### 1.4 Sync & Persistence
- **Cloud Sync (User-Owned):** Client-side **Google Identity Services** using the narrow **`drive.file`** scope plus **Google Picker**, syncing unpacked `.obf` files directly to the user's own Google Drive. No HermesTalk-operated cloud storage or backend server.
- **Web Editor Persistence:** Immediate browser **IndexedDB autosave** on every edit to prevent data loss offline or across sessions.
- **Local Sync Fallback:** Local **Wi-Fi Direct HTTP fallback** served from the Android device for direct device-to-editor transfer without internet access.

### 1.5 Greek Morphology
- **Runtime Engine:** Offline local **SQLite lookup table** bundled with the app and built at compile time from open datasets (`lexicon-builder/`).
- **Behavior:**
  - **Invisible background agreement** (automatic grammatical agreement in the message bar without forcing cognitive load on the communicator).
  - **Opt-in long-press forms** allowing communicators or partners to explicitly select inflected word forms when enabled.

### 1.6 Symbols, Media & Speech Assets
- **Symbol Sets & Images:**
  - **ARASAAC** (CC BY-NC-SA)
  - **Mulberry** (CC BY-SA)
  - **Camera / device photos** for personalized vocabulary
- **Speech Output (TTS):**
  - Offline **Android system TTS** by default
  - Optional local **Piper Greek voice** for high-quality offline Greek synthesis

### 1.7 Privacy, Offline-First & Zero-Backend Guarantee
- Zero runtime network dependency for core communication on Android.
- Zero HermesTalk-hosted backend servers, external analytics, telemetry SDKs, or third-party cloud storage services.

---

## 2. Open Items (Do Not Assume or Build Yet)

The following items are intentionally undecided. **Do not assume answers, hardcode placeholders as final truth, or build features depending on these until explicitly resolved and moved to Section 1:**

1. **Starter Greek Vocabularies:** Content, core/fringe word selection, and progression levels are pending clinical review by Greek SLPs/specialists.
2. **Final Multi-Set Naming:** Final naming conventions for multiple vocabulary sets/levels have not been locked.
3. **Institutional Endorsement Requirements:** Any branding, attribution, compliance, or clinical endorsement requirements from partner institutions are not yet defined.
