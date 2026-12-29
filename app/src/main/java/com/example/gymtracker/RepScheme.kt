package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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

/** Schema einer Übung in einem gespeicherten Training (Kopie beim Beenden, Roadmap 91; null = keins bzw. ältere Trainings) */
fun GymStore.repSchemeIn(t: TrainingSession, exercise: String): RepScheme? =
    if (groupOf(exercise).isCardio || isTimed(exercise)) null else parseRepScheme(t.reps[exercise])

/**
 * Erfüllung über Wiederholungen (Roadmap 91): angerechnete Ziel-Sätze einer Übung. Gezählt werden die ersten `target`
 * Arbeitssätze (nach Zeit); ohne Schema zählt jeder voll, mit Schema anteilig Wdh. ÷ Satz-Ziel (höchstens 1;
 * Bereich = Untergrenze, Pyramide = Ziel des n-ten Satzes – wie der Kreis im Training). Web: goalCredit in repscheme.js.
 */
fun goalCredit(work: List<GymSet>, target: Int, scheme: RepScheme?): Double {
    val counted = work.sortedBy { it.time }.take(target.coerceAtLeast(0))
    return if (scheme == null) counted.size.toDouble()
    else counted.withIndex().sumOf { (i, s) -> (s.reps.toDouble() / scheme.repsFor(i)).coerceIn(0.0, 1.0) }
}

/** Schema einer Übung ohne bekanntes Workout (Übungsdetails): aus dem zuletzt trainierten Workout, das eins hat */
fun GymStore.repSchemeOf(exercise: String): RepScheme? =
    latestWorkoutWith(exercise) { it.reps[exercise] != null }?.let { repSchemeFor(it, exercise) }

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

// ---------- Gewicht als % vom 1RM (Roadmap 76) ----------
// Je Übung im Workout optional ein Prozentwert (bei Pyramiden je Satz), umgerechnet über das beste geschätzte 1RM
// (oneRepMax, Epley) der letzten 90 Tage (sonst aller Zeiten), gerundet mit roundPlate. Nicht für Körpergewicht/Cardio/Zeit.
// Im Training eine antippbare Zeile „🎯 70 % von 1RM … ≈ … kg“ (füllt das kg-Feld); 💡 nennt dieses Gewicht. Deload-Woche: wie bisher ≈ 60 %.

const val MIN_LOAD_PCT = 40
const val MAX_LOAD_PCT = 100
const val LOAD_STEP = 5
const val ORM_DAYS = 90

/** „70“ / „65,70,75“ → Prozentwerte; Ungültiges = null */
fun parseLoad(s: String?): List<Int>? {
    val l = s?.split(",")?.map { it.trim().toIntOrNull() } ?: return null
    return if (l.isNotEmpty() && l.size <= MAX_PYRAMID_SETS && l.all { it != null && it in MIN_LOAD_PCT..MAX_LOAD_PCT }) l.map { it!! } else null
}

/** Vorgabe beim Einschalten: 70 %, Pyramide ansteigend ab 65 % in 5er-Schritten */
fun defaultLoad(scheme: RepScheme?): List<Int> =
    if (scheme?.kind == RepKind.PYRAMID) scheme.values.indices.map { (65 + LOAD_STEP * it).coerceAtMost(MAX_LOAD_PCT) } else listOf(70)

fun encodeLoad(values: List<Int>): String = values.joinToString(",")

/** Anzeige: „70 %“ bzw. „65/70/75 %“ */
fun loadShort(values: List<Int>): String =
    (if (values.distinct().size == 1) "${values[0]}" else values.joinToString("/")) + " %"

/** Prozent-Vorgabe möglich: nicht bei Körpergewicht, Cardio, Zeitübungen */
fun GymStore.supportsLoad(exercise: String): Boolean =
    !groupOf(exercise).isCardio && !isTimed(exercise) && equipmentOf(exercise) != Equipment.KOERPER

/** %-Vorgabe der Übung im Workout (null = keine) */
fun GymStore.loadFor(w: Workout, exercise: String): List<Int>? =
    if (!supportsLoad(exercise)) null else parseLoad(w.load[exercise])

/** Zuletzt trainiertes Workout mit der Übung, das `has` erfüllt (für Übungsdetails ohne Workout) */
private fun GymStore.latestWorkoutWith(exercise: String, has: (Workout) -> Boolean): Workout? {
    val candidates = workouts.filter { exercise in it.exercises && has(it) }
    if (candidates.isEmpty()) return null
    val lastStart = allSessions(this).groupBy { it.workoutId }.mapValues { e -> e.value.maxOf { it.start } }
    return candidates.maxByOrNull { lastStart[it.id] ?: 0L }
}

/** %-Vorgabe ohne bekanntes Workout: aus dem zuletzt trainierten Workout, das eine hat */
fun GymStore.loadOf(exercise: String): List<Int>? = latestWorkoutWith(exercise) { it.load[exercise] != null }?.let { loadFor(it, exercise) }

/** Bestes geschätztes 1RM der Arbeitssätze (top) der letzten 90 Tage vor `before`, sonst aller Zeiten; null ohne Gewicht */
fun GymStore.recentOneRm(exercise: String, before: Long = nowMs()): Double? {
    val tops = setsFor(exercise).filter { it.time < before && it.isTop && it.weight > 0 && it.reps > 0 }
    val recent = tops.filter { it.time >= before - ORM_DAYS * 86_400_000L }
    return recent.ifEmpty { tops }.maxOfOrNull { oneRepMax(it.weight, it.reps) }
}

