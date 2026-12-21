#!/usr/bin/env python3
"""Generate the standalone Q06 Greek Morphology QA `.obz` boardset (46 unique words, zero folders).

Matches HermesTalk's Open Board Format 0.1 + `ext_hermes_*` schema (`BoardManifest`, `ObfBoard`,
`ObfButton`, `StyleCatalog`, Pinned Core linking via `ext_hermes_pinned_core_board_id`).

Output:
  tools/qa/HermesTalk_Q06_Grammar_QA.obz
"""

from __future__ import annotations

import json
import pathlib
import unicodedata
import zipfile

REPO_ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT_OBZ_PATH = REPO_ROOT / "tools" / "qa" / "HermesTalk_Q06_Grammar_QA.obz"

CORE_BOARD_ID = "q06-qa-core"
HOME_BOARD_ID = "q06-qa-home"
CORE_BOARD_REL_PATH = "boards/q06_core.obf"
HOME_BOARD_REL_PATH = "boards/q06_home.obf"

STYLE_VERB = "fitzgerald_verb"
STYLE_NOUN = "fitzgerald_noun"
STYLE_PRONOUN = "fitzgerald_pronoun"
STYLE_DESCRIPTOR = "fitzgerald_descriptor"
STYLE_SOCIAL = "fitzgerald_social"
STYLE_QUESTION = "fitzgerald_question"
STYLE_FOLDER = "fitzgerald_folder"

OBF_COLORS: dict[str, tuple[str, str]] = {
    STYLE_VERB: ("#F0FDF4", "#3B945E"),
    STYLE_NOUN: ("#FFF7ED", "#D97736"),
    STYLE_PRONOUN: ("#FFFBEB", "#D4A72C"),
    STYLE_DESCRIPTOR: ("#EFF6FF", "#3B82C4"),
    STYLE_SOCIAL: ("#FDF2F8", "#C45B84"),
    STYLE_QUESTION: ("#F5F3FF", "#7C4DFF"),
    STYLE_FOLDER: ("#F0FDFA", "#0F8B8D"),
}

STYLES_CATALOG = {
    "schema_version": "0.1",
    "styles": {
        STYLE_VERB: {
            "label": "Verb (Calm Sage)",
            "fitzgerald_role": "verb",
            "light_border": "#95C8A3",
            "light_accent": "#3B945E",
            "dark_border": "#3A6E4D",
            "dark_accent": "#66BA86",
        },
        STYLE_NOUN: {
            "label": "Noun (Calm Terracotta)",
            "fitzgerald_role": "noun",
            "light_border": "#E4AF8A",
            "light_accent": "#D97736",
            "dark_border": "#8A5432",
            "dark_accent": "#E6965E",
        },
        STYLE_PRONOUN: {
            "label": "Pronoun / People (Calm Amber)",
            "fitzgerald_role": "pronoun",
            "light_border": "#E2C87A",
            "light_accent": "#D4A72C",
            "dark_border": "#8C7330",
            "dark_accent": "#E2BD54",
        },
        STYLE_DESCRIPTOR: {
            "label": "Descriptor (Calm Sky)",
            "fitzgerald_role": "descriptor",
            "light_border": "#96BCE0",
            "light_accent": "#3B82C4",
            "dark_border": "#3A648C",
            "dark_accent": "#6AAAE6",
        },
        STYLE_SOCIAL: {
            "label": "Social / Core Control (Calm Rose)",
            "fitzgerald_role": "social",
            "light_border": "#DDA2B8",
            "light_accent": "#C45B84",
            "dark_border": "#82455E",
            "dark_accent": "#DE80A5",
        },
        STYLE_QUESTION: {
            "label": "Question (Calm Lavender)",
            "fitzgerald_role": "question",
            "light_border": "#C4B5FD",
            "light_accent": "#7C4DFF",
            "dark_border": "#5B449E",
            "dark_accent": "#A78BFA",
        },
        STYLE_FOLDER: {
            "label": "Folder (Calm Teal)",
            "fitzgerald_role": "folder",
            "light_border": "#99D6D7",
            "light_accent": "#0F8B8D",
            "dark_border": "#2B6E70",
            "dark_accent": "#4FBAC0",
        },
    },
}

