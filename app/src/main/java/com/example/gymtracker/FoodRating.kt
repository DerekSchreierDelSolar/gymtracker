package com.example.gymtracker

import androidx.compose.material3.Button

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// ---------- Sättigungs-/Eiweiß-Ampel (Roadmap 96) ----------
// Zwei Punkte je Lebensmittel bzw. Vorlage: links Sättigung (Kaloriendichte), rechts Eiweiß pro 100 kcal.
// Grün / Gelb / Grau – bewusst kein Rot (nichts ist „verboten“). Web: foodRating/ratingDots in nutrition.js.

enum class RatingLevel { GOOD, OK, LOW }

/** satiety = null: kein Sättigungspunkt (Getränke – wenig kcal, aber nicht sättigend) */
data class FoodRating(val satiety: RatingLevel?, val protein: RatingLevel)

/** Unter diesem Wert (kcal pro 100 g, z. B. Wasser, Gewürze) sagen die Punkte nichts → keine */
const val RATING_MIN_KCAL = 5.0

/**
 * Bewertung aus den Werten pro 100 g: Kaloriendichte = kcal pro Gramm (grün < 1,5, gelb < 4),
 * Eiweiß pro 100 kcal (grün ≥ 10 g, gelb ≥ 5 g). null = keine Punkte.
 */
fun foodRating(kcalPer100: Double, proteinPer100: Double, drink: Boolean): FoodRating? {
    if (kcalPer100 < RATING_MIN_KCAL) return null
    val density = kcalPer100 / 100.0
    val satiety = if (drink) null else when {
        density < 1.5 -> RatingLevel.GOOD
        density < 4.0 -> RatingLevel.OK
        else -> RatingLevel.LOW
    }
    val perKcal = proteinPer100 / kcalPer100 * 100.0
    val protein = when {
        perKcal >= 10.0 -> RatingLevel.GOOD
        perKcal >= 5.0 -> RatingLevel.OK
        else -> RatingLevel.LOW
    }
    return FoodRating(satiety, protein)
}

fun Food.rating(): FoodRating? = foodRating(kcal, protein, cat == FoodCategory.DRINKS)

/** Vorlage: Summe der (noch vorhandenen) Zutaten auf 100 g umgerechnet; Getränk nur, wenn alle Zutaten Getränke sind */
fun mealRating(store: GymStore, items: List<MealItem>): FoodRating? {
    val valid = items.mapNotNull { it -> store.food(it.food)?.let { f -> f to it.grams } }
    val grams = valid.sumOf { it.second }
    if (grams <= 0) return null
    val t = mealTotals(store, items)
    return foodRating(t.kcal / grams * 100.0, t.protein / grams * 100.0, valid.all { it.first.cat == FoodCategory.DRINKS })
}

fun ratingColor(level: RatingLevel?, neutral: Color): Color = when (level) {
    RatingLevel.GOOD -> Color(0xFF43A047)
    RatingLevel.OK -> Color(0xFFFFA000)
    else -> neutral
}

fun satietyText(level: RatingLevel): String = when (level) {
    RatingLevel.GOOD -> tr("sättigend", "filling")
    RatingLevel.OK -> tr("mittel sättigend", "moderately filling")
    RatingLevel.LOW -> tr("energiedicht", "energy-dense")
}

fun proteinText(level: RatingLevel): String = when (level) {
    RatingLevel.GOOD -> tr("eiweißreich", "high in protein")
    RatingLevel.OK -> tr("etwas Eiweiß", "some protein")
    RatingLevel.LOW -> tr("wenig Eiweiß", "low in protein")
}

/** Kurzbeschreibung für Screenreader und Text im Dialog, z. B. „sättigend · eiweißreich“ */
fun ratingText(r: FoodRating): String = listOfNotNull(r.satiety?.let { satietyText(it) }, proteinText(r.protein)).joinToString(" · ")

@Composable
private fun Dot(level: RatingLevel?) {
    Box(Modifier.size(9.dp).background(ratingColor(level, MaterialTheme.colorScheme.outlineVariant), CircleShape))
}

/** Zwei Punkte für Listen (links Sättigung, rechts Eiweiß); ohne Sättigungspunkt bleibt dessen Platz leer */
@Composable
fun RatingDots(r: FoodRating?, modifier: Modifier = Modifier) {
    if (r == null) return
    Row(modifier.semantics { contentDescription = ratingText(r) }, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (r.satiety != null) Dot(r.satiety) else Spacer(Modifier.width(9.dp))
        Dot(r.protein)
    }
}

/** Zeile im Lebensmittel-Dialog: Punkte + Text + ⓘ (Erklärung) */
@Composable
fun RatingLine(r: FoodRating?) {
    var info by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (r == null) Text(tr("Ampel: erscheint, sobald kcal und Eiweiß eingetragen sind", "Rating: appears once calories and protein are filled in"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        else Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            r.satiety?.let { Dot(it); Text(satietyText(it), style = MaterialTheme.typography.bodySmall) }
            Dot(r.protein); Text(proteinText(r.protein), style = MaterialTheme.typography.bodySmall)
        }
        IconAction(Ico.INFO, onClick = { info = true }, tint = MaterialTheme.colorScheme.primary)
    }
    if (info) RatingInfoDialog { info = false }
}

@Composable
fun RatingInfoDialog(onDismiss: () -> Unit) {
    AppDialog(
        symbol = Ico.INFO,
        onDismissRequest = onDismiss,
        title = { Text(tr("Was bedeuten die Punkte?", "What do the dots mean?")) },
        text = {
            Text(tr(
                "Linker Punkt = Sättigung (Kaloriendichte): grün unter 150 kcal pro 100 g – viel Menge für wenige kcal (Gemüse, Obst, Magerquark, Kartoffeln), gelb unter 400 kcal, grau = energiedicht (Nüsse, Öl, Süßes; nicht verboten, aber kleine Portionen sättigen weniger).\n\nRechter Punkt = Eiweiß pro 100 kcal: grün ab 10 g, gelb ab 5 g, sonst grau.\n\nGetränke bekommen keinen Sättigungspunkt (wenig kcal, aber sie machen nicht satt), unter 5 kcal pro 100 g gibt es keine Punkte. Bei Vorlagen zählt die Summe der Zutaten.",
                "Left dot = satiety (energy density): green below 150 kcal per 100 g – lots of food for few calories (vegetables, fruit, low-fat quark, potatoes), yellow below 400 kcal, grey = energy-dense (nuts, oil, sweets; not forbidden, but small portions fill you up less).\n\nRight dot = protein per 100 kcal: green from 10 g, yellow from 5 g, otherwise grey.\n\nDrinks get no satiety dot (few calories, but they don't fill you up); below 5 kcal per 100 g there are no dots. For templates the sum of the ingredients counts."
            ))
        },
        confirmButton = { Button(onClick = onDismiss) { Text(tr("OK", "OK")) } }
    )
}
