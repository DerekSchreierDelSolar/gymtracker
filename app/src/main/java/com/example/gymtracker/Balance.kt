package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import java.util.Calendar
import kotlin.math.abs

// ---------- Bilanz & Gewichtstrend (Abnehmen sichtbar machen) ----------
// Bilanz eines Tages = gegessen (Ernährungs-Tagebuch) − geschätzter Verbrauch.
// Verbrauch = Grundumsatz (Mifflin-St-Jeor mit Profil, sonst 22 kcal/kg) × 1,4 (Alltag) + aktive kcal der Trainings des Tages
// (ohne den Ruheumsatz während des Trainings, activeKcal – der steckt schon im Grundumsatz).
// Nur Tage mit Einträgen zählen (sonst wäre ein vergessener Tag ein riesiges Defizit); heute läuft noch → nicht in der Summe.
// Tage mit weniger als der Hälfte des Verbrauchs gelten als unvollständig erfasst (partial) und zählen auch nicht.
// Der Zielvorschlag (suggestedNutritionGoal) rechnet mit demselben Verbrauch (dailyBurnEstimate).
// Tempo (kg/Woche) = Regressionsgerade der Messungen der letzten 3 Wochen → Prognose fürs Gewichtsziel.
// Gewichtstrend = exponentiell geglättetes Gewicht (10 % pro Tag, wie „The Hacker's Diet“) → filtert Wasserschwankungen.
// Zeitabhängig: liegt die letzte Messung n Tage zurück, zählt die neue mit 1 − 0,9^n (wer selten wiegt, hinkt nicht hinterher).
// Web: balance.js (gleich).

const val KCAL_PER_KG = 7700.0
const val ACTIVITY_FACTOR = 1.4
private const val TREND_ALPHA = 0.1
/** Unter diesem Anteil des Verbrauchs gilt ein Tag als unvollständig erfasst */
const val MIN_LOGGED_SHARE = 0.5

/** Geschätzter Verbrauch an einem Tag (null ohne Körpergewicht) */
fun burnedOn(store: GymStore, day: Int): Double? {
    val t = timeForDay(day) // heute = jetzt, sonst 12:00
    val kg = store.weightAt(t) ?: return null
    val bmr = bmrKcalPerDay(store.profile, kg, t) ?: (22.0 * kg)
    val training = allSessions(store).filter { dayKey(it.start) == day }.sumOf { activeKcal(store, it) ?: 0.0 }
    return bmr * ACTIVITY_FACTOR + training
}

/** Durchschnittliche aktive Trainings-kcal pro Tag der letzten 4 Wochen (für den Zielvorschlag) */
fun avgTrainingKcalPerDay(store: GymStore): Double {
    val since = nowMs() - 28 * 86_400_000L
    return allSessions(store).filter { it.start >= since }.sumOf { activeKcal(store, it) ?: 0.0 } / 28.0
}

data class DayBalance(val day: Int, val eaten: Double, val burned: Double, val today: Boolean, val protein: Double = 0.0) {
    val diff: Double get() = eaten - burned
    /** Vermutlich nicht alles eingetragen (weniger als die Hälfte des Verbrauchs) → zählt nicht in der Summe */
    val partial: Boolean get() = !today && eaten < burned * MIN_LOGGED_SHARE
    /** Zählt in der Summe: abgeschlossen und vollständig */
    val counts: Boolean get() = !today && !partial
}

/** Bilanz eines Tages (null ohne Einträge oder ohne Körpergewicht) */
fun dayBalance(store: GymStore, day: Int, today: Int = dayKey(nowMs())): DayBalance? {
    val entries = dayEntries(store, day)
    if (entries.isEmpty()) return null
    val burned = burnedOn(store, day) ?: return null
    return DayBalance(day, totalsOf(entries).kcal, burned, day == today, totalsOf(entries).protein)
}

/** Die letzten `days` Tage (heute zuerst) mit Ernährungs-Einträgen und bekanntem Verbrauch */
fun recentBalances(store: GymStore, days: Int = 7): List<DayBalance> {
    val today = dayKey(nowMs())
    return (0 until days).mapNotNull { i -> dayBalance(store, shiftDay(today, -i), today) }
}

