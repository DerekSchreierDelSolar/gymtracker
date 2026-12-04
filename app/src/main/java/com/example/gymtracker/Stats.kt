package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.util.Calendar

// ---------- Trainingsmodus ----------

/** Ergebnis einer Übung innerhalb eines Trainings. */
data class ExerciseResult(
    val name: String,
    val group: MuscleGroup,
    val sets: List<GymSet>,
    /** true = besser als alles vor diesem Training (Gewicht bzw. Minuten bei Cardio) */
    val record: Boolean,
    /** Ziel-Sätze für diese Übung */
    val target: Int,
    /** Sätze vom letzten Mal (letzter Trainingstag davor), leer = erstes Mal */
    val previous: List<GymSet>,
    /** Wdh.-Schema zum Zeitpunkt des Trainings (Roadmap 91), null = keins */
    val scheme: RepScheme? = null
) {
    /** Sätze, die aufs Ziel angerechnet werden (ohne Aufwärmen; mehr als das Ziel zählt nicht extra) */
    val counted: Int get() = minOf(sets.count { it.isWork }, target)
    /** Wie counted, mit Schema anteilig nach Wiederholungen (goalCredit, Roadmap 91) */
    val credit: Double get() = goalCredit(sets.filter { it.isWork }, target, scheme)
}

data class SessionStats(
    val results: List<ExerciseResult>,
    val sets: Int,
    val volume: Double,
    val cardioMinutes: Int,
    val records: Int,
    /** Geschätzter Verbrauch; null, wenn noch kein Körpergewicht eingetragen ist */
    val kcal: Int?,
    /** true = kcal aus dem Puls berechnet (heartRateKcal), sonst MET-Schätzung */
    val kcalFromHr: Boolean = false,
    /** Tatsächliche Pausen in ms (Roadmap 34, restGaps) */
    val rests: List<Long> = emptyList()
) {
    /** Ø-Pause in ms, erst ab MIN_RESTS_SESSION gemessenen Pausen (sonst Zufall) */
    val avgRest: Long? get() = avgRest(rests, MIN_RESTS_SESSION)
    /** Erledigte Ziel-Sätze (pro Übung höchstens das Ziel) */
    val done: Int get() = results.sumOf { it.counted }
    /** Summe aller Ziel-Sätze (optionale Übungen mit Ziel 0 tragen nichts bei) */
    val total: Int get() = results.sumOf { it.target }
    /** Abschluss 0.0 … 1.0 – ohne jedes Ziel zählt: irgendetwas gemacht = 100 %; mit Wdh.-Schema anteilig (Roadmap 91) */
    val completion: Float get() = goalCompletion(results.sumOf { it.credit }, total, sets)
    val percent: Int get() = Math.round(completion * 100)
}

fun exerciseResult(
    store: GymStore,
    name: String,
    start: Long,
    end: Long,
    target: Int,
    freeOnly: Boolean = false
): ExerciseResult {
    val group = store.groupOf(name)
    // Bestleistung: Cardio/Zeitübung = längste Dauer, Kraft = schwerstes Gewicht
    val metric: (GymSet) -> Double =
        if (group.isCardio || isTimed(name)) { s -> s.reps.toDouble() } else { s -> s.weight }
    // Beim freien Training nur Sätze, die zu keinem gespeicherten Training gehören –
    // sonst würden Sätze eines Workouts, das zeitlich dazwischen lag, doppelt gezählt.
    val sets = store.setsBetween(name, start, end).let { list ->
        if (!freeOnly) list
        else list.filter { s -> store.sessions.none { t -> s.time in t.start..t.end && s.exercise in t.exercises } }
    }
    // Aufwärm- und Drop-Sätze zählen nicht für Rekorde
    val best = sets.top().maxOfOrNull(metric)
    val prevBest = store.setsOf(name).filter { it.time < start && it.isTop }.maxOfOrNull(metric)
    // Bestleistung nur, wenn es vorher schon Sätze gab – sonst wäre jedes erste Training ein Rekord
    val record = best != null && prevBest != null && best > prevBest
    // Sätze vom letzten Trainingstag vor diesem Training (für „▲ +2,5 kg vs. letztes Mal“)
    val before = store.setsFor(name).filter { it.time < start && it.isTop }
    val lastDay = before.firstOrNull()?.let { dayKey(it.time) }
    val previous = before.filter { dayKey(it.time) == lastDay }
    return ExerciseResult(name, group, sets, record, target, previous)
}

