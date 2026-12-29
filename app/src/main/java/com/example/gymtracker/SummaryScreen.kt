package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape

/** Übersicht nach dem Training (auch später aus „Letzte Trainings“ aufrufbar). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(store: GymStore, t: TrainingSession, celebrate: Boolean = false, onDone: () -> Unit, onOpenWorkout: (Long) -> Unit = {}) {
    val stats = sessionStats(store, t)
    val wins = remember(t.id, stats.sets) { achievements(store, t, stats) }
    // Konfetti + Vibration nur einmal direkt nach dem Training und nur bei großen Erfolgen (Rekord, Ziel, Wochenziel, Meilenstein)
    var confetti by rememberSaveable(t.id) { mutableStateOf(celebrate && wins.any { it.big }) }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(t.id) { if (confetti) celebrateVibration(context) }

    Box(Modifier.fillMaxSize()) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(tr("Trainingsübersicht", "Workout summary")) },
            actions = { TextButton(onClick = onDone) { Text(tr("Fertig", "Done")) } }
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Erfolge (Achievements.kt) – das Erste, was man nach dem Training sieht
            item { AchievementsCard(wins, fresh = celebrate) }
            item {
                val colors = MaterialTheme.colorScheme
                Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(
                    colors.primaryContainer, colors.surfaceContainerHigh)), RoundedCornerShape(22.dp)).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CompletionRing(stats.completion, Modifier.size(76.dp)) {
                        Text(stats.percent.toString() + "%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(fmtDateTime(t.start), style = MaterialTheme.typography.bodySmall)
                        Text(t.workoutName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            when {
                                t.id < 0 || t.workoutId == FREE_WORKOUT_ID -> tr("Freies Training – zählt als 100 %", "Free workout – counts as 100 %")
                                stats.total == 0 -> tr("Ohne Ziel-Sätze – zählt als 100 %", "No target sets – counts as 100 %")
                                else -> tr(
                                    "${stats.done} von ${stats.total} Ziel-Sätzen erledigt",
                                    "${stats.done} of ${stats.total} target sets done"
                                )
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }

            // Freies Training → als Workout speichern (FreeTraining.kt)
            if (t.workoutId == FREE_WORKOUT_ID) item { SaveAsWorkoutButton(store, t, onOpenWorkout) }

            // Kennzahlen: max. 3 pro Zeile
            item {
                val tiles = buildList {
                    // Triple(Beschriftung, Wert, Erklärung beim Antippen – Roadmap 84)
                    if (t.id >= 0) add(Triple(tr("Dauer", "Duration"), fmtDuration(t.end - t.start), Explain.duration()))
                    add(Triple(tr("Sätze", "Sets"), stats.sets.toString(), Explain.sets(ExplainScope.SESSION)))
                    stats.kcal?.let {
                        add(Triple(if (stats.kcalFromHr) tr("❤ Verbrauch", "❤ Burned") else tr("🔥 Verbrauch", "🔥 Burned"), "~${fmtKcal(it)}\u00A0kcal",
                            Explain.kcal(store, stats.kcalFromHr, t.start, ExplainScope.SESSION)))
                    }
                    if (stats.volume > 0) add(Triple(tr("Volumen", "Volume"), "${fmtVol(stats.volume)}", Explain.volume(ExplainScope.SESSION)))
                    if (stats.cardioMinutes > 0) add(Triple(tr("Cardio", "Cardio"), "${stats.cardioMinutes}\u00A0min", Explain.cardio()))
                    // tatsächliche Ø-Pause zwischen Sätzen derselben Übung (Roadmap 34)
                    stats.avgRest?.let { add(Triple(tr("Ø Pause", "Avg rest"), fmtDuration(it), Explain.avgRest())) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tiles.chunked(if (tiles.size == 3 || tiles.size == 6) 3 else 2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (label, value, explain) -> StatBox(label, value, Modifier.weight(1f), explain) }
                        }
                    }
                    if (Hints.show(Hints.STATS)) Text(
                        tr("Tippe auf eine Zahl für eine Erklärung.", "Tap a number for an explanation."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (stats.kcal == null) {
                        Text(
                            tr(
                                "Tipp: Trag unter „Körper“ dein Gewicht ein, dann schätzt die App den Kalorienverbrauch.",
                                "Tip: enter your weight under \"Body\" and the app will estimate calories burned."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Meerschweinchen-Spruch (Quotes.kt)
            // Sprüche abschaltbar (Einstellungen → Darstellung, Roadmap 64)
            if (store.quotesOn) item { QuoteBubble(remember(t.id, stats.sets) { quoteFor(store, t, wins, stats) }) }

            // Puls (aus Health Connect, z. B. von einer Smartwatch)
            t.hr?.let { hr -> item { HeartRateCard(store, t, hr, stats.kcalFromHr) } }
            // Puls pro Satz: Spitze, Erholung nach 1 min, vor dem nächsten Satz (braucht feine Pulsdaten)
            val setHearts = setHeartRates(store, t, stats.results)
            if (setHearts.isNotEmpty()) item { SetHeartCard(setHearts) }

            // Heatmap: welche Muskeln dieses Training belastet hat (Summe der Sätze)
            val sessionSets = stats.results.flatMap { it.sets }
            if (sessionSets.isNotEmpty()) item {
                MuscleHeatCard(
                    title = tr("Trainierte Muskeln", "Trained muscles"),
                    score = regionScore(sessionSets),
                    showSets = true,
                    empty = tr("Für diese Übungen sind keine Muskeln hinterlegt.", "No muscles known for these exercises.")
                )
            }

            // Diagramm 1: Volumen pro Übung (nur Kraftübungen mit Sätzen)
            val volumeItems = stats.results
                .filter { !it.group.isCardio && !isTimed(it.name) && it.sets.isNotEmpty() }
                .map { exName(it.name) to it.sets.work().sumOf { s -> s.weight * s.reps } }
                .filter { it.second > 0 }   // Körpergewichtsübungen (0 kg) hätten nur einen leeren Balken
                .sortedByDescending { it.second }
            if (volumeItems.size >= 2) {
                item {
                    ChartCard(tr("Volumen pro Übung", "Volume per exercise"), tr("Gewicht × Wiederholungen", "Weight × reps")) {
                        HorizontalBars(volumeItems, wide = true) { "${fmtVol(it)}" }
                    }
                }
            }

            item {
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(tr("Fertig", "Done")) }
            }
        }
    }
    if (confetti) ConfettiOverlay { confetti = false }
    }
}


@Composable
fun StatBox(label: String, value: String, modifier: Modifier = Modifier, explain: Explanation? = null) {
    var open by remember { mutableStateOf(false) }
    if (open && explain != null) ExplainDialog(explain) { open = false }
    // mit Erklärung antippbar (Roadmap 84)
    Card(modifier.then(if (explain != null) Modifier.clip(CardDefaults.shape).clickable { open = true } else Modifier)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 21.sp))
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}



/**
 * Karte „Puls“: Ø / max / min, Verlauf je Minute und – mit Geburtsjahr im Profil – Zeit in den Pulszonen
 * (Anteil an der geschätzten Maximalfrequenz 220 − Alter).
 */
