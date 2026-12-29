package com.example.gymtracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import java.util.Calendar
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat

// ---------- Kalender ----------

/** Tag als Zahl JJJJMMTT (z. B. 20261118) – praktisch zum Gruppieren und Vergleichen. */
fun dayKey(t: Long): Int {
    val c = nowCal().apply { timeInMillis = t }
    return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
}

/** Monat als fortlaufende Zahl (Jahr * 12 + Monat 0–11), damit ‹ › einfach ±1 rechnen kann. */
fun monthIndex(t: Long): Int {
    val c = nowCal().apply { timeInMillis = t }
    return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)
}

/** Grün = komplett, Gelb = mindestens die Hälfte, Rot = weniger. */
@Composable
fun completionColor(p: Float): Color = when {
    p >= 0.999f -> MaterialTheme.colorScheme.secondary
    p >= 0.5f -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.error
}

/** Fortschrittsring (Kreisbogen ab 12 Uhr im Uhrzeigersinn) mit optionalem Inhalt in der Mitte. */
@Composable
fun CompletionRing(progress: Float, modifier: Modifier = Modifier, color: Color = completionColor(progress), content: @Composable () -> Unit = {}) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.11f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(color.copy(alpha = 0.2f), 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            drawArc(
                color, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        content()
    }
}

