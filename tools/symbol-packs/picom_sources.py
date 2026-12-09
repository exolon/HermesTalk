"""Input loaders (local ZIP + Global Symbols API v2 fallback) and image optimizer for PiCom AI sets."""

from __future__ import annotations

import csv
import gzip
import io
import json
import re
import time
import zipfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

import httpx
from PIL import Image, ImageFile

# Recover rare truncated/trailing-chunk upstream PNGs (e.g. bean bag_65999.png) before clean WebP re-encode.
ImageFile.LOAD_TRUNCATED_IMAGES = True

from greek_norm import dedupe_preserve_order, normalize_english_lemma

PACK_ROOT = Path(__file__).resolve().parent
PICOM_CACHE_DIR = PACK_ROOT / ".cache" / "picom"
GLOBAL_SYMBOLS_API_BASE = "https://globalsymbols.com/api/v2"
USER_AGENT = "HermesTalk-SymbolPackager/1.0 (+https://github.com/exolon/HermesTalk)"

RASTER_EXTS = {".png", ".jpg", ".jpeg", ".webp"}
SVG_EXTS = {".svg"}
IMAGE_EXTS = RASTER_EXTS | SVG_EXTS

MAX_IMAGE_DIM = 300
WEBP_QUALITY = 82
# libwebp method=6 on RGBA triggers exhaustive lossless-alpha crunching (~64x slower for ~1-2% smaller bytes);
# use method=5 for RGBA (full quality=82 + alpha) and method=6 for opaque RGB.
WEBP_METHOD_RGB = 6
WEBP_METHOD_RGBA = 5
API_RATE_LIMIT_PER_MIN = 90.0

_TRAILING_ID_RE = re.compile(r"[_\-\s]+(\d+)$")
_SLUG_SAFE_RE = re.compile(r"[^a-z0-9_]+")
_VIEWBOX_RE = re.compile(r'viewBox\s*=\s*["\']\s*[-.\d]+\s+[-.\d]+\s+([.\d]+)\s+([.\d]+)\s*["\']')
_WIDTH_RE = re.compile(r'\bwidth\s*=\s*["\']\s*([.\d]+)')
_HEIGHT_RE = re.compile(r'\bheight\s*=\s*["\']\s*([.\d]+)')


@dataclass(frozen=True)
class PicomSetSpec:
    pack_id: str
    short_prefix: str
    slug: str
    display_name: str
    zip_filename: str

    @property
    def source_url(self) -> str:
        return f"https://globalsymbols.com/symbolsets/{self.slug}"

    @property
    def attribution(self) -> str:
        return (
            f"{self.display_name}, by Sensory App House with Global Symbols "
            f"({self.source_url}), distributed under CC BY-SA 4.0."
        )


PICOM_SETS: dict[str, PicomSetSpec] = {
    "picom-ai-realistic-v1": PicomSetSpec(
        pack_id="picom-ai-realistic-v1",
        short_prefix="picom_realistic",
        slug="ai-realistic-symbols-a-picom-collection",
        display_name="PiCom AI Realistic",
        zip_filename="picom-ai-realistic.zip",
    ),
    "picom-ai-cartoon-v1": PicomSetSpec(
        pack_id="picom-ai-cartoon-v1",
        short_prefix="picom_cartoon",
        slug="ai-cartoon-symbols-picom-core-fringe-set",
        display_name="PiCom AI Cartoon",
        zip_filename="picom-ai-cartoon.zip",
    ),
    "picom-ai-cute-v1": PicomSetSpec(
        pack_id="picom-ai-cute-v1",
        short_prefix="picom_cute",
        slug="ai-cute-symbols",
        display_name="PiCom AI Cute",
        zip_filename="picom-ai-cute.zip",
    ),
}


@dataclass(frozen=True)
class RawSymbolSource:
    symbol_id: str
    primary_label_en: str
    keywords_en: list[str]
    upstream_el: list[str] = field(default_factory=list)
    categories: list[str] = field(default_factory=list)
    ext: str = ".png"
    zip_member: str | None = None
    local_file: Path | None = None


