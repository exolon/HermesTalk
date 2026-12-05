---
trigger: glob
globs: "android/**"
description: Guardrails for the native Kotlin and Jetpack Compose Android AAC communicator.
---

# Android Communicator Guardrails

All code under `android/` must adhere to these constraints:

1. **Pure Native Kotlin + Jetpack Compose Only**
   - Implement the Android communicator exclusively in **Kotlin** with **Jetpack Compose** UI.
   - Do not introduce cross-platform runtimes (Flutter, React Native, WebView shells) or legacy XML View layouts for new UI.

2. **Optimize for Budget Android Tablets**
   - Design for low-RAM, low-CPU budget Android tablets with reliable 60fps touch responsiveness.
   - Minimize recompositions, avoid heavy allocations on the UI thread, decode/cache symbol bitmaps efficiently, and keep cold start and tap-to-speech latency as low as possible.

3. **Protect Motor-Planning Coordinates**
   - Spatial consistency is critical for AAC motor planning: **never shift, reflow, or compact cells when buttons are hidden**.
   - Hidden buttons must keep their exact `(row, col)` grid slots (rendered as empty/inactive spaces) so neighboring symbols never change position.
   - Default navigation is **Pinned Core + Horizontal Snap-Page** fringe; vertical continuous scroll is strictly **opt-in per folder only**.

4. **Zero Network Requirement at Runtime**
   - Core communication, board loading (`.obf` with `ext_hermes_*`), symbol rendering (ARASAAC, Mulberry, local photos), Greek morphology SQLite lookup, and TTS (offline Android TTS + optional local Piper Greek voice) must work 100% offline.
   - Never block app startup or communication flows on network availability, and never add external analytics, telemetry, or HermesTalk-hosted backend dependencies.
   - Sync is strictly user-initiated / user-owned (Google Drive `drive.file` or local Wi-Fi Direct HTTP fallback).
