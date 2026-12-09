"""Accent- and case-insensitive Greek and English text normalization for FTS5 symbol search."""

from __future__ import annotations

import re
import unicodedata
from collections.abc import Iterable

_PUNCT_OR_SPACE_RE = re.compile(r"[^\w]+", re.UNICODE)
_MULTI_SPACE_RE = re.compile(r"\s+")
_PAREN_TAG_RE = re.compile(r"\s*\([^)]*\)\s*")


def strip_diacritics(text: str) -> str:
    """Decomposes Unicode to NFD and strips all combining marks (accents, diaeresis, tonos)."""
    decomposed = unicodedata.normalize("NFD", text)
    return "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn")


def normalize_greek(text: str) -> str:
    """Normalizes Greek (and Latin) text for accent-, case-, and sigma-insensitive matching:
    1. Strip combining marks via NFD
    2. Lowercase
    3. Fold Greek final sigma `ς` -> `σ`
    4. Collapse punctuation and whitespace into single spaces
    """
    if not text:
        return ""
    stripped = strip_diacritics(text).lower().replace("\u03c2", "\u03c3")
    # Also replace underscore since \w matches underscore
    cleaned = _PUNCT_OR_SPACE_RE.sub(" ", stripped.replace("_", " "))
    return _MULTI_SPACE_RE.sub(" ", cleaned).strip()


def normalize_english_lemma(text: str) -> str:
    """Normalizes an English symbol name or keyword (e.g. 'water_,_to' or 'apple (food)')
    into a clean lowercase lookup key."""
    if not text:
        return ""
    s = _PAREN_TAG_RE.sub(" ", text)
    s = s.replace("_,_", " ").replace("_", " ").replace("-", " ")
    return normalize_greek(s)


def build_normalized_search(*fields: str | Iterable[str]) -> str:
    """Builds a deduplicated, whitespace-joined normalized search string from strings/iterables."""
    seen: set[str] = set()
    ordered: list[str] = []

    def _add(raw: str) -> None:
        norm = normalize_greek(raw)
        if not norm:
            return
        if norm not in seen:
            seen.add(norm)
            ordered.append(norm)
        for token in norm.split():
            if token and token not in seen:
                seen.add(token)
                ordered.append(token)

    for item in fields:
        if isinstance(item, str):
            _add(item)
        else:
            for sub in item:
                if sub:
                    _add(sub)
    return " ".join(ordered)


def dedupe_preserve_order(items: Iterable[str]) -> list[str]:
    """Deduplicates strings by their normalized Greek/Latin form while keeping display spelling."""
    seen: set[str] = set()
    out: list[str] = []
    for raw in items:
        cleaned = _MULTI_SPACE_RE.sub(" ", raw.strip())
        if not cleaned:
            continue
        key = normalize_greek(cleaned)
        if key and key not in seen:
            seen.add(key)
            out.append(cleaned)
    return out
