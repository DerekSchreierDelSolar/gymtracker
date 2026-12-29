package com.example.gymtracker

import android.widget.Toast
import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import android.media.AudioAttributes
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize

/**
 * Geführtes Training: eine Übung nach der anderen.
 * Die Sätze werden ganz normal gespeichert – das Training merkt sich nur die Startzeit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingScreen(
    store: GymStore,
    workout: Workout,
    start: Long,
    index: Int,
    onIndex: (Int) -> Unit,
    /** Übung nur für dieses Training tauschen (angezeigte Übung → neue) */
    onSwap: (String, String) -> Unit = { _, _ -> },
    /** Original-Übung, falls die angezeigte eine Alternative ist */
    originalOf: (String) -> String? = { null },
    /** Workout bearbeiten, ohne das Training zu beenden */
    onEdit: () -> Unit = {},
    /** Training ausblenden (läuft weiter, Leiste „Training läuft“ auf den anderen Bildschirmen) */
    onMinimize: () -> Unit = {},
    /** Pause: Endzeitpunkt (null = keine) und Gesamtlänge – liegen in GymApp, damit sie beim Minimieren weiterlaufen */
    restEnd: Long? = null,
    restTotal: Long = 0L,
    onRest: (end: Long?, total: Long) -> Unit = { _, _ -> },
    /** Training beenden; Ende = Zeitpunkt (letzter Satz) oder null = jetzt */
    onFinish: (Long?) -> Unit,
    /** Freies Training (FreeTraining.kt): letzte Seite = „＋ Übung“, Übungen kommen im Training dazu */
    free: Boolean = false,
    onAddExercises: (List<String>) -> Unit = {}
) {
    var confirmEnd by remember { mutableStateOf(false) }
    // Zurück-Taste beendet das Training nicht, sondern minimiert es (Beenden nur über „Beenden“)
    BackHandler { onMinimize() }

    // Stoppuhr: LaunchedEffect startet eine Coroutine, die regelmäßig `nowState` aktualisiert.
    // Sie wird automatisch beendet, wenn der Bildschirm verlassen wird.
    // Weitergegeben wird nur die Lese-Funktion `now`: neu gezeichnet wird dann nur, wer sie aufruft
    // (Dauer in der Kopfzeile, Pausen-Kreis) – nicht der ganze Bildschirm 5× pro Sekunde.
    val nowState = remember { mutableLongStateOf(nowMs()) }
    val now: () -> Long = remember { { nowState.longValue } }
    LaunchedEffect(Unit) {
        while (true) {
            delay(200)
            nowState.longValue = nowMs()
        }
    }

    // Bildschirm während des Trainings anlassen, damit Stoppuhr und Pausen-Timer
    // sichtbar bleiben und die App beim Ablauf der Pause vibrieren darf.
    // DisposableEffect: onDispose läuft, wenn der Trainingsbildschirm verlassen wird.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Pausen-Timer (Ablauf, Vibration, Benachrichtigung): RestTimerEffect in GymApp
    val context = LocalContext.current
    // Ab Android 13 einmalig um Erlaubnis für Benachrichtigungen bitten (für den Pausen-Timer)
    // Vorher kurz erklären, wofür – sonst erscheint der System-Dialog ohne Zusammenhang beim Trainingsstart.
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var explainNotify by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("rest", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false) &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean("asked", true).apply()
            explainNotify = true
        }
    }
    if (explainNotify && Build.VERSION.SDK_INT >= 33) {
        AppDialog(
            symbol = Ico.INFO, scrollMessage = true,
            onDismissRequest = { explainNotify = false },
            title = { Text(tr("Pause als Benachrichtigung", "Rest timer notification")) },
            text = {
                Text(tr(
                    "Damit du die Pause auch siehst, wenn das Handy in der Tasche ist, zeigt GymTracker den Countdown als Benachrichtigung und meldet „Pause vorbei“. Dafür fragt Android gleich nach der Erlaubnis.",
                    "So you can see your rest even with the phone in your pocket, GymTracker shows the countdown as a notification and tells you when the rest is over. Android will ask for permission next."
                ))
            },
            confirmButton = {
                Button(onClick = {
                    explainNotify = false
                    askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text(tr("Weiter", "Continue")) }
            },
            dismissButton = { TextButton(onClick = { explainNotify = false }) { Text(tr("Nicht jetzt", "Not now")) } }
        )
    }
    /** Pause nach einem Satz von `exercise`: eigene Pause der Übung bzw. Standard (Roadmap 28); bei Supersätzen die der letzten Übung */
    fun startRest(exercise: String) {
        val sec = store.restFor(workout, exercise)
        if (sec <= 0) return
        val total = sec * 1000L
        onRest(nowMs() + total, total)
    }

    val n = workout.exercises.size
    val totalSets = workout.exercises.sumOf { store.setsBetween(it, start, Long.MAX_VALUE).count { s -> s.isWork } }
    // Fortschritt wie in der Übersicht: Ziel-Sätze, pro Übung höchstens das Ziel
    val goalTotal = workout.exercises.sumOf { store.targetFor(workout, it) }
    val goalDone = workout.exercises.sumOf {
        minOf(store.setsBetween(it, start, Long.MAX_VALUE).count { s -> s.isWork }, store.targetFor(workout, it))
    }
    // Roadmap 91: mit Wdh.-Schema zählt jeder Satz anteilig (wie der Ring in der Übersicht)
    val goalCredits = workout.exercises.sumOf {
        goalCredit(store.setsBetween(it, start, Long.MAX_VALUE).filter { s -> s.isWork }, store.targetFor(workout, it), store.repSchemeFor(workout, it))
    }
    val goalFraction = goalCompletion(goalCredits, goalTotal, totalSets)
    val goalPercent = Math.round(goalFraction * 100)

    // ----- Wischen zwischen Übungen -----
    // HorizontalPager: eine Seite pro Übung. `index` (aus GymApp) und die Pager-Seite
    // werden in beide Richtungen abgeglichen:
    //  - Buttons/Chips ändern `index` → Pager scrollt animiert dorthin
    //  - Wischen → sobald die Seite eingerastet ist („settled“), wird `index` aktualisiert
    // Freies Training: eine Seite mehr am Ende („＋ Übung“, Index n)
    val pages = if (free) n + 1 else n
    // Anstehender automatischer Wechsel (AutoNext.kt); jede andere Seitenänderung (Wischen, Chips, Knöpfe) bricht ihn ab
    var autoNext by remember { mutableStateOf<AutoNext?>(null) }
    var allDone by remember { mutableStateOf(false) } // Roadmap 80: Dialog „Alle Ziele geschafft“
    LaunchedEffect(index) { autoNext = null }
    val pagerState = rememberPagerState(initialPage = index) { pages }
    val currentOnIndex by rememberUpdatedState(onIndex)
    LaunchedEffect(index) {
        if (pagerState.currentPage != index) pagerState.animateScrollToPage(index)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { currentOnIndex(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                // Pfeil = Training minimieren (läuft weiter), genau wie die Zurück-Taste
                navigationIcon = { IconAction(Ico.BACK, onClick = onMinimize) },
                title = {
                    Column {
                        Text(if (index >= n) workout.name else "${index + 1}/$n · ${workout.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        ElapsedText(start, now)
                    }
                },
                actions = {
                    // Workout während des Trainings anpassen (Übungen hinzufügen/entfernen, Ziel-Sätze) – Training läuft weiter
                    // Freies Training: ＋ springt zur Seite „Übung hinzufügen“
                    if (free) IconAction(Ico.ADD, onClick = { onIndex(n) }) else IconAction(Ico.EDIT, onClick = onEdit)
                    TextButton(onClick = { confirmEnd = true }) { Text(tr("Beenden", "Finish")) }
                }
            )
        },
        bottomBar = {
            Column {
                autoNext?.let { a ->
                    AutoNextBar(a, onDone = {
                        autoNext = null
                        workout.exercises.indexOf(a.target).takeIf { it >= 0 }?.let(onIndex)
                    }, onCancel = { autoNext = null })
                }
                BottomAppBar {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onIndex(index - 1) },
                            enabled = index > 0,
                            modifier = Modifier.weight(1f)
                        ) { Text(tr("‹ Vorherige", "‹ Previous")) }
                        if (index < pages - 1) {
                            Button(onClick = { onIndex(index + 1) }, modifier = Modifier.weight(1f)) {
                                Text(if (index == n - 1 && free) tr("＋ Übung", "＋ Exercise") else tr("Nächste ›", "Next ›"))
                            }
                        } else {
                            Button(onClick = { confirmEnd = true }, modifier = Modifier.weight(1f)) {
                                Text(tr("Training beenden", "Finish workout"))
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        // Edge-to-Edge: das Fenster schrumpft bei offener Tastatur nicht → selbst Platz freihalten,
        // sonst verdeckt die Tastatur die Eingabefelder. consumeWindowInsets: die untere Leiste
        // (Vorherige/Nächste) liegt dann hinter der Tastatur, ihr Platz wird nicht doppelt abgezogen.
        Column(
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .fillMaxSize()
        ) {
            // Fortschrittsbalken (Roadmap 79): erledigte / alle Ziel-Sätze (pro Übung höchstens das Ziel, mit Wdh.-Schema anteilig – 91), ohne Ziele bzw. frei: keiner
            if (goalTotal > 0 && !free) {
                val p by animateFloatAsState(goalFraction, label = "goal")
                val tint = if (goalFraction >= 1f) completionColor(1f) else MaterialTheme.colorScheme.primary
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Ziel-Sätze", "Target sets"), style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(
                        progress = { p }, modifier = Modifier.weight(1f).height(7.dp),
                        color = tint, trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        gapSize = 0.dp, drawStopIndicator = {}
                    )
                    Text("$goalPercent %", style = MaterialTheme.typography.labelLarge, color = tint)
                }
            }
            // Fester Kopf: Fortschritt + Sprungleiste zu allen Übungen (✓ = Ziel erreicht)
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
                // LazyRow statt Row, damit wir automatisch zur aktuellen Übung scrollen können
                val chipState = rememberLazyListState()
                LaunchedEffect(index) { chipState.animateScrollToItem(index) }
                LazyRow(
                    state = chipState,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(workout.exercises) { i, e ->
                        val count = store.setsBetween(e, start, Long.MAX_VALUE).count { it.isWork } // ohne Aufwärmsätze
                        val goal = store.targetFor(workout, e)
                        // ✓ = Ziel erreicht; bei optionalen Übungen: mindestens ein Satz
                        val done = if (goal == 0) count > 0 else count >= goal
                        FilterChip(
                            selected = i == index,
                            onClick = { onIndex(i) },
                            // Stand auf einen Blick: ✓ = Ziel erreicht, sonst „2/4“ (mit Ziel) bzw. „2“ (optional, angefangen)
                            shape = RoundedCornerShape(50),
                            label = { Text(trainingChipLabel(exName(e), count, goal, done), maxLines = 1) }
                        )
                    }
                    if (free) item(key = "add") {
                        FilterChip(selected = index >= n, onClick = { onIndex(n) }, label = { Text(tr("＋ Übung", "＋ Exercise")) })
                    }
                }
            }

            // Wischbarer Bereich: eine Seite pro Übung
            HorizontalPager(
                state = pagerState,
                // Schlüssel der „＋ Übung“-Seite hängt an der Anzahl: kommt eine Übung dazu, bleibt der Pager an der Stelle
                // stehen (= neue Übung) statt der Seite ans Ende zu folgen
                key = { workout.exercises.getOrElse(it) { "＋add_$n" } },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                if (page >= n) {
                    FreeAddPage(
                        store, start, workout.exercises,
                        onAdd = onAddExercises,
                        onOpen = { e -> workout.exercises.indexOf(e).takeIf { it >= 0 }?.let(onIndex) }
                    )
                    return@HorizontalPager
                }
                TrainingExercisePage(
                    store, workout, start,
                    name = workout.exercises[page],
                    now = now, restEnd = restEnd, restTotal = restTotal,
                    onSkipRest = { onRest(null, restTotal); RestTimer.cancel(context) },
                    onAdjustRest = { delta ->
                        val end = restEnd?.plus(delta)
                        if (end != null && end > nowMs()) onRest(end, restTotal + delta)
                        else { onRest(null, restTotal); RestTimer.cancel(context) }
                    },
                    onAdded = {
                        // Supersatz (Supersets.kt): direkt zur nächsten Übung der Gruppe, Pause erst nach der letzten
                        val ex = workout.exercises[page]
                        val warmup = store.setsFor(ex).firstOrNull()?.type == SetType.WARMUP
                        val (next, rest) = supersetNext(store, workout, ex, start, warmup)
                        if (rest) startRest(ex)
                        // Wechsel mit Countdown (AutoNext.kt): Supersatz immer, Satzziel erreicht nur mit Schalter
                        val target = next ?: if (!warmup && store.autoNextOn) goalNext(store, workout, ex, start) else null
                        autoNext = target?.let { AutoNext(it, superset = next != null) }
                        // Letztes Ziel erreicht → einmal fragen, ob Schluss ist (am selben Schalter wie der Auto-Wechsel)
                        if (!warmup && store.autoNextOn && allGoalsJustDone(store, workout, ex, start)) { autoNext = null; allDone = true }
                    },
                    onSwap = { to -> onSwap(workout.exercises[page], to) },
                    onFocusInput = { autoNext = null }, // ins Eingabefeld getippt → hier bleiben
                    original = originalOf(workout.exercises[page])
                )
            }
        }
    }

    if (allDone) AllGoalsDialog(onFinish = { allDone = false; onFinish(null) }, onDismiss = { allDone = false })

    if (confirmEnd) {
        // Letzter Satz > 30 min her → wohl vergessen zu beenden: Ende auf den letzten Satz anbieten (TrainingState.kt)
        val dialogNow = remember { nowMs() } // fester Zeitpunkt beim Öffnen
        val lastSet = remember { forgottenEnd(store, workout.exercises, start, dialogNow) }
        // Verworfen wird nur ganz ohne Satz – auch reine Aufwärmsätze werden gespeichert (finishTraining)
        val anySet = lastSet != null || workout.exercises.any { store.setsBetween(it, start, Long.MAX_VALUE).isNotEmpty() }
        val clock = lastSet?.let { java.text.SimpleDateFormat("HH:mm", appLocale()).format(java.util.Date(it)) }
        AppDialog(
            symbol = Ico.DUMBBELL,
            onDismissRequest = { confirmEnd = false },
            title = { Text(tr("Training beenden?", "Finish workout?")) },
            text = {
                val setsText = plural(totalSets, tr("Satz", "set"), tr("Sätze", "sets")) +
                    tr(" in ", " in ") + fmtDuration((lastSet ?: dialogNow) - start)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        when {
                            !anySet -> tr(
                                "Du hast noch keinen Satz eingetragen – das Training wird verworfen.",
                                "You haven't logged any sets yet – this workout will be discarded."
                            )
                            goalTotal == 0 -> "$setsText."
                            else -> "$setsText – " + tr(
                                "$goalDone von $goalTotal Ziel-Sätzen ($goalPercent\u00A0%).",
                                "$goalDone of $goalTotal target sets ($goalPercent\u00A0%)."
                            )
                        }
                    )
                    if (lastSet != null) Text(
                        tr(
                            "Dein letzter Satz war um $clock (vor ${fmtDuration(dialogNow - lastSet)}). Soll das Training dort enden? Sonst zählen Dauer und kcal bis jetzt.",
                            "Your last set was at $clock (${fmtDuration(dialogNow - lastSet)} ago). End the workout there? Otherwise duration and kcal count until now."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                if (lastSet != null) Row {
                    TextButton(onClick = { confirmEnd = false; onFinish(null) }) { Text(tr("Jetzt", "Now")) }
                    TextButton(onClick = { confirmEnd = false; onFinish(lastSet) }) { Text(tr("Um $clock", "At $clock")) }
                } else Button(onClick = { confirmEnd = false; onFinish(null) }) { Text(tr("Beenden", "Finish")) }
            },
            dismissButton = {
                // Drei Knöpfe: kürzerer Text, damit alles in eine Zeile passt
                TextButton(onClick = { confirmEnd = false }) {
                    Text(if (lastSet != null) tr("Abbrechen", "Cancel") else tr("Weiter trainieren", "Keep training"))
                }
            }
        )
    }
}

@Composable
private fun TrainingPhoto(name: String, expanded: Boolean, toggle: () -> Unit) {
    Box(
        (if (expanded) Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f) else Modifier.size(64.dp))
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = toggle)
    ) {
        ExerciseImage(name, Modifier.matchParentSize())
        AppIcon(
            Ico.CHEVRON,
            Modifier.align(Alignment.BottomEnd).padding(3.dp).size(20.dp)
                .background(Color.Black.copy(alpha = 0.7f), CircleShape)
                .graphicsLayer { rotationZ = if (expanded) -90f else 90f },
            tint = Color.White
        )
    }
}

