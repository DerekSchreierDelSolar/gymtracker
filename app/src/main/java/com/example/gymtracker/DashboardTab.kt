package com.example.gymtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import java.util.Calendar
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// ---------- Tab „Übersicht“ (Dashboard) ----------

/** Ein neuer Rekord: Übung, Satz, an dem er aufgestellt wurde. */
data class RecordEvent(val exercise: String, val set: GymSet, val gain: Double)

/**
 * Alle Rekorde chronologisch: Ein Trainingstag ist ein Rekord, wenn sein bester Wert
 * (Gewicht bzw. Dauer) alles davor übertrifft. Der allererste Tag zählt nicht.
 */
fun recordEvents(store: GymStore): List<RecordEvent> = store.memo("recordEvents") {
    val events = mutableListOf<RecordEvent>()
    store.sets.top().groupBy { it.exercise }.forEach { (name, list) -> // ohne Aufwärm-/Drop-Sätze
        if (store.groupOf(name).isStretch) return@forEach // Dehnen & Mobilität: keine Rekorde (Roadmap 53)
        val byTime = store.groupOf(name).isCardio || isTimed(name)
        val metric: (GymSet) -> Double = if (byTime) { s -> s.reps.toDouble() } else { s -> s.weight }
        var best: Double? = null
        list.sortedBy { it.time }.groupBy { dayKey(it.time) }.values.forEach { day ->
            val top = day.maxBy(metric)
            val prev = best
            if (prev != null && metric(top) > prev) events.add(RecordEvent(name, top, metric(top) - prev))
            if (prev == null || metric(top) > prev) best = metric(top)
        }
    }
    events.sortedByDescending { it.set.time }
}

/**
 * Nächstes Workout nach dem zuletzt trainierten: das folgende in der Liste mit mindestens einer Übung
 * (nach dem letzten wieder das erste). Noch nie trainiert oder Workout gelöscht → das erste.
 */
fun nextWorkoutAfter(workouts: List<Workout>, lastId: Long?): Workout? {
    val i = workouts.indexOfFirst { it.id == lastId }
    if (i < 0) return workouts.firstOrNull()
    return (1..workouts.size).map { workouts[(i + it) % workouts.size] }.firstOrNull { it.exercises.isNotEmpty() }
        ?: workouts[i]
}

/** Serie: Wochen in Folge (inkl. Joker-Wochen); `jokers` = davon per Joker überbrückt, `lastJoker` = Woche des jüngsten Jokers. */
data class Streak(val weeks: Int, val jokers: Int, val lastJoker: Long?)

private fun monthOf(t: Long): Int = nowCal().apply { timeInMillis = t }.let { it.get(Calendar.YEAR) * 12 + it.get(Calendar.MONTH) }

/**
 * Serie ab Woche `from` rückwärts (Roadmap Schritt 8, „Serie ohne Angst“). Joker: pro Kalendermonat (des Wochen-Montags)
 * überbrückt eine Woche ohne Training die Serie, wenn die Woche davor trainiert wurde – also nur einzelne Lücken.
 * Joker-Wochen zählen mit. Pausen-Wochen (`paused`, Pause.kt) ohne Training werden übersprungen: Serie bricht nicht, wächst nicht.
 * Web: streakFrom in stats.js.
 */
fun streakFrom(weeks: Set<Long>, from: Long, paused: Set<Long> = emptySet()): Streak {
    var w = from
    var n = 0
    var jokers = 0
    var last: Long? = null
    val used = mutableSetOf<Int>()
    while (true) {
        if (w in weeks) n++
        else if (w in paused) Unit // Pause (Urlaub/krank): weder zählen noch abbrechen
        else if (monthOf(w) !in used && previousWeek(w) in weeks) { used += monthOf(w); jokers++; n++; if (last == null) last = w }
        else break
        w = previousWeek(w)
    }
    return Streak(n, jokers, last)
}

/** Aktuelle Serie (die laufende Woche zählt, wenn schon trainiert; sonst endet sie nicht sofort). */
fun weekStreakInfo(store: GymStore): Streak {
    val weeks = goalSessions(store).map { startOfWeek(it.start) }.toSet()
    var w = startOfWeek()
    if (w !in weeks) w = previousWeek(w)
    return streakFrom(weeks, w, pauseWeeks(store))
}