def derive_english_label_from_filename(filename: str) -> tuple[str, str | None]:
    """Derives a clean English label and optional numeric ID from a PiCom filename.
    Example: 'creating._71508.png' -> ('creating', '71508').
    """
    stem = Path(filename).stem
    numeric_id: str | None = None
    m = _TRAILING_ID_RE.search(stem)
    if m:
        numeric_id = m.group(1)
        stem = stem[: m.start()]

    cleaned = stem.replace("_", " ").strip(" \t\r\n.,;:!?-_/")
    cleaned = re.sub(r"\s+", " ", cleaned)
    return cleaned, numeric_id


def make_symbol_id(prefix: str, filename: str, numeric_id: str | None) -> str:
    if numeric_id:
        return f"{prefix}_{numeric_id}"
    stem_slug = _SLUG_SAFE_RE.sub("_", Path(filename).stem.lower()).strip("_")
    return f"{prefix}_{stem_slug or 'item'}"


def _parse_bundled_metadata(zf: zipfile.ZipFile) -> dict[str, dict[str, Any]]:
    """Parses any bundled .json / .csv / .obf metadata inside a PiCom ZIP."""
    meta_by_key: dict[str, dict[str, Any]] = {}
    for info in zf.infolist():
        if info.is_dir():
            continue
        ext = Path(info.filename).suffix.lower()
        if ext not in {".json", ".csv", ".obf"}:
            continue
        raw_text = zf.read(info).decode("utf-8-sig", errors="replace")
        if ext == ".csv":
            for row in csv.DictReader(io.StringIO(raw_text)):
                norm_row = {(k.strip().lower() if k else ""): (v.strip() if v else "") for k, v in row.items()}
                fname = norm_row.get("filename") or norm_row.get("file") or norm_row.get("image") or ""
                if not fname:
                    continue
                entry = {
                    "en": norm_row.get("label_en") or norm_row.get("name") or norm_row.get("label") or "",
                    "el": [x.strip() for x in re.split(r"[,;/]+", norm_row.get("label_el") or norm_row.get("greek") or "") if x.strip()],
                    "cats": [x.strip() for x in re.split(r"[,;/]+", norm_row.get("category") or norm_row.get("categories") or "") if x.strip()],
                }
                meta_by_key[Path(fname).name.lower()] = entry
                meta_by_key[Path(fname).stem.lower()] = entry
        else:
            try:
                data = json.loads(raw_text)
            except json.JSONDecodeError:
                continue
            if ext == ".obf" and isinstance(data, dict):
                img_paths = {str(img.get("id", "")): str(img.get("path", "")) for img in (data.get("images") or []) if isinstance(img, dict)}
                for btn in data.get("buttons") or []:
                    if not isinstance(btn, dict):
                        continue
                    path = img_paths.get(str(btn.get("image_id", "")), "")
                    label = str(btn.get("label", "")).strip()
                    if path and label:
                        entry = {"en": label, "el": [], "cats": []}
                        meta_by_key[Path(path).name.lower()] = entry
                        meta_by_key[Path(path).stem.lower()] = entry
            elif isinstance(data, list):
                for item in data:
                    if not isinstance(item, dict):
                        continue
                    fname = str(item.get("filename") or item.get("file") or item.get("image") or "")
                    if not fname:
                        continue
                    el_raw = item.get("tags_el") or item.get("keywords_el") or []
                    cats_raw = item.get("categories") or item.get("category") or []
                    entry = {
                        "en": str(item.get("name") or item.get("label") or item.get("text") or "").strip(),
                        "el": [str(x).strip() for x in (el_raw if isinstance(el_raw, list) else [el_raw]) if str(x).strip()],
                        "cats": [str(x).strip() for x in (cats_raw if isinstance(cats_raw, list) else [cats_raw]) if str(x).strip()],
                    }
                    meta_by_key[Path(fname).name.lower()] = entry
                    meta_by_key[Path(fname).stem.lower()] = entry
    return meta_by_key


