package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    val since = System.currentTimeMillis() - 28 * 86_400_000L
    return allSessions(store).filter { it.start >= since }.sumOf { activeKcal(store, it) ?: 0.0 } / 28.0
}

data class DayBalance(val day: Int, val eaten: Double, val burned: Double, val today: Boolean) {
    val diff: Double get() = eaten - burned
    /** Vermutlich nicht alles eingetragen (weniger als die Hälfte des Verbrauchs) → zählt nicht in der Summe */
    val partial: Boolean get() = !today && eaten < burned * MIN_LOGGED_SHARE
    /** Zählt in der Summe: abgeschlossen und vollständig */
    val counts: Boolean get() = !today && !partial
}

/** Die letzten `days` Tage (heute zuerst) mit Ernährungs-Einträgen und bekanntem Verbrauch */
fun recentBalances(store: GymStore, days: Int = 7): List<DayBalance> {
    val today = dayKey(System.currentTimeMillis())
    return (0 until days).mapNotNull { i ->
        val day = shiftDay(today, -i)
        val entries = dayEntries(store, day)
        if (entries.isEmpty()) return@mapNotNull null
        val burned = burnedOn(store, day) ?: return@mapNotNull null
        DayBalance(day, totalsOf(entries).kcal, burned, day == today)
    }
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
        if (daysLeft < 3 * 365) System.currentTimeMillis() + (daysLeft * 86_400_000L).toLong() else null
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

private val DEFICIT_COLOR = Color(0xFF43A047)
private val SURPLUS_COLOR = Color(0xFFE53935)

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
                Text(tr("Letzte 7 Tage ($daysText erfasst)", "Last 7 days ($daysText logged)"),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${fmtSignedKcal(sum)} kcal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        color = if (sum < 0) DEFICIT_COLOR else SURPLUS_COLOR)
                    Spacer(Modifier.width(10.dp))
                    Text("≈ " + fmtSignedKg(sum / KCAL_PER_KG), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 2.dp))
                }
            }
            // Tage einzeln: gegessen / Verbrauch → Differenz (heute = läuft noch)
            balances.forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (b.today) tr("Heute", "Today") else weekdayShort(weekdayOf(timeForDay(b.day))) + " " + fmtShortDate(timeForDay(b.day)),
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(96.dp))
                    Text("${fmtKcal(b.eaten)} / ${fmtKcal(b.burned)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(when {
                        b.today -> tr("läuft", "ongoing")
                        b.partial -> tr("unvollständig?", "incomplete?")
                        else -> fmtSignedKcal(b.diff)
                    }, style = MaterialTheme.typography.labelLarge,
                        color = when {
                            b.today || b.partial -> MaterialTheme.colorScheme.onSurfaceVariant
                            b.diff < 0 -> DEFICIT_COLOR
                            else -> SURPLUS_COLOR
                        }, textAlign = TextAlign.End)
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
                if (System.currentTimeMillis() - trend.lastWeighed > 7 * 86_400_000L) Text(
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
    if (info) AlertDialog(
        onDismissRequest = { info = false },
        title = { Text(tr("Wie wird gerechnet?", "How is this calculated?")) },
        text = {
            Text(tr(
                "Verbrauch pro Tag ≈ Grundumsatz × 1,4 (Alltag) + kcal deiner Trainings an dem Tag (ohne den Grundumsatz, der während des Trainings ohnehin anfällt). Der Grundumsatz kommt aus deinem Profil (Einstellungen) und Gewicht, ohne Profil grob 22 kcal pro kg. Es zählen nur Tage, an denen du Essen eingetragen hast – und nur, wenn es mindestens die Hälfte des Verbrauchs ist (sonst fehlt vermutlich etwas). Heute läuft noch und zählt erst morgen mit. 7.700 kcal ≈ 1 kg Körperfett.\n\nDer Gewichtstrend glättet dein Gewicht (Wasser, Salz und Verdauung lassen es täglich um 1–2 kg schwanken). Das Tempo kommt aus deinen Messungen der letzten 3 Wochen. Alles sind Schätzungen – der Trend über Wochen ist das, was zählt.",
                "Daily expenditure ≈ basal metabolic rate × 1.4 (daily life) + calories from your workouts that day (without the basal rate you burn during the workout anyway). The metabolic rate comes from your profile (settings) and weight, roughly 22 kcal per kg without a profile. Only days with logged food count – and only if it is at least half of the expenditure (otherwise something is probably missing). Today is still ongoing and counts from tomorrow. 7,700 kcal ≈ 1 kg of body fat.\n\nThe weight trend smooths your weight (water, salt and digestion make it vary by 1–2 kg a day). The pace comes from your weigh-ins of the last 3 weeks. All of this is an estimate – the trend over weeks is what matters."
            ))
        },
        confirmButton = { TextButton(onClick = { info = false }) { Text("OK") } }
    )
}