/**
 * Optionale Angaben für genauere Kalorien (im JSON als "profile", nur wenn etwas gesetzt ist).
 * sex = "m" / "f", birthYear z. B. 1994, heightCm z. B. 180. Fehlt etwas, gilt die einfache MET-Formel.
 */
data class Profile(val sex: String? = null, val birthYear: Int? = null, val heightCm: Int? = null) {
    val isComplete: Boolean get() = sex != null && birthYear != null && heightCm != null
    val isEmpty: Boolean get() = sex == null && birthYear == null && heightCm == null

    companion object {
        fun validYear(y: Int?) = y != null && y in 1900..(nowCal().get(Calendar.YEAR) - 10)
        fun validHeight(h: Int?) = h != null && h in 100..250
    }
}

/** Grundumsatz in kcal pro Tag nach Mifflin-St-Jeor; null, wenn das Profil unvollständig ist. */
fun bmrKcalPerDay(p: Profile, kg: Double, time: Long): Double? {
    if (!p.isComplete) return null
    val year = nowCal().apply { timeInMillis = time }.get(Calendar.YEAR)
    val age = (year - p.birthYear!!).coerceAtLeast(10)
    return 10 * kg + 6.25 * p.heightCm!! - 5 * age + if (p.sex == "m") 5 else -161
}

/**
 * kcal je „MET-Stunde“: Standard 1 kcal × kg; mit vollständigem Profil der persönliche Grundumsatz pro Stunde
 * (korrigierte MET-Methode – berücksichtigt Alter, Größe und Geschlecht).
 */
fun kcalPerMetHour(store: GymStore, kg: Double, time: Long): Double =
    bmrKcalPerDay(store.profile, kg, time)?.let { it / 24.0 } ?: kg

/**
 * Geschätzter Kalorienverbrauch eines Trainings (MET-Methode, siehe CARDIO_MET).
 * Cardio: eingetragene Minuten × MET des Geräts.
 * Kraft: restliche Trainingszeit × 5 MET; beim freien Training (keine echte Dauer)
 * 2,5 Minuten pro Satz inkl. Pause. Mit Profil: × Grundumsatz/24 statt × kg (kcalPerMetHour).
 */
/**
 * Verbrauch aus dem Puls (Formel nach Keytel et al. 2005, kcal/min aus Ø-Puls, Gewicht, Alter, Geschlecht) über die
 * Trainingsdauer. Genauer als MET, weil die tatsächliche Anstrengung zählt. Braucht Puls, Körpergewicht, Geschlecht
 * und Geburtsjahr; sonst null (→ MET-Schätzung).
 */
fun heartRateKcal(store: GymStore, t: TrainingSession): Int? {
    val hr = t.hr ?: return null
    val p = store.profile
    val kg = store.weightAt(t.start) ?: return null
    val sex = p.sex ?: return null
    val year = p.birthYear ?: return null
    val age = (nowCal().apply { timeInMillis = t.start }.get(Calendar.YEAR) - year).coerceAtLeast(10)
    val perMin = if (sex == "m") (-55.0969 + 0.6309 * hr.avg + 0.1988 * kg + 0.2017 * age) / 4.184
    else (-20.4022 + 0.4472 * hr.avg - 0.1263 * kg + 0.074 * age) / 4.184
    val minutes = (t.end - t.start) / 60000.0
    return Math.round(perMin * minutes).toInt().takeIf { it > 0 }
}

fun estimateKcal(store: GymStore, t: TrainingSession, results: List<ExerciseResult>): Int? {
    val kg = store.weightAt(t.start)?.let { kcalPerMetHour(store, it, t.start) } ?: return null
    val cardio = results.filter { it.group.isCardio }.map { it.copy(sets = it.sets.work()) }
    val cardioMinutes = cardio.sumOf { r -> r.sets.sumOf { it.reps } }
    val cardioKcal = cardio.sumOf { r -> r.sets.sumOf { it.reps } * cardioMet(r.name) } * kg / 60.0

    // Dehnen & Mobilität (Roadmap 53): gehaltene Sekunden, mindestens 1 Minute pro Satz (Seitenwechsel, Pause)
    val stretchSets = results.filter { it.group.isStretch }.flatMap { it.sets.work() }
    val stretchMinutes = stretchSets.sumOf { maxOf(it.reps / 60.0, 1.0) }
    val stretchKcal = stretchMinutes * STRETCH_MET * kg / 60.0

    val strengthSets = results.filter { !it.group.isCardio && !it.group.isStretch }.sumOf { it.sets.count { s -> s.isWork } }
    val strengthMinutes = when {
        strengthSets == 0 -> 0.0
        // echte Dauer abzüglich Cardio und Dehnen – aber mindestens 1 Minute pro Satz
        t.id >= 0 -> ((t.end - t.start) / 60000.0 - cardioMinutes - stretchMinutes).coerceAtLeast(strengthSets * 1.0)
        else -> strengthSets * MINUTES_PER_SET
    }
    val strengthKcal = strengthMinutes * STRENGTH_MET * kg / 60.0
    return Math.round(cardioKcal + strengthKcal + stretchKcal).toInt()
}