def load_entries_from_zip(spec: PicomSetSpec, zip_path: Path) -> list[RawSymbolSource]:
    """Input Mode A: loads symbol entries from a local PiCom ZIP archive."""
    entries: list[RawSymbolSource] = []
    seen_ids: set[str] = set()

    with zipfile.ZipFile(zip_path, "r") as zf:
        bundled_meta = _parse_bundled_metadata(zf)
        members = sorted(
            [
                info
                for info in zf.infolist()
                if not info.is_dir()
                and not info.filename.startswith("__MACOSX/")
                and Path(info.filename).suffix.lower() in IMAGE_EXTS
            ],
            key=lambda i: i.filename.lower(),
        )
        for info in members:
            ext = Path(info.filename).suffix.lower()
            derived_label, numeric_id = derive_english_label_from_filename(info.filename)
            meta = bundled_meta.get(Path(info.filename).name.lower()) or bundled_meta.get(Path(info.filename).stem.lower()) or {}

            en_label = str(meta.get("en") or "").strip() or derived_label
            en_norm = normalize_english_lemma(en_label)
            if not en_label:
                en_label = en_norm or Path(info.filename).stem

            base_id = make_symbol_id(spec.short_prefix, info.filename, numeric_id)
            symbol_id = base_id
            suffix = 2
            while symbol_id in seen_ids:
                symbol_id = f"{base_id}_{suffix}"
                suffix += 1
            seen_ids.add(symbol_id)

            kws_en = dedupe_preserve_order([en_label, en_norm, normalize_english_lemma(derived_label)])
            entries.append(
                RawSymbolSource(
                    symbol_id=symbol_id,
                    primary_label_en=en_label,
                    keywords_en=kws_en,
                    upstream_el=list(meta.get("el") or []),
                    categories=list(meta.get("cats") or []),
                    ext=ext,
                    zip_member=info.filename,
                )
            )
    return entries


class _PoliteRateLimiter:
    def __init__(self, max_per_minute: float = API_RATE_LIMIT_PER_MIN) -> None:
        self._min_interval = 60.0 / max(1.0, max_per_minute)
        self._last_ts = 0.0

    def wait(self) -> None:
        now = time.monotonic()
        delta = now - self._last_ts
        if delta < self._min_interval:
            time.sleep(self._min_interval - delta)
        self._last_ts = time.monotonic()


def _api_get_with_backoff(
    client: httpx.Client,
    limiter: _PoliteRateLimiter,
    url: str,
    params: dict[str, Any] | None = None,
    max_attempts: int = 6,
) -> httpx.Response:
    for attempt in range(max_attempts):
        limiter.wait()
        resp = client.get(url, params=params)
        if resp.status_code == 429 or resp.status_code >= 500:
            retry_after = resp.headers.get("Retry-After")
            delay = float(retry_after) if retry_after and retry_after.isdigit() else min(60.0, 2.0 ** (attempt + 1))
            print(f"[picom-api] HTTP {resp.status_code} on {url}; backing off {delay:.1f}s ...")
            time.sleep(delay)
            continue
        resp.raise_for_status()
        return resp
    raise RuntimeError(f"Global Symbols API failed after {max_attempts} retries: {url}")


