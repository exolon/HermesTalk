#!/usr/bin/env python3
"""Compile the HermesTalk offline Modern Greek morphology SQLite lexicon (Q06 / D03).

Data Sources:
  1. Primary: Kaikki.org Modern Greek Wiktionary JSONL dump
     (https://kaikki.org/dictionary/Greek/kaikki.org-dictionary-Greek.jsonl.gz, CC BY-SA 4.0)
  2. Automatic Fallback: UniMorph Modern Greek
     (https://raw.githubusercontent.com/unimorph/ell/master/ell, CC BY-SA 3.0)
  3. Frequency Ranking: hermitdave/FrequencyWords Greek 2016
     (https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2016/el/el_50k.txt, MIT)
  4. Force-included HermesTalk starter boardset vocabulary + `tools/greek_aac_overrides.json`.

Output:
  - `android/app/src/main/assets/greek_morphology.db` (15k-20k everyday Modern Greek lemmas,
    compact `WITHOUT ROWID` tables, `VACUUM` optimized, offline read-only on Android).
"""

from __future__ import annotations

import gzip
import json
import pathlib
import re
import sqlite3
import unicodedata
import urllib.request
import zipfile
from typing import Any

REPO_ROOT = pathlib.Path(__file__).resolve().parents[1]
CACHE_DIR = REPO_ROOT / "tools" / ".lexicon-cache"
OVERRIDES_PATH = REPO_ROOT / "tools" / "greek_aac_overrides.json"
STARTERS_DIR = (
    REPO_ROOT / "android" / "app" / "src" / "main" / "java" / "org" / "hermestalk" / "aac" / "board" / "starters"
)
OUT_DB_PATH = REPO_ROOT / "android" / "app" / "src" / "main" / "assets" / "greek_morphology.db"

KAIKKI_URL = "https://kaikki.org/dictionary/Greek/kaikki.org-dictionary-Greek.jsonl.gz"
UNIMORPH_URL = "https://raw.githubusercontent.com/unimorph/ell/master/ell"
FREQ_URL = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2016/el/el_50k.txt"

TARGET_TOTAL_LEMMAS = 18_000
TARGET_MIN_LEMMAS = 15_000
TARGET_MAX_LEMMAS = 20_000

GREEK_TOKEN_RE = re.compile(r"^[α-ωάέήίόύώϊϋΐΰς]+$")
# Polytonic Greek block (U+1F00..U+1FFF) must be rejected strictly
POLYTONIC_RE = re.compile(r"[\u1f00-\u1fff]")

BAD_ENTRY_TAGS = {
    "archaic",
    "dated",
    "obsolete",
    "Katharevousa",
    "katharevousa",
    "polytonic",
    "ancient",
    "historical",
    "dialectal",
    "vulgar",
    "offensive",
    "slur",
    "profanity",
    "rare",
}
BAD_FORM_TAGS = {
    "archaic",
    "dated",
    "obsolete",
    "Katharevousa",
    "katharevousa",
    "polytonic",
    "formal",
    "literary",
    "rare",
    "dialectal",
    "romanization",
    "table-tags",
    "inflection-template",
}
PROFANITY_ROOTS = (
    "μαλακ", "γαμη", "γαμω", "γαμι", "πουταν", "σκατα", "σκατο", "πουστ",
    "καριολ", "αρχιδ", "κωλοτρυπ", "μουνο", "μουνι", "πουτσ", "καυλ",
)


def normalize_key(word: str) -> str:
    """Accent-insensitive, lowercase, final-sigma-folded lookup key."""
    nfc = unicodedata.normalize("NFC", word.strip().lower())
    nfd = unicodedata.normalize("NFD", nfc)
    stripped = "".join(ch for ch in nfd if unicodedata.category(ch) != "Mn")
    return stripped.replace("ς", "σ")


def clean_greek_token(raw: str) -> str | None:
    """Extract the first clean monotonic single Greek word from a Wiktionary/Kaikki form string."""
    if not raw or raw in ("-", "—", "no-table-tags"):
        return None
    if POLYTONIC_RE.search(raw):
        return None
    # Kaikki often formats alternatives as "κοιμάμαι - κοιμούμαι" or "α / β" or "(ε)..."
    candidate = re.split(r"\s+[-–/]\s+|\s*[,/]\s*", raw.strip())[0].strip()
    # Strip optional parenthetical augment markers like "(ε)" if safe, otherwise reject spaces
    if "(" in candidate or ")" in candidate or " " in candidate or "'" in candidate or "’" in candidate:
        return None
    candidate = unicodedata.normalize("NFC", candidate.lower())
    if len(candidate) < 2 or len(candidate) > 28:
        return None
    if not GREEK_TOKEN_RE.match(candidate):
        return None
    if "ς" in candidate[:-1]:
        return None
    norm = normalize_key(candidate)
    if any(bad in norm for bad in PROFANITY_ROOTS):
        return None
    return candidate


def fetch_cached(url: str, dest: pathlib.Path, timeout: int = 120) -> bool:
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    if dest.is_file() and dest.stat().st_size > 1024:
        return True
    try:
        print(f"Downloading {url} ...")
        req = urllib.request.Request(url, headers={"User-Agent": "HermesTalk-LexiconBuilder/1.0"})
        part = dest.with_suffix(dest.suffix + ".part")
        with urllib.request.urlopen(req, timeout=timeout) as resp, open(part, "wb") as out:
            while True:
                chunk = resp.read(1 << 16)
                if not chunk:
                    break
                out.write(chunk)
        part.replace(dest)
        return True
    except Exception as exc:
        print(f"Download failed for {url}: {exc}")
        return False