/** Prozent für den Satz `index` (0 = erster Arbeitssatz): Pyramide je Satz, sonst der erste Wert */
fun loadPct(values: List<Int>, scheme: RepScheme?, index: Int): Int =
    if (scheme?.kind == RepKind.PYRAMID) values[index.coerceIn(0, values.size - 1)] else values[0]

data class LoadTarget(val pct: Int, val orm: Double, val kg: Double, val setNo: Int?)

/** Zielgewicht des nächsten Arbeitssatzes; null ohne Vorgabe, ohne 1RM oder in der Deload-Woche */
fun GymStore.loadTarget(w: Workout, exercise: String, done: Int, before: Long): LoadTarget? {
    val values = loadFor(w, exercise) ?: return null
    if (isDeload(this)) return null
    val orm = recentOneRm(exercise, before) ?: return null
    val scheme = repSchemeFor(w, exercise)
    val pct = loadPct(values, scheme, done)
    val pyramid = scheme?.kind == RepKind.PYRAMID && values.distinct().size > 1
    return LoadTarget(pct, orm, roundPlate(orm * pct / 100), if (pyramid) done.coerceAtMost(scheme!!.values.size - 1) + 1 else null)
}

/** Zeile im Training: „🎯 70 % von 1RM 100 kg ≈ 70 kg“, antippen = ins kg-Feld */
@Composable
fun LoadTargetLine(t: LoadTarget, onApply: (Double) -> Unit) {
    val pct = t.pct; val orm = fmtKg(t.orm); val kg = fmtKg(t.kg)
    Surface(onClick = { onApply(t.kg) }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text("🎯 " + (t.setNo?.let { n -> tr("Satz $n: ", "Set $n: ") } ?: "") + tr("$pct % von 1RM $orm ≈ $kg", "$pct % of 1RM $orm ≈ $kg"),
                style = MaterialTheme.typography.bodyLarge)
            Text(tr("Antippen = ins kg-Feld übernehmen", "Tap to fill the weight field"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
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
private fun MiniStepper(value: Int, onChange: (Int) -> Unit, min: Int = MIN_SCHEME_REPS, max: Int = MAX_SCHEME_REPS, step: Int = 1, suffix: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(onClick = { onChange((value - step).coerceAtLeast(min)) }, enabled = value > min, contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(40.dp)) { Text("−", style = MaterialTheme.typography.titleMedium) }
        Text("$value$suffix", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            modifier = Modifier.width(if (suffix.isEmpty()) 44.dp else 64.dp))
        FilledTonalButton(onClick = { onChange((value + step).coerceAtMost(max)) }, enabled = value < max, contentPadding = PaddingValues(0.dp),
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
        val choices = listOf(null to tr("Keins", "None"), RepKind.FIXED to tr("Fest", "Fixed"),
            RepKind.RANGE to tr("Bereich", "Range"), RepKind.PYRAMID to tr("Pyramide", "Pyramid"))
        choices.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (kind, label) ->
                    val selected = scheme?.kind == kind
                    Surface(selected = selected, onClick = {
                        if (!selected) set(kind?.let { defaultScheme(it, target) })
                    }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Box(Modifier.heightIn(min = 40.dp).padding(6.dp), contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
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
        if (store.supportsLoad(name)) {
            HorizontalDivider()
            LoadEditor(store, workout, name, scheme)
        }
    }
}

/** „Gewicht: % vom 1RM“ (Roadmap 76): Schalter, darunter der Prozentwert (Pyramide: je Satz) und die Umrechnung */
@Composable
private fun LoadEditor(store: GymStore, workout: Workout, name: String, scheme: RepScheme?) {
    val load = store.loadFor(workout, name)
    fun set(v: List<Int>?) = store.setLoad(workout.id, name, v)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Gewicht: % vom 1RM", "Weight: % of 1RM"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Switch(checked = load != null, onCheckedChange = { on -> set(if (on) defaultLoad(scheme) else null) })
    }
    if (load == null) return
    val pct = " %"
    if (scheme?.kind == RepKind.PYRAMID) {
        val per = scheme.values.indices.map { load.getOrElse(it) { load.last() } }
        per.forEachIndexed { i, v ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Satz ${i + 1}", "Set ${i + 1}"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                MiniStepper(v, { n -> set(per.toMutableList().also { it[i] = n }) }, MIN_LOAD_PCT, MAX_LOAD_PCT, LOAD_STEP, pct)
            }
        }
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Prozent", "Percent"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        MiniStepper(load[0], { set(listOf(it)) }, MIN_LOAD_PCT, MAX_LOAD_PCT, LOAD_STEP, pct)
    }
    val orm = store.recentOneRm(name)
    Text(
        if (orm == null) tr("Noch kein 1RM – die Vorgabe erscheint nach dem ersten Satz mit Gewicht.",
            "No 1RM yet – the target appears after your first set with weight.")
        else {
            val o = fmtKg(orm); val p = load[0]; val kg = fmtKg(roundPlate(orm * p / 100))
            tr("1RM (beste Sätze der letzten 90 Tage) ≈ $o → $p % ≈ $kg", "1RM (best sets of the last 90 days) ≈ $o → $p % ≈ $kg")
        },
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
