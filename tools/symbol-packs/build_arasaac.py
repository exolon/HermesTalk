"""Builds the offline ARASAAC Greek (CC BY-NC-SA 4.0) SQLite + FTS5 symbol pack."""

from __future__ import annotations

import argparse
import asyncio
import io
import json
import os
import time
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Any

import httpx
from PIL import Image

from greek_enricher import (
    ENRICHMENT_ATTRIBUTION,
    EnrichmentResult,
    GreekEnricher,
    MarianMtGreekTranslator,
    OmwGreekIndex,
    pos_hint_from_arasaac_entry,
)
from greek_norm import (
    build_normalized_search,
    dedupe_preserve_order,
    normalize_english_lemma,
)
from schema import SymbolPackBuilder, SymbolRecord, write_pack_manifest

PACK_ROOT = Path(__file__).resolve().parent
CACHE_DIR = PACK_ROOT / ".cache" / "arasaac"
PNG_CACHE_DIR = CACHE_DIR / "png"
DIST_DIR = PACK_ROOT / "dist" / "arasaac-el-v1"
OVERRIDES_PATH = PACK_ROOT / "core_el_overrides.json"

ARASAAC_API_EL = "https://api.arasaac.org/v1/pictograms/all/el"
ARASAAC_API_EN = "https://api.arasaac.org/v1/pictograms/all/en"
ARASAAC_PNG_URL = "https://static.arasaac.org/pictograms/{pid}/{pid}_300.png"

PNG_MAGIC = b"\x89PNG\r\n\x1a\n"
MAX_WORKERS = 10
MAX_RETRIES = 4
USER_AGENT = "HermesTalk-SymbolPackager/1.0 (+https://github.com/exolon/HermesTalk)"

PACK_META = {
    "pack_id": "arasaac-el-v1",
    "version": "1.0.0",
    "display_name": "ARASAAC Greek (Ελληνικά)",
    "license_id": "CC-BY-NC-SA-4.0",
    "attribution": (
        "ARASAAC pictograms are property of the Government of Aragon (CATEDU) "
        "and created by Sergio Palao for ARASAAC (https://arasaac.org), "
        "distributed under CC BY-NC-SA 4.0."
    ),
    "enrichment_attribution": ENRICHMENT_ATTRIBUTION,
    "source_url": "https://arasaac.org",
    "image_format": "webp-lossless",
}


def load_core_overrides() -> dict[str, list[str]]:
    raw = json.loads(OVERRIDES_PATH.read_text(encoding="utf-8"))
    return {
        normalize_english_lemma(k): list(v)
        for k, v in raw.items()
        if not k.startswith("_") and isinstance(v, list)
    }


def fetch_json_cached(url: str, dest: Path, refresh: bool = False) -> list[dict[str, Any]]:
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and dest.stat().st_size > 100 and not refresh:
        print(f"[arasaac] Using cached metadata: {dest.name}")
        return json.loads(dest.read_text(encoding="utf-8"))

    print(f"[arasaac] Fetching {url} ...")
    with httpx.Client(http2=True, timeout=120.0, headers={"User-Agent": USER_AGENT}) as client:
        resp = client.get(url)
        resp.raise_for_status()
        dest.write_bytes(resp.content)
        return resp.json()


def _is_valid_cached_png(path: Path) -> bool:
    if not path.exists() or path.stat().st_size < 64:
        return False
    with path.open("rb") as f:
        return f.read(8) == PNG_MAGIC


async def _download_one_png(
    client: httpx.AsyncClient,
    sem: asyncio.Semaphore,
    pid: int,
    stats: dict[str, int],
    total: int,
) -> None:
    out_path = PNG_CACHE_DIR / f"{pid}.png"
    if _is_valid_cached_png(out_path):
        stats["cached"] += 1
        return

    url = ARASAAC_PNG_URL.format(pid=pid)
    async with sem:
        for attempt in range(MAX_RETRIES):
            try:
                resp = await client.get(url)
                if resp.status_code == 200 and resp.content.startswith(PNG_MAGIC):
                    tmp = out_path.with_suffix(".png.part")
                    tmp.write_bytes(resp.content)
                    tmp.replace(out_path)
                    stats["downloaded"] += 1
                    done = stats["cached"] + stats["downloaded"] + stats["missing"] + stats["failed"]
                    if stats["downloaded"] % 500 == 0 or done == total:
                        print(
                            f"[arasaac] Images progress: {done}/{total} "
                            f"(downloaded={stats['downloaded']}, cached={stats['cached']}, "
                            f"missing={stats['missing']}, failed={stats['failed']})",
                            flush=True,
                        )
                    return
                if resp.status_code == 404:
                    stats["missing"] += 1
                    return
                if resp.status_code in (429, 500, 502, 503, 504):
                    await asyncio.sleep(0.5 * (2**attempt))
                    continue
                stats["failed"] += 1
                return
            except (httpx.HTTPError, OSError):
                if attempt + 1 < MAX_RETRIES:
                    await asyncio.sleep(0.5 * (2**attempt))
                else:
                    stats["failed"] += 1
                    return


