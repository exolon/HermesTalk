# Third-Party Notices

HermesTalk incorporates or interacts with the following third-party software, fonts, datasets, and symbol services. Each component remains subject to its own license terms below.

---

## Web Editor Libraries & Fonts (`web-editor/`)

### `@willwade/aac-processors` (`0.4.2`)
- **Source:** https://github.com/AACTools/AACProcessors-nodejs
- **Author:** Will Wade (`AACTools`)
- **License:** **GNU General Public License v3.0 (`GPL-3.0`)**
- **License Verification Note:** The published npm package `LICENSE` file (`v0.4.2`) contains the verbatim GNU General Public License, Version 3, 29 June 2007 (bare GPLv3 text without an explicit `-only` or `-or-later` file header), although the upstream `package.json` `"license"` field declares `"MIT"`. HermesTalk treats and credits `@willwade/aac-processors` under **GPL-3.0** in accordance with its `LICENSE` file.
- **Usage:** Lazy-loaded strictly client-side in `web-editor/src/converters/` to import third-party AAC board files (`.gridset`, `.sps`, `.spb`, `.ce`).

### `sql.js` (`1.17.0`)
- **Source:** https://github.com/sql-js/sql.js
- **Copyright:** Copyright (c) 2017 sql.js authors
- **License:** **MIT License**
- **Usage:** Lazy-loaded locally in the browser via self-hosted WebAssembly (`sql-wasm-browser.wasm`) only when importing SQLite-backed AAC files (`.sps`, `.spb`, `.ce`).

### Google Sans Variable (`@fontsource-variable/google-sans`, `5.3.5`)
- **Source:** https://github.com/fontsource/font-files (upstream: https://github.com/googlefonts/googlesans)
- **Copyright:** Copyright 2025 The Google Sans Project Authors
- **License:** **SIL Open Font License, Version 1.1 (`OFL-1.1`)**
- **Usage:** Self-hosted `.woff2` variable font subsets (`latin`, `latin-ext`, `greek`, `greek-ext`) bundled into `web-editor/dist/assets/` with zero external font CDN requests.

---

## Offline Greek Morphology Datasets (`android/` & `tools/`)

Used at build time via `tools/build_greek_lexicon.py` to generate `android/app/src/main/assets/greek_morphology.db`:

### Kaikki.org Modern Greek Wiktionary Extract (`el`)
- **Source:** https://kaikki.org / Wiktionary contributors
- **License:** **Creative Commons Attribution-ShareAlike 4.0 International (`CC BY-SA 4.0`)**
- **Fallback:** UniMorph Modern Greek (`unimorph/ell`), licensed under **Creative Commons Attribution-ShareAlike 3.0 (`CC BY-SA 3.0`)**.

### `hermitdave/FrequencyWords` (`content/2016/el/el_50k.txt`)
- **Source:** https://github.com/hermitdave/FrequencyWords
- **License:** **MIT License**

---

## On-Demand Symbol Search (`web-editor/`)

### ARASAAC Pictograms
- **Attribution:** Pictograms author: Sergio Palao. Origin: ARASAAC (https://www.arasaac.org). License: **CC BY-NC-SA 4.0**. Owner: Government of Aragón (Spain).
- **Important Note:** ARASAAC pictograms are **not** bundled in this repository or in Web Editor builds. The Web Editor makes zero external requests while editing locally; external calls happen only on explicit ARASAAC symbol searches (querying `arasaac.org` and embedding the chosen pictogram locally into the exported `.obz` archive) or click-gated client-side Google Drive sync (Google Identity Services `drive.file` + Google Picker). Master and optimized ARASAAC logos under `assets/third-party/arasaac/` and `web-editor/public/attribution/` are included strictly for required CC BY-NC-SA 4.0 attribution.

---

## Trademarks

The **HermesTalk** name and logo (`assets/branding/`) are trademarks of HermesTalk and are excluded from any code license grant.
