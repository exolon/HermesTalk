"""Exports 5 tiny 128x128 WebP style-preview drawables from the local built SQLite symbol packs."""

from __future__ import annotations

import gzip
import io
import re
import sqlite3
from pathlib import Path

from PIL import Image

PACK_ROOT = Path(__file__).resolve().parent
DIST_DIR = PACK_ROOT / "dist"
ANDROID_NODPI_DIR = PACK_ROOT.parent.parent / "android" / "app" / "src" / "main" / "res" / "drawable-nodpi"

PACK_PREVIEW_SPECS = [
    ("arasaac-el-v1", "pack_preview_arasaac.webp"),
    ("mulberry-v1", "pack_preview_mulberry.webp"),
    ("picom-ai-realistic-v1", "pack_preview_picom_realistic.webp"),
    ("picom-ai-cartoon-v1", "pack_preview_picom_cartoon.webp"),
    ("picom-ai-cute-v1", "pack_preview_picom_cute.webp"),
]

# Ordered concrete concepts present across AAC symbol libraries
CANDIDATE_CONCEPTS = [
    ("apple", "μήλο"),
    ("house", "σπίτι"),
    ("water", "νερό"),
    ("dog", "σκύλος"),
]

PREVIEW_SIZE = 128
WEBP_QUALITY = 85
MAX_TOTAL_BYTES = 60 * 1024

_TRAILING_NUM_RE = re.compile(r"(\d+)$")


def _numeric_sort_key(symbol_id: str) -> tuple[int, str]:
    m = _TRAILING_NUM_RE.search(symbol_id)
    return (int(m.group(1)) if m else 10**9, symbol_id)


def find_concept_in_pack(db_path: Path, en_term: str, el_term: str) -> tuple[str, str, bytes] | None:
    uri = f"file:{db_path.resolve().as_posix()}?mode=ro"
    conn = sqlite3.connect(uri, uri=True)
    try:
        rows = conn.execute(
            """
            SELECT s.id, s.mime_type, b.data
            FROM symbols s
            JOIN symbol_blobs b ON b.symbol_id = s.id
            WHERE LOWER(TRIM(s.primary_label_en)) = ?
               OR LOWER(TRIM(s.primary_label_el)) = ?
            """,
            (en_term.lower(), el_term.lower()),
        ).fetchall()
        if not rows:
            return None
        rows.sort(key=lambda r: _numeric_sort_key(str(r[0])))
        sid, mime, data = rows[0]
        return str(sid), str(mime), bytes(data)
    finally:
        conn.close()


def rasterize_to_preview_webp(mime_type: str, blob: bytes) -> bytes:
    if mime_type == "image/svg+xml+gzip":
        svg_str = gzip.decompress(blob).decode("utf-8", errors="replace")
        import resvg_py

        png_bytes = resvg_py.svg_to_bytes(svg_string=svg_str, width=PREVIEW_SIZE * 2, height=PREVIEW_SIZE * 2)
        src_bytes = bytes(png_bytes)
    else:
        src_bytes = blob

    with Image.open(io.BytesIO(src_bytes)) as img:
        img.load()
        rgba = img.convert("RGBA")
        rgba.thumbnail((PREVIEW_SIZE, PREVIEW_SIZE), Image.Resampling.LANCZOS)
        out = io.BytesIO()
        rgba.save(out, format="WEBP", quality=WEBP_QUALITY, method=5)
        return out.getvalue()


def main() -> None:
    ANDROID_NODPI_DIR.mkdir(parents=True, exist_ok=True)

    selected_concept: tuple[str, str] | None = None
    selected_hits: dict[str, tuple[str, str, bytes]] = {}

    for en_term, el_term in CANDIDATE_CONCEPTS:
        hits: dict[str, tuple[str, str, bytes]] = {}
        all_found = True
        for pack_id, _ in PACK_PREVIEW_SPECS:
            db_path = DIST_DIR / pack_id / f"{pack_id}.sqlite"
            if not db_path.is_file():
                raise FileNotFoundError(f"Built pack missing: {db_path}")
            match = find_concept_in_pack(db_path, en_term, el_term)
            if match is None:
                all_found = False
                break
            hits[pack_id] = match
        if all_found:
            selected_concept = (en_term, el_term)
            selected_hits = hits
            break

    if selected_concept is None:
        raise RuntimeError("No candidate concept found across all 5 packs.")

    print(f"[previews] Selected shared concept: {selected_concept[0]!r} / {selected_concept[1]!r}")
    total_bytes = 0
    for pack_id, out_name in PACK_PREVIEW_SPECS:
        sid, mime, blob = selected_hits[pack_id]
        webp_bytes = rasterize_to_preview_webp(mime, blob)
        out_path = ANDROID_NODPI_DIR / out_name
        out_path.write_bytes(webp_bytes)
        total_bytes += len(webp_bytes)
        print(f"  {out_name:34s} <- {sid:24s} ({mime:18s}) | {len(webp_bytes):6,d} B ({len(webp_bytes)/1024:.2f} KB)")

    print(f"[previews] Total size: {total_bytes:,d} B ({total_bytes / 1024:.2f} KB)")
    if total_bytes >= MAX_TOTAL_BYTES:
        raise RuntimeError(f"Combined preview size {total_bytes} B exceeds {MAX_TOTAL_BYTES} B limit")


if __name__ == "__main__":
    main()
