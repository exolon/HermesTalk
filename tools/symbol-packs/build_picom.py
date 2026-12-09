"""Builds offline SQLite + FTS5 packs for the CC BY-SA 4.0 PiCom AI symbol sets."""

from __future__ import annotations

import argparse
import os
import re
import time
import zipfile
from collections import Counter
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

from build_arasaac import load_core_overrides
from build_mulberry import build_arasaac_en_to_el
from greek_enricher import (
    ENRICHMENT_ATTRIBUTION,
    EnrichmentResult,
    GreekEnricher,
    MarianMtGreekTranslator,
    OmwGreekIndex,
)
from greek_norm import (
    build_normalized_search,
    dedupe_preserve_order,
    normalize_english_lemma,
)
from picom_sources import (
    PICOM_CACHE_DIR,
    PICOM_SETS,
    PicomSetSpec,
    RawSymbolSource,
    load_entries_from_api,
    load_entries_from_zip,
    optimize_image_payload,
)
from schema import SymbolPackBuilder, SymbolRecord, write_pack_manifest

PACK_ROOT = Path(__file__).resolve().parent
DIST_ROOT = PACK_ROOT / "dist"

_LEADING_NUM_DUP_RE = re.compile(r"^\d+\s+([a-zA-Z].*)$")


def _lookup_candidates(primary_en: str) -> list[str]:
    """Builds ordered normalized English candidates for Tier 1/2 Greek lookup."""
    candidates: list[str] = []

    def add(raw: str) -> None:
        norm = normalize_english_lemma(raw)
        if norm and norm not in candidates:
            candidates.append(norm)

    add(primary_en)
    m = _LEADING_NUM_DUP_RE.match(primary_en.strip())
    if m:
        add(m.group(1))
    norm_main = normalize_english_lemma(primary_en)
    if norm_main.startswith("the ") and len(norm_main) > 4:
        add(norm_main[4:])
    if norm_main.startswith("a ") and len(norm_main) > 2:
        add(norm_main[2:])
    if norm_main.startswith("an ") and len(norm_main) > 3:
        add(norm_main[3:])
    return candidates


def _resolve_entries_for_set(spec: PicomSetSpec, cache_dir: Path) -> tuple[list[RawSymbolSource], Path | None]:
    zip_path = cache_dir / spec.zip_filename
    if zip_path.is_file():
        print(f"[{spec.pack_id}] Loading local ZIP: {zip_path}")
        return load_entries_from_zip(spec, zip_path), zip_path

    api_key = os.environ.get("GLOBALSYMBOLS_API_KEY", "").strip()
    if api_key:
        print(f"[{spec.pack_id}] Local ZIP absent; fetching via Global Symbols API v2 ({spec.slug}) ...")
        return load_entries_from_api(spec, api_key=api_key, cache_dir=cache_dir), None

    raise FileNotFoundError(
        f"Missing required PiCom ZIP for '{spec.pack_id}': expected {zip_path}. "
        f"Download '{spec.zip_filename}' into {cache_dir} or set GLOBALSYMBOLS_API_KEY to use the API v2 fallback."
    )


def _build_symbol_record(item: tuple[RawSymbolSource, EnrichmentResult, bytes]) -> SymbolRecord:
    src, final_el, raw_bytes = item
    blob, mime_type, width, height = optimize_image_payload(raw_bytes, src.ext)
    kws_el = final_el.keywords_el
    primary_el = kws_el[0] if kws_el else ""
    norm_search = build_normalized_search(primary_el, kws_el, src.primary_label_en, src.keywords_en)
    return SymbolRecord(
        symbol_id=src.symbol_id,
        primary_label_el=primary_el,
        primary_label_en=src.primary_label_en,
        keywords_el=", ".join(kws_el),
        keywords_en=", ".join(src.keywords_en),
        categories=", ".join(dedupe_preserve_order(src.categories)),
        normalized_search=norm_search,
        mime_type=mime_type,
        width=width,
        height=height,
        blob=blob,
        el_source=final_el.el_source,
    )


def _encode_batch(
    batch: list[tuple[RawSymbolSource, EnrichmentResult, bytes]],
    pool: ProcessPoolExecutor | None,
) -> list[SymbolRecord]:
    if pool is None:
        return [_build_symbol_record(it) for it in batch]
    return list(pool.map(_build_symbol_record, batch, chunksize=16))


