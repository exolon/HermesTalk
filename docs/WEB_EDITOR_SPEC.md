# HermesTalk Web Board Editor — Phase 0 Specification (`F56`)

> **Status:** Draft for Review (Phase 0 — Local `.obf`/`.obz` Round-Trip MVP)  
> **Scope:** `/web-editor` static client-side application  
> **Related Docs:** [SPEC.md](SPEC.md) · [ADR-001](adr/001-obf-data-model.md) · [SECURITY_SBOM.md](SECURITY_SBOM.md)  
> **Audited Android Baseline:** `v1.9.2` (Build 45, `main@eeb72cd`)

---

## 1. Stack, Architecture & Cloudflare Pages Deployment

### 1.1 Tech Stack & Codebase Rules
- **Location:** `/web-editor` inside `exolon/HermesTalk` (no separate repo).
- **Runtime:** `Vite` + `React` + `TypeScript` (`strict: true`, `noUncheckedIndexedAccess: true`).
- **Modularity Guardrail:** Keep pure business logic (`.obz`/`.obf` codec, grid mutations, image math, IndexedDB persistence, i18n) strictly separated from React UI components. Target `< 400` lines per non-UI module; split before `500` lines.
- **Zero Backend & Privacy Guarantee:** Zero backend servers, zero OAuth in Phase 0, zero analytics/telemetry SDKs, zero cookies, and zero third-party font/CDN runtime requests (system/bundled fonts only). All parsing, image processing, autosave, and ZIP export run 100% locally in the browser.

### 1.2 Cloudflare Pages Hosting
- **Target Origin:** `https://editor.hermes-talk.gr`
- **Cloudflare Pages Project Settings:**
  - **Source:** Git-connected to `exolon/HermesTalk`
  - **Root directory:** `web-editor`
  - **Build command:** `npm run build`
  - **Build output directory:** `dist`
  - **Build watch paths:** `web-editor/*`
- **Routing & Relative Assets:**
  - Use **hash routing** (`#/`) and Vite `base: './'` so all JS/CSS/icon assets resolve cleanly on both `https://editor.hermes-talk.gr` and Cloudflare Pages preview URLs (`*.pages.dev`) without server-side rewrite rules.
- **Node Version & Reproducible Installs:** Pin the Node LTS version in `web-editor/.nvmrc` (matching Cloudflare Pages `NODE_VERSION`) and require clean `npm ci` with zero peer-dependency workarounds (no `--legacy-peer-deps`).
- **Public Bundle Secret Rule:** Even while `exolon/HermesTalk` is a private repository, everything built into `web-editor/dist/` is served publicly on the open web. **Never** commit or inject secrets, API keys, or private tokens into `/web-editor` source or build env vars.

### 1.3 Proposed Minimal npm Dependencies (Phase 0)

| Package | Approx. Version | Role |
| :--- | :--- | :--- |
| **Runtime** | | |
| `react`, `react-dom` | `^19.0.0` | Component UI & rendering |
| `fflate` | `^0.8.2` | Lightweight (~8 KB gzipped), zero-dep ZIP read/write with raw `Uint8Array` entry access |
| `idb` | `^8.0.1` | Tiny (~1.2 KB gzipped) Promise wrapper over native IndexedDB (stores binary blobs directly) |
| `lucide-react` | `^1.96.0` | Tree-shakeable SVG editor icons (zero external icon font) |
| `@dnd-kit/core` | `^6.3.1` | Pointer + WCAG-accessible keyboard drag-and-drop for tile swap/shift |
| **Dev & Test** | | |
| `vite`, `@vitejs/plugin-react` | `^8.4.5` / `^6.4.0` | Dev server & static production bundler |
| `typescript` | `^5.8.3` | Strict static type checking (pinned `<6.1` for `typescript-eslint` peer compatibility) |
| `@types/react`, `@types/react-dom` | `^19.0.0` | React TypeScript definitions |
| `vitest` | `^5.1.2` | Fast unit & `.obf`/`.obz` round-trip test runner |
| `fake-indexeddb` | `^6.2.9` | Deterministic IndexedDB autosave & draft-recovery tests in Vitest |
| `eslint`, `typescript-eslint`, `eslint-plugin-react-hooks` | `^10.17.0` / `^8.77.0` / `^7.1.1` | Static linting |

