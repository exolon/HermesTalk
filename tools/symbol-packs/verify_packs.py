"""Read-only verification suite for packaged ARASAAC, Mulberry, and PiCom AI SQLite symbol packs."""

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

PREFERRED_PACK_ORDER = [
    "arasaac-el-v1",
    "mulberry-v1",
    "picom-ai-realistic-v1",
    "picom-ai-cartoon-v1",
    "picom-ai-cute-v1",
]

# Known concepts genuinely absent from the smaller ~1,118-concept upstream PiCom AI Cute set
KNOWN_UPSTREAM_ABSENT_QUERIES: dict[str, set[str]] = {
    "picom-ai-cute-v1": {"μουσική", "μπάλα"},
}

GREEK_CORE_QUERIES = [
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

GREEK_FRINGE_QUERIES = [
    "παγωτό",
    "σκύλος",
    "γάτα",
    "μπάλα",
    "γιατρός",
    "σχολείο",
    "δέντρο",
    "ήλιος",
    "βροχή",
    "ψωμί",
    "μήλο",
    "γάλα",
    "παπούτσια",
    "κρεβάτι",
    "χαρούμενος",
]

ENGLISH_TEST_QUERIES = ["water", "eat", "sleep"]

REQUIRED_META_KEYS = {
    "pack_id",
    "version",
    "display_name",
    "license_id",
    "attribution",
    "enrichment_attribution",
    "source_url",
    "symbol_count",
    "image_format",
    "built_at",
}

VALID_EL_SOURCES = {"upstream", "override", "omw", "mt", "none"}


def discover_built_packs(dist_dir: Path = DIST_DIR) -> list[Path]:
    """Auto-discovers built .sqlite packs under dist/, ordered with core + PiCom packs first."""
    found: dict[str, Path] = {}
    if dist_dir.exists():
        for candidate in sorted(dist_dir.glob("*/*.sqlite")):
            if candidate.is_file():
                found[candidate.parent.name] = candidate

    ordered: list[Path] = []
    for pack_id in PREFERRED_PACK_ORDER:
        if pack_id in found:
            ordered.append(found.pop(pack_id))
    for pack_id in sorted(found.keys()):
        ordered.append(found[pack_id])
    return ordered


def _decode_blob(mime_type: str, data: bytes, max_dim: int | None = None) -> str:
    if mime_type in ("image/webp", "image/png"):
        with Image.open(io.BytesIO(data)) as img:
            img.load()
            w, h = img.size
            if max_dim is not None and (w > max_dim or h > max_dim):
                raise ValueError(f"Image exceeds max_dim={max_dim}: {w}x{h}")
            return f"{img.format} {w}x{h}"
    if mime_type == "image/svg+xml+gzip":
        raw = gzip.decompress(data)
        head = raw.lstrip()[:256].decode("utf-8", errors="replace").lower()
        if not ("<svg" in head or head.startswith("<?xml") or "<!doctype svg" in head):
            raise ValueError(f"Decompressed SVG missing <svg>/<?xml header: {head[:60]!r}")
        return f"SVG+gzip ({len(raw)}B raw -> {len(data)}B gz)"
    raise ValueError(f"Unsupported mime_type: {mime_type}")


def _fts_query_pack(conn: sqlite3.Connection, query: str) -> list[tuple[str, str, str, str, str]]:
    norm = normalize_greek(query)
    tokens = norm.split()
    if not tokens:
        return []
    fts_expr = " AND ".join(f'"{t}"' for t in tokens)
    rows = conn.execute(
        """
        SELECT s.id, s.primary_label_el, s.primary_label_en, s.mime_type, s.el_source
        FROM symbols_fts f
        JOIN symbols s ON s.id = f.symbol_id
        WHERE symbols_fts MATCH ?
        ORDER BY
            CASE WHEN s.normalized_search = ? THEN 0 ELSE 1 END,
            CASE s.el_source
                WHEN 'upstream' THEN 0
                WHEN 'override' THEN 1
                WHEN 'omw' THEN 2
                WHEN 'mt' THEN 3
                ELSE 4
            END,
            bm25(symbols_fts, 0.0, 5.0, 2.0, 4.0, 1.5, 1.0)
        LIMIT 5
        """,
        (fts_expr, norm),
    ).fetchall()
    return [(r[0], r[1], r[2], r[3], r[4]) for r in rows]


def verify_single_pack(db_path: Path, mt_sample_limit: int = 10) -> dict[str, Any]:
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

        src_rows = conn.execute("SELECT el_source, COUNT(*) FROM symbols GROUP BY el_source").fetchall()
        src_counts = {str(k): int(v) for k, v in src_rows}
        invalid_sources = set(src_counts.keys()) - VALID_EL_SOURCES
        assert not invalid_sources, f"{db_path.name}: invalid el_source values: {invalid_sources}"

        manifest_path = db_path.parent / "manifest.json"
        assert manifest_path.exists(), f"Missing manifest.json next to {db_path}"
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        actual_sha = sha256_file(db_path)
        actual_bytes = db_path.stat().st_size
        assert manifest["sha256"] == actual_sha, f"{db_path.name}: manifest SHA-256 mismatch"
        assert manifest["bytes"] == actual_bytes, f"{db_path.name}: manifest bytes mismatch"

        pack_id = meta["pack_id"]
        max_dim = 300 if "300" in meta.get("image_format", "") else None
        allowed_absent = KNOWN_UPSTREAM_ABSENT_QUERIES.get(pack_id, set())

        print(f"\n=== Verifying {pack_id} ({meta['display_name']}) ===")
        print(f"License     : {meta['license_id']}")
        print(f"Attribution : {meta['attribution']}")
        print(f"Enrichment  : {meta['enrichment_attribution']}")
        print(
            f"SQLite      : page_size={page_size}, journal_mode={journal_mode}, "
            f"size={actual_bytes / (1024 * 1024):.2f} MB"
        )

        failed_queries: list[str] = []
        absent_queries: list[str] = []
        decoded_ids: set[str] = set()
        all_queries = [*GREEK_CORE_QUERIES, *GREEK_FRINGE_QUERIES, *ENGLISH_TEST_QUERIES]
        for q in all_queries:
            hits = _fts_query_pack(conn, q)
            if not hits:
                if q in allowed_absent:
                    absent_queries.append(q)
                    print(f"  [NOTE] '{q:10s}' -> 0 hits (absent from upstream {pack_id} set)")
                else:
                    failed_queries.append(q)
                    print(f"  [FAIL] '{q}' -> 0 hits")
                continue
            top_id, lbl_el, lbl_en, mime, src = hits[0]
            blob = conn.execute("SELECT data FROM symbol_blobs WHERE symbol_id = ?", (top_id,)).fetchone()[0]
            decoded_info = _decode_blob(mime, blob, max_dim=max_dim)
            decoded_ids.add(top_id)
            print(f"  [OK]   '{q:10s}' -> {top_id} [{src:8s}] (el='{lbl_el}', en='{lbl_en}') [{decoded_info}]")

        if failed_queries:
            raise AssertionError(f"{pack_id}: missing search hits for queries: {failed_queries}")

        # Sample 50 additional evenly spaced blobs across the pack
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
            _decode_blob(mime, data, max_dim=max_dim)
            decoded_ids.add(sid)

        mt_samples = conn.execute(
            """
            SELECT id, primary_label_en, primary_label_el
            FROM symbols
            WHERE el_source = 'mt'
            ORDER BY RANDOM()
            LIMIT ?
            """,
            (mt_sample_limit,),
        ).fetchall()
        print(f"\n  --- {len(mt_samples)} Random MT Spot-Check Samples ({pack_id}) ---")
        for sid, en_lbl, el_lbl in mt_samples:
            print(f"    {sid:32s} | {en_lbl:28s} -> {el_lbl}")

        greek_pct = 100.0 * greek_count / sym_count
        return {
            "pack_id": pack_id,
            "license_id": meta["license_id"],
            "symbol_count": sym_count,
            "greek_count": greek_count,
            "greek_pct": greek_pct,
            "upstream": src_counts.get("upstream", 0),
            "override": src_counts.get("override", 0),
            "omw": src_counts.get("omw", 0),
            "mt": src_counts.get("mt", 0),
            "unmatched": src_counts.get("none", 0),
            "size_mb": actual_bytes / (1024 * 1024),
            "sha256": actual_sha,
            "blobs_decoded": len(decoded_ids),
            "query_hits": f"{len(all_queries) - len(absent_queries)}/{len(all_queries)}",
        }
    finally:
        conn.close()


def main() -> None:
    targets = discover_built_packs(DIST_DIR)
    if not targets:
        raise FileNotFoundError(f"No built .sqlite packs found under {DIST_DIR}")

    summaries = [verify_single_pack(p, mt_sample_limit=10) for p in targets]

    print("\n=== Symbol Pack Verification & Provenance Summary ===")
    header = (
        f"{'Pack ID':22s} | {'Symbols':>7s} | {'Greek (%)':>14s} | "
        f"{'Upstream':>8s} | {'Override':>8s} | {'OMW':>6s} | {'MT':>6s} | {'None':>5s} | "
        f"{'MB':>6s} | SHA-256"
    )
    print(header)
    print("-" * len(header) + "-" * 58)
    for s in summaries:
        greek_str = f"{s['greek_count']} ({s['greek_pct']:.1f}%)"
        print(
            f"{s['pack_id']:22s} | {s['symbol_count']:7,d} | {greek_str:>14s} | "
            f"{s['upstream']:8,d} | {s['override']:8,d} | {s['omw']:6,d} | "
            f"{s['mt']:6,d} | {s['unmatched']:5,d} | {s['size_mb']:6.2f} | {s['sha256']}"
        )


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"\n[VERIFY FAILED] {exc}", file=sys.stderr)
        sys.exit(1)