// ---------- Gemessener Verbrauch (Release 1.28, aus Roadmap 27) ----------
// Statt nur der Formel: Verbrauch = Ø gegessen − Gewichtsänderung × 7.700 kcal ÷ Tage („adaptiver Verbrauch“).
// Fenster = die letzten 28 abgeschlossenen Tage (frühestens ab dem ersten Ernährungs-Eintrag). Braucht mind. 14 vollständig
// erfasste Tage (DayBalance.counts), die mind. 80 % des Fensters abdecken, und mind. 3 Messungen über mind. 10 Tage im Fenster.
// Gewichtsänderung = Regressionsgerade der Messungen im Fenster (robust gegen Wasserschwankungen).
// Gemessener Wert auf 70–140 % der Formel begrenzt (Ausreißer, z. B. Wasserverlust zu Diätbeginn), dann mit der Formel gemischt:
// Gewicht der Messung = erfasste Tage ÷ 28 (mind. 0,5) → wird mit mehr Daten immer mehr „gemessen“. Web: balance.js (gleich).

const val BURN_WINDOW_DAYS = 28
const val BURN_MIN_DAYS = 14
const val BURN_MIN_COVERAGE = 0.8
const val BURN_MIN_WEIGH_SPAN = 10

enum class BurnStatus { OK, NEED_DAYS, GAPS, NEED_WEIGHT }

data class MeasuredBurn(
    val status: BurnStatus,
    /** Ergebnis (gemischt), nur bei OK */
    val kcal: Double?,
    /** Formel-Schätzung (Ø der erfassten Tage) zum Vergleich */
    val formula: Double,
    /** Abgeschlossene Tage im Fenster */
    val days: Int,
    /** Davon vollständig erfasst */
    val logged: Int,
    /** Fehlende vollständig erfasste Tage bis zum Minimum (NEED_DAYS) */
    val missing: Int,
    /** Ø gegessen pro erfasstem Tag */
    val eaten: Double,
    /** Gewichtsänderung pro Woche im Fenster (nur bei OK) */
    val kgPerWeek: Double?
)

/** null = noch nie Essen eingetragen bzw. kein Körpergewicht */
fun measuredBurn(store: GymStore): MeasuredBurn? = store.memo("measuredBurn") {
    val today = dayKey(nowMs())
    val firstLog = store.foodLog.minOfOrNull { dayKey(it.time) } ?: return@memo null
    val window = (1..BURN_WINDOW_DAYS).map { shiftDay(today, -it) }.filter { it >= firstLog }
    val counted = window.mapNotNull { dayBalance(store, it, today) }.filter { it.counts }
    val formula = counted.takeIf { it.isNotEmpty() }?.map { it.burned }?.average()
        ?: burnedOn(store, shiftDay(today, -1)) ?: return@memo null
    val eaten = counted.takeIf { it.isNotEmpty() }?.map { it.eaten }?.average() ?: 0.0
    fun result(status: BurnStatus, kcal: Double? = null, perWeek: Double? = null) = MeasuredBurn(
        status, kcal, formula, window.size, counted.size, (BURN_MIN_DAYS - counted.size).coerceAtLeast(0), eaten, perWeek)
    if (counted.size < BURN_MIN_DAYS) return@memo result(BurnStatus.NEED_DAYS)
    if (counted.size < window.size * BURN_MIN_COVERAGE) return@memo result(BurnStatus.GAPS)
    val from = timeForDay(window.last()) - 12 * 3_600_000L // Beginn des ersten Fenstertags
    val ws = store.weights.filter { it.time >= from }
    if (ws.size < 3 || (ws.last().time - ws.first().time) < BURN_MIN_WEIGH_SPAN * 86_400_000L) return@memo result(BurnStatus.NEED_WEIGHT)
    val xs = ws.map { (it.time - from) / 86_400_000.0 }
    val ys = ws.map { it.kg }
    val mx = xs.average(); val my = ys.average()
    val sxx = xs.sumOf { (it - mx) * (it - mx) }
    val slope = if (sxx > 0) xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / sxx else 0.0 // kg pro Tag
    val measured = (eaten - slope * KCAL_PER_KG).coerceIn(formula * 0.7, formula * 1.4)
    val w = (counted.size / BURN_WINDOW_DAYS.toDouble()).coerceIn(0.5, 1.0)
    result(BurnStatus.OK, w * measured + (1 - w) * formula, slope * 7)
}

