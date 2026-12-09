"""Three-tier Greek keyword enrichment engine (Upstream/Overrides -> OMW -> local OPUS-MT)."""

from __future__ import annotations

import json
import os
import re
import time
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from greek_norm import (
    dedupe_preserve_order,
    normalize_english_lemma,
    normalize_greek,
)

os.environ.setdefault("HF_HUB_DISABLE_SYMLINKS_WARNING", "1")

PACK_ROOT = Path(__file__).resolve().parent
DEFAULT_CACHE_DIR = PACK_ROOT / ".cache"
OPUS_MT_MODEL_ID = "Helsinki-NLP/opus-mt-en-grk"

ENRICHMENT_ATTRIBUTION = (
    "Greek keyword enrichment incorporates Open Multilingual WordNet "
    "(omw-en:1.4, omw-el:1.4; Apache 2.0) and Helsinki-NLP/opus-mt-en-grk (Apache 2.0)."
)

_LATIN_RE = re.compile(r"[A-Za-z]")
_GREEK_RE = re.compile(r"[\u0370-\u03ff\u1f00-\u1fff]")
_EDGE_PUNCT = " \t\r\n.,;:!?…\"'«»()[]{}<>-–—/"
_ARASAAC_POS_MAP = {1: "n", 2: "n", 3: "v", 4: "a"}
_MULBERRY_POS_MAP = {"noun": "n", "verb": "v", "adjective": "a", "adverb": "r"}


@dataclass(frozen=True)
class EnrichmentResult:
    keywords_el: list[str]
    el_source: str  # "upstream" | "override" | "omw" | "mt" | "none"


def pos_hint_from_arasaac_entry(en_entry: dict[str, Any] | None) -> str | None:
    if not en_entry:
        return None
    for kw in en_entry.get("keywords") or []:
        t = kw.get("type")
        if t in _ARASAAC_POS_MAP:
            return _ARASAAC_POS_MAP[t]
    return None


def pos_hint_from_mulberry_grammar(grammar: str | None) -> str | None:
    if not grammar:
        return None
    return _MULBERRY_POS_MAP.get(grammar.strip().lower())


def sanitize_mt_greek(source_en: str, raw_el: str) -> str | None:
    """Applies strict quality filters to MarianMT Greek output.
    Rejects empty strings, Latin leakage, >4x word expansion, and repeated-token loops."""
    if not raw_el:
        return None
    cleaned = raw_el.strip(_EDGE_PUNCT)
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    if not cleaned:
        return None
    if _LATIN_RE.search(cleaned):
        return None
    if not _GREEK_RE.search(cleaned):
        return None

    src_words = [w for w in normalize_english_lemma(source_en).split() if w]
    out_words = [w for w in normalize_greek(cleaned).split() if w]
    if not out_words:
        return None

    max_allowed_words = max(4, 4 * max(1, len(src_words)))
    if len(out_words) > max_allowed_words:
        return None

    # Reject consecutive token loops (e.g. "νερο νερο νερο")
    streak = 1
    for i in range(1, len(out_words)):
        if out_words[i] == out_words[i - 1]:
            streak += 1
            if streak >= 3:
                return None
        else:
            streak = 1

    # Reject bigram loops or high token repetition in multi-word outputs
    if len(out_words) >= 4:
        counts = Counter(out_words)
        if counts.most_common(1)[0][1] >= 3:
            return None
        bigrams = [(out_words[i], out_words[i + 1]) for i in range(len(out_words) - 1)]
        if bigrams and Counter(bigrams).most_common(1)[0][1] >= 2 and len(out_words) >= 6:
            return None

    return cleaned


def _singular_variants(term: str) -> list[str]:
    out = [term]
    if len(term) > 4 and term.endswith("ies"):
        out.append(term[:-3] + "y")
    if len(term) > 4 and term.endswith(("es", "ed")):
        out.append(term[:-2])
    if len(term) > 3 and term.endswith("s") and not term.endswith("ss"):
        out.append(term[:-1])
    if len(term) > 5 and term.endswith("ing"):
        out.append(term[:-3])
        out.append(term[:-3] + "e")
    return out


