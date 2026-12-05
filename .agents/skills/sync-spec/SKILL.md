---
name: sync-spec
description: >-
  Reads docs/SPEC.md and validates a proposed plan, architecture decision, or git diff
  against HermesTalk's locked baseline decisions and open items before coding begins.
  Use before starting new features, refactors, or PR reviews to prevent spec drift.
---

# Sync Spec Check

Run this checklist before implementing a plan or merging a diff to guarantee strict alignment with HermesTalk's locked specification.

## Steps

1. **Read the Source of Truth**
   - Open and read `docs/SPEC.md` in full.
   - Also check `docs/adr/` for any accepted Architecture Decision Records relevant to the proposed change.

2. **Inspect the Proposal or Diff**
   - Review the proposed implementation plan, user request, or current working tree diff (`git diff` / `git diff main...HEAD`).

3. **Check Against Locked Baseline Decisions**
   Verify the proposal does not violate any locked decision:
   - **Architecture:** Pure native Android (Kotlin + Jetpack Compose) + €0 static Web Editor (zero backend).
   - **Navigation & Motor Planning:** Pinned Core + Horizontal Snap-Page fringe by default; vertical continuous scroll opt-in per folder only; hidden cells never shift coordinates.
   - **Data Format:** Native unpacked `.obf` with `ext_hermes_*` namespace for Greek extensions; `.obz` for import/export only.
   - **Sync & Persistence:** Client-side Google Identity Services (`drive.file` + Google Picker) to user's own Drive, IndexedDB autosave in Web Editor, local Wi-Fi Direct HTTP fallback from Android.
   - **Greek Morphology:** Compile-time offline SQLite lookup table from open datasets; invisible background agreement + opt-in long-press forms.
   - **Assets & Speech:** ARASAAC (CC BY-NC-SA), Mulberry (CC BY-SA), camera photos; offline Android TTS + optional local Piper Greek voice.
   - **Privacy & Zero-Backend:** No external analytics, telemetry, or third-party cloud storage servers; zero runtime network dependency on Android.

4. **Check Against Open Items**
   Confirm the proposal does **not** assume, hardcode, or implement any Open Item from `docs/SPEC.md`:
   - Starter Greek vocabularies (pending clinical review)
   - Final multi-set naming
   - Institutional endorsement requirements

5. **Check Architectural & Size Guardrails**
   - Confirm no non-UI business logic file is planned or pushed past 500 lines (target <400 lines) without proposing a modular split first.

6. **Report Findings**
   Output a concise compliance summary with four sections:
   - **Aligned:** Locked decisions satisfied by the plan/diff.
   - **Conflicts:** Any contradiction with Section 1 of `docs/SPEC.md`.
   - **Open-Item Violations:** Any assumption or work touching Section 2 of `docs/SPEC.md`.
   - **Verdict:** `PASS` (safe to proceed) or `BLOCKED` (list exact questions/changes needed before writing code).
