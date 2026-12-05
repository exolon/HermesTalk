---
trigger: always_on
description: Enforces feature branches, small atomic commits, and running tests and linters before reporting work complete.
---

# Git Hygiene & Verification Rules

Follow these git and verification rules for every change in HermesTalk:

1. **Feature Branches Only**
   - Never commit or push directly to `main`.
   - Always work on a dedicated branch prefixed with `feat/`, `fix/`, `docs/`, or `chore/` (e.g., `feat/greek-morphology-lookup`, `fix/pinned-core-height`, `docs/adr-drive-sync`, `chore/gradle-upgrade`).
   - Before making commits, verify the active branch is not `main`.

2. **Small, Atomic Commits**
   - Keep each commit focused on a single logical change so it is easy to review, bisect, and revert.
   - Avoid mixing unrelated refactors, formatting sweeps, and feature changes in the same commit.
   - Never commit secrets, keystores (`*.jks`, `*.keystore`), `local.properties`, `.env` files, or build artifacts.

3. **Verify Before Reporting Done**
   - Run all relevant tests, static analysis, and linters for every touched workspace (`android/`, `web-editor/`, `lexicon-builder/`) before reporting a task complete.
   - If a test or lint suite does not yet exist for a scaffolded directory, explicitly state what checks were run and what remains unverified.
   - Do not bypass failing checks or suppress warnings without documented justification.
