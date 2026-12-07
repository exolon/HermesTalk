# ADR-001: Unpacked Open Board Format (`.obf`) Data Model & Sync Contract

> **Status:** Accepted (v0.1 — Pre-Clinical Freeze)  
> **Applies To:** `/android`, `/web-editor`, `/lexicon-builder`  
> **Related Spec:** [SPEC.md](../SPEC.md)

---

## 1. Context & Decision

HermesTalk requires an offline-first, zero-backend data model shared identically across the Android communicator (`/android`), the static client-side Web Editor (`/web-editor`), and the compile-time Greek lexicon pipeline (`/lexicon-builder`).

We adopt **native unpacked Open Board Format (`open-board-0.1`)** and **`open-board-manifest-0.1`** as the live storage and sync format on disk and in user-owned Google Drive (`drive.file` scope). Bundled **`.obz`** archives are used strictly for **import and export**, never as the live working format.

All HermesTalk-specific and Greek linguistic extensions are isolated under the **`ext_hermes_*`** namespace inside standard OBF JSON payloads, preserving compatibility with standard OBF tooling.

We strictly separate three domain concepts:
1. **Talkbook:** An optional overarching collection of Boardsets.
2. **Boardset:** A single vocabulary set (contains `manifest.json`, boards, styles, pronunciations, and media assets).
3. **User Profile:** Device and communicator access settings (TTS voice, Caregiver Preset tier, touch accommodations, and access flags), stored independently of vocabulary content.

---

## 2. Directory Layout (Synced vs. Device-Local)

### 2.1 Synced Workspace Root (Google Drive `drive.file` / Wi-Fi Direct)

```text
<workspace_root>/
├── talkbook.json
├── profiles/
│   └── <profile_uuid>.json
└── boardsets/
    └── <boardset_uuid>/
        ├── manifest.json
        ├── styles.json
        ├── pronunciations.json
        ├── boards/
        │   └── <board_uuid>.obf
        ├── assets/
        │   ├── images/
        │   │   └── <sha256_16>.webp
        │   └── sounds/
        │       └── <sha256_16>.m4a
        └── logs/                         # Reserved empty dir for Phase 2 opt-in .obl shards
```

- **`talkbook.json`** *(optional container)*:
  - `schema_version` (`string`, e.g. `"0.1"`)
  - `active_boardset_id` (`string`, UUIDv4)
  - `boardsets[]` (`Array<{ id, name, path }>`)
- **`profiles/<profile_uuid>.json`**:
  - **TTS:** `tts.engine` (`"android_system" | "piper"`), `tts.voice_id`, `tts.rate`, `tts.pitch`
  - **Caregiver Preset & Lock:** `caregiver_preset` (`"beginner" | "growing" | "therapist"`), `lock` (`{ method: "pin" | "math" | "hold", pin_hash, hold_ms }`)
  - **Touch Accommodations:** `touch` (`{ activate_on_release, hold_delay_ms, debounce_ms }`)
  - **Behavior & Layout Defaults:** `defaults` (`{ speak_on_tap, auto_return, auto_inflect, text_position, orientation_lock, layout_geometry: { cell_gap_dp, grid_padding_dp } }`)
  - **Reserved Access Flags:** `access_flags` (`{ t2l_enabled, highlight_spoken_word, cvi_theme, auditory_preview, min_volume_floor, reduced_motion, logging_opt_in }`)
- **`boardsets/<boardset_uuid>/manifest.json`**:
  - Standard `open-board-manifest-0.1` fields: `format`, `root`, `paths.boards`, `paths.images`, `paths.sounds`
  - `ext_hermes_boardset`: `{ schema_version, revision, updated_at, device_id, default_locale }`
- **`boardsets/<boardset_uuid>/boards/<board_uuid>.obf`**:
  - One unpacked `.obf` file per board, including a dedicated `core` board referenced by `ext_hermes_pinned_core_board_id`.
