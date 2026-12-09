# HermesTalk Offline Symbol-Pack Packager (`tools/symbol-packs/`)

Reproducible build pipeline that packages official open AAC symbol libraries into self-contained, single-file, read-only SQLite + FTS5 packs (`.sqlite` + `manifest.json`) for HermesTalk's opt-in device-local offline symbol picker (`SPEC.md` F37 / `ADR-001`).

> **Git Hygiene:** Downloaded images, `.zip` archives, `.cache/`, `dist/`, `.venv/`, and `*.sqlite` files are gitignored and must never be committed.

---

## Packaged Symbol Libraries

1. **ARASAAC Greek (`arasaac-el-v1`)**
   - Source: `https://api.arasaac.org/v1/pictograms/all/el` + `/en` + `300px` PNGs converted to lossless WebP (`image/webp`, falling back to PNG only if larger).
   - Output: `dist/arasaac-el-v1/arasaac-el-v1.sqlite` + `manifest.json`.
   - License & Attribution: **CC BY-NC-SA 4.0** — *ARASAAC pictograms are property of the Government of Aragon (CATEDU) and created by Sergio Palao for ARASAAC (https://arasaac.org), distributed under CC BY-NC-SA 4.0.*

2. **Mulberry Symbols v3.6.1 (`mulberry-v1`)**
   - Source: Official GitHub release `v3.6.1` (`mulberry-symbols.zip` + `symbol-info.csv`, SHA-256 verified). Original SVGs are preserved unchanged and stored gzip-compressed (`image/svg+xml+gzip`).
   - Output: `dist/mulberry-v1/mulberry-v1.sqlite` + `manifest.json`.
   - License & Attribution: **CC BY-SA 4.0** — *Mulberry Symbols v3.6.1, Copyright 2018-2026 Steve Lee (https://mulberrysymbols.org), distributed under CC BY-SA 4.0.*

3. **PiCom AI Symbol Collections (`picom-ai-realistic-v1`, `picom-ai-cartoon-v1`, `picom-ai-cute-v1`)**
   - Source (Mode A — primary): Local Global Symbols bulk ZIP archives placed under `.cache/picom/`:
     - `picom-ai-realistic.zip` (`ai-realistic-symbols-a-picom-collection`)
     - `picom-ai-cartoon.zip` (`ai-cartoon-symbols-picom-core-fringe-set`)
     - `picom-ai-cute.zip` (`ai-cute-symbols`)
   - Source (Mode B — fallback): If a local ZIP is absent and `GLOBALSYMBOLS_API_KEY` is exported in the environment, `build_picom.py` fetches symbols via `https://globalsymbols.com/api/v2/` (`X-Api-Key`, polite 90 req/min limiter + 429 backoff, cached under `.cache/picom/api/<slug>/`).
   - Image optimization: Raster PNG/JPG/WebP assets are proportionally resized with `LANCZOS` to max `300×300 px` (never upscaled) and encoded as WebP (`quality=82`, `method=5` for RGBA alpha / `method=6` for opaque RGB, preserving RGBA transparency). Any SVGs are stored unchanged gzip-compressed.
   - Output: `dist/<pack_id>/<pack_id>.sqlite` + `manifest.json`.
   - License & Attribution: **CC BY-SA 4.0** — *`<Display Name>`, by Sensory App House with Global Symbols (`https://globalsymbols.com/symbolsets/<slug>`), distributed under CC BY-SA 4.0.*

---

## 3-Tier Greek Keyword Enrichment (`greek_enricher.py`)

Every symbol records its exact Greek provenance in `symbols.el_source`:

1. **Tier 1 (`upstream` / `override`)** — Authoritative upstream ARASAAC Greek keywords and curated AAC core/fringe overrides in `core_el_overrides.json` (never overwritten).
2. **Tier 2 (`omw`)** — Open Multilingual WordNet (`omw-en:1.4` + `omw-el:1.4`, **Apache 2.0**) synset-linked Greek lemmas using POS hints (`n`/`v`/`a`/`r`) and multi-word/singular fallbacks.
3. **Tier 3 (`mt`)** — Local batched `Helsinki-NLP/opus-mt-en-grk` (**Apache 2.0**, `>>ell<<` target prefix) translation strictly for symbols still unmatched after Tiers 1–2, persisted in `.cache/mt_en_el.json` and filtered to reject Latin leakage, empty strings, >4× word expansion, and repeated-token loops.

---

## SQLite Pack Schema (Read-Only, `page_size=8192`, `journal_mode=DELETE`)

- `pack_meta(key TEXT PRIMARY KEY, value TEXT)` — `pack_id`, `version`, `display_name`, `license_id`, `attribution`, `enrichment_attribution`, `source_url`, `symbol_count`, `image_format`, `built_at`.
- `symbols(id TEXT PRIMARY KEY, primary_label_el, primary_label_en, keywords_el, keywords_en, categories, normalized_search, mime_type, width, height, el_source)` — metadata separated from BLOBs so search queries never scan image pages.
- `symbol_blobs(symbol_id TEXT PRIMARY KEY, data BLOB NOT NULL)` — lossless WebP/PNG or gzipped SVG payload.
- `symbols_fts` — `FTS5` virtual table (`tokenize='unicode61 remove_diacritics 2'`) indexing Greek labels/keywords, English labels/keywords, and `normalized_search` (accent-stripped, lowercase, final sigma `ς -> σ`).

---

## Setup & Usage (Windows & Linux)

```bash
# Create isolated venv and install dependencies
uv venv tools/symbol-packs/.venv
uv pip install --python tools/symbol-packs/.venv/bin/python -r tools/symbol-packs/requirements.txt
# (Windows python path: tools\symbol-packs\.venv\Scripts\python.exe)

# Run normalizer and enricher unit tests
tools/symbol-packs/.venv/bin/python -m unittest discover -s tools/symbol-packs -p "test_*.py" -v

# 1. Build ARASAAC Greek pack (reuses cached PNGs; runs OMW + local OPUS-MT enrichment)
tools/symbol-packs/.venv/bin/python tools/symbol-packs/build_arasaac.py

# 2. Build Mulberry v3.6.1 pack (reuses cached ZIP/CSV and mt_en_el.json)
tools/symbol-packs/.venv/bin/python tools/symbol-packs/build_mulberry.py

# 3. Build PiCom AI packs (Realistic, Cartoon, Cute — uses .cache/picom/*.zip or GLOBALSYMBOLS_API_KEY)
tools/symbol-packs/.venv/bin/python tools/symbol-packs/build_picom.py
# Optional subset: --sets picom-ai-cartoon-v1 picom-ai-cute-v1

# 4. Verify all built read-only packs (schema, 32 Greek/English queries, provenance, BLOBs, MT spot-check)
tools/symbol-packs/.venv/bin/python tools/symbol-packs/verify_packs.py
```