fun weekStreak(store: GymStore): Int = weekStreakInfo(store).weeks

fun previousWeek(weekStart: Long): Long =
    nowCal().apply { timeInMillis = weekStart; add(Calendar.DAY_OF_MONTH, -7) }.timeInMillis

/** Volumen (kg × Wdh.) pro Woche für die letzten `count` Wochen, älteste zuerst. */
fun weeklyVolumes(store: GymStore, count: Int): List<Pair<Long, Double>> {
    val starts = generateSequence(startOfWeek()) { previousWeek(it) }.take(count).toList().reversed()
    val strength = store.sets.filter { it.isWork && !store.groupOf(it.exercise).isCardio && !isTimed(it.exercise) }
    return starts.map { ws ->
        val we = nowCal().apply { timeInMillis = ws; add(Calendar.DAY_OF_MONTH, 7) }.timeInMillis
        ws to strength.filter { it.time in ws until we }.sumOf { it.weight * it.reps }
    }
}

/**
 * Geschätzter Verbrauch (kcal) pro Woche für die letzten `count` Wochen, älteste zuerst (alle Trainings inkl. freier).
 * null, wenn es noch kein Körpergewicht gibt (dann ist keine Schätzung möglich).
 */
fun weeklyKcal(store: GymStore, count: Int): List<Pair<Long, Double>>? {
    if (store.weights.isEmpty()) return null
    val starts = generateSequence(startOfWeek()) { previousWeek(it) }.take(count).toList().reversed()
    val sessions = allSessions(store)
    return starts.map { ws ->
        val we = nowCal().apply { timeInMillis = ws; add(Calendar.DAY_OF_MONTH, 7) }.timeInMillis
        ws to sessions.filter { it.start in ws until we }.sumOf { sessionStats(store, it).kcal ?: 0 }.toDouble()
    }
}

