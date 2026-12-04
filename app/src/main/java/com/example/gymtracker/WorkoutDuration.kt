package com.example.gymtracker

// ---------- Geschätzte Workout-Dauer (Roadmap 32) ----------
// „~ 55 min“ in der Workout-Liste, auf der Schnellstart-Karte und im Workout-Überblick.
// Mit Verlauf: Ø Dauer der letzten DURATION_SESSIONS gestarteten Trainings dieses Workouts (5 min bis 4 h, Ausreißer zählen nicht).
// Ohne Verlauf: Schätzung je Übung aus Ziel-Sätzen × (Satzdauer + Pause dieser Übung) + 1 min Wechsel.
// Nichts gespeichert. Web: workoutDuration in stats.js.

const val DURATION_SESSIONS = 3
private const val MIN_SESSION_MS = 5 * 60_000L
private const val MAX_SESSION_MS = 4 * 3_600_000L
/** Dauer eines Kraftsatzes ohne Pause, Sekunden */
private const val SET_SECONDS = 40
/** Wechsel zur nächsten Übung (Gerät einstellen, Gewicht holen), Sekunden */
private const val SWITCH_SECONDS = 60

/** `measured` = aus echten Trainings, sonst geschätzt; `sessions` = Anzahl der berücksichtigten Trainings */
data class WorkoutDuration(val minutes: Int, val measured: Boolean, val sessions: Int = 0)

fun workoutDuration(store: GymStore, w: Workout): WorkoutDuration? = store.memo("duration:${w.id}") {
    if (w.exercises.isEmpty()) return@memo null
    val recent = store.sessionsFor(w.id).filter { it.end - it.start in MIN_SESSION_MS..MAX_SESSION_MS }.take(DURATION_SESSIONS)
    if (recent.isNotEmpty()) {
        val avg = recent.sumOf { it.end - it.start } / recent.size
        return@memo WorkoutDuration(((avg + 30_000) / 60_000).toInt().coerceAtLeast(1), true, recent.size)
    }
    var seconds = 0
    for (ex in w.exercises) {
        val cardio = store.groupOf(ex).isCardio
        val timed = isTimed(ex)
        // letzter Trainingstag dieser Übung: Satzzahl und Länge als Anhaltspunkt
        val sets = store.setsOf(ex).filter { it.isWork }
        val lastDay = sets.maxByOrNull { it.time }?.let { d -> sets.filter { dayKey(it.time) == dayKey(d.time) } }.orEmpty()
        val count = (w.targets[ex] ?: 0).takeIf { it > 0 } ?: lastDay.size.takeIf { it > 0 } ?: if (cardio) 1 else 3
        val setSeconds = when {
            cardio -> (lastDay.map { it.reps }.average().takeIf { !it.isNaN() } ?: 20.0).toInt() * 60
            timed -> (lastDay.map { it.reps }.average().takeIf { !it.isNaN() } ?: 45.0).toInt()
            else -> SET_SECONDS
        }
        val rest = if (cardio) 0 else store.restFor(w, ex)
        seconds += count * (setSeconds + rest) + SWITCH_SECONDS
    }
    // auf 5 Minuten runden – eine Schätzung soll nicht genauer wirken, als sie ist
    WorkoutDuration(((seconds / 60.0 / 5).let { kotlin.math.round(it) } * 5).toInt().coerceAtLeast(5), false)
}

/** „~ 55 min“ / „~ 1:15 h“ */
fun fmtWorkoutDuration(d: WorkoutDuration): String =
    if (d.minutes < 60) "~ ${d.minutes} min" else "~ ${d.minutes / 60}:${(d.minutes % 60).toString().padStart(2, '0')} h"

/** Erklärung für den Workout-Überblick */
fun workoutDurationNote(d: WorkoutDuration): String =
    if (d.measured && d.sessions == 1) tr("Dauer deines letzten Trainings", "Duration of your last workout")
    else if (d.measured) tr("Ø deiner letzten ${d.sessions} Trainings", "Average of your last ${d.sessions} workouts")
    else tr("Geschätzt aus Ziel-Sätzen und Pausen – nach dem ersten Training wird es genauer",
        "Estimated from target sets and rest times – gets more accurate after your first workout")