> **Zero extra cropper library:** The 1:1 square cropper and `<= 1024px` WebP downscaler use native browser `createImageBitmap` / `<canvas>` + pure TypeScript crop math mirroring Android's `ImageImportMath.kt`.

---

## 2. Lossless `.obf` / `.obz` Round-Trip Contract (Normative)

The Web Editor must round-trip real `.obz` exports produced by HermesTalk Android (`ObzArchiveManager.kt` + `ObzSoundAssetHelper.kt`) with **zero silent data loss**.

### 2.1 ZIP Archive Structure & Security Guards

| ZIP Path | Role in HermesTalk Android `.obz` | Phase 0 Handling |
| :--- | :--- | :--- |
| `manifest.json` | `open-board-manifest-0.1` + `ext_hermes_boardset` | Parse, update `root` & `paths.*` for edited boards/images, preserve unknown keys |
| `styles.json` | `StyleCatalog` (`schema_version: "0.1"`, `styles` map) | Parse & preserve verbatim (seed default Fitzgerald catalog for new boardsets) |
| `boards/<id>.obf` | One `open-board-0.1` JSON file per board (home, folders, pinned core) | Parse, edit, serialize with unknown-key preservation; keep `load_board.path` aligned |
| `images/<name>.<ext>` | Embedded custom photos (`photo_<sha256_16>.webp`) and exported pack symbols (`sym_<pack>_<id>.<ext>`; `.webp`, `.png`, `.jpg`, `.jpeg`, `.svg`, `.svgz`) | Render in UI; pass through byte-for-byte unless replaced or orphaned by explicit removal |
| `sounds/<name>.<ext>` | Embedded custom tile voice clips (`rec_<12hex>.m4a`, `.wav`, `.mp3`, `.ogg`, `.aac`) | Pass through **byte-for-byte**; keep `ObfSound` entries & `manifest.paths.sounds` intact |
| *(any other ZIP entry)* | Unrecognized metadata, third-party files, or future `pronunciations.json` / `logs/*` | Pass through **byte-for-byte** on `.obz` export |

