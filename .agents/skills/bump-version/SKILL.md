---
name: bump-version
description: >-
  Bumps semantic version strings consistently across the Android app, Web Editor,
  docs/CHANGELOG.md, and the in-app changelog. Use whenever preparing a release
  or incrementing the HermesTalk version number.
---

# Bump Version

Use this procedure whenever incrementing HermesTalk's version so that every platform package and both changelogs remain strictly synchronized.

## Steps

1. **Confirm Branch & Target Version**
   - Confirm the active git branch is **not** `main` (use e.g. `chore/bump-vX.Y.Z`).
   - Confirm the target Semantic Version (`MAJOR.MINOR.PATCH`, e.g., `0.2.0`) and release date (`YYYY-MM-DD`).

2. **Locate All Version Declarations**
   Inspect the repository for existing version definitions (skip any component whose scaffold does not exist yet and note it in the final summary):
   - **Android (`android/`):** Gradle build file (`versionName` and integer `versionCode` in `build.gradle.kts` / `libs.versions.toml`). Increment `versionCode` monotonically by `+1` and set `versionName` to `X.Y.Z`.
   - **Web Editor (`web-editor/`):** `package.json` (and lockfile metadata if applicable) `"version": "X.Y.Z"`.
   - **Docs Changelog:** `docs/CHANGELOG.md`.
   - **In-App Changelog:** Locate the in-app changelog file(s) in `android/` and/or `web-editor/` (e.g., bundled markdown/JSON/strings resource displayed in the About / What's New screen).

3. **Update Version Strings**
   - Update Android `versionName` and increment `versionCode`.
   - Update Web Editor `package.json` `"version"`.

4. **Synchronize Both Changelogs Together**
   - In `docs/CHANGELOG.md`:
     - Move all entries under `## [Unreleased]` into a new `## [X.Y.Z] - YYYY-MM-DD` section following [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) categories (`Added`, `Changed`, `Deprecated`, `Removed`, `Fixed`, `Security`).
     - Keep an empty `## [Unreleased]` section at the top.
   - In the **in-app changelog**:
     - Add the matching user-facing release entry for `X.Y.Z` (and date) so it stays strictly in sync with `docs/CHANGELOG.md`.
     - If the in-app changelog does not yet exist in the current milestone, explicitly flag this gap before finishing.

5. **Verify Consistency**
   - Search across the repository for the previous version string to ensure no stale version references remain.
   - Confirm Android `versionName`, Web Editor `package.json`, `docs/CHANGELOG.md`, and the in-app changelog all match `X.Y.Z`.
   - Run relevant build/test/lint checks for any modified project (`android/`, `web-editor/`).
   - Present the diff summary for review; do not commit, tag, or push unless explicitly requested by the user.
