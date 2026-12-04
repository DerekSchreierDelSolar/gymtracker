package com.example.gymtracker

// ---------- Training überspringen (Roadmap 63) ----------
// Schnellstart-Karte „⏭ Überspringen“: das vorgeschlagene Workout gilt für heute als ausgelassen.
// Mit Plan: `dueToday` nimmt es nicht mehr → „Morgen dran“/„Als Nächstes“ bzw. ein anderes heute geplantes Workout,
// keine Trainings-Erinnerung; im Kalender kein „verpasst“ für diesen Tag. Ohne Plan („Weiter mit“): das nächste Workout der Reihe.
// Gespeichert als JSON `skips` = [{ workoutId, day }] (day = dayKey), nur wenn nicht leer; ältere als SKIP_KEEP_DAYS fallen beim Laden weg.
// Web: skippedToday/continueWith/skippedText in stats.js, skipToday/unskipToday in store.js.

data class Skip(val workoutId: Long, val day: Int)

/** So lange bleiben Einträge gespeichert (für „verpasst“ im Kalender reicht die laufende Woche) */
const val SKIP_KEEP_DAYS = 14

/** Heute übersprungene Workouts */
fun GymStore.skippedToday(): Set<Long> {
    val today = dayKey(nowMs())
    return skips.filter { it.day == today }.map { it.workoutId }.toSet()
}

/** Tage (dayKey) mit übersprungenem Training → im Kalender kein „verpasst“/„geplant“ */
fun GymStore.skippedDays(): Set<Int> = skips.map { it.day }.toSet()

/**
 * „Weiter mit“ ohne Plan: das Workout nach dem zuletzt trainierten, heute übersprungene werden ausgelassen
 * (sind alle übersprungen, bleibt es beim normalen Vorschlag).
 */
fun continueWith(store: GymStore, lastId: Long?): Workout? {
    val first = nextWorkoutAfter(store.workouts, lastId) ?: return null
    val skipped = store.skippedToday()
    var w: Workout = first
    repeat(store.workouts.size) {
        if (w.id !in skipped) return w
        w = nextWorkoutAfter(store.workouts, w.id) ?: return first
    }
    return first
}

/** Text der Rückgängig-Leiste bzw. der Zeile auf der Schnellstart-Karte */
fun skippedText(store: GymStore): String? {
    val names = store.skippedToday().mapNotNull { id -> store.workouts.firstOrNull { it.id == id }?.name }
    if (names.isEmpty()) return null
    val list = names.joinToString(", ")
    return tr("⏭ Heute übersprungen: $list", "⏭ Skipped today: $list")
}