**Import Security Guards (mirroring `ZipSecurityGuard.kt`):**
- Enforce all bounds inside `fflate`'s pre-inflate inspection/filter hook **before inflating** entry data:
  - Reject any ZIP entry with blank name, null byte (`\u0000`), leading `/` or `\`, drive qualifier (`:`), or `..` path traversal segment.
  - Enforce `MAX_ZIP_ENTRIES = 2_000` and `MAX_UNCOMPRESSED_BYTES = 250 * 1024 * 1024` (`250 MB`) using entry header sizes prior to decompression and verified again on decompressed byte counts.
- Export strictly normalized relative POSIX paths (`boards/...`, `images/...`, `sounds/...`) with no leading slash.
- **Safe SVG Rendering & Memory Hygiene:** Render all imported `.svg` / `.svgz` and raster assets strictly via `<img src={blobUrl}>` (never inline SVG DOM injection / `dangerouslySetInnerHTML`) to eliminate SVG script-execution XSS, and revoke object URLs (`URL.revokeObjectURL`) on board swap or unmount.

### 2.2 Complete Audited JSON Schema & Extension Keys

#### A. `manifest.json` (`BoardManifest`)
- **Standard fields:** `format` (`"open-board-manifest-0.1"`), `root`, `paths.boards`, `paths.images`, `paths.sounds`.
- **Extension key:**
  - `ext_hermes_boardset`: `{ schema_version, revision, updated_at, device_id, default_locale }` (increment `revision` and refresh UTC `updated_at` on export while preserving `schema_version`, `device_id`, and unknown sub-keys).

#### B. Board-Level `.obf` (`ObfBoard`)
- **Standard fields:** `format` (`"open-board-0.1"`), `id`, `locale`, `name`, `buttons[]`, `grid` (`{ rows, columns, order }`), `images[]` (`{ id, path?, content_type?, width?, height? }`), `sounds[]` (`{ id, path?, content_type?, duration? }`).
- **Extension keys (`8` keys, all `ext_hermes_*`):**
  1. `ext_hermes_board_type`: `"grid" | "vsd"` (default `"grid"`)
  2. `ext_hermes_pinned_core_board_id`: `string | null` (e.g. `"starter-core-el-v1"`, `"starter-core-en-v1"`, or custom core ID)
  3. `ext_hermes_paging_mode`: `"vertical_snap" | "horizontal_snap" | "vertical_scroll"` (default `"vertical_snap"`)
  4. `ext_hermes_page_rows`: `number | null` (rows per page; total `grid.rows = page_rows * page_count`)
  5. `ext_hermes_auto_return`: `"inherit" | "always" | "never"` (default `"inherit"`)
  6. `ext_hermes_context_tags`: `string[]`
  7. `ext_hermes_layout_geometry`: `{ cell_gap_dp: number, grid_padding_dp: number } | null` (keyguard fixed defaults: `8` / `12`; starter/empty defaults: `8` / `10`)
  8. `ext_hermes_vsd_hotspots`: `Array<{ button_id: string, polygon: number[][] }> | null`

#### C. Button-Level `.obf` (`ObfButton`)
- **Standard fields:** `id`, `label`, `vocalization`, `image_id`, `sound_id`, `load_board` (`{ id?, path?, name? }`), `action`, `actions`, `background_color`, `border_color`.
- **Extension keys (`14` keys — `8` `ext_hermes_*` + `6` `ext_hermestalk_*`):**
  1. `ext_hermes_style_id`: `"fitzgerald_verb" | "fitzgerald_noun" | "fitzgerald_pronoun" | "fitzgerald_social" | "fitzgerald_descriptor" | "fitzgerald_question" | "fitzgerald_folder" | "custom_color" | null`
  2. `ext_hermes_visibility`: `"visible" | "hidden_slot" | "text_only"`
  3. `ext_hermes_text_position`: `"inherit" | "above" | "below" | "hidden"`
  4. `ext_hermes_grammar`: `{ lemma?, pos?, gender?, number?, case?, person?, lock_form? } | null`
  5. `ext_hermes_behavior`: `{ kind?, speak_on_tap?, delay_ms?, modifier_op?, sequence_items?, countdown_sec? } | null` (`kind` values in Android: `"word"`, `"folder"`, `"chime"`, `"launch_app"`, plus reserved `"glp_stem"`, `"grammar_modifier"`, `"sequence_list"`, `"countdown_tile"`, `"audio_slice"`)
  6. `ext_hermes_tile_action`: `"speak_text" | "sound_effect" | "system_macro" | "open_app" | null`
  7. `ext_hermes_action_payload`: `string | null` (SFX: `"laugh" | "cheer" | "sigh_oops" | "drumroll" | "attention_chime"`; Macros: `"battery_level" | "current_time"`; App launch: Android package name)
  8. `ext_hermes_timer_seconds`: `number | null`
  9. `ext_hermestalk_hidden`: `boolean | null`
  10. `ext_hermestalk_symbol_pack`: `string | null`
  11. `ext_hermestalk_symbol_id`: `string | null`
  12. `ext_hermestalk_icon_key`: `string | null` (bundled Android vector drawable name without `drawable/` prefix, e.g. `"sym_water"`)
  13. `ext_hermestalk_launch_package`: `string | null`
  14. `ext_hermestalk_stay_in_folder`: `boolean` (default `false`)

### 2.3 Mandatory Preservation & Synchronization Invariants
1. **Unknown JSON Keys Verbatim:** Every parsed JSON object (`manifest`, `manifest.paths`, `ext_hermes_boardset`, `styles.json`, `board`, `grid`, `button`, `load_board`, `image`, `sound`, `ext_hermes_grammar`, `ext_hermes_behavior`, `ext_hermes_layout_geometry`) must retain its raw unknown keys in a sidecar/passthrough map and merge them back verbatim on export.
2. **Binary Asset Passthrough:** Unmodified `images/*`, all `sounds/*` (custom voice clips), and all unrecognized ZIP entries must export byte-for-byte identical to the input archive.
3. **Stable IDs & Motor-Planning Coordinates:**
   - Never mutate an existing board or button `id` or existing `load_board.path` on label rename, move, or re-export. Generate new IDs as `btn_<12char>` and `board_<12char>` (using `crypto.randomUUID()` hex segments, matching `BoardsetEditorEngine`) — never derived from `label`.
   - Preserve explicit `null` cells in `grid.order` and never compact/reflow coordinates on hide or delete.
   - Keep Pinned Core (`ext_hermes_pinned_core_board_id`) edits isolated from the Fringe grid (no cross-region drag-drop).
4. **Dual Hidden-Slot Sync & Action Passthrough:** Android's `ObzArchiveManager.materializeImport()` reads `ext_hermestalk_hidden` first and falls back to `ext_hermes_visibility == "hidden_slot"`. When toggling hidden state in the Web Editor, always synchronize **both** `ext_hermestalk_hidden` (`true` / `false`) and `ext_hermes_visibility` (`"visible" | "hidden_slot" | "text_only"` — preserving `"text_only"` when un-hiding if set, or transitioning `"visible" <-> "hidden_slot"`). Pass through `ext_hermes_tile_action`, `ext_hermes_action_payload`, `ext_hermestalk_launch_package`, and `ext_hermes_timer_seconds` completely unchanged in Phase 0.
5. **Virtual Built-In Drawables (`drawable/sym_*`) & Symbol-Pack Refs:** Starter tiles reference 23 bundled Android vector drawables via `board.images[].path = "drawable/sym_*"` and `button.ext_hermestalk_icon_key = "sym_*"`, and pack-assigned tiles carry `ext_hermestalk_symbol_pack` + `ext_hermestalk_symbol_id`.
   - **Preview strategy:** Render virtual `drawable/sym_*` tiles in the browser using a clean neutral icon placeholder (or optional public-only static SVG preview copies under `web-editor/public/`); **never** zip virtual `drawable/sym_*` entries as new `images/` files in exported `.obz` archives unless the caregiver replaces the tile's image.
   - If the caregiver does **not** change a tile's image, preserve `image_id`, `board.images[]` entry (including `drawable/*`), and all three `ext_hermestalk_*` symbol/icon keys untouched.
   - If the caregiver **replaces** a tile's image with a local uploaded/pasted photo, clear `ext_hermestalk_symbol_pack`, `ext_hermestalk_symbol_id`, and `ext_hermestalk_icon_key` (matching `BoardsetEditorEngine.assignLocalPhotoToTile`) so Android displays the new photo immediately on re-import.
6. **Fitzgerald Color Parity:** When selecting a Fitzgerald preset, write both `ext_hermes_style_id` and the matching OBF `background_color` / `border_color` hex values from Android's `FitzgeraldPresets.kt` (and `#FFFFFF` + custom `#RRGGBB` for `custom_color`).

### 2.4 Known Drift Between `ADR-001` and Current Android Implementation
Implementers of `/web-editor` must follow the **current Android wire contract** above; these known ADR-001 discrepancies are documented here for reference (do not modify `/android` in Phase 0):
- **Dual namespace:** ADR-001 specifies `ext_hermes_*` only; Android also persists 6 `ext_hermestalk_*` keys and 3 newer `ext_hermes_*` action/timer keys (`ext_hermes_tile_action`, `ext_hermes_action_payload`, `ext_hermes_timer_seconds`) plus `BehaviorKind.LAUNCH_APP`.
- **ZIP asset paths:** ADR-001 shows `assets/images/` and `assets/sounds/`; Android `.obz` export writes top-level `images/` and `sounds/` (and virtual `drawable/sym_*` paths for bundled vectors).
- **Hidden-slot dual flag:** Android dual-writes `ext_hermestalk_hidden` alongside `ext_hermes_visibility`.
- **Workspace container files:** Android exports `manifest.json` + `styles.json` in `.obz`; `talkbook.json` and `pronunciations.json` are not emitted by Android today (on-device storage uses `my_boards_index.json` and `tile_symbol_overrides.json`).
- **ID format:** Android mixes slug IDs (`starter-core-el-v1`, `el-h-water`, `custom-home`) and `btn_<12char>` / `board_<12char>` rather than strict UUIDv4; treat `id` as an opaque string.
- **Layout geometry defaults:** `GridGeometryPolicy` uses `grid_padding_dp: 12` (keyguard fixed), while starter/empty builders emit `grid_padding_dp: 10`. Preserve whatever value the imported board declares.

> **Non-blocking `/android` follow-ups (tracked for a future Android/docs cleanup PR — do not modify `/android` during Web Editor Phase 0):**
> 1. Reconcile `docs/adr/001-obf-data-model.md` with current Android `.obz` paths (`images/`, `sounds/`, `drawable/sym_*`), dual `ext_hermestalk_*` keys, `ext_hermes_tile_action` / `action_payload` / `timer_seconds`, and `my_boards_index.json`.
> 2. Update the stale `"File exceeds 50 MB size limit."` exception message in `ObzArchiveManager.readBoundedBytes` to match `ZipSecurityGuard.MAX_UNCOMPRESSED_BYTES` (`250 MB`).
> 3. Align `EmptyBoardBuilder` / `GreekStarterBuilderDsl` `grid_padding_dp` (`10`) with `GridGeometryPolicy.KEYGUARD_OUTER_PADDING_DP` (`12`), if desired.

---

## 3. Phase 0 Functional Scope (In Scope)

### 3.1 Open or Create Boardset
- **Import from Disk:** Open a `.obz` archive or single `.obf` file via file picker or drag-and-drop onto the landing area. Validate ZIP security limits and display a concise summary (board count, tile count, language, preserved audio clips) or actionable bilingual error message on invalid/unsafe files.
- **Create Blank / Starter Boardset:**
  - Choose language (`EL` Greek or `EN` English), title, grid dimensions (`2–8` rows × `2–8` columns), and optional **Pinned Core rail** (`2×3` default core board matching Android's `GreekStarterBuilderDsl` / `StarterEnglishCoreFringe` structure, or empty core).
  - Option to start completely blank (matching `EmptyBoardBuilder`) or with a small editable sample starter grid (non-clinical convenience starter; does not lock Open Item #1).

### 3.2 Visual Grid, Core Rail & Folder Editor
- **Layout Preview:** Side-by-side Pinned Core rail (when present on the boardset) + active Fringe board grid, plus folder breadcrumb bar and multi-page tabs (`Page 1`, `Page 2`, `+ Add Page`, prune empty trailing page).
- **Tile Operations (Motor-Planning Safe):**
  - **Add tile / folder** at any empty `(row, col)` cell.
  - **Edit tile** in a side inspector / modal: `label`, optional spoken `vocalization`, Fitzgerald color preset (`Default`, `Verb`, `Noun`, `Person/Pronoun`, `Social`, `Descriptor`, `Folder`, `Question`, `Custom #RRGGBB`), `Hide / Reveal` toggle (fixed-slot masking), folder link picker (`None`, link to existing board, or create new child board inheriting grid columns/page rows & pinned core reference).
  - **Delete tile / folder:** Clears only that `(row, col)` to `null` (neighbors never shift). Deleting a folder recursively prunes unreferenced child sub-boards while protecting root and pinned core boards (matching `BoardsetEditorEngine.deleteTile`).
  - **Reorder (`Swap` / `Shift`):** Toggle between **Swap** (default, keeps untouched coordinates fixed) and **Shift** (insert-and-shift in reading order, growing by one page if overflowing), matching `GridReorderEngine.kt`. Includes in-session **Undo / Redo** (min 25 steps) and keyboard-accessible Move/Swap controls.
- **Preserved Metadata Badges:** Display subtle non-destructive indicators on tiles that have custom audio (`sound_id`), built-in Android icons (`drawable/sym_*`), or special actions (`sound_effect`, `system_macro`, `open_app`, `timer_seconds`) so caregivers know those Android features remain safely attached.

### 3.3 Local Image Import, 1:1 Cropper & Budget-Tablet Downscaling
- **Three Input Paths:** File picker (`image/*`), drag-and-drop image file directly onto a tile or inspector dropzone, and clipboard paste (`Ctrl+V` / `Cmd+V` while a tile is selected or inside the tile inspector).
- **1:1 Square Cropper & Processing (Matching `ImageImportMath.kt` / `LocalPhotoStore.kt`):**
  - Interactive square crop preview with zoom (`1×` to `4×`) and pan (`X`/`Y` drag + keyboard arrow nudges).
  - Respect EXIF orientation by decoding via `createImageBitmap(file, { imageOrientation: 'from-image' })`.
  - Downscale cropped square to **`<= 1024 × 1024 px`** (never upscale smaller images).
  - Request WebP quality `0.88` from `canvas.toBlob(..., 'image/webp', 0.88)`, then derive **both** the exported filename extension and `ObfImage.content_type` strictly from the actual `blob.type` returned by the browser (`image/webp` -> `.webp`, `image/png` -> `.png`, `image/jpeg` -> `.jpg`), compute the 16-hex-char SHA-256 prefix via `crypto.subtle.digest`, and save as `images/photo_<sha256_16>.<ext>` (updating `board.images`, `manifest.paths.images`, and `button.image_id`, and clearing replaced `ext_hermestalk_symbol_*` / `ext_hermestalk_icon_key` fields).

### 3.4 IndexedDB Autosave & Draft Recovery
- Persist the active workspace (`manifest`, `styles`, `boards`, binary asset map, passthrough ZIP entries, dirty flag, timestamp, source filename) in browser IndexedDB (`hermestalk-web-editor-v1`) using debounced writes (`<= 500 ms` after any edit) so page refreshes or browser crashes lose zero work.
- On app load, if an autosaved draft exists, offer **Resume Draft** or **Discard & Start Fresh**.
- Before loading a new `.obz`/`.obf` or creating a new boardset when an unsaved dirty draft is open, prompt for explicit confirmation (with a quick **Export `.obz` first** action).

### 3.5 Bilingual UI (`EL`/`EN`), Theme & Accessibility
- **Bilingual Caregiver UI:** Complete Greek (`EL`) and English (`EN`) UI strings with 1-click switcher (defaulting to browser language, persisted in `localStorage`). Use `Board` / `Πίνακας` in caregiver UI (respecting Open Item #3).
- **Theme:** Light and Dark modes following `prefers-color-scheme` with manual toggle, using HermesTalk's calm palette and Fitzgerald border/accent tokens (`Color.kt` / `FitzgeraldPresets.kt`).
- **Accessibility Baseline (WCAG 2.2 AA / ETSI EN 301 549 V4.1.1):**
  - Full keyboard operability (roving focus across grid cells, keyboard tile swap/shift, focus-trapped dialogs with `Escape` close, focus restoration).
  - Visible high-contrast focus outlines (`>= 2px`, `>= 3:1` contrast), `>= 4.5:1` text contrast, `>= 44×44 px` minimum interactive target size.
  - Semantic landmarks, localized `aria-label`s, polite `aria-live` status announcements (save, undo, reorder, export), and `prefers-reduced-motion` compliance.

### 3.6 Client-Side Export & Automated Verification (Vitest)
- **Export `.obz`:** Generates a valid ZIP archive ready for direct import into HermesTalk Android (`manifest.json`, `styles.json`, `boards/*.obf`, referenced `images/*`, all `sounds/*`, and passthrough entries), triggering browser download (`<boardset-slug>.obz`).
- **Export `.obf`:** Exports the currently active single board as standalone `<board-slug>.obf` JSON.
- **Required Vitest Suites:**
  1. `.obz` & `.obf` lossless round-trip preserving all `14` button + `8` board + `1` manifest extension keys.
  2. Unknown JSON key preservation at manifest, `styles.json`, board, grid, button, image, sound, `load_board`, `ext_hermes_grammar`, and `ext_hermes_behavior` levels.
  3. Byte-for-byte ZIP passthrough of `.m4a` sound clips, unedited images, and arbitrary extra ZIP files.
  4. ZIP security guard tests (Zip-Slip `../`, absolute paths, drive letters, null bytes, `> 2,000` entries, `> 250 MB` cap).
  5. Grid motor-planning tests (add, hide/reveal dual-flag sync, delete with unreferenced child pruning, Swap & Shift reorder, Pinned Core boundary isolation, multi-page slicing & trailing-page prune).
  6. Image crop & downscale math (`<= 1024px`, no upscale, zoom `1–4×`, pan bounds).
  7. IndexedDB autosave, reload recovery, and dirty-draft overwrite guard (`fake-indexeddb`).

---

## 4. Phased Roadmap & `Q14` Google Drive Sync Split

- **Phase 1–2 (shipped in `v0.2.0`–`v0.4.2`):** Opt-in ARASAAC pictogram search & `F13` skin/hair tinting, `Ctrl+K` Greek-normalized global search, printable A4 board & cutout PDF export, and lazy client-side multi-format AAC converters via `@willwade/aac-processors` (`.gridset`, `.sps`, `.ce`, experimental `.spb`) + `sql.js` WASM.
- **Phase 3A — Single-`.obz` Google Drive Open/Save (`Q14`, shipped in `v0.5.0`, gated behind `VITE_GOOGLE_*` env vars):**
  - Direct client-side open/save of single `.obz` archives (and open-as-copy for `.obf`) via Google Identity Services (`drive.file` narrow scope) + Google Picker (**My Drive** and **Shared with me** tabs), immediately compatible with HermesTalk Android's SAF `.obz` import/export.
  - Zero backend, zero Google network requests until user click, in-memory-only access tokens with `401` re-auth retry, optimistic conflict resolution (`Reload` / `Save copy` / `Overwrite`), and graceful hidden UI when `VITE_GOOGLE_CLIENT_ID` / `VITE_GOOGLE_PICKER_API_KEY` are unset.
  - **Third-party cookie note:** Google Picker's embedded `docs.google.com` iframe requires third-party cookies to be allowed (Private/Incognito windows or strict cookie blockers show Google's cookie prompt), while local `.obz`/`.obf` editing remains 100% cookie-free.
- **Phase 3B (deferred):** Unpacked Google Drive folder sync (`manifest.json`, per-board `.obf`, content-hashed `assets/images/` & `assets/sounds/`, per-board `conflicts/`), `logs/` `.obl` usage analytics heatmaps (`F15`), multi-profile/caseload switching (`F69`), Android companion Drive sync, and local Wi-Fi Direct HTTP fallback.
- **Later:** `F86` Web Board Studio AI prompt bridge; VSD polygon hotspot editing; SLP-gated clinical behavior editors (`glp_stem`, `grammar_modifier`, `delay_ms`, `audio_slice`, `sequence_list` — Open Item #4).

---

## 5. Phase 0 Acceptance Gate

Phase 0 is complete only when **both** automated Vitest checks and the following real-hardware round-trip pass cleanly:

1. **Export from Android:** Export a real customized boardset (containing Greek tiles, folders, hidden slots, symbol-pack artwork, bundled vector drawables, and at least one custom `.m4a` tile voice recording) as `.obz` from HermesTalk on the Pixel Tablet.
2. **Open in Browser:** Load the `.obz` into `https://editor.hermes-talk.gr` (or local Vite preview). Confirm all boards, Pinned Core, folders, pages, hidden slots, images, and audio/action badges display accurately with zero console errors.
3. **Edit in Browser:**
   - Edit **5 tiles** (change display labels, custom `vocalization`, Fitzgerald color presets, hide/reveal one tile, and Swap/Shift two tiles).
   - Paste an image from clipboard (`Ctrl+V`), crop 1:1 in the cropper, and assign it to a tile (verify output `<= 1024px` WebP).
   - Add a **new folder** with tiles inside it and add a **second page** on a board.
   - Reload the browser tab once mid-edit and confirm IndexedDB draft recovery restores all edits intact.
4. **Export & Re-Import on Android:** Export the edited `.obz` from the Web Editor and import it back into HermesTalk on the Pixel Tablet.
5. **Verify on Pixel Tablet:**
   - All 5 tile edits, the pasted/cropped photo, the new folder, and the second page appear and speak correctly.
   - Untouched tiles keep their exact `(page, row, col)` motor-planning coordinates, hidden slots, Fitzgerald colors, and bundled/pack symbols.
   - The previously recorded custom `.m4a` tile voice clip still plays back cleanly.
   - Existing `ext_hermes_*` / `ext_hermestalk_*` metadata (actions, timers, `stay_in_folder`, grammar) survives intact.
