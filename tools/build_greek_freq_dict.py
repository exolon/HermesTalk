#!/usr/bin/env python3
"""Build a compact offline 20,000-word accented Modern Greek frequency dictionary.

Sources:
  - OpenSubtitles 2018 Greek frequency corpus via `hermitdave/FrequencyWords` (MIT / CC BY-SA 4.0)
  - HermesTalk built-in Greek starter AAC vocabulary (Levels 1-3)

Output:
  - `android/app/src/main/assets/greek_freq_dict.tsv` (`word<TAB>weight`, UTF-8 NFC, sorted descending)
    Plain `.tsv` (never `.gz` because Android AAPT2 strips `.gz` extensions on asset packaging;
    the APK/AAB ZIP container compresses `.tsv` automatically to ~125 KB).
"""

from __future__ import annotations

import pathlib
import re
import unicodedata
import urllib.request

REPO_ROOT = pathlib.Path(__file__).resolve().parents[1]
STARTERS_DIR = REPO_ROOT / "android" / "app" / "src" / "main" / "java" / "org" / "hermestalk" / "aac" / "board" / "starters"
OUT_PATH = REPO_ROOT / "android" / "app" / "src" / "main" / "assets" / "greek_freq_dict.tsv"
CORPUS_URL = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/el/el_50k.txt"

TARGET_WORD_COUNT = 20_000

GREEK_WORD_RE = re.compile(r"^[α-ωάέήίόύώϊϋΐΰς]+$")
GREEK_VOWELS = set("αεηιουωάέήίόύώϊϋΐΰ")
ACCENTED_VOWELS = set("άέήίόύώΐΰ")
SINGLE_LETTER_ALLOWED = {"ο", "η", "ή"}

# Common child-safety exclusion roots (profanity/vulgar terms from film subtitles)
EXCLUDED_SUBSTRINGS = (
    "μαλακ", "γαμη", "γαμω", "γαμι", "πουταν", "σκατα", "σκατο", "πουστ",
    "καριολ", "αρχιδ", "κωλοτρυπ", "μουνο", "μουνι", "πουτσ", "καυλ",
)

# High-utility Greek AAC words & quick-phrase words guaranteed present with strong prior weight
AAC_PRIORITY_WORDS = [
    "θέλω", "θέλεις", "θέλει", "θέλουμε", "θέλετε", "θέλουν",
    "όχι", "ναι", "άλλο", "σταμάτα", "βοήθεια", "βοήθησε",
    "νερό", "φαγητό", "παιχνίδι", "μαμά", "μπαμπάς", "σπίτι", "σχολείο",
    "τουαλέτα", "ύπνος", "έξω", "μέσα", "μουσική", "μπάλα", "βιβλίο",
    "χαρούμενος", "χαρούμενη", "λυπημένος", "λυπημένη", "θυμωμένος",
    "φοβάμαι", "πονάω", "κουράστηκα", "πεινάω", "διψάω", "εντάξει",
    "γεια", "ευχαριστώ", "παρακαλώ", "συγγνώμη", "χρειάζομαι", "λίγο", "πολύ",
    "χρόνο", "μπορώ", "μιλήσω", "τώρα", "μετά", "πριν", "πάλι", "τελείωσε",
    "περίμενε", "άνοιξε", "κλείσε", "έλα", "πάω", "τρώω", "πίνω", "παίζω",
    "βλέπω", "ακούω", "δίνω", "κάνω", "εγώ", "εσύ", "αυτό", "εδώ", "εκεί",
    "τι", "πού", "που", "ποιος", "ποια", "πότε", "ποτέ", "γιατί", "πώς", "πως",
    "μεγάλο", "μικρό", "ζεστό", "κρύο", "καλό", "κακό", "γρήγορα", "αργά",
    "δυνατά", "σιγά", "καινούριο", "ίδιο", "μήλο", "ψωμί", "γάλα", "μπανάνα",
    "τυρί", "γιαούρτι", "ζυμαρικά", "κοτόπουλο", "σούπα", "χυμός", "παγωτό",
    "μπισκότο", "αυτοκίνητο", "ποδήλατο", "τσουλήθρα", "κούνια", "παζλ",
    "τουβλάκια", "ζωγραφική", "κούκλα", "τάμπλετ", "βίντεο", "δασκάλα",
    "δάσκαλος", "γιατρός", "θεραπεύτρια", "γιαγιά", "παππούς", "αδερφός",
    "αδερφή", "φίλος", "φίλη", "θάλασσα", "πάρκο", "πισίνα", "παπούτσια",
    "μπουφάν", "μπλούζα", "παντελόνι", "καπέλο", "γυαλιά",
]


def strip_accents(word: str) -> str:
    nfd = unicodedata.normalize("NFD", word.lower())
    stripped = "".join(ch for ch in nfd if unicodedata.category(ch) != "Mn")
    return stripped.replace("ς", "σ")


def has_accent(word: str) -> bool:
    return any(ch in ACCENTED_VOWELS for ch in word)


