package com.example.gymtracker

import androidx.compose.material3.Button

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.ceil

// Automatisch zur nächsten Übung (Roadmap 33 + 78): nach einem Satz erscheint unten im Training eine Leiste
// „Weiter zu: …“ mit 3-s-Countdown und „Abbrechen“; danach blättert der Pager weiter.
// Auslöser: Supersatz (supersetNext, immer) oder Satzziel der Übung erreicht (Schalter store.autoNextOn).
// Abbruch: „Abbrechen“, selbst blättern/wischen (Index ändert sich) oder ins Eingabefeld tippen.

/** Dauer des Countdowns vor dem automatischen Wechsel */
const val AUTO_NEXT_MS = 3000

/** Anstehender Wechsel; `id` macht zwei gleiche Wechsel hintereinander unterscheidbar (Countdown startet neu). */
data class AutoNext(val target: String, val superset: Boolean, val id: Long = nowMs())

/**
 * Nächste offene Übung, wenn `name` mit diesem Satz genau ihr Satzziel erreicht hat (Extra-Sätze lösen nichts aus): die nächste in der Liste (ringsum),
 * die ein Ziel hat und es noch nicht erreicht. Ziel 0 (optional) löst nie aus und ist nie Ziel; sonst null.
 */
fun goalNext(store: GymStore, w: Workout, name: String, start: Long): String? {
    fun done(e: String) = store.setsBetween(e, start, Long.MAX_VALUE).count { it.isWork }
    val target = store.targetFor(w, name)
    if (target <= 0 || done(name) != target) return null // nur beim Erreichen, nicht bei Extra-Sätzen
    val i = w.exercises.indexOf(name)
    val n = w.exercises.size
    if (i < 0) return null
    return (1 until n).map { w.exercises[(i + it) % n] }.firstOrNull { e ->
        val g = store.targetFor(w, e)
        g > 0 && done(e) < g
    }
}

/**
 * Roadmap 80: hat `name` mit diesem Satz genau ihr Satzziel erreicht und sind damit alle Ziele des Workouts geschafft?
 * Nur der Übergang zählt (Extra-Sätze lösen nichts aus) → kein Merker nötig, der Dialog kommt pro Training einmal.
 * Ziel-Summe 0 und freies Training: nie.
 */
fun allGoalsJustDone(store: GymStore, w: Workout, name: String, start: Long): Boolean {
    if (w.id == FREE_WORKOUT_ID) return false
    fun done(e: String) = store.setsBetween(e, start, Long.MAX_VALUE).count { it.isWork }
    val target = store.targetFor(w, name)
    if (target <= 0 || done(name) != target) return false
    return w.exercises.all { e -> store.targetFor(w, e).let { it <= 0 || done(e) >= it } }
}

/** Dialog „Alle Ziele geschafft 🎉 – Training beenden?“ (Roadmap 80) */
@Composable
fun AllGoalsDialog(onFinish: () -> Unit, onDismiss: () -> Unit) {
    AppDialog(
        symbol = Ico.INFO, scrollMessage = true,
        onDismissRequest = onDismiss,
        title = { Text(tr("Alle Ziele geschafft 🎉", "All targets done 🎉")) },
        text = { Text(tr("Du hast alle Ziel-Sätze erledigt. Training jetzt beenden?", "You've completed all target sets. Finish the workout now?")) },
        confirmButton = { Button(onClick = onFinish) { Text(tr("Beenden", "Finish")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Weitermachen", "Keep going")) } }
    )
}

/** Leiste über „Vorherige / Nächste“: Kreis-Countdown, Ziel-Übung, „Abbrechen“. Nach Ablauf onDone(). */
@Composable
fun AutoNextBar(a: AutoNext, onDone: () -> Unit, onCancel: () -> Unit) {
    // Zeit über delay statt Animation: Compose-Animationen folgen der System-Einstellung „Animationen entfernen“
    // und wären dann sofort fertig → Wechsel ohne Countdown und ohne Chance auf „Abbrechen“.
    var left by remember(a) { mutableLongStateOf(AUTO_NEXT_MS.toLong()) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(a) {
        val end = nowMs() + AUTO_NEXT_MS
        while (true) {
            val l = end - nowMs()
            if (l <= 0) break
            left = l
            delay(minOf(l, 40L))
        }
        left = 0
        done()
    }
    val progress = 1f - left.toFloat() / AUTO_NEXT_MS
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { 1f - progress }, modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                Text(ceil(left / 1000.0).toInt().coerceAtLeast(1).toString(), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.width(12.dp))
            val name = exName(a.target)
            Text(
                if (a.superset) tr("Supersatz: weiter zu $name", "Superset: on to $name") else tr("Weiter zu: $name", "Next: $name"),
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onCancel) { Text(tr("Abbrechen", "Cancel")) }
        }
    }
}
