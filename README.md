# HermesTalk

## Local Setup

After cloning, enable the repository's tracked Git hooks (including the `main` branch pre-push guard):

```sh
git config core.hooksPath .githooks
```

## Offline Greek Morphology Lexicon & Data Licenses

`android/app/src/main/assets/greek_morphology.db` is compiled offline via `tools/build_greek_lexicon.py` and `tools/greek_aac_overrides.json` from open linguistic datasets:

- **Kaikki.org Modern Greek Wiktionary extract (`el`):** Wiktionary contributors / Kaikki.org — licensed under **CC BY-SA 4.0** (with automatic fallback support for UniMorph Modern Greek `unimorph/ell`, **CC BY-SA 3.0**).
- **hermitdave/FrequencyWords (`content/2016/el/el_50k.txt`):** licensed under the **MIT License**.