async def download_all_pngs(pids: list[int]) -> dict[str, int]:
    PNG_CACHE_DIR.mkdir(parents=True, exist_ok=True)
    sem = asyncio.Semaphore(MAX_WORKERS)
    stats = {"cached": 0, "downloaded": 0, "missing": 0, "failed": 0}
    limits = httpx.Limits(max_connections=MAX_WORKERS, max_keepalive_connections=MAX_WORKERS)
    timeout = httpx.Timeout(30.0, connect=15.0)
    async with httpx.AsyncClient(
        http2=True,
        limits=limits,
        timeout=timeout,
        headers={"User-Agent": USER_AGENT},
        follow_redirects=True,
    ) as client:
        tasks = [
            asyncio.create_task(_download_one_png(client, sem, pid, stats, len(pids)))
            for pid in pids
        ]
        await asyncio.gather(*tasks)
    print(
        f"[arasaac] Download complete: total={len(pids)}, "
        f"downloaded={stats['downloaded']}, cached={stats['cached']}, "
        f"missing={stats['missing']}, failed={stats['failed']}"
    )
    return stats


def _extract_keywords(entry: dict[str, Any] | None) -> list[str]:
    if not entry:
        return []
    raw_kws = entry.get("keywords") or []
    result: list[str] = []
    for kw in raw_kws:
        word = str(kw.get("keyword", "")).strip()
        if word:
            result.append(word)
        plural = str(kw.get("plural", "")).strip()
        if plural and plural != word:
            result.append(plural)
    return dedupe_preserve_order(result)


def _encode_png_to_webp(png_path: Path) -> tuple[bytes, str, int, int] | None:
    if not _is_valid_cached_png(png_path):
        return None
    raw_png = png_path.read_bytes()
    with Image.open(io.BytesIO(raw_png)) as img:
        img.load()
        width, height = img.size
        buf = io.BytesIO()
        img.save(buf, format="WEBP", lossless=True, method=4)
        webp_bytes = buf.getvalue()

    if len(webp_bytes) <= len(raw_png):
        return webp_bytes, "image/webp", width, height
    return raw_png, "image/png", width, height


def _build_record(
    pid: int,
    el_entry: dict[str, Any] | None,
    en_entry: dict[str, Any] | None,
    kws_en: list[str],
    enriched: EnrichmentResult,
) -> SymbolRecord | None:
    png_path = PNG_CACHE_DIR / f"{pid}.png"
    encoded = _encode_png_to_webp(png_path)
    if encoded is None:
        return None
    blob, mime_type, width, height = encoded

    kws_el = enriched.keywords_el
    primary_el = kws_el[0] if kws_el else ""
    primary_en = kws_en[0] if kws_en else ""
    cats = dedupe_preserve_order(
        [str(c) for c in ((el_entry or {}).get("categories") or [])]
        + [str(c) for c in ((en_entry or {}).get("categories") or [])]
    )

    keywords_el_str = ", ".join(kws_el)
    keywords_en_str = ", ".join(kws_en)
    categories_str = ", ".join(cats)
    norm_search = build_normalized_search(primary_el, kws_el, primary_en, kws_en)

    return SymbolRecord(
        symbol_id=f"arasaac_{pid}",
        primary_label_el=primary_el,
        primary_label_en=primary_en,
        keywords_el=keywords_el_str,
        keywords_en=keywords_en_str,
        categories=categories_str,
        normalized_search=norm_search,
        mime_type=mime_type,
        width=width,
        height=height,
        blob=blob,
        el_source=enriched.el_source,
    )