/** Inhalt einer Übung im Trainingsmodus (eine Seite im HorizontalPager). */
@Composable
fun TrainingExercisePage(
    store: GymStore,
    workout: Workout,
    start: Long,
    name: String,
    now: () -> Long,
    restEnd: Long?,
    restTotal: Long,
    onSkipRest: () -> Unit,
    onAdjustRest: (Long) -> Unit,
    onAdded: () -> Unit,
    /** Für heute durch eine ähnliche Übung ersetzen */
    onSwap: (String) -> Unit = {},
    /** Original, falls diese Seite schon eine Alternative zeigt */
    original: String? = null,
    /** Fokus kommt in ein Eingabefeld (bricht den automatischen Wechsel ab) */
    onFocusInput: () -> Unit = {}
) {
    val group = store.groupOf(name)
    val cardio = group.isCardio
    val timed = isTimed(name)
    val today = store.setsBetween(name, start, Long.MAX_VALUE)
    val todayWork = today.count { it.isWork } // Aufwärmsätze zählen nicht fürs Ziel
    val target = store.targetFor(workout, name)
    // Frühere Trainings dieser Übung (vor diesem Training), nach Tag gruppiert, neuester zuerst
    val previousDays = store.setsFor(name).filter { it.time < start }.groupBy { fmtDate(it.time) }
    var showSwap by remember { mutableStateOf(false) }
    var photoOpen by rememberSaveable(name) { mutableStateOf(false) }
    val hasPhoto = hasExerciseImage(name)
    // 🎯-Zeile antippen → Gewicht ins kg-Feld (Roadmap 76)
    var applied by remember(name) { mutableStateOf<Double?>(null) }
    var applyKey by remember(name) { mutableIntStateOf(0) }
    if (showSwap) SwapSheet(store, workout, start, name, original, onPick = { showSwap = false; onSwap(it) }, onDismiss = { showSwap = false })

    LazyColumn(
        modifier = Modifier.fillMaxSize().onFocusChanged { if (it.hasFocus) onFocusInput() },
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Übungsname, rechts ⓘ fürs Wiki
        item {
            if (hasPhoto && photoOpen) {
                Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                    TrainingPhoto(name, true) { photoOpen = false }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (hasPhoto && !photoOpen) {
                    TrainingPhoto(name, false) { photoOpen = true }
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(group.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(exName(name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                WikiButton(name)
                // ⇄ = für heute eine andere Übung machen (Workout bleibt unverändert)
                IconAction(Ico.SWAP, onClick = { showSwap = true }, tint = MaterialTheme.colorScheme.primary)
            }
            if (original != null) Text(
                tr("Heute statt „${exName(original)}“", "Today instead of \"${exName(original)}\""),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            // Sicherheitshinweis bei riskanten Übungen, nur in den ersten Sätzen (Roadmap 44)
            SafetyLine(store, name)
        }

        // Drei Kreise: Wiederholungs-Ziel · Pause · Sätze dieser Übung
        item {
            val goal = repsGoal(store, name, start, store.repSchemeFor(workout, name), todayWork)
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(22.dp))
                .padding(vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    CircleStat(
                        progress = 1f,
                        color = MaterialTheme.colorScheme.primary,
                        value = goal?.first ?: "–",
                        label = goal?.second ?: tr("Wdh.-Ziel", "Rep goal")
                    )
                    RestCircle(store, workout, original ?: name, name, now, restEnd, restTotal, onSkipRest)
                    val reached = target > 0 && todayWork >= target
                    CircleStat(
                        progress = if (target > 0) todayWork.toFloat() / target else if (todayWork > 0) 1f else 0f,
                        color = if (reached) completionColor(1f) else MaterialTheme.colorScheme.primary,
                        value = if (target > 0) "$todayWork/$target" else "$todayWork",
                        label = if (reached) tr("Ziel erreicht ✓", "Goal reached ✓") else tr("Sätze erledigt", "Sets done")
                    )
                }
                if (restEnd != null) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton({ onAdjustRest(-15_000L) }, Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("−15 s") }
                        OutlinedButton(onSkipRest, Modifier.weight(1.6f), contentPadding = PaddingValues(4.dp)) { Text(tr("Überspringen", "Skip")) }
                        FilledTonalButton({ onAdjustRest(15_000L) }, Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("+15 s") }
                    }
                }
            }
        }

        // % vom 1RM (Roadmap 76): Zielgewicht des nächsten Satzes, antippen = ins kg-Feld
        store.loadTarget(workout, name, todayWork, start)?.let { lt ->
            item { LoadTargetLine(lt, onApply = { applied = it; applyKey++ }) }
        }

        // Supersatz-Hinweis (Supersets.kt)
        supersetOf(workout, name)?.let { g -> item { SupersetHint(g, name) } }

        // Nach jedem eingetragenen Satz startet die Pause
        // Übung in diesem Training noch nicht gemacht → erster Satz „Aufwärmen“ (nicht bei Cardio/Zeitübungen)
        item {
            val strength = !store.groupOf(name).isCardio && !isTimed(name)
            SetInput(
                store, name, onAdded = onAdded,
                startWithWarmup = today.isEmpty() && strength,
                weightOverride = applied, weightApplyKey = applyKey,
                since = start,
                defaultWeight = workout.defaultWeights[name]
            )
        }
        item { NoteButton(store, name) }
        item { RecordLine(store.setsFor(name), cardio, timed) }

        // Heutige Sätze (neuester oben)
        if (today.isNotEmpty()) {
            item { Text(tr("Heute", "Today"), style = MaterialTheme.typography.titleMedium) }
            val sorted = today.sortedBy { it.time }
            val labels = setLabels(sorted)
            sorted.indices.reversed().forEach { i ->
                item(key = sorted[i].id) { SetRow(store, sorted[i], labels[i], cardio) }
            }
        }

        // Verlauf: frühere Trainings dieser Übung
        if (previousDays.isEmpty()) item {
            Text(
                tr("Erstes Mal – viel Erfolg!", "First time – good luck!"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        } else item {
            Text(tr("Verlauf", "History"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        }
        previousDays.forEach { (day, daySets) ->
            item(key = "hist_$day") { HistoryDayCard(store, day, daySets, cardio, timed, repeatable = true) }
        }
    }
}

/** Chip-Text im Training: „✓ Name“ (Ziel erreicht), „Name 2/4“, „Name 2“ (optional) bzw. nur „Name“. Web: chipLabel in training.js. */
fun trainingChipLabel(name: String, count: Int, goal: Int, done: Boolean): String = when {
    done -> "✓ $name"
    goal > 0 -> "$name $count/$goal"
    count > 0 -> "$name $count"
    else -> name
}

/**
 * Wiederholungs-Ziel für den ersten Kreis: (Wert, Beschriftung) oder null ohne frühere Trainings.
 * Kraft: wie der 💡-Vorschlag (doppelte Progression) – nach einer Gewichtserhöhung 8, sonst bisher max. + 1.
 * Zeitübung: längste Zeit + 10 s. Cardio: Minuten vom letzten Mal.
 */
fun repsGoal(store: GymStore, name: String, before: Long, scheme: RepScheme? = null, done: Int = 0): Pair<String, String>? {
    // Wdh.-Schema aus dem Workout (Roadmap 29) statt Schätzung; Pyramide = Ziel des aktuellen Satzes
    if (scheme != null) return when (scheme.kind) {
        RepKind.PYRAMID -> {
            val n = done.coerceAtMost(scheme.values.size - 1) + 1
            "${scheme.repsFor(done)}" to tr("Wdh. · Satz $n", "Reps · set $n")
        }
        else -> scheme.short to tr("Wdh.-Ziel", "Rep goal")
    }
    val prev = store.setsFor(name).filter { it.time < before && it.isTop } // ohne Aufwärm-/Drop-Sätze
    val lastDay = prev.firstOrNull()?.let { dayKey(it.time) } ?: return null
    val last = prev.filter { dayKey(it.time) == lastDay }
    if (store.groupOf(name).isCardio) return "${last.sumOf { it.reps }}" to tr("Minuten zuletzt", "Minutes last time")
    if (isTimed(name)) return fmtSeconds(last.maxOf { it.reps } + 10) to tr("Zeit-Ziel", "Time goal")
    return "${estimatedRepGoal(store, name, before)}" to tr("Wdh.-Ziel", "Rep goal") // eindeutig: Ziel für heute
}

/**
 * Schlanker Kreis mit Wert in der Mitte und Beschriftung darunter (Trainingsseite).
 * progress 0..1 = Anteil des Bogens ab 12 Uhr; big = etwas größer (mittlerer Kreis).
 */
/** Laufende Dauer in der Kopfzeile – eigene Funktion, damit nur dieser Text jede 200 ms neu gezeichnet wird. */
@Composable
private fun ElapsedText(start: Long, now: () -> Long) {
    Text(
        "⏱ " + fmtDuration(now() - start),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Pausen-Kreis: Countdown (antippen = überspringen) bzw. Pausenlänge (antippen = ändern). Liest als Einziges die Uhr. */
@Composable
private fun RowScope.RestCircle(
    store: GymStore, workout: Workout,
    /** Name im gespeicherten Workout (bei Tausch das Original) */
    exercise: String,
    /** angezeigte Übung (Schlüssel im Trainings-Workout) */
    shown: String,
    now: () -> Long, restEnd: Long?, restTotal: Long, onSkipRest: () -> Unit
) {
    val context = LocalContext.current
    // Freies Training hat kein gespeichertes Workout → Kreis ändert den Standard (wie bisher)
    val free = workout.id == FREE_WORKOUT_ID
    val own = !free && shown in workout.rests
    val t = now()
    val resting = restEnd != null && restEnd > t
    val restOptions = listOf(0, 60, 90, 120, 180)
    if (resting) {
        CircleStat(
            progress = (restEnd!! - t).toFloat() / restTotal.coerceAtLeast(1),
            color = Color(0xFFE8703A),
            value = fmtDuration(restEnd - t + 999),
            label = tr("Pause", "Rest"),
            big = true,
            onClick = onSkipRest
        )
    } else {
        val sec = store.restFor(workout, shown)
        CircleStat(
            progress = if (sec > 0) 1f else 0f,
            color = MaterialTheme.colorScheme.primary,
            value = if (sec > 0) fmtDuration(sec * 1000L) else tr("Aus", "Off"),
            // „tippen zum Ändern“, bis die Pausenlänge einmal geändert wurde; danach reicht das ✎
            label = if (Hints.show(Hints.REST)) tr("Pause · tippen zum Ändern", "Rest · tap to change")
                else if (own) tr("Pause (Übung) ✎", "Rest (exercise) ✎") else tr("Pause ✎", "Rest ✎"),
            big = true,
            // nächste Pausenlänge (Aus → 1 min → 90 s → 2 min → 3 min → Aus; eigene Länge aus den Einstellungen → nächstgrößere Stufe)
            onClick = {
                Hints.used(Hints.REST)
                val next = restOptions.firstOrNull { it > sec } ?: 0
                if (free) store.setRest(next)
                else {
                    store.setExerciseRest(workout.id, exercise, next)
                    // Einmal erklären: gilt nur für diese Übung (Verhalten bis 1.28: Standard für alle)
                    if (Hints.show(Hints.REST_EXERCISE)) {
                        Hints.used(Hints.REST_EXERCISE)
                        Toast.makeText(context, tr("Gilt nur für diese Übung. Standard: Einstellungen → Pausen-Timer",
                            "Only for this exercise. Default: Settings → Rest timer"), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}

@Composable
private fun RowScope.CircleStat(
    progress: Float,
    color: Color,
    value: String,
    label: String,
    big: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val track = color.copy(alpha = 0.18f)
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), label = "circle")
    val size = if (big) 104.dp else 88.dp
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .widthIn(max = size).fillMaxWidth().aspectRatio(1f)
                .clip(CircleShape)
                .background(color.copy(alpha = if (big) 0.1f else 0f))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                val stroke = (if (big) 7.dp else 5.dp).toPx()
                val inset = stroke / 2
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                if (animated > 0f) drawArc(
                    color, -90f, 360f * animated, false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
            Text(value, Modifier.fillMaxWidth(0.7f), textAlign = TextAlign.Center, maxLines = 1,
                style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = if (big) 22.sp else 16.sp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Pausen-Countdown (unten im Trainingsmodus): großer Ring, der sich im Uhrzeigersinn leert,
 * die Restzeit in der Mitte. In den letzten 3 Sekunden wird der Ring orange und pulsiert.
 */
@Composable
fun RestTimerBar(
    remainingMs: Long,
    totalMs: Long,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onSkip: () -> Unit
) {
    val fraction = if (totalMs > 0) (remainingMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f
    // Weiches Nachlaufen: Der Ring springt nicht in 200-ms-Schritten, sondern gleitet
    val animated by animateFloatAsState(fraction, animationSpec = tween(250), label = "rest")
    val final = remainingMs <= 3_000
    val ringColor = if (final) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)
    // Leichtes Pulsieren in den letzten Sekunden (Größe 100 % ↔ 106 %)
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f, targetValue = if (final) 1.06f else 1f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "pulse"
    )

    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(96.dp)
                    .graphicsLayer { scaleX = pulse; scaleY = pulse },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 8.dp.toPx()
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    // Restzeit als Bogen ab 12 Uhr
                    drawArc(ringColor, -90f, 360f * animated, false, topLeft, arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round))
                }
                // +999: aufrunden, damit „0:01“ bis zum Schluss angezeigt wird statt vorher „0:00“
                Text(
                    fmtDuration(remainingMs + 999),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tr("Pause", "Rest"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    if (final) tr("Gleich geht's weiter …", "Get ready …")
                    else tr("Nächster Satz in ", "Next set in ") + fmtDuration(remainingMs + 999),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onMinus, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("−15 s") }
                    OutlinedButton(onClick = onPlus, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+15 s") }
                }
                TextButton(onClick = onSkip, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text(tr("Überspringen", "Skip"))
                }
            }
        }
    }
}

/** Ganz kurzes Antippen per Vibration (Countdown 3-2-1). */
fun tick(context: Context) {
    val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    if (vibrator == null || !vibrator.hasVibrator()) return
    if (Build.VERSION.SDK_INT >= 26) {
        vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(40)
    }
}

/** Kurzes Doppel-Vibrieren am Ende der Pause. */
fun vibrate(context: Context) {
    val pattern = longArrayOf(0, 300, 150, 300) // Pause, an, aus, an (ms)
    // Ab Android 12 (API 31) über VibratorManager, davor direkt über den Vibrator-Service
    val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    if (vibrator == null || !vibrator.hasVibrator()) return
    // Als „Wecker“-Vibration markieren, damit sie auch im Lautlos-Modus durchkommt.
    // VibrationEffect gibt es erst ab Android 8 (API 26), minSdk ist 24.
    if (Build.VERSION.SDK_INT >= 33) {
        vibrator.vibrate(
            VibrationEffect.createWaveform(pattern, -1),
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
        )
    } else if (Build.VERSION.SDK_INT >= 26) {
        @Suppress("DEPRECATION")
        vibrator.vibrate(
            VibrationEffect.createWaveform(pattern, -1),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        )
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(pattern, -1)
    }
}

/**
 * Blatt „Übung austauschen“: Suche über alle Übungen, ohne Suche die 3 ähnlichsten und alle Kategorien (antippen klappt auf).
 * Übungen, die schon im Training sind, tragen ✓ und sind nicht wählbar. Ist schon getauscht, steht oben „Zurück zu …“.
 * Web: swapSheet in training.js.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwapSheet(
    store: GymStore,
    workout: Workout,
    start: Long,
    name: String,
    original: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var openGroup by rememberSaveable { mutableStateOf<String?>(null) }
    // Grundübung, deren Ausführungen gerade im Blatt stehen (ExerciseVariants.kt)
    var variants by remember { mutableStateOf<PickItem?>(null) }
    val similar = remember(name, store.studioFilterOn) {
        similarExercises(store, original ?: name, exclude = workout.exercises + listOfNotNull(original), limit = 30).filter { it.first != name && store.studioAllows(it.first) }.take(3)
    }
    val all = remember(store.revision) { allExerciseNames(store).filter { store.studioAllows(it) } }
    val hasSets = store.setsBetween(name, start, Long.MAX_VALUE).isNotEmpty()
    val inTraining = { n: String -> n in workout.exercises }

    @Composable
    fun Line(n: String, note: String? = null) {
        val g = store.groupOf(n)
        val used = inTraining(n)
        val last = store.setsFor(n).firstOrNull()
        Row(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(enabled = !used) { onPick(n) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExerciseIcon(n, g, Modifier.size(72.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                NameWithStar(store, n)
                MachineHint(store, n, query)
                val sub = listOfNotNull(
                    if (used) tr("schon im Training", "already in this workout") else note,
                    last?.let { tr("zuletzt ", "last ") + fmtSet(it, g.isCardio) }
                )
                if (sub.isNotEmpty()) Text(
                    sub.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            WikiButton(n)
            if (used) AppIcon(Ico.CHECK, tint = MaterialTheme.colorScheme.primary)
        }
    }

    @Composable
    fun PickLine(p: PickItem) {
        val single = p.single
        if (single != null) Line(single)
        else {
            val n = p.names.count(inTraining)
            VariantGroupRow(store, p, if (n > 0) tr("✓ $n im Training", "✓ $n in this workout") else null, onClick = { variants = p })
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(
            Modifier.fillMaxHeight(0.92f), // feste Höhe: springt beim Tippen nicht
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item(key = "head") {
                Text(tr("Übung austauschen", "Swap exercise"), style = MaterialTheme.typography.titleLarge)
                Text(
                    tr("Gilt nur für dieses Training – dein Workout bleibt gleich.", "Only for this session – your workout stays the same."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasSets) Text(
                    tr("Deine Sätze von heute bei „${exName(name)}“ bleiben gespeichert.", "Today's sets for \"${exName(name)}\" stay saved."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (original != null) OutlinedButton(onClick = { onPick(original) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(tr("Zurück zu „${exName(original)}“", "Back to \"${exName(original)}\""))
                }
            }
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(tr("Übung suchen …", "Search exercises …")) },
                    leadingIcon = { AppIcon(Ico.SEARCH) },
                    trailingIcon = if (query.isNotEmpty()) { { IconAction(Ico.CLOSE, onClick = { query = "" }) } } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
                StudioChip(store)
            }
            if (query.isNotBlank()) {
                val f = ExerciseFilter(query = query)
                val hits = all.filter { f.matches(it, store.groupOf(it)) }.sortedByName { exName(it) }.favoritesFirst(store) { it }
                if (hits.isEmpty()) item { StatusNotice(tr("Keine Übung gefunden.", "No exercise found."), Ico.SEARCH) }
                items(groupVariants(hits, query), key = { "q_" + it.key }) { PickLine(it) }
            } else {
                if (similar.isNotEmpty()) {
                    item(key = "similar") { Text(tr("Ähnliche Übungen", "Similar exercises"), style = MaterialTheme.typography.titleMedium) }
                    items(similar, key = { "s_" + it.first }) { (alt, percent) -> Line(alt, tr("$percent\u00A0% ähnlich", "$percent\u00A0% similar")) }
                }
                item(key = "all") {
                    Text(tr("Alle Übungen", "All exercises"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                }
                MuscleGroup.entries.forEach { g ->
                    val names = all.filter { store.groupOf(it) == g }
                    if (names.isEmpty()) return@forEach
                    item(key = "g_${g.name}") {
                        CategoryRow(g, names.size, 0, onClick = { openGroup = if (openGroup == g.name) null else g.name })
                    }
                    if (openGroup == g.name) items(groupVariants(names.sortedByName { exName(it) }.favoritesFirst(store) { it }), key = { "e_" + it.key }) { PickLine(it) }
                }
            }
        }
    }
    variants?.let { p ->
        VariantSheet(store, p, chosen = inTraining, onPick = { n -> if (!inTraining(n)) onPick(n) }, onDismiss = { variants = null })
    }
}

/**
 * Ablauf der Pause – in GymApp, damit er auch weiterläuft, wenn das Training minimiert ist.
 * LaunchedEffect startet bei jeder Änderung von `restEnd` neu (vorherige Coroutine wird abgebrochen):
 * Benachrichtigung mit Countdown, bei 3-2-1 kurz vibrieren, am Ende Ton/Vibration laut Einstellung (RestAlert.kt) + „Pause vorbei“.
 */
@Composable
fun RestTimerEffect(restEnd: Long?, exercise: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val currentOnDone by rememberUpdatedState(onDone)
    // auch bei Übungswechsel neu: „Danach: …“ in der Benachrichtigung bleibt aktuell (bereits vergangene 3-2-1-Ticks entfallen)
    LaunchedEffect(restEnd, exercise) {
        val end = restEnd ?: return@LaunchedEffect
        RestTimer.show(context, end, exercise)
        for (s in 3 downTo 1) {
            val wait = end - s * 1000L - nowMs()
            if (wait >= 0) { delay(wait); RestAlert.countdownTick(context) }
        }
        delay((end - nowMs()).coerceAtLeast(0))
        if (RestTimer.appVisible) RestAlert.play(context) // Ton/Vibration laut Einstellung (RestAlert.kt)
        RestTimer.done(context) // im Hintergrund: „Pause vorbei“ (meldet dann selbst)
        currentOnDone()
    }
}

/**
 * Leiste „Training läuft · 12:34“, solange das Training minimiert ist (wie ein Mini-Player).
 * Antippen = zurück ins Training. Zeigt auch den Pausen-Countdown.
 */
@Composable
fun TrainingBar(workoutName: String, start: Long, restEnd: Long?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(nowMs()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            now = nowMs()
        }
    }
    Surface(
        onClick = onOpen,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppIcon(Ico.PLAY, Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tr("Training läuft", "Workout in progress") + " · " + fmtDuration(now - start),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(workoutName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val left = restEnd?.let { it - now }
            if (left != null && left > 0) {
                Text(
                    tr("Pause ", "Rest ") + fmtDuration(left + 999),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE8703A)
                )
            }
            AppIcon(Ico.CHEVRON, Modifier.size(20.dp))
        }
    }
}
