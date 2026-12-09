"""Read-only verification suite for packaged ARASAAC Greek and Mulberry SQLite symbol packs."""

from __future__ import annotations

import gzip
import io
import json
import sqlite3
import sys
from pathlib import Path
from typing import Any

from PIL import Image

from greek_norm import normalize_greek
from schema import sha256_file

PACK_ROOT = Path(__file__).resolve().parent
DIST_DIR = PACK_ROOT / "dist"

GREEK_TEST_QUERIES = [
    "θέλω",
    "θελω",
    "νερό",
    "νερο",
    "μαμά",
    "μπαμπάς",
    "φαγητό",
    "παιχνίδι",
    "ύπνος",
    "μουσική",
    "όχι",
    "ναι",
    "σταμάτα",
    "βοήθεια",
]
ENGLISH_TEST_QUERIES = ["water", "eat", "sleep"]

REQUIRED_META_KEYS = {
    "pack_id",
    "version",
    "display_name",
    "license_id",
    "attribution",
    "source_url",
    "symbol_count",
    "image_format",
    "built_at",
}


def _decode_blob(mime_type: str, data: bytes) -> str:
    if mime_type in ("image/webp", "image/png"):
        with Image.open(io.BytesIO(data)) as img:
            img.load()
            return f"{img.format} {img.size[0]}x{img.size[1]}"
    if mime_type == "image/svg+xml+gzip":
        raw = gzip.decompress(data)
        head = raw.lstrip()[:256].decode("utf-8", errors="replace").lower()
        if not ("<svg" in head or head.startswith("<?xml") or "<!doctype svg" in head):
            raise ValueError(f"Decompressed SVG missing <svg>/<?xml header: {head[:60]!r}")
        return f"SVG+gzip ({len(raw)}B raw -> {len(data)}B gz)"
    raise ValueError(f"Unsupported mime_type: {mime_type}")


def _fts_query_pack(conn: sqlite3.Connection, query: str) -> list[tuple[str, str, str, str]]:
    norm = normalize_greek(query)
    # Use FTS5 token match against normalized_search (plus raw query column matching)
    tokens = norm.split()
    if not tokens:
        return []
    fts_expr = " AND ".join(f'"{t}"' for t in tokens)
    rows = conn.execute(
        """
        SELECT s.id, s.primary_label_el, s.primary_label_en, s.mime_type
        FROM symbols_fts f
        JOIN symbols s ON s.id = f.symbol_id
        WHERE symbols_fts MATCH ?
        ORDER BY bm25(symbols_fts, 0.0, 5.0, 2.0, 4.0, 1.5, 1.0)
        LIMIT 5
        """,
        (fts_expr,),
    ).fetchall()
    return [(r[0], r[1], r[2], r[3]) for r in rows]


