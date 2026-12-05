---
trigger: glob
globs: "web-editor/**"
description: Guardrails for the static client-side HermesTalk Web Editor.
---

# Web Editor Guardrails

All code under `web-editor/` must adhere to these constraints:

1. **Pure Static Client-Side App (Zero Backend)**
   - The Web Editor must compile to static assets deployable on €0 static hosting (**GitHub Pages** or **Cloudflare Pages**).
   - Never add a custom backend server, serverless database, user-account server, analytics SDK, or telemetry service.

2. **IndexedDB Autosave on Every Edit**
   - Persist every board, grid, button, and media edit immediately to browser **IndexedDB** so no caregiver or clinician work is lost on tab close, refresh, or offline use.
   - Treat IndexedDB as the resilient local working draft before and between Drive syncs.

3. **Unpacked Atomic OBF Sync to Google Drive (`drive.file`)**
   - Authenticate strictly client-side via **Google Identity Services** using the minimal **`drive.file`** scope and **Google Picker** — never request broad Drive scopes.
   - Sync boards as **native unpacked `.obf` files** (preserving `ext_hermes_*` extensions) with atomic per-board/file updates rather than rewriting monolithic archives on every edit.
   - Keep `.obz` strictly for import/export workflows.

4. **Client-Side Format Conversion via `@willwade/aac-processors`**
   - Perform all third-party AAC board format imports and conversions (e.g., `.obz` and external AAC formats) entirely client-side in the browser using **`@willwade/aac-processors`**.
   - Never upload user boards or photos to external conversion APIs.
