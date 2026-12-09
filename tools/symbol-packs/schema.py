"""Shared read-only SQLite + FTS5 symbol-pack builder and manifest writer."""

from __future__ import annotations

import hashlib
import json
import sqlite3
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any


@dataclass(frozen=True)
class SymbolRecord:
    symbol_id: str
    primary_label_el: str
    primary_label_en: str
    keywords_el: str
    keywords_en: str
    categories: str
    normalized_search: str
    mime_type: str
    width: int
    height: int
    blob: bytes
    el_source: str = "none"


SCHEMA_SQL = """
CREATE TABLE pack_meta (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL
);

CREATE TABLE symbols (
    id TEXT PRIMARY KEY,
    primary_label_el TEXT NOT NULL,
    primary_label_en TEXT NOT NULL,
    keywords_el TEXT NOT NULL,
    keywords_en TEXT NOT NULL,
    categories TEXT NOT NULL,
    normalized_search TEXT NOT NULL,
    mime_type TEXT NOT NULL,
    width INTEGER NOT NULL,
    height INTEGER NOT NULL,
    el_source TEXT NOT NULL DEFAULT 'none'
);

CREATE TABLE symbol_blobs (
    symbol_id TEXT PRIMARY KEY,
    data BLOB NOT NULL
);

CREATE VIRTUAL TABLE symbols_fts USING fts5(
    symbol_id UNINDEXED,
    primary_label_el,
    keywords_el,
    primary_label_en,
    keywords_en,
    normalized_search,
    tokenize='unicode61 remove_diacritics 2'
);
"""


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


class SymbolPackBuilder:
    """Writes a compact, single-file, read-only SQLite + FTS5 symbol pack."""

    def __init__(self, db_path: Path) -> None:
        self.db_path = db_path
        self.stage_path = db_path.with_suffix(".sqlite.building")
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        for suffix in ("", "-wal", "-shm", "-journal"):
            stale = Path(f"{self.stage_path}{suffix}")
            if stale.exists():
                stale.unlink()

        self.conn = sqlite3.connect(str(self.stage_path))
        self.conn.execute("PRAGMA page_size = 8192;")
        self.conn.execute("PRAGMA journal_mode = MEMORY;")
        self.conn.execute("PRAGMA synchronous = OFF;")
        self.conn.executescript(SCHEMA_SQL)
        self.symbol_count = 0

    def insert_symbols(self, records: list[SymbolRecord]) -> None:
        with self.conn:
            self.conn.executemany(
                """
                INSERT INTO symbols (
                    id, primary_label_el, primary_label_en, keywords_el, keywords_en,
                    categories, normalized_search, mime_type, width, height, el_source
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                [
                    (
                        r.symbol_id,
                        r.primary_label_el,
                        r.primary_label_en,
                        r.keywords_el,
                        r.keywords_en,
                        r.categories,
                        r.normalized_search,
                        r.mime_type,
                        r.width,
                        r.height,
                        r.el_source,
                    )
                    for r in records
                ],
            )
            self.conn.executemany(
                "INSERT INTO symbol_blobs (symbol_id, data) VALUES (?, ?)",
                [(r.symbol_id, r.blob) for r in records],
            )
            self.conn.executemany(
                """
                INSERT INTO symbols_fts (
                    symbol_id, primary_label_el, keywords_el,
                    primary_label_en, keywords_en, normalized_search
                ) VALUES (?, ?, ?, ?, ?, ?)
                """,
                [
                    (
                        r.symbol_id,
                        r.primary_label_el,
                        r.keywords_el,
                        r.primary_label_en,
                        r.keywords_en,
                        r.normalized_search,
                    )
                    for r in records
                ],
            )
        self.symbol_count += len(records)

    def finalize(self, meta: dict[str, str]) -> dict[str, str]:
        """Writes pack_meta, optimizes FTS5, and compacts into a single 8192-byte-page SQLite file."""
        full_meta = {
            **meta,
            "symbol_count": str(self.symbol_count),
            "built_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        }
        with self.conn:
            self.conn.executemany(
                "INSERT OR REPLACE INTO pack_meta (key, value) VALUES (?, ?)",
                sorted(full_meta.items()),
            )
            self.conn.execute("INSERT INTO symbols_fts(symbols_fts) VALUES('optimize');")

        self.conn.execute("PRAGMA journal_mode = DELETE;")
        self.conn.execute("PRAGMA page_size = 8192;")
        self.conn.execute("ANALYZE;")
        self.conn.execute("VACUUM;")
        self.conn.close()
        self.stage_path.replace(self.db_path)
        return full_meta


def write_pack_manifest(
    db_path: Path,
    meta: dict[str, str],
    greek_indexed_count: int,
    el_source_counts: dict[str, int] | None = None,
) -> Path:
    """Writes manifest.json next to the finalized .sqlite pack."""
    size_bytes = db_path.stat().st_size
    manifest: dict[str, Any] = {
        "pack_id": meta["pack_id"],
        "version": meta["version"],
        "display_name": meta["display_name"],
        "license_id": meta["license_id"],
        "attribution": meta["attribution"],
        "enrichment_attribution": meta.get("enrichment_attribution", ""),
        "source_url": meta["source_url"],
        "image_format": meta["image_format"],
        "built_at": meta["built_at"],
        "filename": db_path.name,
        "bytes": size_bytes,
        "mb": round(size_bytes / (1024 * 1024), 2),
        "sha256": sha256_file(db_path),
        "symbol_count": int(meta["symbol_count"]),
        "greek_indexed_count": greek_indexed_count,
    }
    if el_source_counts is not None:
        manifest["el_source_counts"] = el_source_counts
    manifest_path = db_path.parent / "manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return manifest_path
