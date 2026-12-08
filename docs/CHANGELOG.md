# Changelog

All notable changes to HermesTalk will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.1.1] - 2026-12-08 (Build 3)

### Added
- Portrait layout ergonomics: compact horizontal Pinned Core strip above a full-width fringe grid with aspect-capped tile heights (`<= 1.15x` tile width).
- Speech Rate (`0.6x`–`1.4x`) and Pitch (`0.75x`–`1.25x`) sliders with quick Reset in Caregiver Quick Sheet, persisted in `UserProfile`.
- `BuildConfig.GIT_SHA` version stamp footer in Caregiver Quick Sheet and in-app Changelog dialog (`AppChangelog`).

### Changed
- Upgraded 180° Flip Banner with larger auto-sizing partner-facing typography, automatic phrase replay on flip, tap-to-replay surface, and explicit Close/Unflip button.
- Cleaned up Greek TTS voice catalog to include only installed offline Greek voices, deduplicate legacy `*-language` aliases when concrete `*-local` voices exist, format human-readable labels, and collapse to a single status row when only one offline voice is installed.

## [0.1.0] - 2026-12-07 (Builds 1–2)

### Added
- Initial Kotlin + Jetpack Compose Android AAC vertical slice (`org.hermestalk.aac`), ADR-001 unpacked `.obf` dev boardset, Pinned Core + Vertical Snap-Paging / Continuous Vertical Scroll, and offline Greek TTS.

### Fixed
- Requested `AUDIOFOCUS_GAIN_TRANSIENT` so background media pauses cleanly during speech and releases reliably across utterance callbacks and `stop()`/`shutdown()`.
- Fixed Continuous Vertical Scroll row height calculation to match Vertical Snap page heights.
- Persisted Greek TTS voice selection in `UserProfile` and hardened rotation state retention across Android 16+ large screens.