def main() -> None:
    parser = argparse.ArgumentParser(description="Build ARASAAC Greek offline SQLite symbol pack.")
    parser.add_argument("--refresh-meta", action="store_true", help="Re-fetch ARASAAC API JSON.")
    parser.add_argument("--limit", type=int, default=0, help="Optional limit for smoke testing (0 = all).")
    args = parser.parse_args()

    t0 = time.perf_counter()
    el_list = fetch_json_cached(ARASAAC_API_EL, CACHE_DIR / "pictograms_el.json", args.refresh_meta)
    en_list = fetch_json_cached(ARASAAC_API_EN, CACHE_DIR / "pictograms_en.json", args.refresh_meta)
    overrides = load_core_overrides()
    omw_index = OmwGreekIndex.load()
    mt_translator = MarianMtGreekTranslator()
    enricher = GreekEnricher(overrides=overrides, omw_index=omw_index, mt_translator=mt_translator)

    el_by_id = {int(item["_id"]): item for item in el_list if "_id" in item}
    en_by_id = {int(item["_id"]): item for item in en_list if "_id" in item}
    all_pids = sorted(set(el_by_id.keys()) | set(en_by_id.keys()))
    if args.limit > 0:
        all_pids = all_pids[: args.limit]
    print(
        f"[arasaac] Catalog merged: el={len(el_by_id)}, en={len(en_by_id)}, "
        f"union={len(all_pids)} pictograms"
    )

    asyncio.run(download_all_pngs(all_pids))

    # Pass 1: Tier 1 (upstream ARASAAC / core overrides) + Tier 2 (OMW), gather Tier 3 MT targets
    kws_en_by_pid: dict[int, list[str]] = {}
    tier12_by_pid: dict[int, EnrichmentResult] = {}
    mt_targets: list[str] = []

    for pid in all_pids:
        el_entry = el_by_id.get(pid)
        en_entry = en_by_id.get(pid)
        upstream_el = _extract_keywords(el_entry)
        kws_en = _extract_keywords(en_entry)
        kws_en_by_pid[pid] = kws_en
        pos_hint = pos_hint_from_arasaac_entry(en_entry)
        t12 = enricher.resolve_tier1_and_tier2(upstream_el, kws_en, pos_hint=pos_hint)
        tier12_by_pid[pid] = t12
        if not t12.keywords_el and kws_en:
            mt_targets.append(kws_en[0])

    # Tier 3: Batched local OPUS-MT translation ONLY for symbols missing Greek after Tiers 1 & 2
    mt_translator.translate_missing(mt_targets, batch_size=64, max_new_tokens=32)

    enriched_by_pid: dict[int, EnrichmentResult] = {}
    for pid in all_pids:
        kws_en = kws_en_by_pid[pid]
        primary_en = kws_en[0] if kws_en else ""
        enriched_by_pid[pid] = enricher.resolve_with_mt_fallback(tier12_by_pid[pid], primary_en)

    print(f"[arasaac] Encoding lossless WebP + building SQLite with {os.cpu_count() or 4} threads ...")
    db_path = DIST_DIR / "arasaac-el-v1.sqlite"
    builder = SymbolPackBuilder(db_path)

    source_counts: Counter[str] = Counter()
    webp_count = 0
    png_fallback = 0
    batch: list[SymbolRecord] = []

    with ThreadPoolExecutor(max_workers=os.cpu_count() or 4) as pool:
        futures = [
            pool.submit(
                _build_record,
                pid,
                el_by_id.get(pid),
                en_by_id.get(pid),
                kws_en_by_pid[pid],
                enriched_by_pid[pid],
            )
            for pid in all_pids
        ]
        for idx, fut in enumerate(futures, start=1):
            rec = fut.result()
            if rec is None:
                continue
            source_counts[rec.el_source] += 1
            if rec.mime_type == "image/webp":
                webp_count += 1
            else:
                png_fallback += 1
            batch.append(rec)
            if len(batch) >= 500:
                builder.insert_symbols(batch)
                batch.clear()
            if idx % 2000 == 0 or idx == len(all_pids):
                print(f"[arasaac] Packaged {idx}/{len(all_pids)} symbols ...", flush=True)

    if batch:
        builder.insert_symbols(batch)

    greek_indexed = builder.symbol_count - source_counts.get("none", 0)
    el_counts_dict = {
        k: source_counts.get(k, 0) for k in ("upstream", "override", "omw", "mt", "none")
    }
    meta = builder.finalize(PACK_META)
    manifest_path = write_pack_manifest(db_path, meta, greek_indexed, el_counts_dict)
    elapsed = time.perf_counter() - t0
    size_mb = db_path.stat().st_size / (1024 * 1024)
    pct = 100.0 * greek_indexed / max(1, builder.symbol_count)
    print(
        f"[arasaac] Done in {elapsed:.1f}s -> {db_path} ({size_mb:.2f} MB) | "
        f"symbols={builder.symbol_count}, greek={greek_indexed} ({pct:.1f}%), "
        f"sources={el_counts_dict}, webp={webp_count}, png_fallback={png_fallback} | "
        f"manifest={manifest_path}"
    )


if __name__ == "__main__":
    main()