# Pinned Core: 6 high-frequency verbs (3 rows x 2 columns, matching built-in starters)
PINNED_CORE_ROWS: list[list[tuple[str, str, str]]] = [
    [("q06-core-01-thelo", "θέλω", STYLE_VERB), ("q06-core-02-boro", "μπορώ", STYLE_VERB)],
    [("q06-core-03-pao", "πάω", STYLE_VERB), ("q06-core-04-vlepo", "βλέπω", STYLE_VERB)],
    [("q06-core-05-dino", "δίνω", STYLE_VERB), ("q06-core-06-paizo", "παίζω", STYLE_VERB)],
]

# Fringe Grid: 40 tiles in 5 rows x 8 columns (all on Page 1, zero paging)
FRINGE_ROWS: list[list[tuple[str, str, str]]] = [
    # Row 1: Pronouns & People
    [
        ("q06-r1c1-ego", "εγώ", STYLE_PRONOUN),
        ("q06-r1c2-esy", "εσύ", STYLE_PRONOUN),
        ("q06-r1c3-emeis", "εμείς", STYLE_PRONOUN),
        ("q06-r1c4-aftoi", "αυτοί", STYLE_PRONOUN),
        ("q06-r1c5-mama", "μαμά", STYLE_PRONOUN),
        ("q06-r1c6-bampas", "μπαμπάς", STYLE_PRONOUN),
        ("q06-r1c7-giagia", "γιαγιά", STYLE_PRONOUN),
        ("q06-r1c8-pappous", "παππούς", STYLE_PRONOUN),
    ],
    # Row 2: Action Verbs + Extra People
    [
        ("q06-r2c1-troo", "τρώω", STYLE_VERB),
        ("q06-r2c2-pino", "πίνω", STYLE_VERB),
        ("q06-r2c3-koimamai", "κοιμάμαι", STYLE_VERB),
        ("q06-r2c4-erchomai", "έρχομαι", STYLE_VERB),
        ("q06-r2c5-kolympao", "κολυμπάω", STYLE_VERB),
        ("q06-r2c6-katevaino", "κατεβαίνω", STYLE_VERB),
        ("q06-r2c7-antras", "άντρας", STYLE_PRONOUN),
        ("q06-r2c8-boubou", "Μπουμπού", STYLE_PRONOUN),
    ],
    # Row 3: Time Cues & Quantifiers
    [
        ("q06-r3c1-chthes", "χθες", STYLE_DESCRIPTOR),
        ("q06-r3c2-avrio", "αύριο", STYLE_DESCRIPTOR),
        ("q06-r3c3-meta", "μετά", STYLE_DESCRIPTOR),
        ("q06-r3c4-tora", "τώρα", STYLE_DESCRIPTOR),
        ("q06-r3c5-ena", "ένα", STYLE_DESCRIPTOR),
        ("q06-r3c6-dyo", "δύο", STYLE_DESCRIPTOR),
        ("q06-r3c7-tria", "τρία", STYLE_DESCRIPTOR),
        ("q06-r3c8-polla", "πολλά", STYLE_DESCRIPTOR),
    ],
    # Row 4: Core Nouns & Places
    [
        ("q06-r4c1-milo", "μήλο", STYLE_NOUN),
        ("q06-r4c2-nero", "νερό", STYLE_NOUN),
        ("q06-r4c3-bala", "μπάλα", STYLE_NOUN),
        ("q06-r4c4-skylos", "σκύλος", STYLE_NOUN),
        ("q06-r4c5-chymos", "χυμός", STYLE_NOUN),
        ("q06-r4c6-spiti", "σπίτι", STYLE_NOUN),
        ("q06-r4c7-parko", "πάρκο", STYLE_NOUN),
        ("q06-r4c8-scholeio", "σχολείο", STYLE_NOUN),
    ],
    # Row 5: More Nouns, SQLite Edge Cases & Mixed EN
    [
        ("q06-r5c1-pagoto", "παγωτό", STYLE_NOUN),
        ("q06-r5c2-aftokinito", "αυτοκίνητο", STYLE_NOUN),
        ("q06-r5c3-paichnidi", "παιχνίδι", STYLE_NOUN),
        ("q06-r5c4-kafes", "καφές", STYLE_NOUN),
        ("q06-r5c5-dasos", "δάσος", STYLE_NOUN),
        ("q06-r5c6-thalassa", "θάλασσα", STYLE_NOUN),
        ("q06-r5c7-gramma", "γράμμα", STYLE_NOUN),
        ("q06-r5c8-youtube", "YouTube", STYLE_NOUN),
    ],
]