- **`boardsets/<boardset_uuid>/assets/images/<sha256_16>.webp`**:
  - Content-hashed WebP images (auto-downscaled to `<=1024px` on import). Immutable filenames prevent Google Drive sync overwrite conflicts.
- **`boardsets/<boardset_uuid>/assets/sounds/<sha256_16>.m4a`**:
  - Content-hashed M4A audio files for per-tile custom voice recordings and attention chimes.
- **`boardsets/<boardset_uuid>/styles.json`**:
  - Reusable style classes for button presets: neutral fill + calm Fitzgerald Key border/accent tokens, plus an explicit dense-grid full-fill override.
- **`boardsets/<boardset_uuid>/pronunciations.json`**:
  - Per-Boardset Greek TTS pronunciation override map (e.g., `{ "display_or_spoken_token": "phonetic_override" }`).
- **`boardsets/<boardset_uuid>/logs/`**:
  - Reserved empty directory for Phase 2 opt-in `.obl` usage shards analyzed strictly inside the Web Editor. Unused in v1.

### 2.2 Device-Local Only (NEVER Synced to Google Drive)

```text
<device_local_root>/
├── lexicon/
│   └── el_morphology.sqlite
├── symbol-packs/
│   └── *.sqlite
└── history/
    └── say_again.json
```

- **`lexicon/el_morphology.sqlite`**: Bundled compile-time Greek morphology lookup database built by `/lexicon-builder`.
- **`symbol-packs/*.sqlite`**: Phase 2 opt-in single-file 256px WebP blob + FTS5 keyword index packs downloaded from GitHub Releases. Only icons actually placed on a tile are copied into `boardsets/<boardset_uuid>/assets/images/`.
- **`history/say_again.json`**: Local utterance history and saved favorite phrases.

---

## 3. Board-Level `.obf` Contract (`open-board-0.1` + `ext_hermes_*`)

### 3.1 Standard Fields
- `format`: `"open-board-0.1"`
- `id`: `string` (UUIDv4)
- `locale`: `"el"` (or BCP-47 tag)
- `name`: `string`
- `buttons`: `Button[]`
- `grid`: `{ rows: int, columns: int, order: Array<Array<string | null>> }`
- `images`: `ImageRef[]`
- `sounds`: `SoundRef[]`

### 3.2 Paging & Motor Planning
All snap-pages of a board are stored inside the single standard `grid.order` matrix where:
- `grid.rows = ext_hermes_page_rows * page_count`

This guarantees that standard OBF tools never lose multi-page content and that toggling a board or profile between `vertical_snap` and `vertical_scroll` requires **zero data migration**.

### 3.3 Board-Level Extensions
- `ext_hermes_board_type`: `"grid" | "vsd"`
- `ext_hermes_pinned_core_board_id`: `string | null`
- `ext_hermes_paging_mode`: `"vertical_snap" | "horizontal_snap" | "vertical_scroll"`
- `ext_hermes_page_rows`: `int | null`
- `ext_hermes_auto_return`: `"inherit" | "always" | "never"`
- `ext_hermes_context_tags`: `string[]`
- `ext_hermes_layout_geometry`: `{ cell_gap_dp: int, grid_padding_dp: int }`
- `ext_hermes_vsd_hotspots` *(optional)*: `Array<{ button_id: string, polygon: Array<[number, number]> }>` with coordinates normalized to `0..1`.

---

## 4. Button-Level `.obf` Contract

### 4.1 Standard Fields
- `id`: Immutable UUIDv4. **Never derived from `label`**, keeping Phase 2 `.obl` analytics logs stable across label renames.
- `label`: Display text shown on the tile.
- `vocalization`: Optional spoken text override (if omitted, `label` is spoken).
- `image_id`, `sound_id`, `load_board`, `action` / `actions`, `background_color`, `border_color`.

