package com.example.gymtracker

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// ---------- Früheren Satz übernehmen (Roadmap 30) ----------
// Chip „↻ Wie letztes Mal (Satz n)“ über den Eingabefeldern (nur wenn die Felder leer sind) und ↻ je Satz in den
// früheren Tagen des Verlaufs. Übernehmen füllt nur die Felder – gespeichert wird wie immer mit ＋.
// Web: repeatCandidate / repeatSlot in screens/exercise.js.

/** Übernahme aus dem Verlauf: Übung → Satz; `SetInput` liest den Eintrag, füllt die Felder und entfernt ihn wieder. */
object RepeatFill {
    val requests = mutableStateMapOf<String, GymSet>()
}

/** Vorschlag: [number] = Nummer des Arbeitssatzes vom letzten Mal (Aufwärmen: null), [now] = Satz von eben (noch kein „letztes Mal“) */
data class RepeatSuggestion(val set: GymSet, val number: Int?, val now: Boolean)

/**
 * Vorschlag für die Felder oder null. Immer der gleiche Satz wie am letzten Trainingstag vor [since] (Trainingsstart bzw.
 * heute 0 Uhr): 2. Arbeitssatz heute → 2. Arbeitssatz vom letzten Mal; damals weniger Sätze → der letzte.
 * Aufwärmsätze werden getrennt gezählt. Noch nie vorher trainiert → letzter Satz von eben.
 */
fun repeatCandidate(store: GymStore, exercise: String, warmup: Boolean, since: Long): RepeatSuggestion? {
    val sets = store.setsFor(exercise).filter { if (warmup) it.type == SetType.WARMUP else it.isWork } // neueste zuerst
    val (current, before) = sets.partition { it.time >= since }
    val last = before.firstOrNull() ?: return current.firstOrNull()?.let { RepeatSuggestion(it, null, true) }
    val day = before.filter { dayKey(it.time) == dayKey(last.time) }.reversed() // in Trainings-Reihenfolge
    val i = current.size.coerceAtMost(day.size - 1)
    return RepeatSuggestion(day[i], if (warmup) null else i + 1, false)
}

/** Chip über den Eingabefeldern */
@Composable
fun RepeatChip(s: RepeatSuggestion, cardio: Boolean, onClick: () -> Unit) {
    val n = s.number
    val label = when {
        s.now -> tr("↻ Wie eben: ", "↻ Same as before: ")
        n != null -> tr("↻ Wie letztes Mal (Satz $n): ", "↻ Like last time (set $n): ")
        else -> tr("↻ Wie letztes Mal: ", "↻ Like last time: ")
    }
    AssistChip(onClick = onClick, label = { Text(label + fmtSet(s.set, cardio)) })
}

/** Fester Platz für Chip bzw. Hinweis über den Feldern (gleich hoch, damit nichts springt) */
@Composable
fun RepeatSlot(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { content() }
}

@Composable
fun RepeatFilledLine() {
    Text("✓ " + repeatFilledText(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
}

/** Hinweis nach dem Übernehmen, damit niemand denkt, der Satz sei schon gespeichert */
fun repeatFilledText() = tr("Übernommen – mit ＋ speichern", "Filled in – tap ＋ to save")

/** ↻ in einer Satzzeile des Verlaufs: Satz in die Felder holen */
@Composable
fun rememberRepeatAction(set: GymSet): () -> Unit {
    val context = LocalContext.current
    return {
        RepeatFill.requests[set.exercise] = set
        Toast.makeText(context, repeatFilledText(), Toast.LENGTH_SHORT).show()
    }
}
