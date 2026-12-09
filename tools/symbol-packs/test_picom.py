"""Unit tests for PiCom AI source parsing, image optimization, and core overrides."""

from __future__ import annotations

import gzip
import io
import json
import os
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

from PIL import Image

from build_arasaac import load_core_overrides
from build_picom import _resolve_entries_for_set
from picom_sources import (
    PICOM_SETS,
    derive_english_label_from_filename,
    load_entries_from_zip,
    optimize_image_payload,
)


def _make_png_bytes(width: int, height: int, mode: str = "RGBA") -> bytes:
    color = (20, 120, 220, 180) if "A" in mode else (20, 120, 220)
    img = Image.new(mode, (width, height), color=color)
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return buf.getvalue()


class PicomPackagerTests(unittest.TestCase):
    def test_derive_english_label_strips_numeric_suffix_and_edge_punct(self) -> None:
        self.assertEqual(derive_english_label_from_filename("glass of water_58254.png"), ("glass of water", "58254"))
        self.assertEqual(derive_english_label_from_filename("creating._71508.png"), ("creating", "71508"))
        self.assertEqual(derive_english_label_from_filename("ice_cream_12345.png"), ("ice cream", "12345"))
        self.assertEqual(derive_english_label_from_filename("plain_apple.png"), ("plain apple", None))

    def test_optimize_image_downscales_512_preserves_alpha_and_never_upscales_small(self) -> None:
        large_rgba = _make_png_bytes(512, 512, "RGBA")
        blob, mime, w, h = optimize_image_payload(large_rgba, ".png")
        self.assertEqual(mime, "image/webp")
        self.assertEqual((w, h), (300, 300))
        with Image.open(io.BytesIO(blob)) as out:
            self.assertEqual(out.format, "WEBP")
            self.assertEqual(out.size, (300, 300))
            self.assertIn("A", out.getbands())

        # Smaller image must NOT be upscaled
        small_rgb = _make_png_bytes(180, 120, "RGB")
        blob_s, mime_s, ws, hs = optimize_image_payload(small_rgb, ".png")
        self.assertEqual(mime_s, "image/webp")
        self.assertEqual((ws, hs), (180, 120))
        with Image.open(io.BytesIO(blob_s)) as out_s:
            self.assertEqual(out_s.size, (180, 120))

        # SVG stored unchanged gzipped
        svg_raw = b'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><circle r="40"/></svg>'
        svg_blob, svg_mime, sw, sh = optimize_image_payload(svg_raw, ".svg")
        self.assertEqual(svg_mime, "image/svg+xml+gzip")
        self.assertEqual((sw, sh), (100, 100))
        self.assertEqual(gzip.decompress(svg_blob), svg_raw)

    def test_load_entries_from_zip_supports_bundled_metadata_and_filename_fallback(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            zpath = Path(tmp) / "picom-ai-cute.zip"
            meta = [{"filename": "img_1001.png", "name": "seesaw", "tags_el": ["τραμπάλα"], "categories": ["play"]}]
            with zipfile.ZipFile(zpath, "w") as zf:
                zf.writestr("meta.json", json.dumps(meta))
                zf.writestr("img_1001.png", _make_png_bytes(64, 64))
                zf.writestr("ice cream_7002.png", _make_png_bytes(64, 64))

            entries = load_entries_from_zip(PICOM_SETS["picom-ai-cute-v1"], zpath)
            self.assertEqual(len(entries), 2)
            by_id = {e.symbol_id: e for e in entries}
            self.assertEqual(by_id["picom_cute_1001"].primary_label_en, "seesaw")
            self.assertEqual(by_id["picom_cute_1001"].upstream_el, ["τραμπάλα"])
            self.assertEqual(by_id["picom_cute_1001"].categories, ["play"])
            self.assertEqual(by_id["picom_cute_7002"].primary_label_en, "ice cream")

    def test_missing_zip_without_api_key_reports_exact_missing_filename(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            with mock.patch.dict(os.environ, {}, clear=False):
                os.environ.pop("GLOBALSYMBOLS_API_KEY", None)
                with self.assertRaises(FileNotFoundError) as ctx:
                    _resolve_entries_for_set(PICOM_SETS["picom-ai-cartoon-v1"], Path(tmp))
                self.assertIn("picom-ai-cartoon.zip", str(ctx.exception))

    def test_core_overrides_include_cleaned_opus_mt_fringe_fixes(self) -> None:
        overrides = load_core_overrides()
        expected = {
            "seesaw": "τραμπάλα",
            "pool": "μπιλιάρδο",
            "snooker": "σνούκερ",
            "maternal uncle": "θείος",
            "maternal aunt": "θεία",
            "step dad": "πατριός",
            "stairlift": "ανελκυστήρας σκάλας",
            "no smoking": "απαγορεύεται το κάπνισμα",
        }
        for en, el in expected.items():
            self.assertIn(en, overrides, f"Missing override key: {en}")
            self.assertIn(el, overrides[en])


if __name__ == "__main__":
    unittest.main()