### 4.2 Button-Level Extensions
- **`ext_hermes_style_id`**: `string | null` — references a style class in `styles.json`.
- **`ext_hermes_visibility`**: `"visible" | "hidden_slot" | "text_only"` — implements fixed-slot progressive disclosure masking. `hidden_slot` renders an empty placeholder while preserving the tile's exact `(row, col)` coordinates in `grid.order`.
- **`ext_hermes_text_position`**: `"inherit" | "above" | "below" | "hidden"`.
- **`ext_hermes_grammar`**:
  ```json
  {
    "lemma": "string | null",
    "pos": "string | null",
    "gender": "string | null",
    "number": "string | null",
    "case": "string | null",
    "person": "string | null",
    "lock_form": false
  }
  ```
  When `lock_form: true`, proper names and fixed scripts are protected from background auto-inflection.
- **`ext_hermes_behavior`**:
  ```json
  {
    "kind": "word | folder | glp_stem | grammar_modifier | sequence_list | countdown_tile | audio_slice | chime",
    "speak_on_tap": true,
    "delay_ms": 0,
    "modifier_op": null,
    "sequence_items": [],
    "countdown_sec": null
  }
  ```
  - **Implemented in v1:** `word`, `folder`, `chime`.
  - **Reserved / Pending Clinical Review (do not build in v1):** `glp_stem`, `grammar_modifier`, `delay_ms` (Constant Time Delay), `audio_slice`, `sequence_list`, `countdown_tile`.

---

## 5. Normative JSON Examples

### 5.1 `boardsets/<boardset_uuid>/manifest.json`
```json
{
  "format": "open-board-manifest-0.1",
  "root": "boards/00000000-0000-4000-8000-000000000001.obf",
  "paths": {
    "boards": {
      "00000000-0000-4000-8000-000000000001": "boards/00000000-0000-4000-8000-000000000001.obf",
      "00000000-0000-4000-8000-000000000002": "boards/00000000-0000-4000-8000-000000000002.obf"
    },
    "images": {
      "img_apple": "assets/images/9f86d081884c7d65.webp"
    },
    "sounds": {
      "snd_chime": "assets/sounds/4b227777d4dd1fc6.m4a"
    }
  },
  "ext_hermes_boardset": {
    "schema_version": "0.1",
    "revision": 42,
    "updated_at": "2026-12-07T09:00:00Z",
    "device_id": "pixel-tablet-a1b2",
    "default_locale": "el"
  }
}
```

### 5.2 Fringe Board (`boards/00000000-0000-4000-8000-000000000002.obf`)
```json
{
  "format": "open-board-0.1",
  "id": "00000000-0000-4000-8000-000000000002",
  "locale": "el",
  "name": "Φαγητό",
  "ext_hermes_board_type": "grid",
  "ext_hermes_pinned_core_board_id": "00000000-0000-4000-8000-000000000001",
  "ext_hermes_paging_mode": "vertical_snap",
  "ext_hermes_page_rows": 2,
  "ext_hermes_auto_return": "always",
  "ext_hermes_context_tags": ["mealtime"],
  "ext_hermes_layout_geometry": {
    "cell_gap_dp": 8,
    "grid_padding_dp": 12
  },
  "grid": {
    "rows": 4,
    "columns": 2,
    "order": [
      ["b1e7c100-1111-4000-8000-000000000001", "b1e7c100-1111-4000-8000-000000000002"],
      ["b1e7c100-1111-4000-8000-000000000003", null],
      ["b1e7c100-1111-4000-8000-000000000004", null],
      [null, null]
    ]
  },
  "buttons": [
    {
      "id": "b1e7c100-1111-4000-8000-000000000001",
      "label": "μήλο",
      "vocalization": "κόκκινο μήλο",
      "image_id": "img_apple",
      "ext_hermes_style_id": "fitzgerald_noun",
      "ext_hermes_visibility": "visible",
      "ext_hermes_text_position": "below",
      "ext_hermes_grammar": {
        "lemma": "μήλο",
        "pos": "noun",
        "gender": "neuter",
        "number": "singular",
        "case": "accusative",
        "person": null,
        "lock_form": false
      },
      "ext_hermes_behavior": {
        "kind": "word",
        "speak_on_tap": true,
        "delay_ms": 0,
        "modifier_op": null,
        "sequence_items": [],
        "countdown_sec": null
      }
    },
    {
      "id": "b1e7c100-1111-4000-8000-000000000002",
      "label": "μπανάνα",
      "ext_hermes_visibility": "hidden_slot",
      "ext_hermes_text_position": "inherit"
    },
    {
      "id": "b1e7c100-1111-4000-8000-000000000003",
      "label": "Κώστας",
      "ext_hermes_visibility": "visible",
      "ext_hermes_grammar": {
        "lemma": "Κώστας",
        "pos": "proper_noun",
        "gender": "masculine",
        "number": "singular",
        "case": "nominative",
        "person": null,
        "lock_form": true
      },
      "ext_hermes_behavior": {
        "kind": "word",
        "speak_on_tap": true,
        "delay_ms": 0,
        "modifier_op": null,
        "sequence_items": [],
        "countdown_sec": null
      }
    },
    {
      "id": "b1e7c100-1111-4000-8000-000000000004",
      "label": "νερό",
      "ext_hermes_visibility": "visible"
    }
  ],
  "images": [
    {
      "id": "img_apple",
      "path": "assets/images/9f86d081884c7d65.webp",
      "content_type": "image/webp"
    }
  ],
  "sounds": []
}
```