@Composable
fun DashboardTab(
    store: GymStore,
    modifier: Modifier,
    onStartWorkout: (Long) -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenSession: (Long) -> Unit,
    onGoTo: (Int) -> Unit,
    onCalendarDay: (Int) -> Unit,
    onNewWorkout: () -> Unit = { onGoTo(1) },
    onNutrition: () -> Unit = { onGoTo(3) },
    /** Übung öffnen (Reiter Fortschritt), z. B. aus dem Rückblick */
    onOpenExercise: (String) -> Unit = {},
    /** „Startseite anpassen“ öffnen (Einstellungen, HomeCards.kt) */
    onCustomize: () -> Unit = {}
) {
    val sessions = allSessions(store)
    val today = rememberToday()
    val weekStart = startOfWeek(timeForDay(today))
    val end = nowCal().apply { timeInMillis = weekStart; add(Calendar.DAY_OF_MONTH, 7) }.timeInMillis
    val weekSessions = sessions.filter { it.start in weekStart until end }
    val weekStats = weekSessions.map { sessionStats(store, it) }
    // fürs Wochenziel zählen reine Dehn-Einheiten nicht (Roadmap 53)
    val goalWeek = goalSessions(store).count { it.start in weekStart until end }
    val streakInfo = weekStreakInfo(store)
    val streak = streakInfo.weeks
    // Joker in den letzten 2 Wochen eingesetzt → in der Karte erwähnen
    val jokerRecent = streakInfo.lastJoker?.let { it >= previousWeek(previousWeek(weekStart)) } == true
    val goal = store.weeklyGoal
    val pause = store.activePause // Pause-Modus (Pause.kt)
    var editGoal by remember { mutableStateOf(false) }
    // Zeitraum für „Trainierte Muskeln“ und „Sätze pro Muskelgruppe“
    var period by rememberSaveable { mutableStateOf(StatPeriod.WEEK) }

    // Schnellstart: mit Trainingsplan „Heute dran“ bzw. das nächste geplante Workout, sonst „Weiter mit“
    // = das Workout NACH dem zuletzt trainierten (Reihenfolge der Workout-Liste, am Ende wieder vorn)
    val lastSession = store.sessions.maxByOrNull { it.start }
    val pick = planPick(store)
    val nextWorkout = pick?.workout ?: continueWith(store, lastSession?.workoutId) // heute übersprungene ausgelassen (Skip.kt)
    // Überspringen nur für heute: „Heute dran“ oder „Weiter mit“ (nicht „Morgen dran“/„Als Nächstes“)
    val canSkip = nextWorkout != null && (pick == null || dueToday(store)?.id == nextWorkout.id)
    val skippedLine = skippedText(store)
    val nextTitle = pick?.title ?: tr("Weiter mit", "Continue with")

    // Startseite aus Bausteinen (Roadmap 70, HomeCards.kt): jede Karte unter ihrer ID, angezeigt in der gespeicherten
    // Reihenfolge (store.homeCards). Karten mit Bedingung (Erholung, Ernährung …) fehlen einfach, wenn sie nicht passen.
    val cards = HashMap<HomeCardId, @Composable () -> Unit>()
    // Wochenziel + Serie
    cards[HomeCardId.WEEK_GOAL] = {
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()
                .clickable { editGoal = true; Hints.used(Hints.WEEK_GOAL) }
                .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val progress = (goalWeek.toFloat() / goal).coerceAtMost(1f)
                PercentRing(progress, Modifier.size(66.dp),
                    if (progress >= 1f) completionColor(1f) else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Wochenziel", "Weekly goal"), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (pause != null) {
                        // Pause-Modus: statt „0 von 3“ beruhigen – die Serie ist sicher
                        Text(tr("⏸ Pause", "⏸ On a break"), style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (streak > 0) "🔥 " + plural(streak, tr("Woche", "week"), tr("Wochen", "weeks")).let { tr("Deine Serie von $it ist sicher", "Your streak of $it is safe") }
                            else tr("Erhol dich gut!", "Rest well!"),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(pauseSince(pause), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { store.endPause() }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Text(tr("Weiter trainieren", "Back to training"))
                        }
                    } else {
                    Text(
                        // Ziel erreicht/übertroffen → nicht „5 von 3“, sondern „5 Trainings ✓“ (Ziel steht darunter)
                        if (goalWeek >= goal) plural(goalWeek, tr("Training", "workout"), tr("Trainings", "workouts")) + " ✓"
                        else tr("$goalWeek von $goal Trainings", "$goalWeek of $goal workouts"),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        if (streak > 0) "🔥 " + plural(streak, tr("Woche", "week"), tr("Wochen", "weeks")).let { tr("$it in Folge", "$it in a row") } + (if (jokerRecent) tr(" · 🃏 Joker hat sie gerettet", " · 🃏 saved by a joker") else "") else tr("Starte deine Serie!", "Start your streak!"),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    // Trainingsblock (Cycle.kt)
                    cycleLine(store)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                    // „tippen zum Ändern“ nur, bis das Ziel einmal geöffnet wurde (Hints)
                    val hint = Hints.show(Hints.WEEK_GOAL)
                    if (hint || goalWeek >= goal) Text(
                        if (goalWeek >= goal) tr("Ziel $goal/Woche", "Goal $goal/week") + (if (hint) tr(" · tippen zum Ändern", " · tap to change") else "")
                        else tr("Tippen, um das Ziel zu ändern", "Tap to change goal"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            WeekStrip(store, today, dayKey(weekStart), weekSessions.map { dayKey(it.start) }.toSet(), onCalendarDay)
            Row(Modifier.fillMaxWidth().padding(10.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                .padding(vertical = 8.dp)) {
                val kcal = weekStats.mapNotNull { it.kcal }.sum()
                WeekStat(tr("Sätze", "Sets"), weekStats.sumOf { it.sets }.toString(), Modifier.weight(1f), Explain.sets(ExplainScope.WEEK))
                WeekStat(tr("Volumen", "Volume"), "${fmtVol(weekStats.sumOf { it.volume })}", Modifier.weight(1f), Explain.volume(ExplainScope.WEEK))
                WeekStat("kcal", if (kcal > 0) "~${fmtKcal(kcal)}" else "–", Modifier.weight(1f),
                    Explain.kcal(store, null, nowMs(), ExplainScope.WEEK))
            }
        }
    }

    // Erholungs-Check (Recovery.kt, nur mit Health Connect und Daten von heute)
    if (Recovery.rating() != null) cards[HomeCardId.RECOVERY] = { RecoveryCard() }

    // Weiter mit … (Schnellstart)
    cards[HomeCardId.QUICK_START] = {
        if (nextWorkout != null) {
            Card(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onOpenWorkout(nextWorkout.id) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                val palette = MaterialTheme.colorScheme
                Column(
                    Modifier.fillMaxWidth().background(
                        Brush.linearGradient(listOf(palette.primaryContainer, palette.surfaceContainerHighest))
                    ).padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    // Training überspringen (Roadmap 63)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(nextTitle, Modifier.weight(1f).padding(end = 6.dp), style = MaterialTheme.typography.labelLarge, color = palette.primary)
                        if (canSkip) TextButton(
                            onClick = {
                                val w = nextWorkout
                                store.skipToday(w.id)
                                Undo.show(tr("„${w.name}“ übersprungen", "Skipped \"${w.name}\"")) { store.unskipToday(w.id) }
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp)
                        ) { Text(tr("⏭ Überspringen", "⏭ Skip"), color = MaterialTheme.colorScheme.onPrimaryContainer) }
                    }
                    Text(nextWorkout.name, style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(vertical = 3.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    val last = store.sessionsFor(nextWorkout.id).firstOrNull()
                    Text(
                        plural(nextWorkout.exercises.size, tr("Übung", "exercise"), tr("Übungen", "exercises")) +
                            (workoutDuration(store, nextWorkout)?.let { " · " + fmtWorkoutDuration(it) } ?: "") +
                            (last?.let { tr(" · zuletzt ", " · last ") + fmtDate(it.start) } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    // Vorfreude statt Pflicht: Vorschlag fürs heutige Training (Morning.kt)
                    anticipation(store, nextWorkout, today = pick == null || dueToday(store)?.id == nextWorkout.id)?.let {
                        Text("💡 $it", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(top = 4.dp))
                    }
                    // Heute schon übersprungen → anzeigen, antippen = zurücknehmen
                    skippedLine?.let {
                        Text(
                            it + tr(" · rückgängig", " · undo"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.clip(MaterialTheme.shapes.small).clickable { store.unskipToday() }.padding(vertical = 4.dp)
                        )
                    }
                    if (nextWorkout.exercises.isNotEmpty()) {
                        Button(
                            onClick = { onStartWorkout(nextWorkout.id) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small
                        ) {
                            AppIcon(Ico.PLAY, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Training starten", "Start workout"))
                        }
                    }
                }
            }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(tr("Willkommen! 👋", "Welcome! 👋"), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        tr("So geht's: 1. Workout aus einer Vorlage anlegen · 2. Training starten · 3. Sätze eintragen.", "How it works: 1. Create a workout from a template · 2. Start training · 3. Log your sets."),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onNewWorkout) { Text(tr("Vorlage wählen", "Choose a template")) }
                }
            }
        }
    }

    // Ernährung heute (NutritionScreens.kt) – nur, wenn sie genutzt wird (Ziel gesetzt oder schon etwas eingetragen)
    if (!store.nutritionGoal.isEmpty || store.foodLog.isNotEmpty()) cards[HomeCardId.NUTRITION] = { HomeNutritionCard(store, onNutrition) }

    // Level (Levels.kt) mit Abzeichen-Zeile (Badges.kt) – unter dem Schnellstart, damit der ohne Scrollen sichtbar ist
    cards[HomeCardId.LEVEL] = { LevelCard(store) }

    // Langfristige Ziele (Goals.kt) mit den nächsten Meilensteinen (Milestones.kt)
    cards[HomeCardId.GOALS] = { GoalsCard(store) }

    // Rückblick: letzte Woche bzw. letzter Monat im Vergleich (Review.kt)
    if (store.sets.isNotEmpty()) cards[HomeCardId.REVIEW] = { ReviewCard(store, onOpenExercise) }

    // Muskel-Heatmap (Meerschweinchen), darunter aufklappbar „Sätze pro Muskelgruppe“
    if (store.sets.isNotEmpty()) cards[HomeCardId.MUSCLES] = { MuscleHeatCard(store, period, onPeriod = { period = it }) }

    // Verlauf: Volumen bzw. kcal pro Woche (8 Wochen) in einer Karte mit Umschalter
    val volumes = weeklyVolumes(store, 8)
    val kcalWeeks = weeklyKcal(store, 8)?.takeIf { w -> w.any { it.second > 0 } }
    if (volumes.any { it.second > 0 } || kcalWeeks != null) cards[HomeCardId.TREND] = { TrendCard(volumes, kcalWeeks) }

    // Neueste Rekorde (kompakt in einer Karte)
    val records = recordEvents(store).take(10)
    if (records.isNotEmpty()) cards[HomeCardId.RECORDS] = { RecordsCard(store, records, onOpenExercise) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = screenInset(), top = 8.dp, end = screenInset(), bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ausgeblendete Karten (Roadmap 41) fehlen
        val shown = orderedHomeCards(store.homeCards).filter { it.key !in store.homeHidden }.mapNotNull { id -> cards[id]?.let { id to it } }
        items(shown, key = { it.first.key }) { it.second() }
        // Alles ausgeblendet → Hinweis statt leerer Seite
        if (shown.isEmpty()) item(key = "allHidden") {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(tr("Alle Karten sind ausgeblendet", "All cards are hidden"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("Unter „Startseite anpassen“ kannst du sie wieder einblenden.", "You can show them again under \"Customize home screen\"."),
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onCustomize) { Text(tr("Startseite anpassen", "Customize home screen")) }
                }
            }
        }
        // Unten: Startseite anpassen (Roadmap 41)
        if (shown.isNotEmpty()) item(key = "customize") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = onCustomize) {
                    AppIcon(Ico.SETTINGS, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Startseite anpassen", "Customize home screen"))
                }
            }
        }
    }

    if (editGoal) {
        AppDialog(
            onDismissRequest = { editGoal = false },
            title = { Text(tr("Wochenziel", "Weekly goal")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GoalStepper(tr("$goal × pro Woche", "$goal × per week"), goal > 1, goal < 14,
                        { store.changeWeeklyGoal(goal - 1) }, { store.changeWeeklyGoal(goal + 1) })
                    Text(
                        tr("🔥 Serie = Wochen in Folge mit mindestens einem Training. 🃏 Ein Joker pro Monat überbrückt eine Woche Pause (Urlaub, krank) – die Serie bleibt.",
                            "🔥 Streak = weeks in a row with at least one workout. 🃏 One joker per month bridges a week off (holiday, sick) – the streak stays."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PauseSwitch(store)
                    Text(
                        tr("⏸ Für längere Auszeiten: Die Serie bleibt stehen, Erinnerungen und „verpasst“ ruhen. Endet automatisch mit dem nächsten Training.",
                            "⏸ For longer time off: your streak is frozen, reminders and \"missed\" marks pause. Ends automatically with your next workout."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = { Button(onClick = { editGoal = false }) { Text(tr("Fertig", "Done")) } }
        )
    }
}



/** Sieben Kalendertage, auch über Monats- und Jahresgrenzen hinweg. */
@Composable
private fun WeekStrip(store: GymStore, today: Int, monday: Int, trained: Set<Int>, onOpen: (Int) -> Unit) {
    val plan = CalendarPlan(store, today)
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        for (weekday in 1..7) {
            val day = shiftDay(monday, weekday - 1)
            val mark = plan.mark(day, weekday)
            val current = day == today
            val status = when {
                day in trained -> tr("Training", "Workout")
                mark == PlanMark.PLANNED -> tr("geplant", "planned")
                mark == PlanMark.MISSED -> tr("verpasst", "missed")
                else -> ""
            }
            val description = listOf(weekdayLong(weekday), dayLabel(day), status).filter { it.isNotEmpty() }.joinToString(", ")
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                    .background(if (current) colors.primaryContainer else Color.Transparent)
                    .clickable { onOpen(day) }
                    .clearAndSetSemantics { contentDescription = description }
                    .padding(vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val ink = if (current) colors.onPrimaryContainer else colors.onSurface
                Text(weekdayShort(weekday), style = MaterialTheme.typography.labelSmall,
                    color = if (current) ink else colors.onSurfaceVariant)
                Text((day % 100).toString(), style = MaterialTheme.typography.titleSmall, color = ink)
                Box(Modifier.height(14.dp), contentAlignment = Alignment.Center) {
                    if (day in trained) AppIcon(Ico.CHECK, Modifier.size(14.dp), colors.primary)
                    else PlanDot(mark)
                }
            }
        }
    }
}

@Composable
private fun WeekStat(label: String, value: String, modifier: Modifier, explain: Explanation? = null) {
    var open by remember { mutableStateOf(false) }
    if (open && explain != null) ExplainDialog(explain) { open = false }
    // antippen = Erklärung (Roadmap 84) statt Wochenziel-Dialog
    Column(modifier.then(if (explain != null) Modifier.clickable { open = true } else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Karte „Verlauf“: Volumen bzw. geschätzte kcal pro Woche (8 Wochen), Umschalter nur, wenn es kcal gibt. Web: trendCard (home.js). */
@Composable
private fun TrendCard(volumes: List<Pair<Long, Double>>, kcalWeeks: List<Pair<Long, Double>>?) {
    var showKcal by rememberSaveable { mutableStateOf(false) }
    val kcal = showKcal && kcalWeeks != null || volumes.none { it.second > 0 }
    ChartCard(tr("Verlauf pro Woche", "Weekly trend"),
        if (kcal) tr("Letzte 8 Wochen · geschätzt", "Last 8 weeks · estimated")
        else tr("Letzte 8 Wochen · Säule antippen für den Wert", "Last 8 weeks · tap a bar for its value")) {
        if (kcalWeeks != null && volumes.any { it.second > 0 }) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SegmentChip(tr("Volumen", "Volume"), !kcal, { showKcal = false }, Modifier.weight(1f))
                SegmentChip("🔥 kcal", kcal, { showKcal = true }, Modifier.weight(1f))
            }
        }
        val thisWeek = tr("Diese Woche", "This week")
        if (kcal && kcalWeeks != null) HistoryBars(kcalWeeks.map { it.second }, kcalWeeks.map { fmtWeek(it.first) }, thisWeek) { "~${fmtKcal(it)}\u00A0kcal" }
        else HistoryBars(volumes.map { it.second }, volumes.map { fmtWeek(it.first) }, thisWeek) { fmtVol(it) }
    }
}

/** Karte „Neueste Rekorde“: 3 Zeilen, „Alle anzeigen“ klappt bis 10 auf. Web: recordsCard (home.js). */
@Composable
private fun RecordsCard(store: GymStore, records: List<RecordEvent>, onOpenExercise: (String) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 4.dp)) {
            Text(tr("🏆 Neueste Rekorde", "🏆 Latest records"), style = MaterialTheme.typography.titleMedium)
            (if (all) records else records.take(3)).forEach { r ->
                val g = store.groupOf(r.exercise)
                val gain = when {
                    g.isCardio -> "${r.gain.toInt()} min"
                    isTimed(r.exercise) -> fmtSeconds(r.gain.toInt())
                    else -> fmtKg(r.gain)
                }
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onOpenExercise(r.exercise) }
                    .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExerciseIcon(r.exercise, g, Modifier.size(48.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(exName(r.exercise), style = MaterialTheme.typography.titleSmall)
                        Text(fmtDate(r.set.time), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.widthIn(max = 130.dp), horizontalAlignment = Alignment.End) {
                        Text(fmtSet(r.set, g.isCardio), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                        Text("+$gain", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 3.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.extraSmall)
                                .padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                    AppIcon(Ico.CHEVRON, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (records.size > 3) TextButton(onClick = { all = !all }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(if (all) tr("Weniger anzeigen", "Show less") else tr("Mehr anzeigen (${records.size})", "Show more (${records.size})"))
            }
            if (records.size <= 3) Spacer(Modifier.height(8.dp))
        }
    }
}
