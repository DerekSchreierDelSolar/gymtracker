package com.example.gymtracker.ui.theme

import androidx.compose.ui.graphics.Color

// Akzentfarbe: Indigo
val Indigo600 = Color(0xFF493DCF)
val Indigo400 = Color(0xFFA3ADFF)
val Indigo100 = Color(0xFFE0E7FF)
val Indigo900 = Color(0xFF1E1B4B)
val Indigo800 = Color(0xFF312E81)

// Erfolgsfarbe für Fortschritt und positive Werte
val Teal500 = Color(0xFF126343)
val Teal300 = Color(0xFF70E5B0)

// Bernstein für Hinweise und Zwischenstände
val Amber500 = Color(0xFF8D4900)
val Amber100 = Color(0xFFFEF3C7)
val Amber400 = Color(0xFFFBBF24)
val Amber900 = Color(0xFF78350F)

// Hell: hellgrauer Hintergrund, weiße Karten
val LightBackground = Color(0xFFF3F5FB)
val LightCard = Color(0xFFFFFFFF)
val LightContainer = Color(0xFFECEEF4)
val LightContainerHigh = Color(0xFFE4E7EF)
val LightText = Color(0xFF111827)
val LightTextMuted = Color(0xFF4C5970)
val LightOutline = Color(0xFF798399)
// Etwas dunkler als der Dialog-Hintergrund, damit Chip-Ränder überall sichtbar sind
val LightOutlineVariant = Color(0xFFC9CDD6)

// Dunkel: fast schwarzer Hintergrund, leicht aufgehellte Karten
val DarkBackground = Color(0xFF0C101C)
val DarkCard = Color(0xFF191F30)
val DarkContainer = Color(0xFF121828)
val DarkContainerHigh = Color(0xFF232B40)
val DarkText = Color(0xFFF3F4F6)
val DarkTextMuted = Color(0xFFB0BCD2)
val DarkOutline = Color(0xFF75839E)
val DarkOutlineVariant = Color(0xFF414C65)

// Stabile IDs für settings.accent. Dieselben Paletten in web/js/theme.js.
enum class Accent(
    val id: String, val label: String,
    val light: Color, val dark: Color, val pale: Color, val deep: Color, val ink: Color
) {
    INDIGO("indigo", "Indigo", Indigo600, Indigo400, Indigo100, Indigo800, Indigo900),
    EMERALD("emerald", "Emerald", Color(0xFF006550), Color(0xFF5CE4B6), Color(0xFFC9F7E5), Color(0xFF084D40), Color(0xFF032F27)),
    OCEAN("ocean", "Ocean", Color(0xFF005E99), Color(0xFF78CEFF), Color(0xFFD9EFFF), Color(0xFF074567), Color(0xFF002F4B)),
    ENERGY("energy", "Energy", Color(0xFFA33800), Color(0xFFFFAC79), Color(0xFFFFE6D5), Color(0xFF712C08), Color(0xFF431A03)),
    POWER("power", "Power", Color(0xFFB01830), Color(0xFFFF9CA5), Color(0xFFFFE2E5), Color(0xFF74152A), Color(0xFF490B17)),
    BERRY("berry", "Berry", Color(0xFF9E165F), Color(0xFFFF9FD1), Color(0xFFFFE1F1), Color(0xFF6B1745), Color(0xFF44072B)),
    GRAPHITE("graphite", "Graphite", Color(0xFF394960), Color(0xFFC1CEE1), Color(0xFFE1E8F2), Color(0xFF354259), Color(0xFF142237)),
    CARBON("carbon", "Carbon", Color(0xFF545F00), Color(0xFFE3FA42), Color(0xFFF0F7BD), Color(0xFF414B0B), Color(0xFF1F2500));

    companion object {
        fun from(id: String?) = entries.firstOrNull { it.id == id } ?: INDIGO
    }
}
