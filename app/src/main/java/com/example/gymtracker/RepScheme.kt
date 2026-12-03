package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// ---------- Satzschema / Wdh.-Ziel pro Übung (Roadmap 29) ----------
// Je Übung im Workout optional: fest („5“ → 3 × 5), Bereich („8-12“) oder Pyramide („12,10,8“, Wdh. je Satz).
// Gespeichert als Text in Workout.reps (JSON "reps" nur wenn nicht leer). Pyramide legt die Zahl der Ziel-Sätze fest.
// Nutzen: Wdh.-Ziel im Training (repsGoal) und doppelte Progression (progressionSuggestion). Nicht für Cardio/Zeitübungen.
// Web: repscheme.js (gleich).

enum class RepKind { FIXED, RANGE, PYRAMID }

const val MIN_SCHEME_REPS = 1
const val MAX_SCHEME_REPS = 50
const val MAX_PYRAMID_SETS = 10

data class RepScheme(val kind: RepKind, val values: List<Int>) {
    /** Text fürs JSON: „5“, „8-12“, „12,10,8“ */
    fun encode(): String = when (kind) {
        RepKind.FIXED -> "${values[0]}"
        RepKind.RANGE -> "${values[0]}-${values[1]}"
        RepKind.PYRAMID -> values.joinToString(",")
    }

    /** Anzeige: „5“, „8–12“, „12/10/8“ */
    val short: String get() = when (kind) {
        RepKind.FIXED -> "${values[0]}"
        RepKind.RANGE -> "${values[0]}–${values[1]}"
        RepKind.PYRAMID -> values.joinToString("/")
    }

    /** Wdh.-Ziel des Satzes `index` (0 = erster Arbeitssatz); beim Bereich die Untergrenze */
    fun repsFor(index: Int): Int = when (kind) {
        RepKind.FIXED, RepKind.RANGE -> values[0]
        RepKind.PYRAMID -> values[index.coerceIn(0, values.size - 1)]
    }

    /** Ab hier gibt es mehr Gewicht: fest = die Zahl, Bereich = Obergrenze */
    val top: Int get() = if (kind == RepKind.RANGE) values[1] else values[0]
}

/** Liest „5“ / „8-12“ / „12,10,8“; Ungültiges = null (wird beim Laden übersprungen) */
fun parseRepScheme(s: String?): RepScheme? {
    val t = s?.trim().orEmpty()
    if (t.isEmpty()) return null
    val ok = { n: Int? -> n != null && n in MIN_SCHEME_REPS..MAX_SCHEME_REPS }
    return when {
        "," in t -> t.split(",").map { it.trim().toIntOrNull() }
            .takeIf { l -> l.size in 2..MAX_PYRAMID_SETS && l.all(ok) }?.let { l -> RepScheme(RepKind.PYRAMID, l.map { it!! }) }
        "-" in t -> t.split("-").map { it.trim().toIntOrNull() }
            .takeIf { l -> l.size == 2 && l.all(ok) && l[0]!! < l[1]!! }?.let { l -> RepScheme(RepKind.RANGE, l.map { it!! }) }
        else -> t.toIntOrNull()?.takeIf { ok(it) }?.let { RepScheme(RepKind.FIXED, listOf(it)) }
    }
}

/** Schema einer Übung im Workout (null = keins bzw. Cardio/Zeitübung) */
fun GymStore.repSchemeFor(w: Workout, exercise: String): RepScheme? =
    if (groupOf(exercise).isCardio || isTimed(exercise)) null else parseRepScheme(w.reps[exercise])

/** Schema einer Übung ohne bekanntes Workout (Übungsdetails): aus dem zuletzt trainierten Workout, das eins hat */
fun GymStore.repSchemeOf(exercise: String): RepScheme? {
    val withScheme = workouts.filter { exercise in it.exercises && it.reps[exercise] != null }
    if (withScheme.isEmpty()) return null
    val lastStart = allSessions(this).groupBy { it.workoutId }.mapValues { e -> e.value.maxOf { it.start } }
    return repSchemeFor(withScheme.maxByOrNull { lastStart[it.id] ?: 0L }!!, exercise)
}

/**
 * Geschätztes Wdh.-Ziel ohne Schema (wie der Kreis im Training): letzter Trainingstag vor `before`, am Top-Gewicht
 * mind. 2 Sätze mit 8+ Wdh. → 8 (nächstes Mal schwerer), sonst beste Wdh. + 1. Null ohne Verlauf bzw. bei Cardio/Zeitübung.
 */
fun estimatedRepGoal(store: GymStore, name: String, before: Long): Int? {
    if (store.groupOf(name).isCardio || isTimed(name)) return null
    val prev = store.setsFor(name).filter { it.time < before && it.isTop }
    val lastDay = prev.firstOrNull()?.let { dayKey(it.time) } ?: return null
    val last = prev.filter { dayKey(it.time) == lastDay }
    val top = last.maxOf { it.weight }
    val atTop = last.filter { it.weight == top }
    val heavier = top > 0 && atTop.size >= 2 && atTop.minOf { it.reps } >= 8
    return if (heavier) 8 else atTop.maxOf { it.reps } + 1
}

