package app.tsundoku.book.reader.ui.theme

import androidx.compose.ui.graphics.Color

// A reading room, not a dashboard: paper-toned grounds, ink for text, and one
// cloth-binding oxblood reserved for actions and progress. The brass tone is
// used only for ratings, so stars never compete with the primary action.

// Accent - light
val Oxblood = Color(0xFF7B3B2F)
val OxbloodSoft = Color(0xFFF0E1DA)
val Brass = Color(0xFFB08A4E)

// Accent - dark
val OxbloodLight = Color(0xFFE3A795)
val OxbloodDeep = Color(0xFF4A2620)
val BrassLight = Color(0xFFD9B77E)

// Neutrals - light
val Ink = Color(0xFF26221E)
val InkMuted = Color(0xFF6B635A)
val InkSubtle = Color(0xFF9A9188)
val Paper = Color(0xFFF7F3EC)
val PaperRaised = Color(0xFFFFFDF9)
val Rule = Color(0xFFE4DDD2)

val PaperContainerLowest = Color(0xFFFFFFFF)
val PaperContainerLow = Color(0xFFF3EEE6)
val PaperContainer = Color(0xFFEDE7DD)
val PaperContainerHigh = Color(0xFFE7E0D5)
val PaperContainerHighest = Color(0xFFE0D8CC)

// Neutrals - dark
val Night = Color(0xFF171513)
val NightRaised = Color(0xFF201D1A)
val OnNight = Color(0xFFEFE9E1)
val OnNightMuted = Color(0xFFA8A097)
val RuleDark = Color(0xFF35302B)

val NightContainerLowest = Color(0xFF110F0E)
val NightContainerLow = Color(0xFF1C1917)
val NightContainer = Color(0xFF24211E)
val NightContainerHigh = Color(0xFF2D2925)
val NightContainerHighest = Color(0xFF36312C)

val ErrorRed = Color(0xFFB3261E)
val ErrorRedLight = Color(0xFFF2B8B5)

/** Muted spines for books with no cover, picked by title so a book keeps its colour. */
val SpinePalette = listOf(
    Color(0xFF5E6B5A),
    Color(0xFF7B3B2F),
    Color(0xFF3F4E63),
    Color(0xFF8A6A3F),
    Color(0xFF5B4A63),
    Color(0xFF4D6461)
)
