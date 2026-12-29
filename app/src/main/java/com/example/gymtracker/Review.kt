package com.example.gymtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import kotlin.math.roundToInt

// ---------- Wochen-/Monatsrückblick (Karte auf der Startseite) ----------
//
// Zeigt den letzten ABGESCHLOSSENEN Zeitraum (letzte Woche Mo–So bzw. letzten Kalendermonat)
// im Vergleich zum Zeitraum davor. Web: review.js (gleiche Logik).

enum class ReviewPeriod { WEEK, MONTH }

/** Beginn des Zeitraums, der `back` Zeiträume vor dem laufenden liegt (back = 1 → letzte Woche bzw. letzter Monat). */
fun reviewStart(period: ReviewPeriod, back: Int, now: Long = nowMs()): Long =
    when (period) {
        ReviewPeriod.WEEK -> nowCal().apply { timeInMillis = startOfWeek(now); add(Calendar.DAY_OF_MONTH, -7 * back) }.timeInMillis
        ReviewPeriod.MONTH -> nowCal().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -back)
        }.timeInMillis
    }

/** Kennzahlen eines Zeitraums [start, end). */
data class PeriodSummary(
    val sessions: Int,
    /** Trainingstage (Roadmap 97): verschiedene Kalendertage – freies Training + Workout am selben Tag = 1 */
    val days: Int,
    val sets: Int,
    val volume: Double,
    /** Trainingszeit in ms (nur gestartete Workouts – freie Trainings haben keine echte Dauer) */
    val duration: Long,
    /** null = kein Training mit bekanntem Körpergewicht */
    val kcal: Int?,
    /** Ø-Pause zwischen Sätzen in ms (Roadmap 34), null unter MIN_RESTS_PERIOD Pausen */
    val avgRest: Long? = null,
    /** Ø Ruhetage zwischen Trainingstagen (Roadmap 37), null unter MIN_REST_DAY_GAPS Abständen */
    val restDays: Double? = null
)

/** Ø Ruhetage erst ab so vielen Abständen (= 3 Trainingstage) */
const val MIN_REST_DAY_GAPS = 2

