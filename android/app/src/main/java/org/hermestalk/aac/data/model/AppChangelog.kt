package org.hermestalk.aac.data.model

data class ChangelogEntry(
    val version: String,
    val buildNumber: Int,
    val date: String,
    val highlights: List<String>
)

object AppChangelog {
    val entries: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            version = "0.4.0",
            buildNumber = 6,
            date = "2026-12-09",
            highlights = listOf(
                "Added downloadable offline symbol libraries (ARASAAC Greek and Mulberry), offline Greek and English symbol search, a locked Caregiver Edit Mode to swap tile pictures on the tablet, and fixed Pocket TTS Greek downloads."
            )
        ),
        ChangelogEntry(
            version = "0.3.0",
            buildNumber = 5,
            date = "2026-12-08",
            highlights = listOf(
                "Added optional Pocket TTS Greek neural voice pack (7 voices including Athina & Kostas for 6 GB+ RAM tablets), clarified extra voice-pack download buttons, and unified neural utterance caching."
            )
        ),
        ChangelogEntry(
            version = "0.2.0",
            buildNumber = 4,
            date = "2026-12-08",
            highlights = listOf(
                "Offline neural Greek multi-voice TTS (sherpa-onnx 2.0 + Supertonic 3 INT8), plain per-file Wi-Fi pack downloader with OpenRAIL-M notice, local utterance cache + idle Home pre-warming, playback-time rate/pitch."
            )
        ),
        ChangelogEntry(
            version = "0.1.1",
            buildNumber = 3,
            date = "2026-12-08",
            highlights = listOf(
                "Portrait layout ergonomics: compact horizontal Pinned Core strip and aspect-capped fringe tiles.",
                "Larger auto-sizing 180° Flip Banner with automatic replay on flip, tap-to-replay, and explicit Close.",
                "Offline Greek TTS voice cleanup (excludes cloud/missing voices, deduplicates legacy aliases) + Speech Rate and Pitch sliders.",
                "Version stamp footer and in-app Changelog viewer."
            )
        ),
        ChangelogEntry(
            version = "0.1.0",
            buildNumber = 2,
            date = "2026-12-08",
            highlights = listOf(
                "Audio Focus transient gain pauses background media cleanly during speech.",
                "Continuous Vertical Scroll row-height fix matching Vertical Snap page heights.",
                "Installed Greek TTS voice persistence in UserProfile.",
                "Rotation-safe UI state and TTS lifecycle retention on Android 16+ large screens."
            )
        ),
        ChangelogEntry(
            version = "0.1.0",
            buildNumber = 1,
            date = "2026-12-07",
            highlights = listOf(
                "Initial Kotlin + Jetpack Compose AAC vertical slice.",
                "ADR-001 unpacked OBF boardset with fixed-slot progressive disclosure masking.",
                "Pinned Core + Vertical Snap-Paging fringe boards and offline Greek TTS."
            )
        )
    )
}
