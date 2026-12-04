package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// ---------- Grund- vs. Isolationsübung (Roadmap 95) ----------
// Feld "compound": true | false | null je Grundübung in assets/wiki/*.json (null = kein Etikett: Cardio, Halte-,
// Sprung-/Ausdauerübungen). Gilt für alle Varianten. Eigene Übungen haben kein Etikett. Web: compound.js.

/** true = Grundübung, false = Isolationsübung, null = kein Etikett */
fun isCompound(name: String): Boolean? = wikiFor(name)?.compound

/** Anteil im Workout: Grund-/Isolationsübungen und ob eine Isolationsübung vor einer Grundübung steht */
data class CompoundMix(val compound: Int, val isolation: Int, val isolationFirst: Boolean)

fun compoundMix(exercises: List<String>): CompoundMix {
    val labels = exercises.mapNotNull { isCompound(it) }
    val firstIso = labels.indexOf(false)
    return CompoundMix(labels.count { it }, labels.count { !it }, firstIso >= 0 && labels.drop(firstIso).any { it })
}

/** Etikett „🏗 Grundübung“ / „🎯 Isolationsübung“; antippen = Erklärung */
@Composable
fun CompoundLabel(compound: Boolean, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    if (open) ExplainDialog(Explain.compound(compound)) { open = false }
    AssistChip(
        onClick = { open = true }, modifier = modifier,
        label = { Text(if (compound) tr("🏗 Grundübung", "🏗 Compound exercise") else tr("🎯 Isolationsübung", "🎯 Isolation exercise")) }
    )
}

/** Zeile im Workout-Überblick: „4 Grundübungen · 3 Isolationsübungen“ + Tipp, wenn eine Isolationsübung vorn steht */
@Composable
fun CompoundMixCard(workout: Workout) {
    val mix = compoundMix(workout.exercises)
    if (mix.compound + mix.isolation == 0) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val c = plural(mix.compound, tr("Grundübung", "compound exercise"), tr("Grundübungen", "compound exercises"))
            val i = plural(mix.isolation, tr("Isolationsübung", "isolation exercise"), tr("Isolationsübungen", "isolation exercises"))
            Text(tr("Übungsarten", "Exercise types"), style = MaterialTheme.typography.titleMedium)
            Text("🏗 $c · 🎯 $i", style = MaterialTheme.typography.bodyLarge)
            if (mix.isolationFirst) Text(
                tr("💡 Tipp: Grundübungen zuerst – dann hast du dafür die meiste Kraft.",
                    "💡 Tip: compound exercises first – that's when you have the most strength for them."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
