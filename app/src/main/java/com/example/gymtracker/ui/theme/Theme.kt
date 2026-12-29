package com.example.gymtracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/*
 * Farbschema. Material 3 verwendet für Karten, Textfelder usw. die „surfaceContainer*“-Farben:
 * Gefüllte Karten nehmen surfaceContainerHighest – das setzen wir auf Weiß (hell) bzw.
 * ein aufgehelltes Dunkelgrau, damit sich Karten klar vom Hintergrund abheben.
 */
private val LightColorScheme = lightColorScheme(
    primary = Indigo600,
    onPrimary = Color.White,
    primaryContainer = Indigo100,
    onPrimaryContainer = Indigo900,
    error = Color(0xFFB51E30),
    secondary = Teal500,
    onSecondary = Color.White,
    tertiary = Amber500,
    onTertiary = Color.White,
    tertiaryContainer = Amber100,
    onTertiaryContainer = Amber900,
    background = LightBackground,
    onBackground = LightText,
    surface = LightBackground,
    onSurface = LightText,
    onSurfaceVariant = LightTextMuted,
    surfaceContainerLowest = LightCard,
    surfaceContainerLow = LightCard,
    surfaceContainer = LightContainer,
    surfaceContainerHigh = LightContainerHigh,
    surfaceContainerHighest = LightCard,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

private val DarkColorScheme = darkColorScheme(
    primary = Indigo400,
    onPrimary = Indigo900,
    primaryContainer = Indigo800,
    onPrimaryContainer = Indigo100,
    error = Color(0xFFFFABB0),
    secondary = Teal300,
    onSecondary = Color.Black,
    tertiary = Amber400,
    onTertiary = Color.Black,
    tertiaryContainer = Amber900,
    onTertiaryContainer = Amber100,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkBackground,
    onSurface = DarkText,
    onSurfaceVariant = DarkTextMuted,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkContainer,
    surfaceContainer = DarkContainer,
    surfaceContainerHigh = DarkContainerHigh,
    surfaceContainerHighest = DarkCard,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

/** Stärker abgerundete Ecken als der Material-Standard. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun GymTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    accent: Accent = Accent.INDIGO,
    oled: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val tinted = if (dynamicColor) colorScheme else colorScheme.copy(
        primary = if (darkTheme) accent.dark else accent.light,
        inversePrimary = if (darkTheme) accent.light else accent.dark,
        inverseSurface = if (darkTheme) DarkText else LightText,
        inverseOnSurface = if (darkTheme) DarkBackground else LightCard,
        onPrimary = if (darkTheme) accent.ink else Color.White,
        primaryContainer = if (darkTheme) accent.deep else accent.pale,
        onPrimaryContainer = if (darkTheme) accent.pale else accent.ink,
        secondaryContainer = if (darkTheme) accent.deep else accent.pale,
        onSecondaryContainer = if (darkTheme) accent.pale else accent.ink,
        surfaceTint = if (darkTheme) accent.dark else accent.light
    )
    MaterialTheme(
        colorScheme = if (!oled) tinted else tinted.copy(
            background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF090909), surfaceContainer = Color(0xFF090909),
            surfaceContainerHigh = Color(0xFF202020), surfaceContainerHighest = Color(0xFF141414)
        ),
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