def verify_single_pack(db_path: Path) -> dict[str, Any]:
    if not db_path.exists():
        raise FileNotFoundError(f"Pack SQLite not found: {db_path}")

    uri = f"file:{db_path.resolve().as_posix()}?mode=ro"
    conn = sqlite3.connect(uri, uri=True)
    try:
        meta = dict(conn.execute("SELECT key, value FROM pack_meta").fetchall())
        missing_keys = REQUIRED_META_KEYS - set(meta.keys())
        if missing_keys:
            raise AssertionError(f"{db_path.name}: missing pack_meta keys: {sorted(missing_keys)}")

        page_size = conn.execute("PRAGMA page_size;").fetchone()[0]
        journal_mode = str(conn.execute("PRAGMA journal_mode;").fetchone()[0]).lower()
        assert page_size == 8192, f"{db_path.name}: expected page_size=8192, got {page_size}"
        assert journal_mode == "delete", f"{db_path.name}: expected journal_mode=delete, got {journal_mode}"

        sym_count = conn.execute("SELECT COUNT(*) FROM symbols").fetchone()[0]
        blob_count = conn.execute("SELECT COUNT(*) FROM symbol_blobs").fetchone()[0]
        fts_count = conn.execute("SELECT COUNT(*) FROM symbols_fts").fetchone()[0]
        greek_count = conn.execute(
            "SELECT COUNT(*) FROM symbols WHERE TRIM(primary_label_el) != '' OR TRIM(keywords_el) != ''"
        ).fetchone()[0]

        assert sym_count == blob_count == fts_count == int(meta["symbol_count"]), (
            f"{db_path.name}: count mismatch meta={meta['symbol_count']} "
            f"symbols={sym_count} blobs={blob_count} fts={fts_count}"
        )
        assert sym_count > 0, f"{db_path.name}: pack is empty"

        # Verify manifest.json matches on-disk SHA-256 and size
        manifest_path = db_path.parent / "manifest.json"
        assert manifest_path.exists(), f"Missing manifest.json next to {db_path}"
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        actual_sha = sha256_file(db_path)
        actual_bytes = db_path.stat().st_size
        assert manifest["sha256"] == actual_sha, f"{db_path.name}: manifest SHA-256 mismatch"
        assert manifest["bytes"] == actual_bytes, f"{db_path.name}: manifest bytes mismatch"

        print(f"\n=== Verifying {meta['pack_id']} ({meta['display_name']}) ===")
        print(f"License     : {meta['license_id']}")
        print(f"Attribution : {meta['attribution']}")
        print(f"SQLite      : page_size={page_size}, journal_mode={journal_mode}, size={actual_bytes / (1024 * 1024):.2f} MB")

        failed_queries: list[str] = []
        decoded_ids: set[str] = set()
        for q in [*GREEK_TEST_QUERIES, *ENGLISH_TEST_QUERIES]:
            hits = _fts_query_pack(conn, q)
            if not hits:
                failed_queries.append(q)
                print(f"  [FAIL] '{q}' -> 0 hits")
                continue
            top_id, lbl_el, lbl_en, mime = hits[0]
            blob = conn.execute("SELECT data FROM symbol_blobs WHERE symbol_id = ?", (top_id,)).fetchone()[0]
            decoded_info = _decode_blob(mime, blob)
            decoded_ids.add(top_id)
            print(f"  [OK]   '{q:8s}' -> {top_id} (el='{lbl_el}', en='{lbl_en}') [{decoded_info}]")

        if failed_queries:
            raise AssertionError(f"{meta['pack_id']}: missing search hits for queries: {failed_queries}")

        # Sample 50 additional evenly spaced blobs across the pack to ensure zero corrupt images
        step = max(1, sym_count // 50)
        sample_rows = conn.execute(
            """
            SELECT s.id, s.mime_type, b.data
            FROM symbols s
            JOIN symbol_blobs b ON b.symbol_id = s.id
            WHERE (s.rowid % ?) = 0
            LIMIT 50
            """,
            (step,),
        ).fetchall()
        for sid, mime, data in sample_rows:
            _decode_blob(mime, data)
            decoded_ids.add(sid)

        greek_pct = 100.0 * greek_count / sym_count
        return {
            "pack_id": meta["pack_id"],
            "license_id": meta["license_id"],
            "symbol_count": sym_count,
            "greek_count": greek_count,
            "greek_pct": greek_pct,
            "size_mb": actual_bytes / (1024 * 1024),
            "sha256": actual_sha,
            "blobs_decoded": len(decoded_ids),
        }
    finally:
        conn.close()


def main() -> None:
    targets = [
        DIST_DIR / "arasaac-el-v1" / "arasaac-el-v1.sqlite",
        DIST_DIR / "mulberry-v1" / "mulberry-v1.sqlite",
    ]
    summaries = [verify_single_pack(p) for p in targets]

    print("\n=== Symbol Pack Verification Summary ===")
    print(f"{'Pack ID':16s} | {'Symbols':>8s} | {'Greek Indexed':>16s} | {'Size (MB)':>9s} | {'Blobs OK':>8s} | SHA-256")
    print("-" * 126)
    for s in summaries:
        greek_str = f"{s['greek_count']} ({s['greek_pct']:.1f}%)"
        print(
            f"{s['pack_id']:16s} | {s['symbol_count']:8,d} | {greek_str:>16s} | "
            f"{s['size_mb']:9.2f} | {s['blobs_decoded']:8d} | {s['sha256']}"
        )


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"\n[VERIFY FAILED] {exc}", file=sys.stderr)
        sys.exit(1)