def count_syllable_approx(word: str) -> int:
    # Rough vowel cluster count to detect clearly missing-accent polysyllabic subtitle typos
    clusters = 0
    in_vowel = False
    for ch in word:
        if ch in GREEK_VOWELS:
            if not in_vowel:
                clusters += 1
                in_vowel = True
        else:
            in_vowel = False
    return clusters


def extract_starter_words() -> set[str]:
    words: set[str] = set(AAC_PRIORITY_WORDS)
    quote_re = re.compile(r'"([^"]+)"')
    for kt_file in STARTERS_DIR.glob("*.kt"):
        text = kt_file.read_text(encoding="utf-8")
        for match in quote_re.findall(text):
            for token in re.split(r"[\s&/,—·-]+", match.strip().lower()):
                if GREEK_WORD_RE.match(token) and (len(token) >= 2 or token in SINGLE_LETTER_ALLOWED):
                    words.add(token)
    return words


def is_clean_word(word: str) -> bool:
    if len(word) == 1:
        return word in SINGLE_LETTER_ALLOWED
    if len(word) < 2 or len(word) > 22:
        return False
    if not GREEK_WORD_RE.match(word):
        return False
    # Reject internal final sigma (`ς` only valid at word end)
    if "ς" in word[:-1]:
        return False
    norm = strip_accents(word)
    if any(bad in norm for bad in EXCLUDED_SUBSTRINGS):
        return False
    return True


def main() -> int:
    print(f"Downloading Greek frequency corpus from {CORPUS_URL} ...")
    with urllib.request.urlopen(CORPUS_URL, timeout=20) as resp:
        raw_lines = resp.read().decode("utf-8").splitlines()

    raw_counts: dict[str, int] = {}
    for line in raw_lines:
        parts = line.strip().split()
        if len(parts) != 2:
            continue
        word = unicodedata.normalize("NFC", parts[0].lower())
        if not is_clean_word(word):
            continue
        try:
            count = int(parts[1])
        except ValueError:
            continue
        if count <= 0:
            continue
        raw_counts[word] = max(raw_counts.get(word, 0), count)

    # Group by unaccented skeleton to prune unaccented subtitle typos when an accented polysyllabic form exists
    by_skeleton: dict[str, list[tuple[str, int]]] = {}
    for word, cnt in raw_counts.items():
        by_skeleton.setdefault(strip_accents(word), []).append((word, cnt))

    cleaned: dict[str, int] = {}
    for skeleton, variants in by_skeleton.items():
        accented_variants = [(w, c) for w, c in variants if has_accent(w)]
        for word, cnt in variants:
            # Drop unaccented polysyllabic subtitle typos (e.g. "θελω" when "θέλω" exists)
            if not has_accent(word) and accented_variants and count_syllable_approx(word) >= 2:
                # Keep rare legitimate enclitic/unaccented words only if much more frequent than accented form
                max_accented = max(c for _, c in accented_variants)
                if cnt < max_accented * 0.5:
                    continue
            cleaned[word] = max(cleaned.get(word, 0), cnt)

    # Ensure all HermesTalk starter/AAC words are present with strong baseline weight
    starter_words = extract_starter_words()
    for word in starter_words:
        if is_clean_word(word):
            cleaned[word] = max(cleaned.get(word, 0), 150_000)

    # Take top 20,000 sorted by frequency descending; compress weights to compact integers (1..99999)
    top_entries = sorted(cleaned.items(), key=lambda kv: (-kv[1], kv[0]))[:TARGET_WORD_COUNT]
    max_freq = top_entries[0][1] if top_entries else 1

    tsv_lines = []
    for word, freq in top_entries:
        # Log-compressed or scaled compact weight in [1..99999]
        scaled = max(1, min(99_999, int(round((freq / max_freq) * 99_999))))
        tsv_lines.append(f"{word}\t{scaled}")

    payload = ("\n".join(tsv_lines) + "\n").encode("utf-8")
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_bytes(payload)

    raw_bytes = OUT_PATH.stat().st_size
    print(f"Wrote {OUT_PATH.relative_to(REPO_ROOT)}: {len(top_entries)} words, {raw_bytes / 1024:.1f} KB plain UTF-8 TSV")

    # Sanity checks
    entry_set = {w for w, _ in top_entries}
    for probe in (
        "θέλω", "θέλεις", "θέλει", "θέλουμε", "νερό", "λίγο", "πολύ",
        "βοήθεια", "σταμάτα", "μαμά", "μπαμπάς", "σπίτι", "φαγητό",
        "πότε", "ποτέ", "ευχαριστώ",
    ):
        assert probe in entry_set, f"Missing expected word: {probe}"
    for typo in ("νερο", "θελω", "λιγο"):
        assert typo not in entry_set, f"Unaccented typo '{typo}' should be pruned"
    print("Sanity checks passed (all required Greek AAC/core/homograph words present; unaccented typos pruned).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