/** Ring mit Prozentzahl in der Mitte. */
@Composable
fun PercentRing(progress: Float, modifier: Modifier = Modifier, color: Color = completionColor(progress)) {
    CompletionRing(progress, modifier, color) {
        Text(
            "${Math.round(progress * 100)}%",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SessionHistoryCard(t: TrainingSession, stats: SessionStats, onOpen: (Long) -> Unit) {
    val hasTargets = t.id >= 0 && t.workoutId != FREE_WORKOUT_ID && stats.total > 0
    val details = listOfNotNull(
        if (t.id < 0) plural(stats.results.size, tr("Übung", "exercise"), tr("Übungen", "exercises")) else fmtDuration(t.end - t.start),
        plural(stats.sets, tr("Satz", "set"), tr("Sätze", "sets")),
        if (stats.volume > 0) fmtVol(stats.volume) else null,
        stats.kcal?.let { "🔥 " + fmtKcal(it) + " kcal" }
    )
    Card(onClick = { onOpen(t.id) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PercentRing(stats.completion, Modifier.size(56.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (t.id < 0) fmtDate(t.start) else fmtDateTime(t.start),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(t.workoutName, style = MaterialTheme.typography.titleMedium)
                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (hasTargets || stats.records > 0) Text(listOfNotNull(
                    if (hasTargets) "${stats.done}/${stats.total} " + tr("Ziel-Sätze", "target sets") else null,
                    if (stats.records > 0) "🏆 ${stats.records}" else null
                ).joinToString(" · "), style = MaterialTheme.typography.labelMedium)
            }
            AppIcon(Ico.CHEVRON, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Tab „Kalender“: Monatsansicht mit Trainingstagen und Details zum gewählten Tag. */
@Composable
fun CalendarTab(
    store: GymStore,
    modifier: Modifier,
    month: Int,
    onMonth: (Int) -> Unit,
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    onOpenSession: (Long) -> Unit
) {
    val year = month / 12
    val m = month % 12 // 0 = Januar
    val first = nowCal().apply { clear(); set(year, m, 1) }
    // Wochentag des 1. als Spalte 0–6 mit Montag = 0 (Calendar: Sonntag = 1, Montag = 2 …)
    val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH)
    val todayKey = rememberToday()

    // Daten vorbereiten: gespeicherte Trainings + freie Trainings (Sätze ohne Workout, 1 pro Tag)
    // 0 = ganzer Monat. Nur für den sichtbaren Monat Statistiken laden.
    val monthSessions = allSessions(store).filter { dayKey(it.start) / 100 == year * 100 + m + 1 }.sortedByDescending { it.start }
    val wholeMonth = selectedDay / 100 != year * 100 + m + 1
    val statsBySession = monthSessions.associate { it.id to sessionStats(store, it) }
    val sessionsByDay = monthSessions.groupBy { dayKey(it.start) }
    val plan = CalendarPlan(store, todayKey)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onMonth(month - 1); onSelectDay(0) }) { AppIcon(Ico.CHEVRON, Modifier.size(24.dp).graphicsLayer { scaleX = -1f }) }
                        Text(
                            // "LLLL" = Monatsname in Nominativ („November“), in der App-Sprache
                            SimpleDateFormat("LLLL yyyy", appLocale()).format(first.time),
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onMonth(month + 1); onSelectDay(0) }) { AppIcon(Ico.CHEVRON) }
                    }
                    Row {
                        (1..7).map { weekdayShort(it) }.forEach {
                            Text(
                                it,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val rows = (offset + daysInMonth + 6) / 7
                    Column {
                        for (r in 0 until rows) {
                            Row {
                                for (c in 0 until 7) {
                                    val day = r * 7 + c - offset + 1
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                    ) {
                                        if (day in 1..daysInMonth) {
                                            val key = year * 10000 + (m + 1) * 100 + day
                                            // Bei mehreren Trainings an einem Tag zählt das beste
                                            val best = sessionsByDay[key]?.maxOfOrNull { statsBySession.getValue(it.id).completion }
                                            DayCell(
                                                day = day,
                                                completion = best,
                                                isToday = key == todayKey,
                                                isSelected = key == selectedDay,
                                                onClick = { onSelectDay(if (key == selectedDay) 0 else key) },
                                                plan = plan.mark(key, c + 1)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp))
                .clickable { onSelectDay(0) }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (monthSessions.isEmpty()) {
                    Text(tr("Keine Trainingseinheiten in diesem Monat", "No workouts this month"))
                } else {
                    val avg = statsBySession.values.map { it.completion }.average().toFloat()
                    val kcal = statsBySession.values.mapNotNull { it.kcal }.sum()
                    PercentRing(avg, Modifier.size(52.dp))
                    Column(Modifier.weight(1f)) {
                        Text(plural(monthSessions.size, tr("Training", "Workout"), tr("Trainings", "Workouts")) +
                            " · " + plural(sessionsByDay.size, tr("Tag", "day"), tr("Tage", "days")), style = MaterialTheme.typography.titleMedium)
                        Text("Ø " + Math.round(avg * 100) + " % " + tr("Ziel-Sätze", "Target sets") +
                            (if (kcal > 0) " · 🔥 ~" + fmtKcal(kcal) + " kcal" else ""), style = MaterialTheme.typography.bodySmall)
                    }
                    AppIcon(Ico.LIST)
                }
            }
        }

        // Legende (Erklärung zum Prozentwert hinter ⓘ)
        item {
            var info by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1f to "100 %", 0.5f to "≥ 50 %", 0.25f to "< 50 %").forEach { (p, label) ->
                            CompletionRing(p, Modifier.size(16.dp))
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (plan.hasDays) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlanDot(PlanMark.PLANNED); Text(tr("geplant", "planned"), style = MaterialTheme.typography.labelSmall)
                        PlanDot(PlanMark.MISSED); Text(tr("verpasst", "missed"), style = MaterialTheme.typography.labelSmall)
                    }
                }
                IconAction(Ico.INFO, onClick = { info = !info }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (info) Text(
                tr(
                    "Prozent = erledigte Ziel-Sätze. Sätze ohne gestartetes Workout zählen als freies Training mit 100 %. Punkte = Trainingstage laut Plan (verpasst nur in der laufenden Woche).",
                    "Percent = target sets done. Sets logged without starting a workout count as a free workout with 100 %. Dots = planned training days (missed only in the current week)."
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (wholeMonth) tr("Letzte Trainingseinheiten", "Recent sessions") else
                    SimpleDateFormat(if (dateDots) "EEEE, dd.MM.yyyy" else "EEEE, dd/MM/yyyy", appLocale()).format(timeForDay(selectedDay)),
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (!wholeMonth) TextButton(onClick = { onSelectDay(0) }) { Text(tr("Monat", "Month")) }
                if (selectedDay != todayKey) TextButton(onClick = {
                    onMonth(monthIndex(timeForDay(todayKey))); onSelectDay(todayKey)
                }) { Text(tr("Heute", "Today")) }
            }
        }
        val visible = if (wholeMonth) monthSessions else sessionsByDay[selectedDay].orEmpty().sortedBy { it.start }
        if (!wholeMonth && visible.isEmpty()) item {
            StatusNotice(tr("Kein Training an diesem Tag.", "No workout on this day."), Ico.CALENDAR)
        }
        items(visible, key = { it.id }) { t ->
            SessionHistoryCard(t, statsBySession.getValue(t.id), onOpenSession)
        }
    }
}

/** Markierung eines Kalendertags laut Trainingsplan */
enum class PlanMark { NONE, PLANNED, MISSED }

/** Gleiche Markierungen im Monat und in der Wochenleiste. 1 = Montag. */
class CalendarPlan(store: GymStore, private val today: Int) {
    private val days = store.workouts.filter { it.exercises.isNotEmpty() }.flatMap { it.days }.toSet()
    private val skipped = store.skippedDays()
    private val monday = startOfWeek(timeForDay(today))
    private val since = dayKey(monday)
    private val paused = monday in pauseWeeks(store)
    val hasDays get() = days.isNotEmpty()

    fun mark(key: Int, weekday: Int): PlanMark = when {
        weekday !in days || key in skipped -> PlanMark.NONE
        key >= today -> PlanMark.PLANNED
        key >= since && !paused -> PlanMark.MISSED
        else -> PlanMark.NONE
    }
}

@Composable
fun PlanDot(mark: PlanMark, modifier: Modifier = Modifier, selected: Boolean = false) {
    if (mark == PlanMark.NONE) return
    // geplant = gefüllter Punkt, verpasst = roter Ring (unterscheidbar auch ohne Farbsehen)
    val base = modifier.size(7.dp).clip(CircleShape)
    Box(
        if (mark == PlanMark.PLANNED) base.background(if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
        else base.border(1.5.dp, MaterialTheme.colorScheme.error, CircleShape)
    )
}

@Composable
fun DayCell(
    day: Int,
    completion: Float?,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    plan: PlanMark = PlanMark.NONE
) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(2.dp)
            .clip(CircleShape)
            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (completion != null) CompletionRing(completion, Modifier.fillMaxSize().padding(3.dp))
        Text(
            day.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday || completion != null) FontWeight.Bold else FontWeight.Normal,
            color = when {
                isSelected -> MaterialTheme.colorScheme.onPrimary
                isToday -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
        // Plan-Punkt unter der Zahl (nur ohne Training an dem Tag)
        if (completion == null) PlanDot(plan, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), isSelected)
    }
}


