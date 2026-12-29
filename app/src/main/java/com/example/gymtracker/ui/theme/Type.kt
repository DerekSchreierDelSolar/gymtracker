package com.example.gymtracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp

// Ausgangspunkt sind die Material-Standardgrößen; Überschriften werden kräftiger,
// das wirkt moderner als die eher dünnen Standardgewichte.
private val Base = Typography()

/**
 * Ausgeglichener Zeilenumbruch: mehrzeilige Texte bekommen etwa gleich lange Zeilen, statt die erste Zeile
 * vollzumachen und ein einzelnes Wort („hast.“) allein in die nächste zu schieben (wie CSS `text-wrap: balance`).
 */
private val Balanced = LineBreak(LineBreak.Strategy.Balanced, LineBreak.Strictness.Normal, LineBreak.WordBreak.Default)
private fun TextStyle.balanced() = copy(lineBreak = Balanced, fontFeatureSettings = "tnum")

val Typography = Typography(
    displayLarge = Base.displayLarge.balanced(),
    displayMedium = Base.displayMedium.balanced(),
    displaySmall = Base.displaySmall.balanced(),
    headlineLarge = Base.headlineLarge.balanced(),
    headlineMedium = Base.headlineMedium.copy(fontWeight = FontWeight.Bold).balanced(),
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.Bold).balanced(),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp).balanced(),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold).balanced(),
    titleSmall = Base.titleSmall.copy(fontWeight = FontWeight.SemiBold).balanced(),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.2.sp
    ).balanced(),
    bodyMedium = Base.bodyMedium.balanced(),
    bodySmall = Base.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp).balanced(),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.SemiBold).balanced(),
    labelMedium = Base.labelMedium.copy(letterSpacing = 0.15.sp).balanced(),
    labelSmall = Base.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.1.sp).balanced(),
)
