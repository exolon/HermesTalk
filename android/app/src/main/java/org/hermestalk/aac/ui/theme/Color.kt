package org.hermestalk.aac.ui.theme

import androidx.compose.ui.graphics.Color

// Light Theme — clean neutral canvas with high figure-ground symbol contrast
val LightCanvasBackground = Color(0xFFF4F6F8)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE9EEF2)
val LightOnSurface = Color(0xFF15202B)
val LightOnSurfaceMuted = Color(0xFF526273)
val LightPrimary = Color(0xFF1B6B6D)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFD6F0F0)
val LightOnPrimaryContainer = Color(0xFF0A383A)
val LightError = Color(0xFFC23B3B)
val LightOutline = Color(0xFFD0D9E2)

// Soft Off-White / Warm Cream Light Theme (D09 prep) — calm low-glare surface with dark charcoal high contrast
val SoftLightCanvasBackground = Color(0xFFF7F4EC)
val SoftLightSurface = Color(0xFFEFECE3)
val SoftLightSurfaceVariant = Color(0xFFE5E1D5)
val SoftLightOnSurface = Color(0xFF1E1D1A)
val SoftLightOnSurfaceMuted = Color(0xFF545149)
val SoftLightPrimary = Color(0xFF196466)
val SoftLightPrimaryContainer = Color(0xFFD3EAEA)
val SoftLightOnPrimaryContainer = Color(0xFF093335)
val SoftLightOutline = Color(0xFFCCC6B8)

// Dark Theme — calm low-glare slate with crisp legibility
val DarkCanvasBackground = Color(0xFF10161C)
val DarkSurface = Color(0xFF1A232C)
val DarkSurfaceVariant = Color(0xFF23303C)
val DarkOnSurface = Color(0xFFF1F5F9)
val DarkOnSurfaceMuted = Color(0xFF9FB0C2)
val DarkPrimary = Color(0xFF5CC4C7)
val DarkOnPrimary = Color(0xFF072B2C)
val DarkPrimaryContainer = Color(0xFF14484A)
val DarkOnPrimaryContainer = Color(0xFFD0F4F5)
val DarkError = Color(0xFFF07B7B)
val DarkOutline = Color(0xFF334353)

// True Black (OLED) Dark Theme — pure #000000 canvas/surfaces with crisp borders & high-contrast text
val TrueBlackBackground = Color(0xFF000000)
val TrueBlackSurface = Color(0xFF000000)
val TrueBlackSurfaceVariant = Color(0xFF12171E)
val TrueBlackOutline = Color(0xFF3F5164)

// Warm amber/orange accents for Google Drive update indicators (distinct from primary teal & error red)
val DriveUpdateAccentLight = Color(0xFFD97706)
val DriveUpdateAccentDark = Color(0xFFF59E0B)
val DriveUpdatePillBgLight = Color(0xFFFEF3C7)
val DriveUpdatePillFgLight = Color(0xFF92400E)
val DriveUpdatePillBgDark = Color(0xFF3E2A06)
val DriveUpdatePillFgDark = Color(0xFFFDE68A)

data class FitzgeraldAccent(
    val border: Color,
    val accent: Color
)

data class FitzgeraldPalette(
    val neutral: FitzgeraldAccent,
    val pronoun: FitzgeraldAccent,
    val verb: FitzgeraldAccent,
    val noun: FitzgeraldAccent,
    val descriptor: FitzgeraldAccent,
    val social: FitzgeraldAccent,
    val question: FitzgeraldAccent,
    val folder: FitzgeraldAccent
)

// Calm muted Fitzgerald Key border & top-accent tokens (F18) — no full colored fills on small grids
val LightFitzgeraldPalette = FitzgeraldPalette(
    neutral = FitzgeraldAccent(border = Color(0xFFCBD5E1), accent = Color(0xFF94A3B8)),
    pronoun = FitzgeraldAccent(border = Color(0xFFE2C87A), accent = Color(0xFFD4A72C)),
    verb = FitzgeraldAccent(border = Color(0xFF95C8A3), accent = Color(0xFF3B945E)),
    noun = FitzgeraldAccent(border = Color(0xFFE4AF8A), accent = Color(0xFFD97736)),
    descriptor = FitzgeraldAccent(border = Color(0xFF96BCE0), accent = Color(0xFF3B82C4)),
    social = FitzgeraldAccent(border = Color(0xFFDDA2B8), accent = Color(0xFFC45B84)),
    question = FitzgeraldAccent(border = Color(0xFFC4A7E7), accent = Color(0xFF7C4DFF)),
    folder = FitzgeraldAccent(border = Color(0xFF7EC5C7), accent = Color(0xFF0F8B8D))
)

val DarkFitzgeraldPalette = FitzgeraldPalette(
    neutral = FitzgeraldAccent(border = Color(0xFF425263), accent = Color(0xFF7B8FA3)),
    pronoun = FitzgeraldAccent(border = Color(0xFF8C7330), accent = Color(0xFFE2BD54)),
    verb = FitzgeraldAccent(border = Color(0xFF3A6E4D), accent = Color(0xFF66BA86)),
    noun = FitzgeraldAccent(border = Color(0xFF8A5432), accent = Color(0xFFE6965E)),
    descriptor = FitzgeraldAccent(border = Color(0xFF3A648C), accent = Color(0xFF6AAAE6)),
    social = FitzgeraldAccent(border = Color(0xFF82455E), accent = Color(0xFFDE80A5)),
    question = FitzgeraldAccent(border = Color(0xFF63489A), accent = Color(0xFFB394F7)),
    folder = FitzgeraldAccent(border = Color(0xFF286B6D), accent = Color(0xFF52C7C9))
)

// High-contrast Fitzgerald Key tokens tuned specifically for pure #000000 True Black (OLED) surfaces (F07)
val TrueBlackFitzgeraldPalette = FitzgeraldPalette(
    neutral = FitzgeraldAccent(border = Color(0xFF5A6E82), accent = Color(0xFF9CB0C4)),
    pronoun = FitzgeraldAccent(border = Color(0xFFD4AC3B), accent = Color(0xFFF5D56A)),
    verb = FitzgeraldAccent(border = Color(0xFF4EA86F), accent = Color(0xFF7AD69D)),
    noun = FitzgeraldAccent(border = Color(0xFFD98043), accent = Color(0xFFF7AE78)),
    descriptor = FitzgeraldAccent(border = Color(0xFF4E92D4), accent = Color(0xFF82BFF7)),
    social = FitzgeraldAccent(border = Color(0xFFC9678E), accent = Color(0xFFF299BD)),
    question = FitzgeraldAccent(border = Color(0xFF8D6CE0), accent = Color(0xFFCBB2FF)),
    folder = FitzgeraldAccent(border = Color(0xFF36A3A6), accent = Color(0xFF6BE0E3))
)