class OmwGreekIndex:
    """In-memory English -> Greek WordNet index built from Apache 2.0 omw-en:1.4 + omw-el:1.4."""

    def __init__(
        self,
        by_pos: dict[tuple[str, str], list[str]],
        any_pos: dict[str, list[str]],
    ) -> None:
        self._by_pos = by_pos
        self._any_pos = any_pos

    @classmethod
    def load(cls, cache_dir: Path = DEFAULT_CACHE_DIR) -> "OmwGreekIndex":
        import wn

        wn_dir = (cache_dir / "wn").resolve()
        wn_dir.mkdir(parents=True, exist_ok=True)
        wn.config.data_directory = str(wn_dir)

        installed = {f"{lex.id}:{lex.version}" for lex in wn.lexicons()}
        for spec in ("omw-en:1.4", "omw-el:1.4"):
            if spec not in installed:
                print(f"[omw] Downloading {spec} into {wn_dir} ...")
                wn.download(spec)

        t0 = time.perf_counter()
        en_wn = wn.Wordnet("omw-en:1.4")
        el_wn = wn.Wordnet("omw-el:1.4")

        el_by_ili: dict[str, list[str]] = {}
        for syn in el_wn.synsets():
            if not syn.ili:
                continue
            clean_lemmas = [
                lemma.replace("_", " ").strip()
                for lemma in syn.lemmas()
                if lemma and not _LATIN_RE.search(lemma) and _GREEK_RE.search(lemma)
            ]
            if clean_lemmas:
                el_by_ili.setdefault(syn.ili.id, []).extend(clean_lemmas)

        by_pos_raw: dict[tuple[str, str], list[str]] = {}
        any_pos_raw: dict[str, list[str]] = {}
        for syn in en_wn.synsets():
            if not syn.ili or syn.ili.id not in el_by_ili:
                continue
            el_words = el_by_ili[syn.ili.id]
            pos = "a" if syn.pos == "s" else syn.pos
            for raw_en in syn.lemmas():
                key = normalize_english_lemma(raw_en)
                if not key:
                    continue
                by_pos_raw.setdefault((key, pos), []).extend(el_words)
                any_pos_raw.setdefault(key, []).extend(el_words)

        by_pos = {k: dedupe_preserve_order(v)[:8] for k, v in by_pos_raw.items()}
        any_pos = {k: dedupe_preserve_order(v)[:8] for k, v in any_pos_raw.items()}
        print(
            f"[omw] Loaded OMW index in {time.perf_counter() - t0:.2f}s "
            f"({len(any_pos):,} English terms -> Greek)"
        )
        return cls(by_pos=by_pos, any_pos=any_pos)

    def lookup(self, english_terms: list[str], pos_hint: str | None = None, limit: int = 8) -> list[str]:
        """Looks up linked Greek lemmas, trying exact multi-word phrase + POS before fallbacks."""
        hits: list[str] = []
        norm_terms = [normalize_english_lemma(t) for t in english_terms if t]
        norm_terms = [t for t in dict.fromkeys(norm_terms) if t]

        # 1. Exact phrase with POS hint
        if pos_hint:
            for term in norm_terms:
                if (term, pos_hint) in self._by_pos:
                    hits.extend(self._by_pos[(term, pos_hint)])
            if hits:
                return dedupe_preserve_order(hits)[:limit]

        # 2. Exact phrase across any POS
        for term in norm_terms:
            if term in self._any_pos:
                hits.extend(self._any_pos[term])
        if hits:
            return dedupe_preserve_order(hits)[:limit]

        # 3. Lemmatized / singularized variants
        for term in norm_terms:
            for variant in _singular_variants(term)[1:]:
                if pos_hint and (variant, pos_hint) in self._by_pos:
                    hits.extend(self._by_pos[(variant, pos_hint)])
                elif variant in self._any_pos:
                    hits.extend(self._any_pos[variant])
            if hits:
                return dedupe_preserve_order(hits)[:limit]

        return []


