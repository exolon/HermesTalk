# HermesTalk Agent Instructions

These invariants apply to every contributor and AI agent operating anywhere in the HermesTalk repository.

## Project Invariants

1. **Spec First, Never Invent Open Items**
   - Always read `docs/SPEC.md` before planning, designing, or writing code.
   - Never invent, assume, or implement features or content listed under Open Items in `docs/SPEC.md`. If a task touches an open item, stop and ask for clarification.

2. **Branch Protection & Git Discipline**
   - Never commit or push directly to `main`.
   - Every task must run on a dedicated feature branch prefixed with `feat/`, `fix/`, `docs/`, or `chore/` (e.g., `feat/obf-parser`, `fix/grid-coordinates`, `docs/adr-sync`, `chore/bootstrap`).

3. **Modular Business Logic & File Size Guardrail**
   - Keep business logic modular and cleanly separated from UI components.
   - Target **< 400 lines** for non-UI logic files.
   - **Stop and propose a split** before pushing any non-UI logic file past **500 lines**.

4. **Synchronized Version & Changelog Bumps**
   - Whenever bumping a version, update **both** `docs/CHANGELOG.md` and the in-app changelog together, along with all platform version declarations.

5. **Offline-First & Zero-Backend Rule**
   - HermesTalk operates offline-first with zero custom backend infrastructure.
   - Never add external analytics, telemetry, crash-reporting trackers, or third-party cloud storage servers. Cloud sync is strictly client-side to the user's own Google Drive (`drive.file` + Google Picker), with local Wi-Fi Direct HTTP fallback from Android.