def make_button(tile_id: str, label: str, style_id: str) -> dict:
    clean_label = unicodedata.normalize("NFC", label)
    bg, border = OBF_COLORS[style_id]
    # Leave `vocalization` omitted/null so the morphology engine processes every word naturally.
    # Text-only tiles with zero bundled images.
    return {
        "id": tile_id,
        "label": clean_label,
        "background_color": bg,
        "border_color": border,
        "ext_hermes_style_id": style_id,
        "ext_hermes_visibility": "text_only",
        "ext_hermes_text_position": "inherit",
        "ext_hermes_behavior": {
            "kind": "word",
            "speak_on_tap": True,
        },
    }


def make_board(
    board_id: str,
    name: str,
    rows_spec: list[list[tuple[str, str, str]]],
    pinned_core_board_id: str | None,
    context_tags: list[str],
    cell_gap_dp: int = 6,
    grid_padding_dp: int = 8,
) -> dict:
    num_rows = len(rows_spec)
    num_cols = len(rows_spec[0])
    buttons: list[dict] = []
    order: list[list[str]] = []
    for row in rows_spec:
        assert len(row) == num_cols, f"Inconsistent row width in board {board_id}"
        row_ids: list[str] = []
        for tile_id, label, style_id in row:
            buttons.append(make_button(tile_id, label, style_id))
            row_ids.append(tile_id)
        order.append(row_ids)

    board = {
        "format": "open-board-0.1",
        "id": board_id,
        "locale": "el",
        "name": name,
        "buttons": buttons,
        "grid": {
            "rows": num_rows,
            "columns": num_cols,
            "order": order,
        },
        "images": [],
        "sounds": [],
        "ext_hermes_board_type": "grid",
        "ext_hermes_paging_mode": "vertical_snap",
        "ext_hermes_page_rows": num_rows,
        "ext_hermes_auto_return": "never",
        "ext_hermes_context_tags": context_tags,
        "ext_hermes_layout_geometry": {
            "cell_gap_dp": cell_gap_dp,
            "grid_padding_dp": grid_padding_dp,
        },
    }
    if pinned_core_board_id is not None:
        board["ext_hermes_pinned_core_board_id"] = pinned_core_board_id
    return board