/**
 * Trainings-kcal ohne den Ruheumsatz (1 MET) während des Trainings – der steckt schon im Grundumsatz (Bilanz, Balance.kt).
 * Freies Training hat keine echte Dauer → geschätzt aus den kcal bei Ø 5 MET. null ohne kcal/Körpergewicht.
 */
fun activeKcal(store: GymStore, t: TrainingSession): Double? {
    val total = sessionStats(store, t).kcal ?: return null
    val kg = store.weightAt(t.start) ?: return null
    val perHour = kcalPerMetHour(store, kg, t.start)
    val hours = if (t.id >= 0) (t.end - t.start) / 3_600_000.0 else total / (STRENGTH_MET * perHour)
    return (total - perHour * hours).coerceAtLeast(0.0)
}

fun sessionStats(store: GymStore, t: TrainingSession): SessionStats = store.memo("sessionStats" to t) {
    // Ältere Trainings ohne gespeicherte Ziele bekommen den Standard
    val results = t.exercises.map {
        exerciseResult(
            store, it, t.start, t.end, t.targets[it] ?: defaultTarget(store.groupOf(it)),
            freeOnly = t.id < 0 // negative ID = freies Training
        ).copy(scheme = store.repSchemeIn(t, it))
    }
    // Volumen nur aus Kraftübungen mit Wiederholungen (bei Zeitübungen wäre kg × Sekunden sinnlos)
    // Aufwärmsätze zählen weder fürs Volumen noch für die Satzzahl
    val strength = results.filter { !it.group.isCardio && !isTimed(it.name) }.flatMap { it.sets.work() }
    val cardio = results.filter { it.group.isCardio }.flatMap { it.sets.work() }
    val hrKcal = heartRateKcal(store, t)
    SessionStats(
        results = results,
        sets = results.sumOf { it.sets.count { s -> s.isWork } },
        volume = strength.sumOf { it.weight * it.reps },
        cardioMinutes = cardio.sumOf { it.reps },
        records = results.count { it.record },
        kcal = hrKcal ?: estimateKcal(store, t, results),
        kcalFromHr = hrKcal != null,
        rests = restGaps(store, t, results)
    )
}

// ---------- Tatsächliche Pause (Roadmap 34) ----------

const val MAX_REST_MS = 10 * 60_000L
/** Kürzer = nachträglich schnell hintereinander eingetragen, keine echte Pause */
const val MIN_REST_MS = 15_000L
const val MIN_RESTS_SESSION = 3
const val MIN_RESTS_PERIOD = 10

/**
 * Pausen eines Trainings: Abstand aufeinanderfolgender Sätze DERSELBEN Übung (alle Sätze des Trainings nach Zeit).
 * Nicht gezählt: Übungswechsel (A → B → A), Abstände < 15 s (nachgetragen) oder > 10 min, Cardio/Zeitübungen, Übungen in Supersatz-Gruppen.
 * Aufwärmsätze zählen mit – es geht um die echte Zeit zwischen den Sätzen. Web: restGaps in stats.js.
 */
fun restGaps(store: GymStore, t: TrainingSession, results: List<ExerciseResult>): List<Long> {
    val superset = store.workouts.firstOrNull { it.id == t.workoutId }
        ?.let { w -> supersetGroups(w).filter { it.size > 1 }.flatten().toSet() } ?: emptySet()
    val sets = results.flatMap { it.sets }.sortedBy { it.time }
    return sets.zipWithNext().mapNotNull { (a, b) ->
        val gap = b.time - a.time
        val ex = a.exercise
        if (ex != b.exercise || ex in superset || store.groupOf(ex).isCardio || isTimed(ex) || gap < MIN_REST_MS || gap > MAX_REST_MS) null
        else gap
    }
}

/** Durchschnitt in ms, null unter `min` Werten. */
fun avgRest(gaps: List<Long>, min: Int): Long? = if (gaps.size < min) null else gaps.sum() / gaps.size

/** Alle Trainings inkl. freier Trainings (eines pro Tag mit Sätzen ohne Workout). */
fun allSessions(store: GymStore): List<TrainingSession> = store.memo("allSessions") {
    store.sessions + store.freeSetsByDay().keys.mapNotNull { store.freeSession(it) }
}