def load_frequency_ranks() -> dict[str, int]:
    """Load Greek word frequency scores keyed by normalized accent-stripped token."""
    freq_path = CACHE_DIR / "el_50k.txt"
    if not fetch_cached(FREQ_URL, freq_path, timeout=45):
        print("Warning: FrequencyWords download unavailable; falling back to uniform weights.")
        return {}
    scores: dict[str, int] = {}
    for line in freq_path.read_text(encoding="utf-8", errors="ignore").splitlines():
        parts = line.strip().split()
        if len(parts) != 2:
            continue
        tok = clean_greek_token(parts[0])
        if not tok:
            continue
        try:
            cnt = int(parts[1])
        except ValueError:
            continue
        key = normalize_key(tok)
        if cnt > scores.get(key, 0):
            scores[key] = cnt
    return scores


def extract_starter_words() -> set[str]:
    """Extract every Greek token from HermesTalk built-in Greek starter boardsets."""
    words: set[str] = set()
    for kt_file in STARTERS_DIR.glob("*.kt"):
        if "English" in kt_file.name:
            continue
        text = kt_file.read_text(encoding="utf-8")
        for match in re.findall(r'"([^"]+)"', text):
            for part in re.split(r"[\s&/,—·\-!?.;:()]+", match.strip().lower()):
                tok = clean_greek_token(part)
                if tok:
                    words.add(tok)
    return words


def entry_is_rejected(obj: dict[str, Any]) -> bool:
    senses = obj.get("senses") or []
    if senses:
        all_bad = True
        for sense in senses:
            tags = set(sense.get("tags") or [])
            if not (tags & BAD_ENTRY_TAGS):
                all_bad = False
                break
        if all_bad:
            return True
    entry_tags = set(obj.get("tags") or [])
    if entry_tags & BAD_ENTRY_TAGS:
        return True
    return False


def extract_noun_gender(obj: dict[str, Any]) -> str | None:
    for ht in obj.get("head_templates") or []:
        args = ht.get("args") or {}
        g = (args.get("g") or (args.get("1") if ht.get("name") == "el-noun" else "") or "").lower()
        if g.startswith("m"):
            return "M"
        if g.startswith("f"):
            return "F"
        if g.startswith("n"):
            return "N"
    for fm in obj.get("forms") or []:
        if "inflection-template" in (fm.get("tags") or []):
            tpl = fm.get("form") or ""
            if "el-nM-" in tpl:
                return "M"
            if "el-nF-" in tpl:
                return "F"
            if "el-nN-" in tpl:
                return "N"
    return None


def parse_kaikki_noun(obj: dict[str, Any], lemma: str) -> dict[str, Any] | None:
    gender = extract_noun_gender(obj)
    if gender not in ("M", "F", "N"):
        return None
    nom_sg = acc_sg = nom_pl = acc_pl = None
    for fm in obj.get("forms") or []:
        tags = set(fm.get("tags") or [])
        if tags & BAD_FORM_TAGS:
            continue
        tok = clean_greek_token(fm.get("form") or "")
        if not tok:
            continue
        if "nominative" in tags and "singular" in tags and not nom_sg:
            nom_sg = tok
        elif "accusative" in tags and "singular" in tags and not acc_sg:
            acc_sg = tok
        elif "nominative" in tags and "plural" in tags and not nom_pl:
            nom_pl = tok
        elif "accusative" in tags and "plural" in tags and not acc_pl:
            acc_pl = tok

    nom_sg = nom_sg or lemma
    if not acc_sg:
        if gender == "M" and nom_sg.endswith("ς") and len(nom_sg) > 3:
            acc_sg = nom_sg[:-1]
        else:
            acc_sg = nom_sg
    if not nom_pl and acc_pl:
        nom_pl = acc_pl
    if not acc_pl and nom_pl:
        acc_pl = nom_pl
    # Keep uncountable/singular-only Modern Greek nouns (e.g. γάλα, μουσική, βοήθεια, ύπνος)
    # when they have a genuine inflection template or explicit singular forms in Kaikki.
    has_declension = any(
        "nominative" in (fm.get("tags") or []) or "inflection-template" in (fm.get("tags") or [])
        for fm in (obj.get("forms") or [])
    )
    if not nom_pl:
        if not has_declension:
            return None
        nom_pl = nom_sg
        acc_pl = acc_sg
    return {
        "norm_key": normalize_key(lemma),
        "lemma": lemma,
        "gender": gender,
        "is_animate_person": 0,
        "nom_sg": nom_sg,
        "acc_sg": acc_sg,
        "nom_pl": nom_pl,
        "acc_pl": acc_pl,
        "diminutive": None,
    }


