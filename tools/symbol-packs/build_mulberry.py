"""Builds the offline Mulberry Symbols v3.6.1 (CC BY-SA 4.0) SQLite + FTS5 symbol pack."""

from __future__ import annotations

import csv
import gzip
import io
import re
import time
import zipfile
from collections import Counter
from pathlib import Path

import httpx

from build_arasaac import (
    ARASAAC_API_EL,
    ARASAAC_API_EN,
    CACHE_DIR as ARASAAC_CACHE_DIR,
    fetch_json_cached,
    load_core_overrides,
)
from greek_enricher import (
    ENRICHMENT_ATTRIBUTION,
    EnrichmentResult,
    GreekEnricher,
    MarianMtGreekTranslator,
    OmwGreekIndex,
    pos_hint_from_mulberry_grammar,
)
from greek_norm import (
    build_normalized_search,
    dedupe_preserve_order,
    normalize_english_lemma,
)
from schema import SymbolPackBuilder, SymbolRecord, sha256_file, write_pack_manifest

PACK_ROOT = Path(__file__).resolve().parent
CACHE_DIR = PACK_ROOT / ".cache" / "mulberry"
DIST_DIR = PACK_ROOT / "dist" / "mulberry-v1"

MULBERRY_ZIP_URL = (
    "https://github.com/mulberrysymbols/mulberry-symbols/releases/download/v3.6.1/mulberry-symbols.zip"
)
MULBERRY_ZIP_SHA256 = "9da3f23a17bd71aec3c94eae9a3367e977e7b65d3d7feeaadb3f4690182aa05b"

MULBERRY_CSV_URL = (
    "https://github.com/mulberrysymbols/mulberry-symbols/releases/download/v3.6.1/symbol-info.csv"
)
MULBERRY_CSV_SHA256 = "7ab9c0a3a964334c4f8d38fb2d49bd3e08a3be652a1eca36ac9036ba7adc568c"

USER_AGENT = "HermesTalk-SymbolPackager/1.0 (+https://github.com/exolon/HermesTalk)"

PACK_META = {
    "pack_id": "mulberry-v1",
    "version": "3.6.1",
    "display_name": "Mulberry Symbols v3.6.1",
    "license_id": "CC-BY-SA-4.0",
    "attribution": (
        "Mulberry Symbols v3.6.1, Copyright 2018-2026 Steve Lee "
        "(https://mulberrysymbols.org), distributed under CC BY-SA 4.0."
    ),
    "enrichment_attribution": ENRICHMENT_ATTRIBUTION,
    "source_url": "https://mulberrysymbols.org",
    "image_format": "svg+gzip",
}

_VIEWBOX_RE = re.compile(r'viewBox\s*=\s*["\']\s*[-.\d]+\s+[-.\d]+\s+([.\d]+)\s+([.\d]+)\s*["\']')
_WIDTH_RE = re.compile(r'\bwidth\s*=\s*["\']\s*([.\d]+)')
_HEIGHT_RE = re.compile(r'\bheight\s*=\s*["\']\s*([.\d]+)')
_SUFFIX_NOISE_RE = re.compile(
    r"\s*,?\s*\b(to|a|an|the|parent|female|male|lady|ladies|man|mans|woman|boy|girl|person|1a|1b|2a|2b|1|2|3|4|5)\b$",
    re.IGNORECASE,
)


def download_verified(url: str, dest: Path, expected_sha256: str) -> Path:
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and sha256_file(dest) == expected_sha256:
        print(f"[mulberry] Verified cached {dest.name} (SHA-256 OK)")
        return dest

    print(f"[mulberry] Downloading {url} ...")
    tmp = dest.with_suffix(dest.suffix + ".part")
    with httpx.Client(http2=True, timeout=180.0, follow_redirects=True, headers={"User-Agent": USER_AGENT}) as client:
        with client.stream("GET", url) as resp:
            resp.raise_for_status()
            with tmp.open("wb") as f:
                for chunk in resp.iter_bytes(chunk_size=1024 * 256):
                    f.write(chunk)

    actual = sha256_file(tmp)
    if actual != expected_sha256:
        tmp.unlink(missing_ok=True)
        raise ValueError(f"SHA-256 mismatch for {dest.name}: expected {expected_sha256}, got {actual}")
    tmp.replace(dest)
    print(f"[mulberry] Downloaded and verified {dest.name} ({dest.stat().st_size / (1024 * 1024):.2f} MB)")
    return dest