def load_entries_from_api(
    spec: PicomSetSpec,
    api_key: str,
    cache_dir: Path = PICOM_CACHE_DIR,
) -> list[RawSymbolSource]:
    """Input Mode B: resumable Global Symbols API v2 fetcher (90 req/min + 429 backoff)."""
    set_cache = cache_dir / "api" / spec.slug
    img_dir = set_cache / "images"
    img_dir.mkdir(parents=True, exist_ok=True)
    index_path = set_cache / "symbols_index.json"

    headers = {"X-Api-Key": api_key, "User-Agent": USER_AGENT, "Accept": "application/json"}
    limiter = _PoliteRateLimiter(API_RATE_LIMIT_PER_MIN)

    with httpx.Client(http2=True, timeout=60.0, follow_redirects=True, headers=headers) as client:
        if index_path.exists():
            items: list[dict[str, Any]] = json.loads(index_path.read_text(encoding="utf-8"))
        else:
            items = []
            page = 1
            while True:
                resp = _api_get_with_backoff(
                    client,
                    limiter,
                    f"{GLOBAL_SYMBOLS_API_BASE}/symbols/search",
                    params={"symbolset": spec.slug, "language": "eng", "limit": 200, "page": page},
                )
                payload = resp.json()
                batch = payload if isinstance(payload, list) else (payload.get("data") or payload.get("symbols") or [])
                if not batch:
                    break
                items.extend(batch)
                if len(batch) < 200:
                    break
                page += 1
            tmp = index_path.with_suffix(".json.tmp")
            tmp.write_text(json.dumps(items, ensure_ascii=False, indent=2), encoding="utf-8")
            tmp.replace(index_path)

        entries: list[RawSymbolSource] = []
        seen_ids: set[str] = set()
        for idx, item in enumerate(items):
            raw_id = str(item.get("id") or idx)
            img_url = str(item.get("picto_url") or item.get("image_url") or item.get("url") or "")
            if not img_url:
                continue
            ext = Path(img_url.split("?")[0]).suffix.lower()
            if ext not in IMAGE_EXTS:
                ext = ".png"
            local_path = img_dir / f"{raw_id}{ext}"
            if not local_path.exists() or local_path.stat().st_size == 0:
                img_resp = _api_get_with_backoff(client, limiter, img_url)
                tmp = local_path.with_suffix(ext + ".part")
                tmp.write_bytes(img_resp.content)
                tmp.replace(local_path)

            label_en = str(item.get("text") or item.get("name") or item.get("label") or raw_id).strip()
            symbol_id = f"{spec.short_prefix}_{raw_id}"
            if symbol_id in seen_ids:
                continue
            seen_ids.add(symbol_id)
            entries.append(
                RawSymbolSource(
                    symbol_id=symbol_id,
                    primary_label_en=label_en,
                    keywords_en=dedupe_preserve_order([label_en, normalize_english_lemma(label_en)]),
                    categories=[str(c).strip() for c in (item.get("categories") or []) if str(c).strip()],
                    ext=ext,
                    local_file=local_path,
                )
            )
    return entries


def _parse_svg_dims(svg_bytes: bytes) -> tuple[int, int]:
    head = svg_bytes[:2048].decode("utf-8", errors="ignore")
    m_vb = _VIEWBOX_RE.search(head)
    if m_vb:
        return int(round(float(m_vb.group(1)))), int(round(float(m_vb.group(2))))
    m_w, m_h = _WIDTH_RE.search(head), _HEIGHT_RE.search(head)
    if m_w and m_h:
        return int(round(float(m_w.group(1)))), int(round(float(m_h.group(1))))
    return 0, 0


def optimize_image_payload(raw_bytes: bytes, ext: str) -> tuple[bytes, str, int, int]:
    """Optimizes raster images to <=300px WebP (q=82, method=6, RGBA preserved) or gzipped SVG."""
    ext_lower = ext.lower()
    if ext_lower in SVG_EXTS:
        w, h = _parse_svg_dims(raw_bytes)
        return gzip.compress(raw_bytes, compresslevel=9, mtime=0), "image/svg+xml+gzip", w, h

    with Image.open(io.BytesIO(raw_bytes)) as img:
        img.load()
        has_alpha = (
            "A" in img.getbands()
            or img.mode in ("RGBA", "LA", "PA")
            or (img.mode == "P" and "transparency" in img.info)
        )
        converted = img.convert("RGBA" if has_alpha else "RGB")
        if has_alpha:
            lo, _ = converted.getchannel("A").getextrema()
            if lo == 255:
                converted = converted.convert("RGB")
                has_alpha = False
        if converted.width > MAX_IMAGE_DIM or converted.height > MAX_IMAGE_DIM:
            converted.thumbnail((MAX_IMAGE_DIM, MAX_IMAGE_DIM), Image.Resampling.LANCZOS)
        out_w, out_h = converted.size
        buf = io.BytesIO()
        webp_method = WEBP_METHOD_RGBA if has_alpha else WEBP_METHOD_RGB
        converted.save(buf, format="WEBP", quality=WEBP_QUALITY, method=webp_method)
        return buf.getvalue(), "image/webp", out_w, out_h