def parse_kaikki_verb(obj: dict[str, Any], lemma: str, control_keys: set[str]) -> dict[str, Any] | None:
    is_deponent = lemma.endswith("μαι")
    slots: dict[str, str] = {}
    imp_imperf: str | None = None

    for fm in obj.get("forms") or []:
        tags = set(fm.get("tags") or [])
        if tags & BAD_FORM_TAGS:
            continue
        if is_deponent:
            if "active" in tags and "passive" not in tags:
                continue
        else:
            if "passive" in tags and "active" not in tags:
                continue
        tok = clean_greek_token(fm.get("form") or "")
        if not tok:
            continue

        # Present indicative (imperfective)
        if "present" in tags and "indicative" in tags and "dependent" not in tags and "participle" not in tags:
            if "first-person" in tags and "singular" in tags:
                slots.setdefault("pres_1s", tok)
            elif "second-person" in tags and "singular" in tags:
                slots.setdefault("pres_2s", tok)
            elif "third-person" in tags and "singular" in tags:
                slots.setdefault("pres_3s", tok)
            elif "first-person" in tags and "plural" in tags:
                slots.setdefault("pres_1p", tok)
            elif "third-person" in tags and "plural" in tags:
                slots.setdefault("pres_3p", tok)

        # Simple past / aorist indicative (perfective)
        elif "past" in tags and "perfective" in tags and "indicative" in tags and "imperfect" not in tags:
            if "first-person" in tags and "singular" in tags:
                slots.setdefault("past_1s", tok)
            elif "second-person" in tags and "singular" in tags:
                slots.setdefault("past_2s", tok)
            elif "third-person" in tags and "singular" in tags:
                slots.setdefault("past_3s", tok)
            elif "first-person" in tags and "plural" in tags:
                slots.setdefault("past_1p", tok)
            elif "third-person" in tags and "plural" in tags:
                slots.setdefault("past_3p", tok)

        # Dependent / subjunctive (perfective)
        elif "dependent" in tags and "perfective" in tags:
            if "first-person" in tags and "singular" in tags:
                slots.setdefault("dep_1s", tok)
            elif "second-person" in tags and "singular" in tags:
                slots.setdefault("dep_2s", tok)
            elif "third-person" in tags and "singular" in tags:
                slots.setdefault("dep_3s", tok)
            elif "first-person" in tags and "plural" in tags:
                slots.setdefault("dep_1p", tok)
            elif "third-person" in tags and "plural" in tags:
                slots.setdefault("dep_3p", tok)

        # Imperative 2sg (prefer perfective; fallback to imperfective)
        elif "imperative" in tags and "second-person" in tags and "singular" in tags:
            if "perfective" in tags:
                slots.setdefault("imp_2s", tok)
            elif not imp_imperf:
                imp_imperf = tok

    if "pres_1s" not in slots or "pres_3s" not in slots:
        return None
    # Require either dependent/past stem OR a full present paradigm (covers stative verbs without aorist)
    if "dep_1s" not in slots and "past_1s" not in slots and "pres_1p" not in slots:
        return None

    pres_1s = slots["pres_1s"]
    pres_2s = slots.get("pres_2s", pres_1s)
    pres_3s = slots["pres_3s"]
    pres_1p = slots.get("pres_1p", pres_1s)
    pres_3p = slots.get("pres_3p", pres_3s)

    dep_1s = slots.get("dep_1s", pres_1s)
    dep_2s = slots.get("dep_2s", pres_2s)
    dep_3s = slots.get("dep_3s", pres_3s)
    dep_1p = slots.get("dep_1p", pres_1p)
    dep_3p = slots.get("dep_3p", pres_3p)

    past_1s = slots.get("past_1s", pres_1s)
    past_2s = slots.get("past_2s", past_1s)
    past_3s = slots.get("past_3s", past_1s)
    past_1p = slots.get("past_1p", past_1s)
    past_3p = slots.get("past_3p", past_3s)

    imp_2s = slots.get("imp_2s") or imp_imperf or pres_2s
    norm = normalize_key(lemma)
    return {
        "norm_key": norm,
        "lemma": lemma,
        "is_control": 1 if norm in control_keys else 0,
        "pres_1s": pres_1s,
        "pres_2s": pres_2s,
        "pres_3s": pres_3s,
        "pres_1p": pres_1p,
        "pres_3p": pres_3p,
        "past_1s": past_1s,
        "past_2s": past_2s,
        "past_3s": past_3s,
        "past_1p": past_1p,
        "past_3p": past_3p,
        "dep_1s": dep_1s,
        "dep_2s": dep_2s,
        "dep_3s": dep_3s,
        "dep_1p": dep_1p,
        "dep_3p": dep_3p,
        "imp_2s": imp_2s,
    }


def parse_kaikki_adj(obj: dict[str, Any], lemma: str) -> dict[str, Any] | None:
    slots: dict[str, str] = {}
    for fm in obj.get("forms") or []:
        tags = set(fm.get("tags") or [])
        if tags & BAD_FORM_TAGS:
            continue
        if "comparative" in tags or "superlative" in tags:
            continue
        tok = clean_greek_token(fm.get("form") or "")
        if not tok:
            continue
        g = "m" if "masculine" in tags else "f" if "feminine" in tags else "n" if "neuter" in tags else None
        c = "nom" if "nominative" in tags else "acc" if "accusative" in tags else None
        n = "sg" if "singular" in tags else "pl" if "plural" in tags else None
        if g and c and n:
            slots.setdefault(f"{g}_{c}_{n}", tok)

    required = ("m_nom_sg", "f_nom_sg", "n_nom_sg", "n_nom_pl")
    if not all(k in slots for k in required):
        return None
    m_nom_sg = slots["m_nom_sg"]
    f_nom_sg = slots["f_nom_sg"]
    n_nom_sg = slots["n_nom_sg"]
    return {
        "norm_key": normalize_key(lemma),
        "lemma": lemma,
        "m_nom_sg": m_nom_sg,
        "m_acc_sg": slots.get("m_acc_sg", m_nom_sg[:-1] if m_nom_sg.endswith("ς") else m_nom_sg),
        "m_nom_pl": slots.get("m_nom_pl", m_nom_sg),
        "m_acc_pl": slots.get("m_acc_pl", slots.get("m_nom_pl", m_nom_sg)),
        "f_nom_sg": f_nom_sg,
        "f_acc_sg": slots.get("f_acc_sg", f_nom_sg),
        "f_nom_pl": slots.get("f_nom_pl", f_nom_sg),
        "f_acc_pl": slots.get("f_acc_pl", slots.get("f_nom_pl", f_nom_sg)),
        "n_nom_sg": n_nom_sg,
        "n_acc_sg": slots.get("n_acc_sg", n_nom_sg),
        "n_nom_pl": slots["n_nom_pl"],
        "n_acc_pl": slots.get("n_acc_pl", slots["n_nom_pl"]),
    }