/** Pyramide auf `n` Sätze bringen: kürzen bzw. mit 2 Wdh. weniger je Satz verlängern (mind. 1) */
fun pyramidOf(values: List<Int>, n: Int): List<Int> =
    if (n <= values.size) values.take(n)
    else values + (values.size until n).map { i -> (values.last() - 2 * (i - values.size + 1)).coerceAtLeast(MIN_SCHEME_REPS) }

/** Vorgabe beim Umschalten der Art */
fun defaultScheme(kind: RepKind, sets: Int): RepScheme = when (kind) {
    RepKind.FIXED -> RepScheme(kind, listOf(10))
    RepKind.RANGE -> RepScheme(kind, listOf(8, 12))
    RepKind.PYRAMID -> RepScheme(kind, pyramidOf(listOf(12), sets.coerceIn(2, MAX_PYRAMID_SETS)))
}

/** Kurztext für die Ziel-Pille: „3 × 8–12“, „12/10/8“ */
fun schemeLabel(scheme: RepScheme, target: Int): String = when {
    scheme.kind == RepKind.PYRAMID -> scheme.short
    target > 0 -> "$target × ${scheme.short}"
    else -> scheme.short + " " + tr("Wdh.", "reps")
}

/** Kleines −/+ mit Zahl in der Mitte */
@Composable
private fun MiniStepper(value: Int, onChange: (Int) -> Unit, min: Int = MIN_SCHEME_REPS, max: Int = MAX_SCHEME_REPS) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(onClick = { onChange(value - 1) }, enabled = value > min, contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(40.dp)) { Text("−", style = MaterialTheme.typography.titleMedium) }
        Text("$value", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.width(44.dp))
        FilledTonalButton(onClick = { onChange(value + 1) }, enabled = value < max, contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(40.dp)) { Text("+", style = MaterialTheme.typography.titleMedium) }
    }
}

/**
 * „Wdh.-Schema“ im Ziel-Dialog der Workout-Liste und in WorkoutExercisePage: Chips Keins / Fest / Bereich / Pyramide,
 * darunter die Zahlen. Nichts bei Cardio/Zeitübungen.
 */
@Composable
fun RepSchemeEditor(store: GymStore, workout: Workout, name: String) {
    if (store.groupOf(name).isCardio || isTimed(name)) return
    val scheme = store.repSchemeFor(workout, name)
    val target = store.targetFor(workout, name)
    fun set(s: RepScheme?) = store.setRepScheme(workout.id, name, s)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Wdh.-Schema", "Rep scheme"), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SegmentChip(tr("Keins", "None"), scheme == null, { set(null) }, Modifier.weight(1f))
            SegmentChip(tr("Fest", "Fixed"), scheme?.kind == RepKind.FIXED,
                { if (scheme?.kind != RepKind.FIXED) set(defaultScheme(RepKind.FIXED, target)) }, Modifier.weight(1f))
            SegmentChip(tr("Bereich", "Range"), scheme?.kind == RepKind.RANGE,
                { if (scheme?.kind != RepKind.RANGE) set(defaultScheme(RepKind.RANGE, target)) }, Modifier.weight(1f))
            SegmentChip(tr("Pyramide", "Pyramid"), scheme?.kind == RepKind.PYRAMID,
                { if (scheme?.kind != RepKind.PYRAMID) set(defaultScheme(RepKind.PYRAMID, target)) }, Modifier.weight(1f))
        }
        when (scheme?.kind) {
            null -> Text(tr("Ohne Schema schätzt die App das Wdh.-Ziel aus deinem letzten Training.",
                "Without a scheme the app estimates the rep goal from your last workout."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RepKind.FIXED -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Wdh. pro Satz", "Reps per set"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                MiniStepper(scheme.values[0], { set(scheme.copy(values = listOf(it))) })
            }
            RepKind.RANGE -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("von", "from"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    MiniStepper(scheme.values[0], { set(scheme.copy(values = listOf(it, scheme.values[1]))) }, max = scheme.values[1] - 1)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("bis", "to"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    MiniStepper(scheme.values[1], { set(scheme.copy(values = listOf(scheme.values[0], it))) }, min = scheme.values[0] + 1)
                }
                Text(tr("Schaffst du in allen Sätzen die Obergrenze, schlägt 💡 mehr Gewicht vor.",
                    "Once you hit the upper limit in all sets, 💡 suggests more weight."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RepKind.PYRAMID -> {
                scheme.values.forEachIndexed { i, v ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Satz ${i + 1}", "Set ${i + 1}"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        MiniStepper(v, { n -> set(scheme.copy(values = scheme.values.toMutableList().also { it[i] = n })) })
                    }
                }
                Text(tr("Die Pyramide legt die Ziel-Sätze fest (oben ändern = Sätze dazu oder weg).",
                    "The pyramid sets the target sets (change them above to add or remove sets)."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