### 5.3 `profiles/<profile_uuid>.json`
```json
{
  "schema_version": "0.1",
  "id": "p0000000-0000-4000-8000-000000000001",
  "name": "Default Profile",
  "caregiver_preset": "beginner",
  "lock": {
    "method": "pin",
    "pin_hash": "sha256:...",
    "hold_ms": 2000
  },
  "tts": {
    "engine": "android_system",
    "voice_id": "el-GR-default",
    "rate": 1.0,
    "pitch": 1.0
  },
  "touch": {
    "activate_on_release": false,
    "hold_delay_ms": 0,
    "debounce_ms": 150
  },
  "defaults": {
    "speak_on_tap": true,
    "auto_return": true,
    "auto_inflect": true,
    "text_position": "below",
    "orientation_lock": "landscape",
    "layout_geometry": {
      "cell_gap_dp": 8,
      "grid_padding_dp": 12
    }
  },
  "access_flags": {
    "t2l_enabled": false,
    "highlight_spoken_word": true,
    "cvi_theme": false,
    "auditory_preview": false,
    "min_volume_floor": 0.25,
    "reduced_motion": false,
    "logging_opt_in": false
  }
}
```

---

## 6. Sync & Conflict Strategy

1. **Atomic Per-File Writes:** Local edits write to a temporary file and atomically rename into place so crashes never corrupt `.obf` or `manifest.json`.
2. **Content-Hashed Media:** Images (`.webp`) and sounds (`.m4a`) are named by `<sha256_16>`, making media uploads idempotent and conflict-free.
3. **Revision Tracking:** `manifest.json` increments `ext_hermes_boardset.revision` monotonically and records UTC `updated_at` and `device_id`.
4. **Non-Destructive Per-Board Conflict Handling:** When a sync detects diverging edits on the same `<board_uuid>.obf`, HermesTalk **never** silently overwrites either copy. Instead, it preserves the conflicting remote/local version under `conflicts/<board_uuid>_<timestamp>.obf` for caregiver review in the Web Editor.

---

## 7. Consequences & Clinical Flexibility

- **Zero-Rewrite Clinical Adaptation:** Clinical defaults (`auto_inflect`, `speak_on_tap`, `delay_ms`, `glp_stem`, and symbol pack selection) are driven purely by configuration and schema flags. When Athena completes her clinical review, updating defaults or enabling reserved behaviors requires **zero schema migrations**.
- **Clean Sync Boundary:** Keeping `el_morphology.sqlite`, `symbol-packs/*.sqlite`, and `say_again.json` strictly device-local keeps Google Drive sync fast, small, and compliant with privacy expectations.