/** Ziel-kcal aus einem Verbrauch: −500 (≈ 0,5 kg/Woche); ist das offene Gewichtsziel höher als der Trend → +250 (zunehmen) */
fun kcalGoalFor(store: GymStore, burn: Double): Int {
    val trend = weightTrend(store)
    val gain = trend?.target != null && trend.target > trend.trend
    return (Math.round((burn + if (gain) 250 else -500) / 50.0).toInt() * 50).coerceAtLeast(1200)
}

/**
 * Vorschlag, das kcal-Ziel an den gemessenen Verbrauch anzupassen: nur mit eigenem Ziel, gemessenem Verbrauch und mehr als
 * 100 kcal Abstand; Schritt höchstens ±150 kcal (auf 10 gerundet). null = nichts vorschlagen.
 */
fun goalAdjustment(store: GymStore): Int? {
    val current = store.nutritionGoal.kcal
    if (current <= 0) return null
    val burn = measuredBurn(store)?.takeIf { it.status == BurnStatus.OK }?.kcal ?: return null
    val diff = kcalGoalFor(store, burn) - current
    if (abs(diff) <= 100) return null
    return Math.round((current + diff.coerceIn(-150, 150)) / 10.0).toInt() * 10
}

/** Vorschlag höchstens einmal pro Woche (Übernehmen oder „Später“ merkt sich den Zeitpunkt; gerätegebunden, nicht im Export) */
object GoalHint {
    private const val KEY = "goalHintAt"
    private const val WEEK = 7 * 86_400_000L
    fun due(context: Context): Boolean =
        nowMs() - context.getSharedPreferences("nutrition", Context.MODE_PRIVATE).getLong(KEY, 0L) >= WEEK
    fun mark(context: Context) = context.getSharedPreferences("nutrition", Context.MODE_PRIVATE).edit().putLong(KEY, nowMs()).apply()
}

data class WeightTrend(
    val trend: Double,          // geglättetes Gewicht heute (kg)
    val perWeek: Double?,       // Änderung pro Woche (kg), null = zu wenig Verlauf (< 7 Tage)
    val target: Double?,        // Ziel aus „Meine Ziele“ (Körpergewicht), noch nicht erreicht
    val eta: Long?,             // geschätztes Erreichen bei diesem Tempo (null = Tempo passt nicht / kein Ziel)
    val lastWeighed: Long       // Zeitpunkt der letzten Messung
)

/** Geglätteter Gewichtsverlauf bis heute, Tempo der letzten 14 Tage (bzw. 7), Prognose fürs Gewichtsziel */
fun weightTrend(store: GymStore): WeightTrend? {
    val weights = store.weights
    if (weights.size < 2) return null
    // ein Wert pro Tag (letzter Eintrag); zeitabhängig glätten: n Tage Abstand → neue Messung zählt mit 1 − 0,9^n
    val daily = weights.groupBy { dayKey(it.time) }.map { it.value.last() }
    var trend = daily.first().kg
    var prev = daily.first().time
    for (w in daily.drop(1)) {
        val gapDays = ((w.time - prev) / 86_400_000.0).coerceAtLeast(1.0)
        trend += (1 - Math.pow(1 - TREND_ALPHA, gapDays)) * (w.kg - trend)
        prev = w.time
    }
    // Tempo = Regressionsgerade durch die Messungen der 21 Tage bis zur LETZTEN Messung (die Glättung allein reagiert
    // zu träge für eine Prognose; nach der letzten Messung wäre der Trend nur ein stehender Wert, kein echtes „±0“).
    // Braucht mind. 3 Messungen über mind. 7 Tage.
    val last = weights.last().time
    val recent = weights.filter { it.time >= last - 21 * 86_400_000L }
    val span = (last - recent.first().time) / 86_400_000.0
    val perWeek = if (recent.size >= 3 && span >= 7) {
        val xs = recent.map { (it.time - last) / 86_400_000.0 }
        val ys = recent.map { it.kg }
        val mx = xs.average(); val my = ys.average()
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        if (sxx > 0) xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / sxx * 7 else null
    } else null
    val goal = store.goals.firstOrNull { it.type == GoalType.BODYWEIGHT && goalProgress(store, it).reachedAt == null }
    val target = goal?.target
    val eta = if (target != null && perWeek != null && abs(perWeek) >= 0.05 && (target - trend) / perWeek > 0) {
        val daysLeft = (target - trend) / perWeek * 7
        if (daysLeft < 3 * 365) nowMs() + (daysLeft * 86_400_000L).toLong() else null
    } else null
    return WeightTrend(trend, perWeek, target, eta, weights.last().time)
}

