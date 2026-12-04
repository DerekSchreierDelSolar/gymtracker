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
// Chip „↻ Wie eben / Wie letztes Mal“ über den Eingabefeldern (nur wenn die Felder leer sind) und ↻ je Satz in den
// früheren Tagen des Verlaufs. Übernehmen füllt nur die Felder – gespeichert wird wie immer mit ＋.
// Web: repeatCandidate / repeatChip in screens/exercise.js.

/** Übernahme aus dem Verlauf: Übung → Satz; `SetInput` liest den Eintrag, füllt die Felder und entfernt ihn wieder. */
object RepeatFill {
    val requests = mutableStateMapOf<String, GymSet>()
}

/**
 * Vorschlag für die Felder: (Satz, heute?) oder null.
 * Heute schon trainiert → letzter passender Satz von heute („Wie eben“); sonst vom letzten Trainingstag der beste
 * Arbeitssatz (höchstes Gewicht, dann mehr Wdh.; ohne Aufwärmen/Drop, falls möglich). Aufwärmen gewählt → letzter Aufwärmsatz.
 */
fun repeatCandidate(store: GymStore, exercise: String, warmup: Boolean): Pair<GymSet, Boolean>? {
    val sets = store.setsFor(exercise).filter { if (warmup) it.type == SetType.WARMUP else it.isWork } // neueste zuerst
    val today = dayKey(nowMs())
    sets.firstOrNull { dayKey(it.time) == today }?.let { return it to true }
    val last = sets.firstOrNull() ?: return null
    if (warmup) return last to false
    val day = sets.filter { dayKey(it.time) == dayKey(last.time) }
    val pool = day.filter { it.isTop }.ifEmpty { day }
    return pool.maxWith(compareBy<GymSet>({ it.weight }, { it.reps })) to false
}

/** Chip über den Eingabefeldern */
@Composable
fun RepeatChip(set: GymSet, today: Boolean, cardio: Boolean, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text((if (today) tr("↻ Wie eben: ", "↻ Same as before: ") else tr("↻ Wie letztes Mal: ", "↻ Like last time: ")) + fmtSet(set, cardio)) }
    )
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