class MarianMtGreekTranslator:
    """Batched local Helsinki-NLP/opus-mt-en-grk translator with persistent JSON cache."""

    def __init__(self, cache_path: Path = DEFAULT_CACHE_DIR / "mt_en_el.json") -> None:
        self.cache_path = cache_path
        self.cache: dict[str, str] = {}
        if cache_path.exists():
            self.cache = json.loads(cache_path.read_text(encoding="utf-8"))

    def get(self, english_label: str) -> str | None:
        key = normalize_english_lemma(english_label)
        if not key:
            return None
        val = self.cache.get(key, "")
        return val if val else None

    def translate_missing(
        self,
        english_labels: list[str],
        batch_size: int = 64,
        max_new_tokens: int = 32,
    ) -> int:
        """Translates only uncached deduplicated English labels and persists cache to disk."""
        missing_keys: list[str] = []
        seen: set[str] = set()
        for raw in english_labels:
            key = normalize_english_lemma(raw)
            if not key or key in seen or key in self.cache:
                continue
            seen.add(key)
            missing_keys.append(key)

        if not missing_keys:
            print(f"[mt] Cache hit for all requested labels ({len(self.cache):,} cached entries).")
            return 0

        import torch
        from transformers import MarianMTModel, MarianTokenizer

        device = "cuda" if torch.cuda.is_available() else "cpu"
        print(
            f"[mt] Loading {OPUS_MT_MODEL_ID} on {device} for {len(missing_keys):,} uncached labels ..."
        )
        t0 = time.perf_counter()
        tokenizer = MarianTokenizer.from_pretrained(OPUS_MT_MODEL_ID)
        model = MarianMTModel.from_pretrained(OPUS_MT_MODEL_ID).to(device)
        model.eval()
        if hasattr(model, "generation_config") and model.generation_config is not None:
            model.generation_config.max_length = None

        # Verify Modern Greek target token from tokenizer metadata/vocab
        supported = list(getattr(tokenizer, "supported_language_codes", None) or [])
        vocab = tokenizer.get_vocab()
        lang_prefix = ">>ell<< " if (">>ell<<" in supported or ">>ell<<" in vocab) else ""
        print(f"[mt] Target language prefix: {lang_prefix!r} (batch_size={batch_size}, device={device})")

        accepted = 0
        rejected = 0
        for start in range(0, len(missing_keys), batch_size):
            batch_keys = missing_keys[start : start + batch_size]
            prompts = [f"{lang_prefix}{k}" for k in batch_keys]
            encoded = tokenizer(
                prompts,
                return_tensors="pt",
                padding=True,
                truncation=True,
                max_length=64,
            ).to(device)
            with torch.inference_mode():
                generated = model.generate(
                    **encoded,
                    max_new_tokens=max_new_tokens,
                    num_beams=1,
                    do_sample=False,
                )
            decoded = tokenizer.batch_decode(generated, skip_special_tokens=True)
            for src_key, raw_el in zip(batch_keys, decoded):
                clean = sanitize_mt_greek(src_key, raw_el)
                if clean:
                    self.cache[src_key] = clean
                    accepted += 1
                else:
                    self.cache[src_key] = ""
                    rejected += 1

            done = min(start + batch_size, len(missing_keys))
            if done % 640 == 0 or done == len(missing_keys):
                elapsed = time.perf_counter() - t0
                rate = done / max(elapsed, 0.1)
                print(
                    f"[mt] Translated {done:,}/{len(missing_keys):,} "
                    f"(accepted={accepted:,}, rejected={rejected:,}, {rate:.1f} items/s)",
                    flush=True,
                )

        self.cache_path.parent.mkdir(parents=True, exist_ok=True)
        tmp = self.cache_path.with_suffix(".json.tmp")
        tmp.write_text(json.dumps(self.cache, indent=2, ensure_ascii=False, sort_keys=True), encoding="utf-8")
        tmp.replace(self.cache_path)
        print(
            f"[mt] Saved {len(self.cache):,} cached entries to {self.cache_path.name} "
            f"in {time.perf_counter() - t0:.1f}s"
        )
        return accepted


class GreekEnricher:
    """Applies strict 3-tier Greek enrichment with provenance tracking."""

    def __init__(
        self,
        overrides: dict[str, list[str]],
        omw_index: OmwGreekIndex | None,
        mt_translator: MarianMtGreekTranslator | None = None,
    ) -> None:
        self.overrides = overrides
        self.omw_index = omw_index
        self.mt_translator = mt_translator

    def resolve_tier1_and_tier2(
        self,
        upstream_el: list[str],
        english_candidates: list[str],
        pos_hint: str | None = None,
        max_keywords: int = 10,
    ) -> EnrichmentResult:
        """Resolves Tier 1 (upstream ARASAAC / core_el_overrides) and Tier 2 (OMW)."""
        override_hits: list[str] = []
        for cand in english_candidates:
            norm = normalize_english_lemma(cand)
            if norm in self.overrides:
                override_hits.extend(self.overrides[norm])

        # Tier 1a: Upstream ARASAAC Greek (never overwritten; overrides may append synonyms)
        if upstream_el:
            merged = dedupe_preserve_order([*upstream_el, *override_hits])[:max_keywords]
            return EnrichmentResult(keywords_el=merged, el_source="upstream")

        # Tier 1b: Curated core_el_overrides.json
        if override_hits:
            return EnrichmentResult(
                keywords_el=dedupe_preserve_order(override_hits)[:max_keywords],
                el_source="override",
            )

        # Tier 2: Open Multilingual WordNet (omw-en:1.4 + omw-el:1.4)
        if self.omw_index is not None and english_candidates:
            omw_hits = self.omw_index.lookup(english_candidates, pos_hint=pos_hint, limit=max_keywords)
            if omw_hits:
                return EnrichmentResult(keywords_el=omw_hits, el_source="omw")

        return EnrichmentResult(keywords_el=[], el_source="none")

    def resolve_with_mt_fallback(
        self,
        tier12: EnrichmentResult,
        primary_en: str,
    ) -> EnrichmentResult:
        """Applies Tier 3 MT fallback ONLY when Tiers 1 & 2 yielded zero Greek keywords."""
        if tier12.keywords_el:
            return tier12
        if self.mt_translator is not None and primary_en:
            mt_el = self.mt_translator.get(primary_en)
            if mt_el:
                return EnrichmentResult(keywords_el=[mt_el], el_source="mt")
        return EnrichmentResult(keywords_el=[], el_source="none")