def build_arasaac_en_to_el() -> dict[str, list[str]]:
    """Builds a deterministic English -> Greek dictionary from upstream ARASAAC en<->el."""
    el_list = fetch_json_cached(ARASAAC_API_EL, ARASAAC_CACHE_DIR / "pictograms_el.json")
    en_list = fetch_json_cached(ARASAAC_API_EN, ARASAAC_CACHE_DIR / "pictograms_en.json")

    el_by_id: dict[int, list[str]] = {}
    for item in el_list:
        pid = item.get("_id")
        if pid is None:
            continue
        kws = [str(k.get("keyword", "")).strip() for k in (item.get("keywords") or []) if k.get("keyword")]
        if kws:
            el_by_id[int(pid)] = dedupe_preserve_order(kws)

    en_to_el: dict[str, list[str]] = {}
    for item in en_list:
        pid = item.get("_id")
        if pid is None or int(pid) not in el_by_id:
            continue
        el_words = el_by_id[int(pid)]
        for k in item.get("keywords") or []:
            en_kw = normalize_english_lemma(str(k.get("keyword", "")))
            if not en_kw:
                continue
            bucket = en_to_el.setdefault(en_kw, [])
            for w in el_words[:3]:
                if len(bucket) < 8:
                    bucket.append(w)

    return {k: dedupe_preserve_order(v) for k, v in en_to_el.items()}


def _english_lookup_candidates(raw_name: str, tags: list[str]) -> list[str]:
    """Produces ordered English lookup lemmas for a Mulberry symbol name."""
    candidates: list[str] = []

    def add(s: str) -> None:
        norm = normalize_english_lemma(s)
        if norm and norm not in candidates:
            candidates.append(norm)

    base_part = raw_name.split("_,_")[0]
    add(base_part)
    add(raw_name)

    stripped = normalize_english_lemma(base_part)
    while True:
        next_s = _SUFFIX_NOISE_RE.sub("", stripped).strip()
        if not next_s or next_s == stripped:
            break
        add(next_s)
        stripped = next_s

    for cand in list(candidates):
        if len(cand) > 3 and cand.endswith("s") and not cand.endswith("ss"):
            add(cand[:-1])
        if len(cand) > 4 and cand.endswith("es"):
            add(cand[:-2])

    for tag in tags:
        add(tag)
    return candidates


def _parse_svg_dimensions(svg_bytes: bytes) -> tuple[int, int]:
    head = svg_bytes[:2048].decode("utf-8", errors="ignore")
    m_vb = _VIEWBOX_RE.search(head)
    if m_vb:
        return int(round(float(m_vb.group(1)))), int(round(float(m_vb.group(2))))
    m_w = _WIDTH_RE.search(head)
    m_h = _HEIGHT_RE.search(head)
    if m_w and m_h:
        return int(round(float(m_w.group(1)))), int(round(float(m_h.group(1))))
    return 0, 0


def _read_symbol_info_csv(csv_path: Path) -> list[dict[str, str]]:
    text = csv_path.read_text(encoding="utf-8-sig")
    reader = csv.DictReader(io.StringIO(text))
    return [
        {(k.strip().lower() if k else ""): (v.strip() if v else "") for k, v in row.items()}
        for row in reader
    ]