def load_from_kaikki(
    kaikki_path: pathlib.Path, control_keys: set[str]
) -> tuple[dict[str, dict[str, Any]], dict[str, dict[str, Any]], dict[str, dict[str, Any]], dict[str, str]]:
    nouns: dict[str, dict[str, Any]] = {}
    verbs: dict[str, dict[str, Any]] = {}
    adjs: dict[str, dict[str, Any]] = {}
    diminutive_links: dict[str, str] = {}

    with gzip.open(kaikki_path, "rt", encoding="utf-8") as handle:
        for line in handle:
            obj = json.loads(line)
            pos = obj.get("pos")
            if pos not in ("noun", "verb", "adj"):
                continue
            lemma = clean_greek_token(obj.get("word") or "")
            if not lemma:
                continue
            if entry_is_rejected(obj):
                continue

            # Capture reverse diminutive links (e.g. γατάκι -> diminutive of γάτα)
            if pos == "noun":
                for sense in obj.get("senses") or []:
                    stags = set(sense.get("tags") or [])
                    if "diminutive" in stags:
                        for fo in sense.get("form_of") or []:
                            base_tok = clean_greek_token(fo.get("word") or "")
                            if base_tok and base_tok != lemma:
                                diminutive_links.setdefault(normalize_key(base_tok), lemma)

            key = normalize_key(lemma)
            if pos == "noun" and key not in nouns:
                parsed = parse_kaikki_noun(obj, lemma)
                if parsed:
                    nouns[key] = parsed
            elif pos == "verb" and key not in verbs:
                parsed = parse_kaikki_verb(obj, lemma, control_keys)
                if parsed:
                    verbs[key] = parsed
            elif pos == "adj" and key not in adjs:
                parsed = parse_kaikki_adj(obj, lemma)
                if parsed:
                    adjs[key] = parsed

    return nouns, verbs, adjs, diminutive_links


def load_from_unimorph(
    unimorph_path: pathlib.Path, control_keys: set[str]
) -> tuple[dict[str, dict[str, Any]], dict[str, dict[str, Any]], dict[str, dict[str, Any]], dict[str, str]]:
    """Fallback UniMorph Modern Greek parser (`lemma\tform\tfeatures`)."""
    grouped: dict[tuple[str, str], list[tuple[str, set[str]]]] = {}
    for line in unimorph_path.read_text(encoding="utf-8", errors="ignore").splitlines():
        parts = line.strip().split("\t")
        if len(parts) != 3:
            continue
        lemma = clean_greek_token(parts[0])
        form = clean_greek_token(parts[1])
        if not lemma or not form:
            continue
        feats = set(parts[2].split(";"))
        pos = "noun" if "N" in feats else "verb" if "V" in feats else "adj" if "ADJ" in feats else None
        if pos:
            grouped.setdefault((pos, lemma), []).append((form, feats))

    nouns: dict[str, dict[str, Any]] = {}
    verbs: dict[str, dict[str, Any]] = {}
    adjs: dict[str, dict[str, Any]] = {}
    for (pos, lemma), items in grouped.items():
        key = normalize_key(lemma)
        if pos == "noun":
            gender = "M" if any("MASC" in f for _, f in items) else "F" if any("FEM" in f for _, f in items) else "N"
            nom_sg = next((w for w, f in items if {"NOM", "SG"} <= f), lemma)
            acc_sg = next((w for w, f in items if {"ACC", "SG"} <= f), nom_sg)
            nom_pl = next((w for w, f in items if {"NOM", "PL"} <= f), None)
            acc_pl = next((w for w, f in items if {"ACC", "PL"} <= f), nom_pl)
            if nom_pl and acc_pl:
                nouns[key] = {
                    "norm_key": key, "lemma": lemma, "gender": gender, "is_animate_person": 0,
                    "nom_sg": nom_sg, "acc_sg": acc_sg, "nom_pl": nom_pl, "acc_pl": acc_pl, "diminutive": None,
                }
        elif pos == "verb":
            p1s = next((w for w, f in items if {"IND", "PRS", "1", "SG"} <= f), None)
            p3s = next((w for w, f in items if {"IND", "PRS", "3", "SG"} <= f), None)
            if not p1s or not p3s:
                continue
            verbs[key] = {
                "norm_key": key, "lemma": lemma, "is_control": 1 if key in control_keys else 0,
                "pres_1s": p1s,
                "pres_2s": next((w for w, f in items if {"IND", "PRS", "2", "SG"} <= f), p1s),
                "pres_3s": p3s,
                "pres_1p": next((w for w, f in items if {"IND", "PRS", "1", "PL"} <= f), p1s),
                "pres_3p": next((w for w, f in items if {"IND", "PRS", "3", "PL"} <= f), p3s),
                "past_1s": next((w for w, f in items if {"IND", "PST", "PFV", "1", "SG"} <= f), p1s),
                "past_2s": next((w for w, f in items if {"IND", "PST", "PFV", "2", "SG"} <= f), p1s),
                "past_3s": next((w for w, f in items if {"IND", "PST", "PFV", "3", "SG"} <= f), p3s),
                "past_1p": next((w for w, f in items if {"IND", "PST", "PFV", "1", "PL"} <= f), p1s),
                "past_3p": next((w for w, f in items if {"IND", "PST", "PFV", "3", "PL"} <= f), p3s),
                "dep_1s": next((w for w, f in items if {"SBJV", "PFV", "1", "SG"} <= f), p1s),
                "dep_2s": next((w for w, f in items if {"SBJV", "PFV", "2", "SG"} <= f), p1s),
                "dep_3s": next((w for w, f in items if {"SBJV", "PFV", "3", "SG"} <= f), p3s),
                "dep_1p": next((w for w, f in items if {"SBJV", "PFV", "1", "PL"} <= f), p1s),
                "dep_3p": next((w for w, f in items if {"SBJV", "PFV", "3", "PL"} <= f), p3s),
                "imp_2s": next((w for w, f in items if {"IMP", "2", "SG"} <= f), p1s),
            }
    return nouns, verbs, adjs, {}