def build_picom_set(
    spec: PicomSetSpec,
    overrides: dict[str, list[str]],
    arasaac_en_to_el: dict[str, list[str]],
    enricher: GreekEnricher,
    mt_translator: MarianMtGreekTranslator,
    cache_dir: Path = PICOM_CACHE_DIR,
    dist_root: Path = DIST_ROOT,
    workers: int = 8,
) -> Path:
    t0 = time.perf_counter()
    entries, zip_path = _resolve_entries_for_set(spec, cache_dir)
    print(f"[{spec.pack_id}] Discovered {len(entries):,} symbols; resolving Tiers 1 & 2 Greek keywords ...")

    tier12_results: list[tuple[RawSymbolSource, EnrichmentResult, str]] = []
    mt_targets: list[str] = []

    for src in entries:
        candidates = _lookup_candidates(src.primary_label_en)

        # Tier 1a: Bundled metadata Greek (if ZIP provided it)
        if src.upstream_el:
            t12 = enricher.resolve_tier1_and_tier2(src.upstream_el, candidates)
        else:
            # Tier 1b: Curated core_el_overrides.json
            override_hits: list[str] = []
            for cand in candidates:
                if cand in overrides:
                    override_hits.extend(overrides[cand])

            # Tier 1c: Upstream ARASAAC en<->el exact match on primary candidates
            arasaac_hits: list[str] = []
            for cand in candidates[:3]:
                if cand in arasaac_en_to_el:
                    arasaac_hits.extend(arasaac_en_to_el[cand][:3])
                    break

            if override_hits:
                t12 = EnrichmentResult(
                    keywords_el=dedupe_preserve_order([*override_hits, *arasaac_hits])[:10],
                    el_source="override",
                )
            elif arasaac_hits:
                t12 = EnrichmentResult(
                    keywords_el=dedupe_preserve_order(arasaac_hits)[:10],
                    el_source="upstream",
                )
            else:
                # Tier 2: OMW (omw-en:1.4 + omw-el:1.4)
                t12 = enricher.resolve_tier1_and_tier2([], candidates)

        mt_prompt = candidates[0] if candidates else normalize_english_lemma(src.primary_label_en)
        if not t12.keywords_el and mt_prompt:
            mt_targets.append(mt_prompt)
        tier12_results.append((src, t12, mt_prompt))

    # Tier 3: Batched local OPUS-MT fallback for unmatched labels (reuses & updates .cache/mt_en_el.json)
    mt_translator.translate_missing(mt_targets, batch_size=64, max_new_tokens=32)

    resolved_items: list[tuple[RawSymbolSource, EnrichmentResult]] = []
    source_counts: Counter[str] = Counter()
    for src, t12, mt_prompt in tier12_results:
        final = enricher.resolve_with_mt_fallback(t12, mt_prompt)
        source_counts[final.el_source] += 1
        resolved_items.append((src, final))

    db_path = dist_root / spec.pack_id / f"{spec.pack_id}.sqlite"
    builder = SymbolPackBuilder(db_path)

    print(
        f"[{spec.pack_id}] Optimizing {len(resolved_items):,} images to <=300px WebP (q=82, workers={workers}) ..."
    )
    t_img = time.perf_counter()
    batch_size = 500
    zf = zipfile.ZipFile(zip_path, "r") if zip_path is not None else None
    pool = ProcessPoolExecutor(max_workers=workers) if workers > 1 else None
    try:
        for start in range(0, len(resolved_items), batch_size):
            chunk = resolved_items[start : start + batch_size]
            payload_batch: list[tuple[RawSymbolSource, EnrichmentResult, bytes]] = []
            for src, final_el in chunk:
                if zf is not None and src.zip_member is not None:
                    raw_bytes = zf.read(src.zip_member)
                elif src.local_file is not None:
                    raw_bytes = src.local_file.read_bytes()
                else:
                    raise RuntimeError(f"Symbol {src.symbol_id} has neither zip_member nor local_file")
                payload_batch.append((src, final_el, raw_bytes))

            records = _encode_batch(payload_batch, pool=pool)
            builder.insert_symbols(records)
            done = min(start + batch_size, len(resolved_items))
            if done % 2000 == 0 or done == len(resolved_items):
                rate = done / max(time.perf_counter() - t_img, 0.1)
                print(f"[{spec.pack_id}] Encoded & inserted {done:,}/{len(resolved_items):,} ({rate:.0f} img/s)", flush=True)
    finally:
        if pool is not None:
            pool.shutdown(wait=True)
        if zf is not None:
            zf.close()

    greek_indexed = builder.symbol_count - source_counts.get("none", 0)
    el_counts_dict = {k: source_counts.get(k, 0) for k in ("upstream", "override", "omw", "mt", "none")}
    pack_meta = {
        "pack_id": spec.pack_id,
        "version": "1.0.0",
        "display_name": spec.display_name,
        "license_id": "CC-BY-SA-4.0",
        "attribution": spec.attribution,
        "enrichment_attribution": ENRICHMENT_ATTRIBUTION,
        "source_url": spec.source_url,
        "image_format": "webp-300-q82",
    }
    meta = builder.finalize(pack_meta)
    manifest_path = write_pack_manifest(db_path, meta, greek_indexed, el_counts_dict)

    elapsed = time.perf_counter() - t0
    size_mb = db_path.stat().st_size / (1024 * 1024)
    pct = 100.0 * greek_indexed / max(1, builder.symbol_count)
    print(
        f"[{spec.pack_id}] Done in {elapsed:.1f}s -> {db_path} ({size_mb:.2f} MB) | "
        f"symbols={builder.symbol_count:,}, greek={greek_indexed:,} ({pct:.1f}%), "
        f"sources={el_counts_dict} | manifest={manifest_path}"
    )
    return db_path


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Build offline SQLite FTS5 packs for PiCom AI symbol sets.")
    parser.add_argument(
        "--sets",
        nargs="+",
        choices=list(PICOM_SETS.keys()),
        default=list(PICOM_SETS.keys()),
        help="PiCom AI pack IDs to build (default: all three).",
    )
    parser.add_argument(
        "--workers",
        type=int,
        default=min(12, max(2, os.cpu_count() or 4)),
        help="Worker threads for Pillow 300px WebP encoding.",
    )
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    overrides = load_core_overrides()
    arasaac_en_to_el = build_arasaac_en_to_el()
    omw_index = OmwGreekIndex.load()
    mt_translator = MarianMtGreekTranslator()
    enricher = GreekEnricher(overrides=overrides, omw_index=omw_index, mt_translator=mt_translator)

    for pack_id in args.sets:
        build_picom_set(
            spec=PICOM_SETS[pack_id],
            overrides=overrides,
            arasaac_en_to_el=arasaac_en_to_el,
            enricher=enricher,
            mt_translator=mt_translator,
            workers=args.workers,
        )


if __name__ == "__main__":
    main()