def encode_json(obj: dict) -> bytes:
    return (json.dumps(obj, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def validate_obz(obz_path: pathlib.Path) -> None:
    expected_labels = [lbl for row in PINNED_CORE_ROWS for _, lbl, _ in row] + [
        lbl for row in FRINGE_ROWS for _, lbl, _ in row
    ]
    assert len(expected_labels) == 46, f"Expected 46 words, got {len(expected_labels)}"
    assert len(set(expected_labels)) == 46, "Duplicate word labels found in spec"

    with zipfile.ZipFile(obz_path, "r") as zf:
        assert zf.testzip() is None, "Corrupt ZIP CRC detected"
        names = set(zf.namelist())
        for req in ("manifest.json", "styles.json", CORE_BOARD_REL_PATH, HOME_BOARD_REL_PATH):
            assert req in names, f"Missing required archive entry: {req}"
        for name in names:
            assert not name.startswith("/") and ".." not in name, f"Unsafe ZIP entry path: {name}"

        manifest = json.loads(zf.read("manifest.json").decode("utf-8"))
        assert manifest["format"] == "open-board-manifest-0.1"
        assert manifest["root"] == HOME_BOARD_REL_PATH
        assert manifest["ext_hermes_boardset"]["default_locale"] == "el"

        core = json.loads(zf.read(CORE_BOARD_REL_PATH).decode("utf-8"))
        home = json.loads(zf.read(HOME_BOARD_REL_PATH).decode("utf-8"))

        assert home["name"] == "Q06 Greek Grammar QA"
        assert home["locale"] == "el"
        assert home["ext_hermes_pinned_core_board_id"] == CORE_BOARD_ID
        assert home["grid"]["rows"] == 5 and home["grid"]["columns"] == 8
        assert core["grid"]["rows"] == 3 and core["grid"]["columns"] == 2

        all_buttons = core["buttons"] + home["buttons"]
        assert len(all_buttons) == 46
        ids = [b["id"] for b in all_buttons]
        assert len(set(ids)) == 46, "Duplicate button IDs found"

        labels = [b["label"] for b in all_buttons]
        assert labels == expected_labels, "Board labels do not match exact 46-word Q06 list"

        for btn in all_buttons:
            assert "load_board" not in btn, f"Unexpected folder link on {btn['id']}"
            assert "vocalization" not in btn, f"Unexpected spoken_text override on {btn['id']}"
            assert "image_id" not in btn, f"Unexpected image_id on {btn['id']}"

        # Verify every grid order coordinate references a real button ID with zero duplicates
        for board in (core, home):
            btn_ids = {b["id"] for b in board["buttons"]}
            grid_ids = [cid for row in board["grid"]["order"] for cid in row]
            assert len(grid_ids) == len(btn_ids) and set(grid_ids) == btn_ids


def main() -> int:
    manifest = {
        "format": "open-board-manifest-0.1",
        "root": HOME_BOARD_REL_PATH,
        "paths": {
            "boards": {
                CORE_BOARD_ID: CORE_BOARD_REL_PATH,
                HOME_BOARD_ID: HOME_BOARD_REL_PATH,
            },
            "images": {},
            "sounds": {},
        },
        "ext_hermes_boardset": {
            "schema_version": "0.1",
            "revision": 1,
            "updated_at": "2026-12-21T06:00:00Z",
            "device_id": "qa-q06-generator",
            "default_locale": "el",
        },
    }

    core_board = make_board(
        board_id=CORE_BOARD_ID,
        name="Βασικές Λέξεις (Q06)",
        rows_spec=PINNED_CORE_ROWS,
        pinned_core_board_id=None,
        context_tags=["core", "qa"],
        cell_gap_dp=6,
        grid_padding_dp=6,
    )
    home_board = make_board(
        board_id=HOME_BOARD_ID,
        name="Q06 Greek Grammar QA",
        rows_spec=FRINGE_ROWS,
        pinned_core_board_id=CORE_BOARD_ID,
        context_tags=["home", "qa", "q06-morphology"],
        cell_gap_dp=6,
        grid_padding_dp=8,
    )

    OUT_OBZ_PATH.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(OUT_OBZ_PATH, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        zf.writestr("manifest.json", encode_json(manifest))
        zf.writestr("styles.json", encode_json(STYLES_CATALOG))
        zf.writestr(CORE_BOARD_REL_PATH, encode_json(core_board))
        zf.writestr(HOME_BOARD_REL_PATH, encode_json(home_board))

    validate_obz(OUT_OBZ_PATH)
    size_bytes = OUT_OBZ_PATH.stat().st_size
    print(f"Generated & validated: {OUT_OBZ_PATH}")
    print(f"Archive size: {size_bytes:,} bytes ({size_bytes / 1024:.2f} KB)")
    print("Grid layout: Pinned Core 3x2 (6 tiles) + Fringe 5x8 (40 tiles, Page 1) = 46 unique words, 0 folders")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