def score_entry(entry: dict[str, Any], freq: dict[str, int], force_keys: set[str], form_fields: tuple[str, ...]) -> int:
    key = entry["norm_key"]
    if key in force_keys:
        return 10_000_000_000 + freq.get(key, 0)
    best = freq.get(key, 0)
    for field in form_fields:
        val = entry.get(field)
        if val:
            fk = normalize_key(val)
            if fk in force_keys:
                return 10_000_000_000 + freq.get(fk, 0)
            s = freq.get(fk, 0)
            if s > best:
                best = s
    return best


def main() -> int:
    overrides = json.loads(OVERRIDES_PATH.read_text(encoding="utf-8"))
    control_keys = {normalize_key(v) for v in overrides["control_verbs"]}
    starter_words = extract_starter_words()
    freq = load_frequency_ranks()

    kaikki_path = CACHE_DIR / "kaikki-greek.jsonl.gz"
    unimorph_path = CACHE_DIR / "unimorph-ell.tsv"

    if fetch_cached(KAIKKI_URL, kaikki_path):
        source_name = "Kaikki.org Modern Greek Wiktionary (el)"
        source_license = "CC BY-SA 4.0 (Wiktionary contributors / Kaikki.org) + MIT (FrequencyWords)"
        print("Parsing Kaikki.org Modern Greek JSONL dump ...")
        nouns, verbs, adjs, dim_links = load_from_kaikki(kaikki_path, control_keys)
    elif fetch_cached(UNIMORPH_URL, unimorph_path):
        source_name = "UniMorph Modern Greek (ell)"
        source_license = "CC BY-SA 3.0 (UniMorph) + MIT (FrequencyWords)"
        print("Kaikki unreachable; falling back to UniMorph Modern Greek ...")
        nouns, verbs, adjs, dim_links = load_from_unimorph(unimorph_path, control_keys)
    else:
        raise RuntimeError("Neither Kaikki.org nor UniMorph Modern Greek could be downloaded.")

    print(f"Raw extracted from {source_name}: nouns={len(nouns)}, verbs={len(verbs)}, adjs={len(adjs)}, dims={len(dim_links)}")

    # Attach reverse-linked diminutives from Wiktionary first
    for base_key, dim_word in dim_links.items():
        if base_key in nouns and not nouns[base_key]["diminutive"]:
            nouns[base_key]["diminutive"] = dim_word

    # Apply curated AAC overrides (animate person flags, irregular verbs, invariable loanwords, diminutives)
    force_keys: set[str] = {normalize_key(w) for w in starter_words}
    for lemma, info in overrides["animate_person_nouns"].items():
        k = normalize_key(lemma)
        force_keys.add(k)
        nouns[k] = {
            "norm_key": k,
            "lemma": lemma,
            "gender": info["gender"],
            "is_animate_person": 1,
            "nom_sg": info["nom_sg"],
            "acc_sg": info["acc_sg"],
            "nom_pl": info["nom_pl"],
            "acc_pl": info["acc_pl"],
            "diminutive": info.get("diminutive"),
        }
    for lemma, info in overrides["noun_overrides"].items():
        k = normalize_key(lemma)
        force_keys.add(k)
        nouns[k] = {
            "norm_key": k,
            "lemma": lemma,
            "gender": info["gender"],
            "is_animate_person": 0,
            "nom_sg": info["nom_sg"],
            "acc_sg": info["acc_sg"],
            "nom_pl": info["nom_pl"],
            "acc_pl": info["acc_pl"],
            "diminutive": info.get("diminutive"),
        }
    for lemma, dim in overrides["noun_diminutives"].items():
        k = normalize_key(lemma)
        force_keys.add(k)
        if k in nouns:
            nouns[k]["diminutive"] = dim
    for lemma, info in overrides["verb_overrides"].items():
        k = normalize_key(lemma)
        force_keys.add(k)
        verbs[k] = {
            "norm_key": k,
            "lemma": lemma,
            "is_control": 1 if info.get("is_control") or k in control_keys else 0,
            **{f: info[f] for f in (
                "pres_1s", "pres_2s", "pres_3s", "pres_1p", "pres_3p",
                "past_1s", "past_2s", "past_3s", "past_1p", "past_3p",
                "dep_1s", "dep_2s", "dep_3s", "dep_1p", "dep_3p", "imp_2s"
            )},
        }
    for lemma, info in overrides.get("adjective_overrides", {}).items():
        k = normalize_key(lemma)
        force_keys.add(k)
        adjs[k] = {
            "norm_key": k,
            "lemma": lemma,
            **{f: info[f] for f in (
                "m_nom_sg", "m_acc_sg", "m_nom_pl", "m_acc_pl",
                "f_nom_sg", "f_acc_sg", "f_nom_pl", "f_acc_pl",
                "n_nom_sg", "n_acc_sg", "n_nom_pl", "n_acc_pl"
            )},
        }
    for alias_word, spec in overrides["aliases"].items():
        force_keys.add(normalize_key(alias_word))
        force_keys.add(normalize_key(spec["target"]))

    # Deduplicate closed_words by normalized key (prefer accented form like μία/δύο first)
    closed_by_key: dict[str, dict[str, Any]] = {}
    for cw in overrides["closed_words"]:
        ck = normalize_key(cw["lemma"])
        closed_by_key.setdefault(ck, cw)
    closed_words = list(closed_by_key.values())
    closed_count = len(closed_words)

    # Rank per POS with guaranteed verb coverage (all clean Modern Greek verbs + top nouns + top adjectives)
    open_budget = TARGET_TOTAL_LEMMAS - closed_count
    verb_scored = sorted(
        [(score_entry(r, freq, force_keys, ("pres_1s", "pres_3s", "past_1s", "dep_1s", "imp_2s")), k, r) for k, r in verbs.items()],
        key=lambda item: (-item[0], item[1]),
    )
    sel_verbs = [r for _, _, r in verb_scored[: min(len(verb_scored), 2_200)]]

    noun_scored = sorted(
        [(score_entry(r, freq, force_keys, ("nom_sg", "acc_sg", "nom_pl", "acc_pl")), k, r) for k, r in nouns.items()],
        key=lambda item: (-item[0], item[1]),
    )
    adj_scored = sorted(
        [(score_entry(r, freq, force_keys, ("m_nom_sg", "f_nom_sg", "n_nom_sg", "n_nom_pl")), k, r) for k, r in adjs.items()],
        key=lambda item: (-item[0], item[1]),
    )
    # Allocate remaining budget (~74% nouns, ~26% adjectives, always keeping all forced entries)
    remaining = open_budget - len(sel_verbs)
    noun_budget = min(len(noun_scored), int(remaining * 0.74))
    adj_budget = min(len(adj_scored), remaining - noun_budget)
    if noun_budget + adj_budget < remaining:
        noun_budget = min(len(noun_scored), remaining - adj_budget)
    sel_nouns = [r for _, _, r in noun_scored[:noun_budget]]
    sel_adjs = [r for _, _, r in adj_scored[:adj_budget]]

    # Build alias_map for variant lookups (curated aliases + neuter singular of selected adjectives)
    sel_noun_keys = {r["norm_key"] for r in sel_nouns}
    sel_verb_keys = {r["norm_key"] for r in sel_verbs}
    sel_adj_keys = {r["norm_key"] for r in sel_adjs}
    aliases: dict[str, tuple[str, str]] = {}

    for lemma, info in overrides.get("adjective_overrides", {}).items():
        k = normalize_key(lemma)
        force_keys.add(k)
        adjs[k] = {
            "norm_key": k,
            "lemma": lemma,
            **{f: info[f] for f in (
                "m_nom_sg", "m_acc_sg", "m_nom_pl", "m_acc_pl",
                "f_nom_sg", "f_acc_sg", "f_nom_pl", "f_acc_pl",
                "n_nom_sg", "n_acc_sg", "n_nom_pl", "n_acc_pl"
            )},
        }
    for alias_word, spec in overrides["aliases"].items():
        ak = normalize_key(alias_word)
        tk = normalize_key(spec["target"])
        pos = spec["pos"]
        if (pos == "NOUN" and tk in sel_noun_keys) or (pos == "VERB" and tk in sel_verb_keys) or (pos == "ADJ" and tk in sel_adj_keys):
            aliases[ak] = (pos, tk)

    # Map contracted -ώ variants of -άω verbs (e.g. μιλώ -> μιλάω, αγαπώ -> αγαπάω)
    for row in sel_verbs:
        if row["lemma"].endswith("άω"):
            short_key = normalize_key(row["lemma"][:-2] + "ώ")
            if short_key != row["norm_key"] and short_key not in sel_verb_keys and short_key not in sel_noun_keys:
                aliases.setdefault(short_key, ("VERB", row["norm_key"]))

    # Map neuter singular forms of selected adjectives when unambiguous (e.g. μεγάλο -> μεγάλος)
    for row in sel_adjs:
        nk = normalize_key(row["n_nom_sg"])
        if nk != row["norm_key"] and nk not in sel_noun_keys and nk not in sel_verb_keys and nk not in sel_adj_keys:
            aliases.setdefault(nk, ("ADJ", row["norm_key"]))

    # Map plural forms of selected nouns when unambiguous (e.g. παπούτσια -> παπούτσι)
    for row in sel_nouns:
        pk = normalize_key(row["nom_pl"])
        if pk != row["norm_key"] and pk not in sel_noun_keys and pk not in sel_verb_keys and pk not in sel_adj_keys:
            aliases.setdefault(pk, ("NOUN", row["norm_key"]))

    total_lemmas = len(sel_nouns) + len(sel_verbs) + len(sel_adjs) + closed_count
    assert TARGET_MIN_LEMMAS <= total_lemmas <= TARGET_MAX_LEMMAS, f"Expected 15k-20k lemmas, got {total_lemmas}"

    # Compile compact SQLite database
    OUT_DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    tmp_db = OUT_DB_PATH.with_suffix(".db.tmp")
    if tmp_db.exists():
        tmp_db.unlink()

    conn = sqlite3.connect(str(tmp_db))
    conn.execute("PRAGMA page_size = 4096")
    conn.execute("PRAGMA journal_mode = OFF")
    conn.execute("PRAGMA synchronous = OFF")
    conn.executescript(
        """
        CREATE TABLE meta (
            key TEXT PRIMARY KEY,
            value TEXT NOT NULL
        ) WITHOUT ROWID;

        CREATE TABLE nouns (
            norm_key TEXT PRIMARY KEY,
            lemma TEXT NOT NULL,
            gender TEXT NOT NULL,
            is_animate_person INTEGER NOT NULL DEFAULT 0,
            nom_sg TEXT NOT NULL,
            acc_sg TEXT NOT NULL,
            nom_pl TEXT NOT NULL,
            acc_pl TEXT NOT NULL,
            diminutive TEXT
        ) WITHOUT ROWID;

        CREATE TABLE verbs (
            norm_key TEXT PRIMARY KEY,
            lemma TEXT NOT NULL,
            is_control INTEGER NOT NULL DEFAULT 0,
            pres_1s TEXT NOT NULL,
            pres_2s TEXT NOT NULL,
            pres_3s TEXT NOT NULL,
            pres_1p TEXT NOT NULL,
            pres_3p TEXT NOT NULL,
            past_1s TEXT NOT NULL,
            past_2s TEXT NOT NULL,
            past_3s TEXT NOT NULL,
            past_1p TEXT NOT NULL,
            past_3p TEXT NOT NULL,
            dep_1s TEXT NOT NULL,
            dep_2s TEXT NOT NULL,
            dep_3s TEXT NOT NULL,
            dep_1p TEXT NOT NULL,
            dep_3p TEXT NOT NULL,
            imp_2s TEXT NOT NULL
        ) WITHOUT ROWID;

        CREATE TABLE adjectives (
            norm_key TEXT PRIMARY KEY,
            lemma TEXT NOT NULL,
            m_nom_sg TEXT NOT NULL,
            m_acc_sg TEXT NOT NULL,
            m_nom_pl TEXT NOT NULL,
            m_acc_pl TEXT NOT NULL,
            f_nom_sg TEXT NOT NULL,
            f_acc_sg TEXT NOT NULL,
            f_nom_pl TEXT NOT NULL,
            f_acc_pl TEXT NOT NULL,
            n_nom_sg TEXT NOT NULL,
            n_acc_sg TEXT NOT NULL,
            n_nom_pl TEXT NOT NULL,
            n_acc_pl TEXT NOT NULL
        ) WITHOUT ROWID;

        CREATE TABLE closed_words (
            norm_key TEXT PRIMARY KEY,
            lemma TEXT NOT NULL,
            pos TEXT NOT NULL,
            person INTEGER,
            number TEXT,
            gender TEXT,
            m_form TEXT,
            f_form TEXT,
            n_form TEXT
        ) WITHOUT ROWID;

        CREATE TABLE alias_map (
            alias_key TEXT PRIMARY KEY,
            pos TEXT NOT NULL,
            target_key TEXT NOT NULL
        ) WITHOUT ROWID;
        """
    )

    conn.executemany(
        """INSERT INTO nouns (norm_key, lemma, gender, is_animate_person, nom_sg, acc_sg, nom_pl, acc_pl, diminutive)
           VALUES (:norm_key, :lemma, :gender, :is_animate_person, :nom_sg, :acc_sg, :nom_pl, :acc_pl, :diminutive)""",
        sel_nouns,
    )
    conn.executemany(
        """INSERT INTO verbs (norm_key, lemma, is_control, pres_1s, pres_2s, pres_3s, pres_1p, pres_3p,
           past_1s, past_2s, past_3s, past_1p, past_3p, dep_1s, dep_2s, dep_3s, dep_1p, dep_3p, imp_2s)
           VALUES (:norm_key, :lemma, :is_control, :pres_1s, :pres_2s, :pres_3s, :pres_1p, :pres_3p,
           :past_1s, :past_2s, :past_3s, :past_1p, :past_3p, :dep_1s, :dep_2s, :dep_3s, :dep_1p, :dep_3p, :imp_2s)""",
        sel_verbs,
    )
    conn.executemany(
        """INSERT INTO adjectives (norm_key, lemma, m_nom_sg, m_acc_sg, m_nom_pl, m_acc_pl,
           f_nom_sg, f_acc_sg, f_nom_pl, f_acc_pl, n_nom_sg, n_acc_sg, n_nom_pl, n_acc_pl)
           VALUES (:norm_key, :lemma, :m_nom_sg, :m_acc_sg, :m_nom_pl, :m_acc_pl,
           :f_nom_sg, :f_acc_sg, :f_nom_pl, :f_acc_pl, :n_nom_sg, :n_acc_sg, :n_nom_pl, :n_acc_pl)""",
        sel_adjs,
    )
    conn.executemany(
        """INSERT INTO closed_words (norm_key, lemma, pos, person, number, gender, m_form, f_form, n_form)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
        [
            (
                normalize_key(cw["lemma"]), cw["lemma"], cw["pos"], cw["person"],
                cw["number"], cw["gender"], cw["m_form"], cw["f_form"], cw["n_form"],
            )
            for cw in closed_words
        ],
    )
    conn.executemany(
        "INSERT INTO alias_map (alias_key, pos, target_key) VALUES (?, ?, ?)",
        [(ak, pos, tk) for ak, (pos, tk) in aliases.items()],
    )

    pron_count = sum(1 for cw in closed_words if cw["pos"] == "PRON")
    num_count = sum(1 for cw in closed_words if cw["pos"] == "NUM")
    conn.executemany(
        "INSERT INTO meta (key, value) VALUES (?, ?)",
        [
            ("schema_version", "1"),
            ("source", source_name),
            ("license", source_license),
            ("noun_count", str(len(sel_nouns))),
            ("verb_count", str(len(sel_verbs))),
            ("adj_count", str(len(sel_adjs))),
            ("pron_count", str(pron_count)),
            ("num_count", str(num_count)),
            ("total_lemmas", str(total_lemmas)),
            ("alias_count", str(len(aliases))),
        ],
    )
    conn.commit()
    conn.execute("VACUUM")
    conn.execute("ANALYZE")
    conn.close()

    tmp_db.replace(OUT_DB_PATH)

    # Measure uncompressed and APK-like DEFLATE compressed size
    raw_bytes = OUT_DB_PATH.stat().st_size
    tmp_zip = CACHE_DIR / "size_probe.zip"
    with zipfile.ZipFile(tmp_zip, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        zf.write(OUT_DB_PATH, arcname="greek_morphology.db")
    comp_bytes = tmp_zip.stat().st_size
    tmp_zip.unlink(missing_ok=True)

    print("\n=== HermesTalk Greek Morphology DB Compiled ===")
    print(f"Source        : {source_name}")
    print(f"Output        : {OUT_DB_PATH.relative_to(REPO_ROOT)}")
    print(f"Nouns         : {len(sel_nouns):,}")
    print(f"Verbs         : {len(sel_verbs):,}")
    print(f"Adjectives    : {len(sel_adjs):,}")
    print(f"Pronouns      : {pron_count:,}")
    print(f"Numerals      : {num_count:,}")
    print(f"Total Lemmas  : {total_lemmas:,}")
    print(f"Alias Entries : {len(aliases):,}")
    print(f"Raw DB Size   : {raw_bytes:,} bytes ({raw_bytes / 1024 / 1024:.2f} MB)")
    print(f"APK ZIP Size  : {comp_bytes:,} bytes ({comp_bytes / 1024 / 1024:.2f} MB)")

    # Sanity verification probes directly against SQLite
    verify = sqlite3.connect(str(OUT_DB_PATH))
    for noun_probe, exp_pl in [
        ("μήλο", "μήλα"), ("σκύλος", "σκύλοι"), ("δάσος", "δάση"),
        ("ποδήλατο", "ποδήλατα"), ("θάλασσα", "θάλασσες"), ("αυτοκίνητο", "αυτοκίνητα"),
        ("μαμά", "μαμάδες"), ("μπαμπάς", "μπαμπάδες"),
    ]:
        row = verify.execute(
            "SELECT lemma, gender, is_animate_person, acc_sg, nom_pl FROM nouns WHERE norm_key = ?",
            (normalize_key(noun_probe),),
        ).fetchone()
        assert row is not None, f"Missing noun probe: {noun_probe}"
        assert row[4] == exp_pl, f"Noun {noun_probe} nom_pl={row[4]} != {exp_pl}"
    for verb_probe, exp_dep1s, exp_past1s in [
        ("παίζω", "παίξω", "έπαιξα"),
        ("τρώω", "φάω", "έφαγα"),
        ("πίνω", "πιω", "ήπια"),
        ("κοιμάμαι", "κοιμηθώ", "κοιμήθηκα"),
        ("έρχομαι", "έρθω", "ήρθα"),
        ("κολυμπάω", "κολυμπήσω", "κολύμπησα"),
    ]:
        row = verify.execute(
            "SELECT lemma, dep_1s, past_1s FROM verbs WHERE norm_key = ?",
            (normalize_key(verb_probe),),
        ).fetchone()
        assert row is not None, f"Missing verb probe: {verb_probe}"
        assert row[1] == exp_dep1s, f"Verb {verb_probe} dep_1s={row[1]} != {exp_dep1s}"
        assert row[2] == exp_past1s, f"Verb {verb_probe} past_1s={row[2]} != {exp_past1s}"
    verify.close()
    print("All SQLite morphological verification probes passed!")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
