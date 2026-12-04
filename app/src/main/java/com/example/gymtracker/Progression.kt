package com.example.gymtracker

import java.util.Calendar
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// ---------- Progressions-Vorschlag ----------

/** Vorschlag fürs nächste Training: `weight` kann übernommen werden (null = kein Gewicht). */
data class Suggestion(val title: String, val reason: String, val weight: Double?)

/** Mitternacht heute (Sätze von heute zählen nicht als „letztes Mal“). */
fun startOfToday(): Long = nowCal().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/**
 * „Doppelte Progression“: Erst die Wiederholungen steigern, dann das Gewicht.
 * Grundlage ist der letzte Trainingstag dieser Übung vor `before`.
 */
fun progressionSuggestion(
    store: GymStore, name: String, before: Long,
    scheme: RepScheme? = store.repSchemeOf(name),
    load: List<Int>? = store.loadOf(name)
): Suggestion? {
    if (store.groupOf(name).isCardio || store.groupOf(name).isStretch) return null
    val prev = store.setsFor(name).filter { it.time < before && it.isTop } // ohne Aufwärm-/Drop-Sätze
    val lastDay = prev.firstOrNull()?.let { dayKey(it.time) } ?: return null
    val last = prev.filter { dayKey(it.time) == lastDay }

    if (isTimed(name)) {
        val best = last.maxOf { it.reps }
        return Suggestion(
            tr("Ziel: ${fmtSeconds(best + 10)}", "Goal: ${fmtSeconds(best + 10)}"),
            tr("Letztes Mal max. ${fmtSeconds(best)} – 10 s länger versuchen", "Last time max ${fmtSeconds(best)} – try 10 s longer"),
            null
        )
    }
    val top = last.maxOf { it.weight }
    val atTop = last.filter { it.weight == top }
    val minReps = atTop.minOf { it.reps }
    val maxReps = atTop.maxOf { it.reps }

    if (top <= 0.0) { // Körpergewicht: Wiederholungen steigern
        return Suggestion(
            tr("Ziel: ${maxReps + 1} Wdh.", "Goal: ${maxReps + 1} reps"),
            tr("Letztes Mal max. $maxReps Wdh.", "Last time max $maxReps reps"),
            null
        )
    }
    val step = when {
        isLb -> plateStep // 5 lbs
        equipmentOf(name) == Equipment.KURZHANTEL || equipmentOf(name) == Equipment.KETTLEBELL -> 2.0
        else -> 2.5
    }
    // nächstes Gewicht; in lbs auf 5 lbs runden (alte kg-Einträge ergeben sonst krumme Werte wie 170,3)
    val next = if (isLb) roundPlate(top + step) else top + step
    // Deload-Woche (Cycle.kt): leichter statt schwerer
    if (isDeload(store)) return Suggestion(
        tr("Deload: ${fmtKg(deloadWeight(top))}", "Deload: ${fmtKg(deloadWeight(top))}"),
        tr("Leichte Woche – ca. 60 % von ${fmtKg(top)} und weniger Sätze, damit du dich erholst", "Light week – about 60 % of ${fmtKg(top)} and fewer sets so you recover"),
        deloadWeight(top)
    )
    // % vom 1RM (Roadmap 76): Gewicht aus dem 1RM statt Schritt für Schritt – steigt mit dem 1RM von selbst
    if (load != null) store.recentOneRm(name, before)?.let { orm ->
        val pct = load[0]; val kg = roundPlate(orm * pct / 100); val k = fmtKg(kg); val o = fmtKg(orm)
        return Suggestion(tr("Heute $k?", "Try $k today?"),
            tr("$pct % von deinem 1RM ≈ $o (beste Sätze der letzten 90 Tage)", "$pct % of your 1RM ≈ $o (best sets of the last 90 days)"), kg)
    }
    // Ziel erreicht → mehr Gewicht. Ohne Schema: 2 Sätze mit 8+ Wdh.; mit Schema (Roadmap 29): fest = alle Sätze mit der Zahl,
    // Bereich = alle mit der Obergrenze, Pyramide = jeder Satz (in Reihenfolge) mit seinem Ziel
    val chrono = last.sortedBy { it.time }
    val reached = when (scheme?.kind) {
        null -> atTop.size >= 2 && minReps >= 8
        RepKind.PYRAMID -> chrono.size >= scheme.values.size && scheme.values.indices.all { chrono[it].reps >= scheme.values[it] }
        else -> atTop.size >= 2 && minReps >= scheme.top
    }
    // Wdh. in Reserve (Effort.kt): noch ≥ 3 im Tank → gleich mehr Gewicht, auch ohne 8+ Wdh.
    val minRir = atTop.mapNotNull { it.rir }.minOrNull()
    if (minRir != null && minRir >= 3 && !reached) return Suggestion(
        tr("Heute ${fmtKg(next)}?", "Try ${fmtKg(next)} today?"),
        tr("Letztes Mal bei ${fmtKg(top)} noch ${if (minRir >= 4) "4+" else minRir} Wdh. in Reserve – das geht schwerer",
            "Last time at ${fmtKg(top)} you had ${if (minRir >= 4) "4+" else minRir} reps in reserve – go heavier"),
        next
    )
    if (scheme != null) {
        val short = scheme.short
        val lo = scheme.values[0]; val hi = scheme.top
        return if (reached) Suggestion(
            tr("Heute ${fmtKg(next)}?", "Try ${fmtKg(next)} today?"),
            when (scheme.kind) {
                RepKind.FIXED -> tr("Letztes Mal alle Sätze mit ${fmtKg(top)} und mind. $hi Wdh. – Zeit für mehr Gewicht",
                    "Last time all sets at ${fmtKg(top)} with at least $hi reps – time to go heavier")
                RepKind.RANGE -> tr("Letztes Mal ${atTop.size} Sätze mit ${fmtKg(top)} und mind. $hi Wdh. (Bereich $short) – mehr Gewicht, wieder ab $lo Wdh.",
                    "Last time ${atTop.size} sets at ${fmtKg(top)} with at least $hi reps (range $short) – go heavier, back to $lo reps")
                RepKind.PYRAMID -> tr("Letztes Mal alle Pyramiden-Sätze ($short) geschafft – Zeit für mehr Gewicht",
                    "Last time you completed every pyramid set ($short) – time to go heavier")
            },
            next
        ) else when (scheme.kind) {
            RepKind.FIXED -> Suggestion(
                tr("${fmtKg(top)}, Ziel: $hi Wdh.", "${fmtKg(top)}, goal: $hi reps"),
                tr("Erst wenn alle Sätze $hi Wdh. schaffen, lohnt sich mehr Gewicht", "Go heavier once all sets hit $hi reps"), top)
            RepKind.RANGE -> {
                val goal = (maxReps + 1).coerceIn(lo, hi)
                Suggestion(
                    tr("${fmtKg(top)}, Ziel: $goal+ Wdh.", "${fmtKg(top)}, goal: $goal+ reps"),
                    tr("Bei $hi Wdh. in allen Sätzen lohnt sich mehr Gewicht (Bereich $short)", "Go heavier once all sets hit $hi reps (range $short)"), top)
            }
            RepKind.PYRAMID -> Suggestion(
                tr("${fmtKg(top)}, Ziel: $short", "${fmtKg(top)}, goal: $short"),
                tr("Erst wenn jeder Satz sein Ziel schafft, lohnt sich mehr Gewicht", "Go heavier once every set hits its goal"), top)
        }
    }
    return if (reached) {
        Suggestion(
            tr("Heute ${fmtKg(next)}?", "Try ${fmtKg(next)} today?"),
            tr(
                "Letztes Mal ${atTop.size} Sätze mit ${fmtKg(top)} und mind. $minReps Wdh. – Zeit für mehr Gewicht",
                "Last time ${atTop.size} sets at ${fmtKg(top)} with at least $minReps reps – time to go heavier"
            ),
            next
        )
    } else {
        Suggestion(
            tr("${fmtKg(top)}, Ziel: ${maxReps + 1}+ Wdh.", "${fmtKg(top)}, goal: ${maxReps + 1}+ reps"),
            tr(
                "Erst bei 2 Sätzen mit 8+ Wdh. lohnt sich mehr Gewicht",
                "Go heavier once you hit 8+ reps on 2 sets"
            ),
            top
        )
    }
}

/** Karte mit dem Vorschlag und „Übernehmen“-Button (füllt das kg-Feld). */
@Composable
fun ProgressionHint(store: GymStore, name: String, before: Long = startOfToday(), onApply: (Double) -> Unit) {
    val s = progressionSuggestion(store, name, before) ?: return
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("💡", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(s.reason, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            if (s.weight != null) {
                TextButton(onClick = { onApply(s.weight) }) { Text(tr("Übernehmen", "Apply")) }
            }
        }
    }
}


