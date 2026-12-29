# HermesTalk

Offline-first, Greek-first Augmentative and Alternative Communication (AAC) Android app and companion browser-based board editor for Open Board Format (`.obf` / `.obz`) files.

- **Website:** https://hermes-talk.gr
- **User Guide:** [English](https://hermes-talk.gr/guide-en.html) · [Ελληνικά](https://hermes-talk.gr/guide.html)
- **Web Editor:** https://editor.hermes-talk.gr
- **Privacy Policy:** https://hermes-talk.gr/privacy.html
- **Feedback & Releases:** [Feedback](https://feedback.hermes-talk.gr) · [GitHub Releases](https://github.com/exolon/HermesTalk/releases)

| Soft Off-White — Pinned Core & Tinted Folders | True Black OLED — Silhouette Symbol Halo |
| :---: | :---: |
| ![HermesTalk home board in Soft Off-White showing six pinned core words and teal-tinted folders](website/assets/screenshots/board-home-light.png) | ![HermesTalk home board in True Black OLED with subtle silhouette halos behind dark-ink symbols](website/assets/screenshots/board-oled-dark.png) |

<details>
<summary>More screenshots (Caregiver Settings & Edit Mode)</summary>

| Caregiver Settings | Edit Mode & Tile Editor |
| :---: | :---: |
| ![Caregiver Settings with Edit Board in the top bar, compact experience-level switcher, and grouped settings cards](website/assets/screenshots/caregiver-settings-quick.png) | ![Edit Mode with the Edit Tile sheet showing live symbol matches, 3-state visibility, photo options, and voice recording](website/assets/screenshots/edit-tile-sheet.png) |

</details>

## Highlights

- **Offline-first & privacy by design:** Zero backend servers, zero ads, and zero telemetry SDKs. Independently security-audited by Quokka (see [docs/SECURITY_SBOM.md](docs/SECURITY_SBOM.md)); Sentence History defaults OFF on fresh installs and uses `AndroidKeyStore` AES-GCM encryption when enabled.
- **Offline Greek neural voices + Android TTS:** 17 downloadable on-device Greek neural voices (Pocket TTS Greek and Supertonic 3 via `sherpa-onnx`) alongside system Android TTS for Greek and English, plus per-tile custom voice recordings.
- **Smart Greek Grammar engine:** Built-in offline Greek morphology SQLite lexicon for verb conjugation, noun/adjective cases, and gender/number agreement when building sentences.
- **Graded starter boards with fixed motor planning:** Three Greek starter levels (3×3, 4×5, 5×6) keeping six core words anchored in fixed positions across folders and levels, plus English Core + Fringe and high-contrast Car & Travel boards.
- **Five offline symbol packs & 3-way Fitzgerald Keying:** Downloadable ARASAAC Greek, Mulberry Symbols, and PiCom AI (Realistic, Cartoon, Cute) libraries with Greek/English search, one-tap board restyling, tinted folders with inline `›` chevrons, and `Accent Band` / `Full Tint` / `Off` Fitzgerald color modes.
- **Motor, eye-tracking & kiosk access:** Configurable touch activation (`On Release`, `First Touched`, `Touch & Hold`), USB-C IR eye-tracker and head-mouse hover dwell, keyguard-aligned fixed grids, 2-second Caregiver Hold Lock, Screen Pinning, and Dedicated AAC Launcher mode.
- **Open Board Format, optional Drive sync & local rollback:** Full `.obz` / `.obf` export/import (including Android "Open With"), automatic 5-snapshot local rollback ring, and opt-in Caregiver Google Drive (`drive.file`) sync with Wi-Fi-gated update checks and version history.
- **Companion client-side Web Editor:** Edit boards on desktop at [editor.hermes-talk.gr](https://editor.hermes-talk.gr), print A4 boards, sync `.obz` files with Google Drive, and convert Grid 3 (`.gridset`), TD Snap (`.sps` / `.spb`), and TouchChat (`.ce`) files locally in the browser.

## Repository Layout

| Path | Description |
| :--- | :--- |
| `android/` | Native Android communicator application (Kotlin + Jetpack Compose, offline-first). |
| `web-editor/` | Static client-side `.obf` / `.obz` board editor (Vite + React + TypeScript, hosted on Cloudflare Pages). |
| `website/` | Static public website for `hermes-talk.gr`. |
| `tools/` | Offline data pipelines and QA utilities (Greek morphology SQLite builder, overrides, TTS/board helpers). |
| `lexicon-builder/` | Compile-time Greek morphology lexicon builder assets and pipeline workspace. |
| `vocabularies/` | Greek AAC vocabulary packages and boardset assets. |
| `assets/branding/` | HermesTalk app icon, logo, and brand artwork. |
| `docs/` | Product and technical specifications (`docs/SPEC.md`, `docs/WEB_EDITOR_SPEC.md`, `docs/CHANGELOG.md`, and `docs/adr/`). |
| `.agents/` & `AGENTS.md` | Contributor and AI agent invariants, rules, and repository skills. |
| `.githooks/` | Tracked Git hooks, including the `main` branch pre-push guard. |

## Local Setup

After cloning, enable the repository's tracked Git hooks (including the `main` branch pre-push guard):

```sh
git config core.hooksPath .githooks
```

### Android App (`android/`)

Requires **JDK 17** and **Android SDK Platform 36** (`compileSdk = 36`, `buildToolsVersion = 36.0.0`, `minSdk = 26`). On first build, Gradle automatically downloads and SHA-256-verifies `sherpa-onnx-2.0.3.aar`.

```bash
cd android
./gradlew :app:testDebugUnitTest   # JVM unit tests
./gradlew :app:assembleDebug       # per-ABI debug APKs (arm64-v8a, armeabi-v7a)
```

### Web Editor (`web-editor/`)

```bash
cd web-editor
npm ci
npm run dev      # local dev server
npm run test     # Vitest suite
npm run build    # production build to dist/
```

Optional Google Drive `.obz` open/save is configured via environment variables (`VITE_GOOGLE_CLIENT_ID`, `VITE_GOOGLE_PICKER_API_KEY`; see `web-editor/.env.example`). When unset, all Google Drive controls remain hidden and the editor runs purely locally.

## Data & Symbol Licenses

### Offline Greek Morphology Lexicon

`android/app/src/main/assets/greek_morphology.db` is compiled offline via `tools/build_greek_lexicon.py` and `tools/greek_aac_overrides.json` from open linguistic datasets:

- **Kaikki.org Modern Greek Wiktionary extract (`el`):** Wiktionary contributors / Kaikki.org — licensed under **CC BY-SA 4.0** (with automatic fallback support for UniMorph Modern Greek `unimorph/ell`, **CC BY-SA 3.0**).
- **hermitdave/FrequencyWords (`content/2016/el/el_50k.txt`):** licensed under the **MIT License**.

### Optional Symbol Packs, Web Editor Symbol Search (ARASAAC) & Google Drive Sync

The web editor makes no external requests by default. External network calls occur only when you explicitly trigger an opt-in feature:

- **ARASAAC symbol search:** Queries `arasaac.org` on submission, downloads the chosen pictogram, and embeds it locally into the exported `.obz` archive.
- **Google Drive `.obz` sync (click-gated):** Uses client-side Google Identity Services (`drive.file` narrow scope) and Google Picker to open or save `.obz` files directly between your browser and your own Google Drive, with strictly in-memory OAuth tokens and zero HermesTalk backend servers.

- **ARASAAC:** Pictograms author: Sergio Palao. Origin: ARASAAC (https://www.arasaac.org). License: CC BY-NC-SA 4.0. Owner: Government of Aragón (Spain).
- **Mulberry Symbols:** Mulberry Symbols v3.6.1, Copyright 2018–2026 Steve Lee (https://mulberrysymbols.org), licensed under **CC BY-SA 4.0** (optional downloadable offline symbol pack in HermesTalk Android).

### Web Editor Multi-Format AAC Import

Client-side conversion of third-party AAC board files runs 100% locally in the browser and is lazy-loaded only when importing non-OBF/OBZ files:

- **Tested on real English exports (Greek UTF-8 verified via synthetic fixtures):** Grid 3 (`.gridset`), TD Snap (`.sps`), and TouchChat (`.ce`).
- **Experimental (not yet tested on a real export):** TD Snap (`.spb`).
- Proprietary symbols (Widgit, PCS, SymbolStix, Grid 3) are never bundled or fetched; embedded custom photos are preserved and stay intact when refilling blank tiles in HermesTalk Android (`Boards & Display → Symbol Libraries → Apply to Board`).
- **`@willwade/aac-processors`:** licensed under **GNU GPL-3.0** per the upstream `LICENSE` file (https://github.com/AACTools/AACProcessors-nodejs; note that upstream `package.json` lists `MIT`, while the shipped `LICENSE` file is GNU General Public License v3).
- **`sql.js`:** licensed under the **MIT License** (used locally in browser via self-hosted WASM for SQLite-based `.sps`/`.spb`/`.ce` files).

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for the full list of third-party libraries, fonts, and datasets.

## License

HermesTalk source code is licensed under the **GNU General Public License v3.0 (`GPL-3.0-only`)** — see [LICENSE](LICENSE) for the full text. Third-party dependencies, fonts, symbol services, and linguistic datasets remain under their respective licenses as listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Trademarks

The **HermesTalk** name and logo (`assets/branding/`) are trademarks of HermesTalk and are excluded from any code license grant.