/** „−2.800 kcal“ mit Vorzeichen (Minus = Defizit) */
fun fmtSignedKcal(v: Double): String = (if (v > 0.5) "+" else if (v < -0.5) "−" else "") + fmtKcal(abs(v))

/** „−0,4 kg“ mit Vorzeichen in der Gewichtseinheit */
fun fmtSignedKg(kg: Double): String {
    val r = Math.round(abs(kg) * 10) / 10.0 // erst runden, dann das Vorzeichen (sonst „−0 kg“)
    return (if (r == 0.0) "±" else if (kg > 0) "+" else "−") + fmtKg(r)
}


@Composable
private fun balanceTint(diff: Double) = when {
    abs(diff) < 0.5 -> MaterialTheme.colorScheme.onSurface
    diff < 0 -> MaterialTheme.colorScheme.secondary
    else -> MaterialTheme.colorScheme.error
}

/** Karte „⚖️ Bilanz & Trend“ im Tab Körper (unter der Ernährung); nichts anzeigen, wenn es noch nichts zu zeigen gibt */
@Composable
fun BalanceCard(store: GymStore) {
    val balances = recentBalances(store)
    val trend = weightTrend(store)
    if (balances.isEmpty() && trend == null) return
    var info by remember { mutableStateOf(false) }
    val done = balances.filter { it.counts }
    val sum = done.sumOf { it.diff }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("⚖️ Bilanz & Trend", "⚖️ Balance & trend"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconAction(Ico.INFO, onClick = { info = true }, tint = MaterialTheme.colorScheme.primary)
            }
            if (done.isNotEmpty()) {
                val daysText = plural(done.size, tr("Tag", "day"), tr("Tage", "days"))
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
                    .padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Letzte 7 Tage ($daysText erfasst)", "Last 7 days ($daysText logged)"),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(fmtSignedKcal(sum) + " kcal", style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold, color = balanceTint(sum))
                    Text("≈ " + fmtSignedKg(sum / KCAL_PER_KG), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (balances.isNotEmpty()) Text(tr("Gegessen / Verbrauch (kcal)", "Eaten / burned (kcal)"),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val peak = done.maxOfOrNull { abs(it.diff) }?.coerceAtLeast(1.0) ?: 1.0
            balances.forEach { b ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (b.today) tr("Heute", "Today") else weekdayShort(weekdayOf(timeForDay(b.day))) + " " + fmtShortDate(timeForDay(b.day)),
                            style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(0.9f))
                        Text(fmtKcal(b.eaten) + " / " + fmtKcal(b.burned), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.15f))
                        Text(when {
                            b.today -> tr("läuft", "ongoing")
                            b.partial -> tr("unvollständig?", "incomplete?")
                            else -> fmtSignedKcal(b.diff)
                        }, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f),
                            color = if (b.counts) balanceTint(b.diff) else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End)
                    }
                    if (b.counts) {
                        val shape = RoundedCornerShape(50)
                        Box(Modifier.fillMaxWidth().height(7.dp).background(MaterialTheme.colorScheme.surfaceContainer, shape)) {
                            Row(Modifier.fillMaxSize()) {
                                listOf(true, false).forEach { left ->
                                    Box(Modifier.weight(1f), contentAlignment = if (left) Alignment.CenterEnd else Alignment.CenterStart) {
                                        if ((b.diff < 0) == left) Box(Modifier.fillMaxHeight()
                                            .fillMaxWidth((abs(b.diff) / peak).toFloat()).background(balanceTint(b.diff), shape))
                                    }
                                }
                            }
                            Box(Modifier.align(Alignment.Center).width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline))
                        }
                    }
                }
            }
            if (balances.any { it.partial }) Text(
                tr("„unvollständig?“ = weniger als die Hälfte des Verbrauchs eingetragen – zählt nicht mit.",
                    "“incomplete?” = less than half of the expenditure logged – not counted."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (balances.isEmpty()) Text(
                tr("Trag dein Essen ein – dann siehst du hier, ob du im Defizit bist.", "Log your food – then you'll see here whether you're in a deficit."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MeasuredBurnSection(store)
            if (trend != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(tr("📉 Gewichtstrend: ${fmtKg(Math.round(trend.trend * 10) / 10.0)}", "📉 Weight trend: ${fmtKg(Math.round(trend.trend * 10) / 10.0)}") +
                    (trend.perWeek?.let { tr(" · ${fmtSignedKg(it)} pro Woche", " · ${fmtSignedKg(it)} per week") } ?: ""),
                    style = MaterialTheme.typography.bodyLarge)
                if (trend.perWeek == null) Text(
                    tr("Für das Tempo braucht es mindestens 3 Messungen über eine Woche.", "The pace needs at least 3 weigh-ins over one week."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Lange nicht gewogen → Trend und Tempo sind veraltet
                if (nowMs() - trend.lastWeighed > 7 * 86_400_000L) Text(
                    tr("Zuletzt gewogen am ${fmtDate(trend.lastWeighed)} – am besten 2–3× pro Woche morgens wiegen.",
                        "Last weighed on ${fmtDate(trend.lastWeighed)} – ideally weigh yourself 2–3 times a week in the morning."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (trend.target != null) Text(
                    trend.eta?.let { tr("🎯 ${fmtKg(trend.target)} etwa am ${fmtDate(it)} – bei diesem Tempo", "🎯 ${fmtKg(trend.target)} around ${fmtDate(it)} – at this pace") }
                        ?: tr("🎯 Ziel ${fmtKg(trend.target)} – für eine Prognose muss der Trend in diese Richtung zeigen.",
                            "🎯 Goal ${fmtKg(trend.target)} – a forecast needs the trend to head that way."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    if (info) AppDialog(
        symbol = Ico.INFO,
        onDismissRequest = { info = false },
        title = { Text(tr("Wie wird gerechnet?", "How is this calculated?")) },
        text = {
            Text(tr(
                "Gemessener Verbrauch: Nach 14 vollständig erfassten Tagen (in den letzten 4 Wochen, höchstens jeder fünfte Tag fehlt) und mindestens 3 Wiegungen über 10 Tage rechnet die App zurück: Ø gegessen − Gewichtsänderung × 7.700 kcal. Das ist genauer als jede Formel, weil es deinen echten Alltag enthält. Anfangs wird er mit der Formel gemischt, nach 4 Wochen zählt nur noch die Messung.\n\n",
                "Measured expenditure: after 14 fully logged days (within the last 4 weeks, at most every fifth day missing) and at least 3 weigh-ins over 10 days, the app calculates backwards: average eaten − weight change × 7,700 kcal. This is more accurate than any formula because it reflects your real daily life. At first it is blended with the formula; after 4 weeks only the measurement counts.\n\n"
            ) + tr(
                "Verbrauch pro Tag ≈ Grundumsatz × 1,4 (Alltag) + kcal deiner Trainings an dem Tag (ohne den Grundumsatz, der während des Trainings ohnehin anfällt). Der Grundumsatz kommt aus deinem Profil (Einstellungen) und Gewicht, ohne Profil grob 22 kcal pro kg. Es zählen nur Tage, an denen du Essen eingetragen hast – und nur, wenn es mindestens die Hälfte des Verbrauchs ist (sonst fehlt vermutlich etwas). Heute läuft noch und zählt erst morgen mit. 7.700 kcal ≈ 1 kg Körperfett.\n\nDer Gewichtstrend glättet dein Gewicht (Wasser, Salz und Verdauung lassen es täglich um 1–2 kg schwanken). Das Tempo kommt aus deinen Messungen der letzten 3 Wochen. Alles sind Schätzungen – der Trend über Wochen ist das, was zählt.",
                "Daily expenditure ≈ basal metabolic rate × 1.4 (daily life) + calories from your workouts that day (without the basal rate you burn during the workout anyway). The metabolic rate comes from your profile (settings) and weight, roughly 22 kcal per kg without a profile. Only days with logged food count – and only if it is at least half of the expenditure (otherwise something is probably missing). Today is still ongoing and counts from tomorrow. 7,700 kcal ≈ 1 kg of body fat.\n\nThe weight trend smooths your weight (water, salt and digestion make it vary by 1–2 kg a day). The pace comes from your weigh-ins of the last 3 weeks. All of this is an estimate – the trend over weeks is what matters."
            ))
        },
        confirmButton = { Button(onClick = { info = false }) { Text("OK") } }
    )
}


/** „🔥 Dein Verbrauch“ in der Bilanz-Karte: gemessen bzw. was noch fehlt; darunter ggf. der Vorschlag fürs Tagesziel */
@Composable
private fun MeasuredBurnSection(store: GymStore) {
    val mb = measuredBurn(store) ?: return
    val context = LocalContext.current
    var hintDue by remember { mutableStateOf(GoalHint.due(context)) }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    val formula = fmtKcal(mb.formula)
    when (mb.status) {
        BurnStatus.OK -> {
            val kcal = fmtKcal(mb.kcal ?: 0.0)
            Text(tr("🔥 Dein Verbrauch (gemessen): ≈ $kcal kcal pro Tag", "🔥 Your expenditure (measured): ≈ $kcal kcal per day"),
                style = MaterialTheme.typography.bodyLarge)
            val days = plural(mb.logged, tr("Tag", "day"), tr("Tagen", "days"))
            Text(tr("Formel: $formula kcal · aus $days Essen + Gewichtstrend", "Formula: $formula kcal · from $days of food + weight trend"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> {
            Text(tr("🔥 Gemessener Verbrauch – bald", "🔥 Measured expenditure – soon"), style = MaterialTheme.typography.bodyLarge)
            val missing = plural(mb.missing, tr("Tag", "day"), tr("Tage", "days"))
            Text(when (mb.status) {
                BurnStatus.NEED_DAYS -> tr("Noch $missing vollständig erfassen – dann rechnet die App aus Essen und Gewicht deinen echten Verbrauch aus (bisher Formel: $formula kcal).",
                    "Log $missing more in full – then the app works out your real expenditure from food and weight (formula so far: $formula kcal).")
                BurnStatus.GAPS -> tr("In den letzten 4 Wochen fehlen zu viele Tage – trag möglichst jeden Tag alles ein (bisher Formel: $formula kcal).",
                    "Too many days are missing in the last 4 weeks – try to log everything every day (formula so far: $formula kcal).")
                else -> tr("Wieg dich dafür mindestens 3× über 10 Tage (bisher Formel: $formula kcal).",
                    "For this, weigh yourself at least 3 times over 10 days (formula so far: $formula kcal).")
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val next = goalAdjustment(store)
    if (next != null && hintDue) {
        val current = store.nutritionGoal.kcal
        val from = fmtKcal(current.toDouble()); val to = fmtKcal(next.toDouble())
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(tr("🎯 Tagesziel anpassen: $from → $to kcal?", "🎯 Adjust daily goal: $from → $to kcal?"),
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(tr("Passt zu deinem gemessenen Verbrauch (in Schritten von höchstens 150 kcal pro Woche).",
                    "Matches your measured expenditure (in steps of at most 150 kcal per week)."),
                    style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { GoalHint.mark(context); hintDue = false }) { Text(tr("Später", "Later")) }
                    TextButton(onClick = {
                        val old = store.nutritionGoal
                        store.changeNutritionGoal(old.copy(kcal = next))
                        GoalHint.mark(context); hintDue = false
                        Undo.show(tr("Tagesziel: $to kcal", "Daily goal: $to kcal")) { store.changeNutritionGoal(old) }
                    }) { Text(tr("Übernehmen", "Apply")) }
                }
            }
        }
    }
}