/** Training nur aus „Dehnen & Mobilität“ (Roadmap 53); ohne Sätze zählt es wie bisher. */
fun isStretchOnly(store: GymStore, t: TrainingSession): Boolean {
    val done = sessionStats(store, t).results.filter { it.sets.isNotEmpty() }
    return done.isNotEmpty() && done.all { it.group.isStretch }
}

/** Trainings fürs Wochenziel und die Serie: reine Dehn-Einheiten zählen nicht (Web: goalSessions in stats.js). */
fun goalSessions(store: GymStore): List<TrainingSession> = store.memo("goalSessions") {
    allSessions(store).filter { !isStretchOnly(store, it) }
}



// ---------- Pulszonen ----------

/** Geschätzte maximale Herzfrequenz (220 − Alter) zum Zeitpunkt `time`; null ohne Geburtsjahr im Profil. */
fun maxHeartRate(store: GymStore, time: Long): Int? {
    val year = store.profile.birthYear ?: return null
    val age = nowCal().apply { timeInMillis = time }.get(Calendar.YEAR) - year
    return (220 - age).coerceAtLeast(120)
}

/** Namen der 5 Pulszonen (< 60, 60–70, 70–80, 80–90, > 90 % der max. Herzfrequenz). */
fun heartZoneNames(): List<String> = listOf(
    tr("1 Aufwärmen", "1 Warm-up"),
    tr("2 Locker", "2 Easy"),
    tr("3 Aerob", "3 Aerobic"),
    tr("4 Schwelle", "4 Threshold"),
    tr("5 Maximal", "5 Maximum")
)

/** Minuten je Pulszone (jeder Wert der Puls-Kurve = eine Minute, 0 = keine Messung). */
fun heartZoneMinutes(hr: HeartRate, maxHr: Int): IntArray {
    val minutes = IntArray(5)
    hr.curve.filter { it > 0 }.forEach { bpm -> minutes[(((bpm * 100 / maxHr) - 50) / 10).coerceIn(0, 4)]++ }
    return minutes
}

// ---------- Puls pro Satz ----------

/**
 * Puls zu einem Satz (aus `HeartRate.fine`): Spitze am Satzende, Puls 1 Minute danach und tiefster Puls vor dem
 * nächsten Satz. `recovered` = vor dem nächsten Satz mindestens halb zurück zur Ausgangslage (Minimum des Trainings);
 * false → Pause evtl. zu kurz, null = kein nächster Satz/keine Messung.
 */
data class SetHeart(val set: GymSet, val label: String, val peak: Int, val after60: Int?, val beforeNext: Int?, val recovered: Boolean?) {
    /** Erholung in der ersten Minute (Spitze − Puls 1 min später), null = keine Messung */
    val drop60: Int? get() = after60?.let { peak - it }
}

/** Puls pro Kraftsatz eines Trainings; leer ohne feine Pulsdaten. Satzende ≈ Zeitpunkt des Eintragens. */
fun setHeartRates(store: GymStore, t: TrainingSession, results: List<ExerciseResult>): List<SetHeart> {
    val hr = t.hr ?: return emptyList()
    if (hr.fine.isEmpty()) return emptyList()
    val all = results.flatMap { it.sets }.sortedBy { it.time }
    val labels = results.flatMap { r -> r.sets.sortedBy { it.time }.let { s -> s.zip(setLabels(s)) } }.toMap()
    return all.mapIndexedNotNull { i, s ->
        if (store.groupOf(s.exercise).isCardio) return@mapIndexedNotNull null
        // Spitze: kurz vor bis kurz nach dem Eintragen (der Puls steigt nach dem Satz oft noch etwas)
        val (peak, peakTime) = hr.peak(t.start, s.time - 60_000L, s.time + 30_000L) ?: return@mapIndexedNotNull null
        val after = hr.at(t.start, peakTime + 60_000L)
        val next = all.getOrNull(i + 1)
        // Vor dem nächsten Satz: tiefster Wert der Pause (der nächste Satz beginnt ca. 45 s vor seinem Eintragen)
        val before = next?.let { n -> if (n.time - 45_000L - (s.time + 30_000L) >= 10_000L) hr.low(t.start, s.time + 30_000L, n.time - 45_000L) else null }
        val recovered = before?.let { b -> peak - hr.min <= 5 || (peak - b) * 2 >= peak - hr.min }
        SetHeart(s, labels[s] ?: "", peak, after, before, recovered)
    }
}