@Composable
fun HeartRateCard(store: GymStore, t: TrainingSession, hr: HeartRate, kcalFromHr: Boolean) {
    val curve = hr.curve.filter { it > 0 }
    ChartCard(
        tr("❤ Puls", "❤ Heart rate"),
        tr("Ø ${hr.avg} · max ${hr.max} · min ${hr.min}\u00A0bpm", "avg ${hr.avg} · max ${hr.max} · min ${hr.min}\u00A0bpm")
    ) {
        if (curve.size >= 2) LineChart(curve.map { it.toDouble() }, "bpm", headline = "Ø ${hr.avg}\u00A0bpm", dots = false)
        val maxHr = maxHeartRate(store, t.start)
        if (maxHr != null && curve.isNotEmpty()) {
            val zones = heartZoneNames()
            val minutes = heartZoneMinutes(hr, maxHr)
            Spacer(Modifier.height(8.dp))
            Text(tr("Pulszonen", "Heart rate zones"), style = MaterialTheme.typography.labelLarge)
            Text(
                tr("< 60 · 60–70 · 70–80 · 80–90 · > 90 % der max. Herzfrequenz (~$maxHr\u00A0bpm = 220 − Alter)",
                    "< 60 · 60–70 · 70–80 · 80–90 · > 90 % of max heart rate (~$maxHr\u00A0bpm = 220 − age)"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            HorizontalBars(zones.mapIndexed { i, z -> z to minutes[i].toDouble() }) { "${it.toInt()}\u00A0min" }
        }
        val p = store.profile
        if (!kcalFromHr && (p.sex == null || p.birthYear == null)) Text(
            tr("Tipp: Mit Geschlecht und Geburtsjahr im Profil (Einstellungen) berechnet die App die kcal aus dem Puls.",
                "Tip: with sex and birth year in your profile (settings) the app calculates calories from heart rate."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Karte „Puls pro Satz“: je Übung und Satz Spitze → 1 min später (Erholung) und Puls vor dem nächsten Satz;
 * ⚠ = vor dem nächsten Satz nicht einmal halb zurück zur Ausgangslage (Pause evtl. zu kurz).
 */
@Composable
fun SetHeartCard(items: List<SetHeart>) {
    val warn = MaterialTheme.colorScheme.error
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val drops = items.mapNotNull { it.drop60 }
    ChartCard(
        tr("❤ Puls pro Satz", "❤ Heart rate per set"),
        tr("Spitze → 1 min später · vor dem nächsten Satz", "Peak → 1 min later · before the next set")
    ) {
        // Nach Übung gruppiert, in der Reihenfolge des Trainings
        items.groupBy { it.set.exercise }.forEach { (exercise, list) ->
            Text(exName(exercise), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            list.forEach { h ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(h.label, style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.width(28.dp))
                    Text(
                        "${h.peak}" + (h.after60?.let { " → $it (−${h.peak - it})" } ?: "") + " bpm",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)
                    )
                    h.beforeNext?.let {
                        Text(
                            (if (h.recovered == false) "⚠ " else "") + tr("vor nächstem: $it", "before next: $it"),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (h.recovered == false) warn else muted
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (drops.isNotEmpty()) {
            val avg = Math.round(drops.average()).toInt()
            Text(
                tr("Ø Erholung 1 min nach dem Satz: −$avg\u00A0bpm", "Avg recovery 1 min after the set: −$avg\u00A0bpm") +
                    tr(" (über 12 normal, ab 20 gut trainiert)", " (above 12 normal, 20+ well trained)"),
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (items.any { it.recovered == false }) Text(
            tr("⚠ = Puls vor dem nächsten Satz noch nicht einmal halb gesunken – die Pause war evtl. zu kurz.",
                "⚠ = heart rate hadn't even dropped halfway before the next set – the rest may have been too short."),
            style = MaterialTheme.typography.bodySmall, color = muted
        )
    }
}