def main() -> None:
    t0 = time.perf_counter()
    zip_path = download_verified(MULBERRY_ZIP_URL, CACHE_DIR / "mulberry-symbols.zip", MULBERRY_ZIP_SHA256)
    csv_path = download_verified(MULBERRY_CSV_URL, CACHE_DIR / "symbol-info.csv", MULBERRY_CSV_SHA256)

    overrides = load_core_overrides()
    arasaac_en_to_el = build_arasaac_en_to_el()
    omw_index = OmwGreekIndex.load()
    mt_translator = MarianMtGreekTranslator()
    enricher = GreekEnricher(overrides=overrides, omw_index=omw_index, mt_translator=mt_translator)

    csv_rows = _read_symbol_info_csv(csv_path)
    meta_by_stem: dict[str, dict[str, str]] = {}
    for row in csv_rows:
        name = row.get("symbol-en") or row.get("symbol") or row.get("name") or row.get("filename") or ""
        stem = Path(name).stem.lower()
        if stem:
            meta_by_stem[stem] = row

    staged_items: list[dict[str, object]] = []
    mt_targets: list[str] = []
    seen_ids: set[str] = set()

    with zipfile.ZipFile(zip_path, "r") as zf:
        svg_members = sorted(
            [info for info in zf.infolist() if not info.is_dir() and info.filename.lower().endswith(".svg")],
            key=lambda i: i.filename.lower(),
        )
        print(f"[mulberry] Reading {len(svg_members)} SVGs + resolving Tiers 1 & 2 ...")

        for info in svg_members:
            stem = Path(info.filename).stem
            stem_lower = stem.lower()
            symbol_id = f"mulberry_{stem_lower}"
            if symbol_id in seen_ids:
                continue
            seen_ids.add(symbol_id)

            svg_bytes = zf.read(info)
            width, height = _parse_svg_dimensions(svg_bytes)
            gz_blob = gzip.compress(svg_bytes, compresslevel=9, mtime=0)

            row = meta_by_stem.get(stem_lower, {})
            raw_en_label = row.get("symbol-en") or row.get("symbol") or stem
            display_en = normalize_english_lemma(raw_en_label.split("_,_")[0]) or normalize_english_lemma(stem)
            tags = [t.strip() for t in re.split(r"[\s,;/]+", row.get("tags", "")) if t.strip()]
            raw_cat = row.get("category-en", "") or row.get("category", "") or row.get("categories", "")
            cats = [c.strip() for c in re.split(r"[,;/]+", raw_cat) if c.strip()]
            pos_hint = pos_hint_from_mulberry_grammar(row.get("grammar"))

            kws_en = dedupe_preserve_order([display_en, normalize_english_lemma(stem), *tags])
            name_candidates = _english_lookup_candidates(raw_en_label, [])

            # Tier 1a: curated core_el_overrides on symbol name candidates
            override_hits: list[str] = []
            for cand in name_candidates:
                if cand in overrides:
                    override_hits.extend(overrides[cand])

            # Tier 1b: upstream ARASAAC en<->el exact match on primary base lemma
            arasaac_el_hits: list[str] = []
            for cand in name_candidates[:3]:
                if cand in arasaac_en_to_el:
                    arasaac_el_hits.extend(arasaac_en_to_el[cand][:3])
                    break

            if override_hits:
                t12 = EnrichmentResult(
                    keywords_el=dedupe_preserve_order([*override_hits, *arasaac_el_hits])[:10],
                    el_source="override",
                )
            elif arasaac_el_hits:
                t12 = EnrichmentResult(
                    keywords_el=dedupe_preserve_order(arasaac_el_hits)[:10],
                    el_source="upstream",
                )
            else:
                t12 = enricher.resolve_tier1_and_tier2([], name_candidates, pos_hint=pos_hint)

            # Clean primary MT prompt (base English without Mulberry '_,_to' or trailing variant suffixes)
            mt_prompt = display_en
            while True:
                trimmed = _SUFFIX_NOISE_RE.sub("", mt_prompt).strip()
                if not trimmed or trimmed == mt_prompt:
                    break
                mt_prompt = trimmed
            if not t12.keywords_el and mt_prompt:
                mt_targets.append(mt_prompt)

            staged_items.append(
                {
                    "symbol_id": symbol_id,
                    "display_en": display_en,
                    "mt_prompt": mt_prompt,
                    "kws_en": kws_en,
                    "cats": cats,
                    "width": width,
                    "height": height,
                    "gz_blob": gz_blob,
                    "t12": t12,
                }
            )

    # Tier 3: Batched local OPUS-MT translation for unmatched Mulberry labels
    mt_translator.translate_missing(mt_targets, batch_size=64, max_new_tokens=32)

    db_path = DIST_DIR / "mulberry-v1.sqlite"
    builder = SymbolPackBuilder(db_path)
    records: list[SymbolRecord] = []
    source_counts: Counter[str] = Counter()

    for item in staged_items:
        t12 = item["t12"]
        assert isinstance(t12, EnrichmentResult)
        mt_prompt = str(item["mt_prompt"])
        final = enricher.resolve_with_mt_fallback(t12, mt_prompt)
        source_counts[final.el_source] += 1

        kws_el = final.keywords_el
        primary_el = kws_el[0] if kws_el else ""
        display_en = str(item["display_en"])
        kws_en = list(item["kws_en"])  # type: ignore[arg-type]
        cats = list(item["cats"])  # type: ignore[arg-type]

        norm_search = build_normalized_search(primary_el, kws_el, display_en, kws_en)
        records.append(
            SymbolRecord(
                symbol_id=str(item["symbol_id"]),
                primary_label_el=primary_el,
                primary_label_en=display_en,
                keywords_el=", ".join(kws_el),
                keywords_en=", ".join(kws_en),
                categories=", ".join(dedupe_preserve_order(cats)),
                normalized_search=norm_search,
                mime_type="image/svg+xml+gzip",
                width=int(item["width"]),  # type: ignore[arg-type]
                height=int(item["height"]),  # type: ignore[arg-type]
                blob=bytes(item["gz_blob"]),  # type: ignore[arg-type]
                el_source=final.el_source,
            )
        )

    builder.insert_symbols(records)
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
        f"[mulberry] Done in {elapsed:.1f}s -> {db_path} ({size_mb:.2f} MB) | "
        f"symbols={builder.symbol_count}, greek={greek_indexed} ({pct:.1f}%), "
        f"sources={el_counts_dict} | manifest={manifest_path}"
    )


if __name__ == "__main__":
    main()