/** Mitternacht des Tages (Ortszeit) – für Tagesabstände unabhängig von der Uhrzeit */
private fun midnight(t: Long): Long = nowCal().apply {
    timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Ø Ruhetage zwischen aufeinanderfolgenden Trainingstagen (Mo + Mi = 1 Ruhetag); null bei zu wenigen Tagen */
fun avgRestDays(starts: List<Long>): Double? {
    val days = starts.map { midnight(it) }.distinct().sorted()
    if (days.size < MIN_REST_DAY_GAPS + 1) return null
    // round statt Ganzzahl-Division: Zeitumstellung macht einen Tag 23 bzw. 25 Stunden lang
    val gaps = days.zipWithNext { a, b -> Math.round((b - a) / 86_400_000.0) - 1 }
    return gaps.average()
}

fun periodSummary(store: GymStore, start: Long, end: Long): PeriodSummary {
    val list = allSessions(store).filter { it.start in start until end }
    val stats = list.map { sessionStats(store, it) }
    return PeriodSummary(
        sessions = list.size,
        days = list.map { dayKey(it.start) }.toSet().size,
        sets = stats.sumOf { it.sets },
        volume = stats.sumOf { it.volume },
        duration = list.filter { it.id >= 0 }.sumOf { (it.end - it.start).coerceAtLeast(0) },
        kcal = stats.mapNotNull { it.kcal }.takeIf { it.isNotEmpty() }?.sum(),
        avgRest = avgRest(stats.flatMap { it.rests }, MIN_RESTS_PERIOD),
        restDays = avgRestDays(list.map { it.start })
    )
}

data class Review(
    val start: Long,
    val end: Long,
    val now: PeriodSummary,
    val before: PeriodSummary,
    val records: List<RecordEvent>,
    /** Muskel-IDs, am meisten trainiert zuerst (höchstens 3) */
    val topMuscles: List<String>,
    /** Muskeln, die in den 3 Zeiträumen davor trainiert wurden, jetzt aber kaum (< 20 % des Spitzenmuskels) */
    val neglected: List<String>
)

/** Rückblick auf den Zeitraum `back` Zeiträume vor dem laufenden (1 = letzte Woche bzw. letzter Monat, 2 = vorletzter …) */
fun review(store: GymStore, period: ReviewPeriod, back: Int = 1, now: Long = nowMs()): Review {
    val start = reviewStart(period, back, now)
    val end = reviewStart(period, back - 1, now)
    val prev = reviewStart(period, back + 1, now)
    val earlier = reviewStart(period, back + 3, now) // 3 Zeiträume vor dem Rückblick = „normalerweise trainiert“
    val load = relativeLoad(muscleScoreOf(regionScore(store.sets.filter { it.time in start until end })))
    val usual = muscleScoreOf(regionScore(store.sets.filter { it.time in earlier until start })).filterValues { it > 0f }.keys
    return Review(
        start = start,
        end = end,
        now = periodSummary(store, start, end),
        before = periodSummary(store, prev, start),
        records = recordEvents(store).filter { it.set.time in start until end },
        topMuscles = load.entries.filter { it.value > 0f }.sortedByDescending { it.value }.take(3).map { it.key },
        neglected = MUSCLES.keys.filter { it in usual && (load[it] ?: 0f) < 0.2f }
    )
}

// ---------- Ernährung im Rückblick (Release 1.28, aus Roadmap 27) ----------
// Nur vollständig erfasste Tage (DayBalance.counts, Balance.kt); Woche ab 4, Monat ab 12 solcher Tage. Neutral, ohne Farben. Web: review.js.

data class PeriodNutrition(val days: Int, val eaten: Double, val burned: Double, val protein: Double) {
    /** Summe der Bilanz über die erfassten Tage (Minus = Defizit) */
    val balance: Double get() = (eaten - burned) * days
}

fun periodNutrition(store: GymStore, start: Long, end: Long): PeriodNutrition? {
    val today = dayKey(nowMs())
    val days = store.foodLog.filter { it.time in start until end }.map { dayKey(it.time) }.distinct()
        .mapNotNull { dayBalance(store, it, today) }.filter { it.counts }
    if (days.isEmpty()) return null
    return PeriodNutrition(days.size, days.map { it.eaten }.average(), days.map { it.burned }.average(), days.map { it.protein }.average())
}

fun minNutritionDays(period: ReviewPeriod) = if (period == ReviewPeriod.WEEK) 4 else 12

// ---------- „Hier steckt noch Potenzial“ (Roadmap 35) ----------
// Übungen, deren Arbeitssätze (top) im Zeitraum am häufigsten unter dem Wdh.-Ziel lagen. Ziel = Schema des Workouts (RepScheme.kt;
// Bereich = Untergrenze, Pyramide = Ziel des n-ten Satzes), sonst die Schätzung von damals (estimatedRepGoal). Nur ab 3 Trainingstagen
// der Übung im Zeitraum, höchstens 3, positiv formuliert. Web: review.js.

data class Challenge(val exercise: String, val under: Int, val total: Int, val scheme: RepScheme?)

const val MIN_CHALLENGE_DAYS = 3

fun challengingExercises(store: GymStore, start: Long, end: Long): List<Challenge> = store.memo("challenging" to (start to end)) {
    val days = mutableMapOf<String, MutableSet<Int>>()
    val under = mutableMapOf<String, Int>()
    val total = mutableMapOf<String, Int>()
    val schemes = mutableMapOf<String, RepScheme>()
    for (t in allSessions(store).filter { it.start in start until end }.sortedBy { it.start }) {
        val w = store.workouts.find { it.id == t.workoutId }
        for (r in sessionStats(store, t).results) {
            val name = r.name
            if (store.groupOf(name).isCardio || isTimed(name)) continue
            val sets = r.sets.top().sortedBy { it.time }
            if (sets.isEmpty()) continue
            // Schema von damals (Kopie im Training, Roadmap 91); ältere Trainings ohne Kopie: aktuelles Workout
            val scheme = if (t.reps.isNotEmpty()) r.scheme else w?.let { store.repSchemeFor(it, name) }
            val goals = scheme?.let { s -> sets.indices.map { s.repsFor(it) } }
                ?: estimatedRepGoal(store, name, t.start)?.let { g -> List(sets.size) { g } } ?: continue
            days.getOrPut(name) { mutableSetOf() } += dayKey(t.start)
            total[name] = (total[name] ?: 0) + sets.size
            under[name] = (under[name] ?: 0) + sets.indices.count { sets[it].reps < goals[it] }
            if (scheme != null) schemes[name] = scheme
        }
    }
    days.filter { it.value.size >= MIN_CHALLENGE_DAYS && (under[it.key] ?: 0) > 0 }.keys
        .map { Challenge(it, under[it]!!, total[it]!!, schemes[it]) }
        .sortedWith(compareByDescending<Challenge> { it.under.toDouble() / it.total }.thenByDescending { it.under })
        .take(3)
}

/** Veränderung als Text + Farbe: „+12 %“ (grün) / „−5 %“ (rot) bzw. bei Anzahlen „+1“. null = kein Vergleich möglich. */
@Composable
private fun deltaOf(now: Double, before: Double, percent: Boolean): Pair<String, Color>? {
    if (before <= 0.0 && now <= 0.0) return null
    val diff = now - before
    val text = when {
        percent && before <= 0.0 -> return tr("neu", "new") to MaterialTheme.colorScheme.primary
        percent -> (diff / before * 100).roundToInt().let { if (it > 0) "+$it\u00A0%" else if (it < 0) "−${-it}\u00A0%" else "±0 %" }
        else -> diff.roundToInt().let { if (it > 0) "+$it" else if (it < 0) "−${-it}" else "±0" }
    }
    val color = when {
        diff > 0 -> MaterialTheme.colorScheme.secondary
        diff < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    return text to color
}

@Composable
private fun ReviewStat(label: String, value: String, delta: Pair<String, Color>?, modifier: Modifier, sub: String? = null,
                       explain: Explanation? = null) {
    var open by remember { mutableStateOf(false) }
    if (open && explain != null) ExplainDialog(explain) { open = false }
    // antippen = Erklärung (Roadmap 84)
    Column(modifier.then(if (explain != null) Modifier.clickable { open = true } else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Text(delta?.first ?: " ", style = MaterialTheme.typography.labelMedium, color = delta?.second ?: Color.Unspecified)
        // unter dem Δ, damit die Δ-Zeilen der Reihe auf einer Höhe bleiben
        sub?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
    }
}

/** Trainingszeit kurz: „3 h 20 min“ bzw. „45 min“ */
fun fmtHoursMinutes(ms: Long): String {
    val min = (ms / 60000).toInt()
    return if (min >= 60) "${min / 60} h ${min % 60}\u00A0min" else "$min\u00A0min"
}

/**
 * Wie viele abgeschlossene Monate sich zurückblättern lassen: bis zum Monat des ersten Satzes
 * (mindestens 1 = letzter Monat, höchstens 36). Web: reviewMonths in review.js.
 */
fun reviewMonths(store: GymStore, now: Long = nowMs()): Int {
    val first = store.sets.minOfOrNull { it.time } ?: return 1
    val a = nowCal().apply { timeInMillis = first }
    val b = nowCal().apply { timeInMillis = now }
    val diff = (b.get(Calendar.YEAR) - a.get(Calendar.YEAR)) * 12 + b.get(Calendar.MONTH) - a.get(Calendar.MONTH)
    return diff.coerceIn(1, 36)
}

/** Name eines Rückblick-Monats: „Oktober“, aus einem anderen Jahr „Dezember 2025“ */
fun reviewMonthLabel(start: Long, now: Long = nowMs()): String {
    val year = nowCal().apply { timeInMillis = now }.get(Calendar.YEAR)
    val c = nowCal().apply { timeInMillis = start }
    // "LLLL" = Monatsname im Nominativ, in der App-Sprache
    return SimpleDateFormat(if (c.get(Calendar.YEAR) == year) "LLLL" else "LLLL yyyy", appLocale()).format(c.time)
}

/**
 * Karte „Rückblick“ mit Umschalter Woche/Monat; bei Monat darunter wischbare Monats-Chips
 * (letzter Monat zuerst, zurück bis zum ersten Training). Nichts anzeigen, solange es in beiden Zeiträumen kein Training gibt.
 */
@Composable
fun ReviewCard(store: GymStore, onOpenExercise: (String) -> Unit = {}) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var periodName by rememberSaveable { mutableStateOf(ReviewPeriod.WEEK.name) }
    var monthBack by rememberSaveable { mutableIntStateOf(1) } // 1 = letzter Monat, 2 = vorletzter …
    val period = ReviewPeriod.valueOf(periodName)
    val months = reviewMonths(store)
    val back = if (period == ReviewPeriod.MONTH) monthBack.coerceIn(1, months) else 1
    val r = review(store, period, back)
    // Auch nach einer längeren Pause bleiben abgeschlossene Jahre erreichbar.
    if (r.now.sessions == 0 && r.before.sessions == 0 && period == ReviewPeriod.WEEK &&
        review(store, ReviewPeriod.MONTH).let { it.now.sessions == 0 && it.before.sessions == 0 } && defaultReviewYear(store) == null) return
    val vs = if (period == ReviewPeriod.WEEK) tr("ggü. Vorwoche", "vs. week before") else tr("ggü. Vormonat", "vs. month before")

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Rückblick", "Review"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) tr("Weniger anzeigen", "Show less") else tr("Details", "Details"))
                    AppIcon(Ico.CHEVRON, Modifier.size(18.dp).rotate(if (expanded) -90f else 90f))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SegmentChip(tr("Letzte Woche", "Last week"), period == ReviewPeriod.WEEK, { periodName = ReviewPeriod.WEEK.name }, Modifier.weight(1f))
                SegmentChip(tr("Monat", "Month"), period == ReviewPeriod.MONTH, { periodName = ReviewPeriod.MONTH.name }, Modifier.weight(1f))
            }
            if (period == ReviewPeriod.MONTH && months > 1) {
                // wie overflow-x: auto im Web – die Reihe lässt sich seitlich wischen
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..months).forEach { b ->
                        FilterChip(
                            selected = b == back,
                            onClick = { monthBack = b },
                            label = { Text(reviewMonthLabel(reviewStart(ReviewPeriod.MONTH, b))) }
                        )
                    }
                }
            }
            Text(
                "${fmtDate(r.start)} – ${fmtDate(r.end - 1)} · $vs",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (r.now.sessions == 0) {
                StatusNotice(tr("Keine Trainingseinheiten in diesem Zeitraum.", "No workouts in this period."), Ico.CALENDAR)
            } else {
                val scope = if (period == ReviewPeriod.WEEK) ExplainScope.REVIEW_WEEK else ExplainScope.REVIEW_MONTH
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                    .padding(vertical = 8.dp)) {
                    ReviewStat(tr("Einheiten", "Workouts"), r.now.sessions.toString(),
                        deltaOf(r.now.sessions.toDouble(), r.before.sessions.toDouble(), false), Modifier.weight(1f),
                        // Trainingstage nur, wenn es weniger Tage als Einheiten sind (Roadmap 97)
                        sub = r.now.days.takeIf { it != r.now.sessions }?.let { n -> plural(n, tr("Tag", "day"), tr("Tagen", "days")).let { tr("an $it", "on $it") } },
                        explain = Explain.sessions(scope))
                    ReviewStat(tr("Sätze", "Sets"), r.now.sets.toString(),
                        deltaOf(r.now.sets.toDouble(), r.before.sets.toDouble(), false), Modifier.weight(1f), explain = Explain.sets(scope))
                    ReviewStat(tr("Volumen", "Volume"), "${fmtVol(r.now.volume)}",
                        deltaOf(r.now.volume, r.before.volume, true), Modifier.weight(1f), explain = Explain.volume(scope))
                }
                if (!expanded) {
                    YearReviewButton(store)
                    return@Column
                }
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                    .padding(vertical = 8.dp)) {
                    ReviewStat(tr("Trainingszeit", "Training time"), if (r.now.duration > 0) fmtHoursMinutes(r.now.duration) else "–",
                        deltaOf(r.now.duration.toDouble(), r.before.duration.toDouble(), true).takeIf { r.now.duration > 0 }, Modifier.weight(1f), explain = Explain.trainingTime(scope))
                    ReviewStat("🔥 kcal", r.now.kcal?.let { "~${fmtKcal(it)}" } ?: "–",
                        r.now.kcal?.let { deltaOf(it.toDouble(), (r.before.kcal ?: 0).toDouble(), true) }, Modifier.weight(1f),
                        explain = Explain.kcal(store, null, nowMs(), scope))
                    ReviewStat(tr("Rekorde", "Records"), "🏆 ${r.records.size}", null, Modifier.weight(1f), explain = Explain.records())
                }
                if (r.records.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        r.records.map { it.exercise }.distinct().forEach { exercise ->
                            AssistChip(onClick = { onOpenExercise(exercise) }, label = { Text("🏆 " + exName(exercise)) },
                                trailingIcon = { AppIcon(Ico.CHEVRON, Modifier.size(16.dp)) })
                        }
                    }
                }
                // tatsächliche Ø-Pause (Roadmap 34), neutral neben der eingestellten – lange Pausen sind für Kraft richtig
                r.now.avgRest?.let { avg ->
                    val rest = fmtDuration(avg)
                    ReviewLine("⏱️", tr("Ø Pause $rest zwischen Sätzen", "Avg rest $rest between sets") +
                        if (store.restSeconds > 0) fmtDuration(store.restSeconds * 1000L).let { tr(" · eingestellt $it", " · set to $it") } else "")
                }
                // Ø Ruhetage zwischen Trainings (Roadmap 37), neutral – mehr Ruhe ist nicht schlechter
                r.now.restDays?.let { d ->
                    val days = fmtW(Math.round(d * 10) / 10.0)
                    ReviewLine("🛌", tr("Ø $days Ruhetage zwischen Trainings", "Avg $days rest days between workouts") +
                        (r.before.restDays?.let { b -> fmtW(Math.round(b * 10) / 10.0).let { tr(" · davor Ø $it", " · before avg $it") } } ?: ""))
                }
                if (r.topMuscles.isNotEmpty()) ReviewLine("💪", tr("Am meisten: ", "Most: ") + r.topMuscles.joinToString(", ") { muscleLabel(it) })
                if (r.neglected.isNotEmpty()) ReviewLine("💤", tr("Kaum trainiert: ", "Barely trained: ") + r.neglected.joinToString(", ") { muscleLabel(it) })
            }
            // Ernährung (Release 1.28): auch ohne Training im Zeitraum
            periodNutrition(store, r.start, r.end)?.takeIf { it.days >= minNutritionDays(period) }?.let { n ->
                val before = periodNutrition(store, reviewStart(period, back + 1), r.start)?.takeIf { it.days >= minNutritionDays(period) }
                val eaten = fmtKcal(n.eaten); val burned = fmtKcal(n.burned)
                val days = plural(n.days, tr("Tag", "day"), tr("Tage", "days"))
                ReviewLine("🍽", tr("Ø $eaten kcal gegessen · Ø $burned verbraucht ($days erfasst)", "Avg $eaten kcal eaten · avg $burned burned ($days logged)") +
                    (before?.let { b -> fmtKcal(b.eaten).let { tr(" · davor Ø $it", " · before avg $it") } } ?: ""))
                val bal = fmtSignedKcal(n.balance); val kg = fmtSignedKg(n.balance / KCAL_PER_KG); val protein = fmtProtein(n.protein)
                ReviewLine("⚖️", tr("Bilanz $bal kcal ≈ $kg · Ø $protein g Eiweiß", "Balance $bal kcal ≈ $kg · avg $protein g protein"))
            }
            if (!expanded) {
                YearReviewButton(store)
                return@Column
            }
            // Roadmap 35: wo noch Luft nach oben ist – antippen öffnet den Fortschritt der Übung
            val challenges = if (r.now.sessions == 0) emptyList() else challengingExercises(store, r.start, r.end)
            if (challenges.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(tr("🌱 Hier steckt noch Potenzial", "🌱 Room to grow"), style = MaterialTheme.typography.titleSmall)
                Text(tr("Sätze unter dem Wdh.-Ziel – genau hier wächst du als Nächstes.", "Sets below the rep goal – this is where you grow next."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                challenges.forEach { c ->
                    val sets = plural(c.total, tr("Satz", "set"), tr("Sätzen", "sets"))
                    val count = c.under
                    Surface(onClick = { onOpenExercise(c.exercise) }, shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(exName(c.exercise) + (c.scheme?.let { " · " + it.short } ?: ""),
                                    style = MaterialTheme.typography.titleSmall)
                                Text(tr("$count von $sets unter dem Ziel", "$count of $sets below goal"),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LinearProgressIndicator(progress = { count.toFloat() / c.total }, modifier = Modifier.fillMaxWidth())
                            }
                            AppIcon(Ico.CHEVRON, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            // „Über dich“ und „Dein Jahr“ auch ohne Training im gewählten Zeitraum (z. B. Pause über die Feiertage → 1. Januar)
            // Über dich (Schritt 10): unabhängig vom Zeitraum
            val me = identityLines(store)
            if (me.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(tr("Über dich", "About you"), style = MaterialTheme.typography.titleSmall)
                me.forEach { (icon, text) -> ReviewLine(icon, text) }
                // Trainings-Zeitfenster als Balken (Roadmap 37)
                trainingTimes(store)?.let { times ->
                    Text(tr("Wann du trainierst (90 Tage)", "When you train (90 days)"), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    HorizontalBars(times) { it.toInt().toString() }
                }
            }
            // Jahresrückblick (Wrapped.kt)
            YearReviewButton(store)
        }
    }
}

@Composable
private fun ReviewLine(icon: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(icon, modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small).padding(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------- „Über dich“ (Roadmap Schritt 10, Identität statt Pflicht) ----------
// Sätze über die eigene Routine: „9 von 10 Wochen Ziel geschafft – das ist Routine“, Lieblingsübung, typische
// Trainingszeit, stärkste Muskelgruppe. Grundlage: die letzten 10 abgeschlossenen Wochen bzw. 90 Tage. Web: review.js.

/** Zeilen (Symbol, Text) für „Über dich“; leer, solange es zu wenig Daten gibt. */
fun identityLines(store: GymStore, now: Long = nowMs()): List<Pair<String, String>> {
    val out = mutableListOf<Pair<String, String>>()
    val sessions = allSessions(store)
    if (sessions.size < 3) return out
    // Wochenziel in den letzten (bis zu) 10 abgeschlossenen Wochen seit dem ersten Training
    val first = startOfWeek(sessions.minOf { it.start })
    // Pausen-Wochen (Pause.kt) zählen nur mit, wenn das Ziel trotzdem geschafft wurde
    val perWeek = goalSessions(store).groupingBy { startOfWeek(it.start) }.eachCount() // ohne reine Dehn-Einheiten
    val paused = pauseWeeks(store, now)
    val weeks = generateSequence(previousWeek(startOfWeek(now))) { previousWeek(it) }.takeWhile { it >= first }
        .filter { it !in paused || (perWeek[it] ?: 0) >= store.weeklyGoal }.take(10).toList()
    if (weeks.size >= 4) {
        val hit = weeks.count { (perWeek[it] ?: 0) >= store.weeklyGoal }
        if (hit * 10 >= weeks.size * 6) out += "✅" to tr("$hit von ${weeks.size} Wochen Ziel geschafft – das ist Routine", "$hit of ${weeks.size} weeks on target – that's a habit")
        else if (hit * 10 >= weeks.size * 3) out += "✅" to tr("$hit von ${weeks.size} Wochen Ziel geschafft – du bleibst dran", "$hit of ${weeks.size} weeks on target – you're sticking with it")
    }
    val since = now - 90L * 86_400_000
    val recent = store.sets.filter { it.isWork && it.time >= since }
    // Lieblingsübung: die meisten Sätze
    recent.groupingBy { it.exercise }.eachCount().maxByOrNull { it.value }?.takeIf { it.value >= 5 }?.let { (ex, n) ->
        val sets = plural(n, tr("Satz", "set"), tr("Sätze", "sets"))
        out += "❤️" to tr("Lieblingsübung: ${exName(ex)} · $sets", "Favourite exercise: ${exName(ex)} · $sets")
    }
    // Typische Trainingszeit + Lieblings-Wochentag
    val starts = sessions.filter { it.start >= since }.map { it.start }
    if (starts.size >= 3) {
        fun bucket(t: Long) = when (timeSlot(t)) {
            0 -> tr("morgens", "in the morning")
            1 -> tr("mittags", "around midday")
            2 -> tr("nachmittags", "in the afternoon")
            3 -> tr("abends", "in the evening")
            else -> tr("spätabends", "late at night")
        }
        val time = starts.groupingBy { bucket(it) }.eachCount().maxBy { it.value }.key
        val day = starts.groupingBy { weekdayOf(it) }.eachCount().maxBy { it.value }
        val dayText = if (day.value * 10 >= starts.size * 3) tr(", am liebsten ${weekdayPlural(day.key)}", ", mostly on ${weekdayPlural(day.key)}") else ""
        out += "🕐" to tr("Du trainierst meist $time$dayText", "You usually train $time$dayText")
    }
    // Stärkste Muskelgruppe (die meisten Sätze, ohne Cardio/Sonstige)
    recent.groupingBy { store.groupOf(it.exercise) }.eachCount()
        .filterKeys { it != MuscleGroup.CARDIO && it != MuscleGroup.SONSTIGE && it != MuscleGroup.DEHNEN }
        .maxByOrNull { it.value }?.takeIf { it.value >= 5 }?.let { (g, _) ->
            out += "💪" to tr("Deine Stärke: ${g.label}", "Your strength: ${g.label}")
        }
    return out
}

// ---------- Trainings-Zeitfenster (Roadmap 37) ----------

/** Tageszeit eines Trainingsbeginns: 0 morgens (bis 10 Uhr) · 1 mittags (11–14) · 2 nachmittags (15–17) · 3 abends (18–20) · 4 spätabends */
fun timeSlot(t: Long): Int = when (nowCal().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY)) {
    in 0..10 -> 0
    in 11..14 -> 1
    in 15..17 -> 2
    in 18..20 -> 3
    else -> 4
}

/** Trainings der letzten 90 Tage je Tageszeit (alle 5, auch leere), null unter 3 Trainings – wie die Zeile in „Über dich“ */
fun trainingTimes(store: GymStore, now: Long = nowMs()): List<Pair<String, Double>>? {
    val since = now - 90L * 86_400_000
    val starts = allSessions(store).filter { it.start >= since }.map { it.start }
    if (starts.size < 3) return null
    val counts = IntArray(5).also { c -> starts.forEach { c[timeSlot(it)]++ } }
    val labels = listOf(tr("🌅 Morgens", "🌅 Morning"), tr("☀️ Mittags", "☀️ Midday"), tr("🌤 Nachmittags", "🌤 Afternoon"),
        tr("🌆 Abends", "🌆 Evening"), tr("🌙 Spätabends", "🌙 Late"))
    return labels.mapIndexed { i, l -> l to counts[i].toDouble() }
}
