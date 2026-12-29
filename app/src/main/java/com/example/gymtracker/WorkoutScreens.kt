package com.example.gymtracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// ---------- Workouts ----------

private fun workoutFacts(store: GymStore, w: Workout): String {
    val targets = w.exercises.sumOf { store.targetFor(w, it) }
    return listOfNotNull(
        plural(w.exercises.size, tr("Übung", "exercise"), tr("Übungen", "exercises")),
        if (targets > 0) plural(targets, tr("Ziel-Satz", "target set"), tr("Ziel-Sätze", "target sets")) else null,
        workoutDuration(store, w)?.let { fmtWorkoutDuration(it) }
    ).joinToString(" · ")
}

/** Tab „Workouts“: Liste aller Workouts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutList(store: GymStore, modifier: Modifier, onOpen: (Long) -> Unit, onNew: () -> Unit, onStart: (Long) -> Unit, onFree: () -> Unit) {
    if (store.workouts.isEmpty()) {
        Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            FreeTrainingCard(store, onFree, onStart = { onStart(FREE_WORKOUT_ID) })
            Spacer(Modifier.height(16.dp))
            StatusNotice(tr(
                    "Noch keine Workouts. Ein Workout fasst mehrere Übungen zusammen, z. B. „Push-Tag“ oder „Beine“.",
                    "No workouts yet. A workout groups several exercises, e.g. \"Push day\" or \"Legs\"."
                ), Ico.LIST)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onNew) { Text(tr("Workout anlegen", "Create workout")) }
        }
        return
    }
    val due = dueToday(store)?.id
    val startLabel = tr("Training starten", "Start workout")
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "free") { FreeTrainingCard(store, onFree, onStart = { onStart(FREE_WORKOUT_ID) }) }
        items(store.workouts, key = { it.id }) { w ->
            val today = w.id == due
            val colors = MaterialTheme.colorScheme
            Card(
                onClick = { onOpen(w.id) }, modifier = Modifier.fillMaxWidth(),
                border = if (today) BorderStroke(1.5.dp, colors.primary) else null
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (w.days.isNotEmpty()) {
                                Text((if (today) tr("Heute dran", "Today") + " · " else "") + daysLabel(w.days),
                                    style = MaterialTheme.typography.labelLarge, color = colors.primary)
                            }
                            Text(w.name, style = MaterialTheme.typography.titleLarge)
                            Text(workoutFacts(store, w), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        if (w.exercises.isNotEmpty()) {
                            FilledIconButton(
                                onClick = { onStart(w.id) },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = if (today) colors.primary else colors.primaryContainer,
                                    contentColor = if (today) colors.onPrimary else colors.onPrimaryContainer
                                ),
                                modifier = Modifier.size(50.dp).semantics { contentDescription = startLabel + " · " + w.name }
                            ) { AppIcon(Ico.PLAY) }
                        } else AppIcon(Ico.CHEVRON, tint = colors.onSurfaceVariant)
                    }
                    if (w.exercises.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            w.exercises.take(4).forEach { name ->
                                ExerciseIcon(name, store.groupOf(name), Modifier.size(44.dp))
                            }
                            if (w.exercises.size > 4) Box(
                                Modifier.size(44.dp).background(colors.surfaceContainer, MaterialTheme.shapes.small),
                                contentAlignment = Alignment.Center
                            ) { Text("+" + (w.exercises.size - 4), style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                    val last = store.sessionsFor(w.id).firstOrNull()
                    if (last != null || w.exercises.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                w.exercises.map { store.groupOf(it) }.distinct().sortedBy { it.ordinal }.forEach {
                                    MuscleIcon(it, Modifier.size(22.dp))
                                }
                            }
                            if (last != null) Text(tr("Zuletzt: ", "Last: ") + fmtDate(last.start),
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Fester Eintrag „Freies Training“ oben in der Workout-Liste (kein echtes Workout, daher nicht löschbar):
 * öffnet FreeTrainingScreen mit allen eigenen Übungen. Web: freeTrainingCard in workout.js.
 */
@Composable
private fun FreeTrainingCard(store: GymStore, onClick: () -> Unit, onStart: () -> Unit) {
    val lastSession = lastFreeSession(store)
    val last = lastSession?.start
    Card(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        val colors = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(colors.primaryContainer, colors.surfaceContainerHighest)))
            .padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) { AppIcon(Ico.DUMBBELL, tint = MaterialTheme.colorScheme.onPrimary) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Freies Training", "Free workout"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    tr("Einzelne Übungen ohne festen Plan", "Single exercises without a fixed plan"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    plural(store.exercises.size, tr("Übung", "exercise"), tr("Übungen", "exercises")) +
                        (last?.let { tr(" · zuletzt ", " · last ") + fmtDate(it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                )
                // Vorschau: was letztes Mal dran war
                lastSession?.exercises?.distinct()?.takeIf { it.isNotEmpty() }?.let { ex ->
                    Text(
                        tr("Zuletzt: ", "Last: ") + ex.take(4).joinToString(", ") { exName(it) } + if (ex.size > 4) " …" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                        maxLines = 2
                    )
                }
            }
            // ▶ startet das freie Training (leer, Übungen kommen im Training dazu)
            FilledIconButton(onClick = onStart, modifier = Modifier.size(52.dp)) { AppIcon(Ico.PLAY) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewWorkoutDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit, onWizard: () -> Unit, onTemplate: (WorkoutTemplate) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    val template = TEMPLATES.getOrNull(selected)
    val colors = MaterialTheme.colorScheme
    val back: () -> Unit = { if (template == null) onDismiss() else selected = -1 }
    val scroll = rememberScrollState()
    AppDialog(
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(),
        onDismissRequest = back,
        title = { Text(template?.label ?: tr("Neues Workout", "New workout")) },
        text = {
            Column(Modifier.verticalScroll(if (template == null) scroll else rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (template != null) {
                    WorkoutPreview(template.exercises)
                } else {
                    OutlinedTextField(name, { name = it }, singleLine = true,
                        label = { Text(tr("Name, z. B. Push-Tag", "Name, e.g. Push day")) },
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    Surface(onClick = onWizard, shape = RoundedCornerShape(16.dp), color = colors.primaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppIcon(Ico.CHAT, tint = colors.primary)
                            Column(Modifier.weight(1f)) {
                                Text(tr("Workout-Assistent", "Workout assistant"), style = MaterialTheme.typography.titleSmall)
                                Text(tr("Muskeln und Geräte wählen", "Choose muscles and equipment"), style = MaterialTheme.typography.bodySmall)
                            }
                            AppIcon(Ico.CHEVRON, Modifier.size(18.dp))
                        }
                    }
                    Text(tr("Vorlage wählen", "Choose a template"), modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.titleSmall, color = colors.primary)
                    TEMPLATES.forEachIndexed { index, t ->
                        Surface(onClick = { selected = index }, shape = RoundedCornerShape(14.dp), color = colors.surfaceContainerHighest) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(t.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                Text(plural(t.exercises.size, tr("Übung", "exercise"), tr("Übungen", "exercises")),
                                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                                AppIcon(Ico.CHEVRON, Modifier.size(16.dp), colors.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (template != null) onTemplate(template) else onCreate(name) },
                enabled = template != null || name.isNotBlank()) { Text(tr("Anlegen", "Create")) }
        },
        dismissButton = { TextButton(onClick = back) { Text(if (template == null) tr("Abbrechen", "Cancel") else tr("Zurück", "Back")) } }
    )
}

@Composable
fun WorkoutPreview(exercises: List<String>) {
    val colors = MaterialTheme.colorScheme
    val sets = exercises.fold(0) { total, name -> total + if (catalogGroup(name)?.isCardio == true) 1 else 3 }
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(colors.primaryContainer, colors.surfaceContainerHigh)),
        RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(plural(exercises.size, tr("Übung", "exercise"), tr("Übungen", "exercises")) + " · " +
            plural(sets, tr("Satz", "set"), tr("Sätze", "sets")), style = MaterialTheme.typography.titleSmall, color = colors.primary)
        exercises.forEachIndexed { i, exercise ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text((i + 1).toString(), Modifier.width(20.dp), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                Text(exName(exercise), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            }
        }
    }
}

/** Ein Workout: seine Übungen als Liste in der festgelegten Reihenfolge (ziehen zum Umsortieren). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    store: GymStore,
    workout: Workout,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onEdit: () -> Unit,
    onStart: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onDuplicate: () -> Unit,
    /** Läuft gerade (minimiert) ein Training mit diesem Workout? → „Training fortsetzen“ */
    running: Boolean = false,
    /** Reiter: 0 = Übungen, 1 = Überblick (Trainingstage, Muskeln, letzte Trainings); Zustand liegt in GymApp */
    tab: Int = 0,
    onTab: (Int) -> Unit = {}
) {
    var confirmDelete by remember { mutableStateOf(false) }


    // ----- Supersatz bilden: Auswahlmodus (Kästchen statt Griff, unten „Verbinden“) -----
    var selecting by rememberSaveable(workout.id) { mutableStateOf(false) }
    var selected by remember(workout.id) { mutableStateOf(setOf<String>()) }
    BackHandler(enabled = selecting) { selecting = false }

    // ----- Reihenfolge ändern: Sortiermodus -----
    // Zeile lange gedrückt halten (SORT_PRESS_MS) → Sortiermodus: alle Zeilen sofort ziehbar, unten Abbrechen / Speichern.
    // Umsortiert wird nur im Entwurf (draft); erst „Speichern“ schreibt ihn ins Workout.
    var sorting by remember(workout.id) { mutableStateOf(false) }
    var draft by remember(workout.id) { mutableStateOf(workout) }
    val shown = if (sorting) draft else workout
    val groups = supersetGroups(shown)

    // ----- Drag & Drop zum Umsortieren (Liste) -----
    val listState = rememberLazyListState()
    val overviewState = rememberLazyListState()
    // Prinzip: Gemerkt wird nur, wo die Zeile beim Greifen stand (dragStart, Bildschirm-Koordinaten der Liste)
    // und wie weit der Finger seitdem gewandert ist (dragDelta). Die Verschiebung der Zeile wird beim Zeichnen
    // aus dem AKTUELLEN Layout berechnet (dragShift) – so bleibt sie unter dem Finger, egal wann Tausch und
    // Neuaufbau passieren (kein Nachrechnen mit veralteten Positionen mehr).
    var dragKey by remember { mutableStateOf<String?>(null) }  // gerade gezogene Übung
    var dragStart by remember { mutableFloatStateOf(0f) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    // Stand beim Greifen: Supersatz-Verbindungen werden immer gegenüber diesem Stand berechnet (movedLinks),
    // sonst würde schon das Vorbeiziehen an einem Supersatz ihn auflösen
    var dragOrigin by remember { mutableStateOf<Workout?>(null) }
    // Loslassen: Zeile gleitet von der Finger-Position an ihren Platz
    var settleKey by remember { mutableStateOf<String?>(null) }
    val settle = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    /** Aktuelle Übungsliste des Entwurfs (die Gesten-Coroutine überdauert Recompositions). */
    fun liveExercises(): List<String> = draft.exercises

    fun startSorting() {
        draft = store.workouts.firstOrNull { it.id == workout.id } ?: workout
        sorting = true
    }

    /** Verschiebung der Zeile gegenüber ihrem Platz im aktuellen Layout. */
    fun dragShift(name: String): Float {
        val cur = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == name } ?: return 0f
        return dragStart + dragDelta - cur.offset
    }

    fun startDrag(name: String) {
        if (selecting || !sorting) return // im Auswahlmodus wird nicht umsortiert
        val cur = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == name } ?: return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        settleKey = null
        dragOrigin = draft
        dragStart = cur.offset.toFloat()
        dragDelta = 0f
        dragKey = name
    }

    /** Überdeckt die gezogene Zeile den Nachbarn zur Hälfte → Plätze tauschen. */
    fun checkSwap(name: String) {
        val origin = dragOrigin ?: return
        val exercises = liveExercises()
        val items = listState.layoutInfo.visibleItemsInfo
        // Erst wieder tauschen, wenn das Layout den letzten Tausch schon zeigt (sonst doppelte/falsche Tausche)
        val shown = items.mapNotNull { it.key as? String }.filter { it in exercises }
        val first = exercises.indexOf(shown.firstOrNull() ?: return)
        if (first < 0 || first + shown.size > exercises.size || exercises.subList(first, first + shown.size) != shown) return
        val cur = items.firstOrNull { it.key == name } ?: return
        val idx = exercises.indexOf(name)
        val top = dragStart + dragDelta
        val below = exercises.getOrNull(idx + 1)?.let { n -> items.firstOrNull { it.key == n } }
        val above = exercises.getOrNull(idx - 1)?.let { n -> items.firstOrNull { it.key == n } }
        val target = when {
            below != null && top + cur.size > below.offset + below.size / 2f -> idx + 1
            above != null && top < above.offset + above.size / 2f -> idx - 1
            else -> return
        }
        val neighbor = exercises[target]
        // LazyColumn hält ihre Position am obersten sichtbaren Eintrag (per key) fest. Wird der getauscht,
        // würde die Liste ihm hinterherscrollen – daher die aktuelle Position ausdrücklich beibehalten.
        val firstIndex = listState.firstVisibleItemIndex
        val firstOffset = listState.firstVisibleItemScrollOffset
        val firstKey = items.firstOrNull()?.key
        val order = exercises.toMutableList().apply { add(target, removeAt(idx)) }
        val from = origin.exercises.indexOf(name)
        val links = if (from < 0) origin.links else movedLinks(origin, from, target)
        draft = draft.copy(exercises = order, links = links)
        if (firstKey == name || firstKey == neighbor) listState.requestScrollToItem(firstIndex, firstOffset)
    }

    fun dragBy(name: String, dy: Float) {
        if (dragKey != name) return
        dragDelta += dy
        checkSwap(name)
    }

    fun endDrag() {
        // onDragCancel kommt auch, wenn Compose die Gesten-Coroutine abbricht (z. B. Bildschirm verlassen),
        // ohne dass gezogen wurde → nur nach echtem Ziehen als „benutzt“ merken
        val name = dragKey ?: return
        val shift = dragShift(name)
        dragKey = null
        dragOrigin = null
        settleKey = name
        scope.launch {
            settle.snapTo(shift)
            settle.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
            settleKey = null
        }
    }

    fun stopSorting(save: Boolean) {
        if (save) {
            if (draft.exercises != workout.exercises || draft.links != workout.links) {
                store.reorderWorkout(workout.id, draft.exercises, draft.links)
                store.saveNow()
            }
            Hints.used(Hints.DRAG)
        }
        // Die Liste hält ihre Position an der obersten sichtbaren Übung fest – nach Abbrechen steht die woanders
        // → Bildschirm-Position beibehalten (der Tipp-Hinweis oben kommt ggf. als Zeile dazu)
        val hint = if (Hints.show(Hints.DRAG)) 1 else 0
        listState.requestScrollToItem(listState.firstVisibleItemIndex + hint, listState.firstVisibleItemScrollOffset)
        dragKey = null
        dragOrigin = null
        sorting = false
    }

    BackHandler(enabled = sorting) { stopSorting(save = false) }
    // Reiter gewechselt → Sortieren abbrechen
    LaunchedEffect(tab) { if (tab != 0 && sorting) stopSorting(save = false) }

    // Auto-Scroll: liegt die gezogene Zeile am oberen/unteren Rand, schiebt eine Schleife (einmal pro Bild)
    // die Liste weiter – je tiefer im Randbereich, desto schneller. LaunchedEffect startet die Schleife,
    // sobald gezogen wird, und bricht sie ab, wenn dragKey wieder null ist.
    val density = LocalDensity.current
    LaunchedEffect(dragKey) {
        val name = dragKey ?: return@LaunchedEffect
        val zone = with(density) { 72.dp.toPx() }
        val maxSpeed = with(density) { 6.dp.toPx() } // Pixel pro Bild
        while (true) {
            withFrameNanos { }
            val info = listState.layoutInfo
            val cur = info.visibleItemsInfo.firstOrNull { it.key == name } ?: continue
            val top = dragStart + dragDelta   // die Zeile bleibt unter dem Finger, auch wenn die Liste scrollt
            val bottom = top + cur.size
            val start = info.viewportStartOffset.toFloat()
            val end = info.viewportEndOffset.toFloat()
            val speed = when {
                top < start + zone -> -maxSpeed * ((start + zone - top) / zone).coerceAtMost(1f)
                bottom > end - zone -> maxSpeed * ((bottom - end + zone) / zone).coerceAtMost(1f)
                else -> 0f
            }
            if (speed == 0f) continue
            // Inhalt wandert unter der Zeile durch → ggf. mit dem Nachbarn tauschen
            if (listState.scrollBy(speed) != 0f) checkSwap(name)
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(workout.name, style = MaterialTheme.typography.headlineSmall) },
                    navigationIcon = { IconAction(Ico.BACK, onClick = onBack) },
                    actions = {
                        IconAction(Ico.COPY, onClick = onDuplicate)
                        IconAction(Ico.DELETE, onClick = { confirmDelete = true })
                    }
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    listOf(tr("Übungen", "Exercises"), tr("Überblick", "Overview")).forEachIndexed { i, label ->
                        Tab(
                            selected = tab == i, onClick = { onTab(i) },
                            text = { Text(label, maxLines = 1) },
                            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        bottomBar = {
            // Sortiermodus: Abbrechen / Speichern fest unten
            if (sorting && tab == 0) Surface(tonalElevation = 3.dp) {
              Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                    tr("Ziehe die Übungen an die gewünschte Stelle.", "Drag the exercises to where you want them."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { stopSorting(save = false) }, modifier = Modifier.weight(1f)) { Text(tr("Abbrechen", "Cancel")) }
                    Button(onClick = { stopSorting(save = true) }, modifier = Modifier.weight(1f)) { Text(tr("Speichern", "Save")) }
                }
              }
            }
            // Auswahlmodus: Abbrechen / Verbinden fest unten
            if (selecting && tab == 0) Surface(tonalElevation = 3.dp) {
              Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                val ordered = workout.exercises.filter { it in selected }
                Text("🔗 " + supersetLabel(selected.size) + " · " +
                    plural(selected.size, tr("Übung", "exercise"), tr("Übungen", "exercises")),
                    style = MaterialTheme.typography.titleSmall)
                if (ordered.size < 2) Text(
                    tr("Tippe die Übungen an, die du abwechselnd machen willst (mind. 2). Sie rücken in der Liste zusammen.",
                        "Tap the exercises you want to alternate (at least 2). They will be moved next to each other."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (ordered.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ordered.forEachIndexed { index, exercise ->
                        InputChip(selected = true, onClick = { selected = selected - exercise },
                            label = { Text("${index + 1} · " + exName(exercise)) },
                            trailingIcon = { AppIcon(Ico.CLOSE, Modifier.size(16.dp)) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { selecting = false }, modifier = Modifier.weight(1f)) { Text(tr("Abbrechen", "Cancel")) }
                    Button(
                        onClick = {
                            store.linkSuperset(workout.id, selected)
                            selecting = false
                        },
                        enabled = selected.size >= 2,
                        modifier = Modifier.weight(1f)
                    ) { Text(tr("Verbinden", "Link")) }
                }
              }
            }
        },
        floatingActionButton = {
            if (workout.exercises.isNotEmpty() && !((selecting || sorting) && tab == 0)) {
                ExtendedFloatingActionButton(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    onClick = onStart,
                    icon = { AppIcon(Ico.PLAY) },
                    text = { Text(if (running) tr("Training fortsetzen", "Resume workout") else tr("Training starten", "Start workout")) },
                    // beim Scrollen nur noch das Symbol → verdeckt keinen Text
                    expanded = (if (tab == 0) listState else overviewState).firstVisibleItemIndex == 0
                )
            }
        }
    ) { padding ->
        val modifier = Modifier
            .padding(padding)
            .fillMaxSize()
        if (tab == 1) {
            WorkoutOverview(store, workout, store.sessionsFor(workout.id), overviewState, modifier, onOpenSession)
        } else if (workout.exercises.isEmpty()) {
            Column(modifier.padding(16.dp)) {
                Text(tr("Dieses Workout hat noch keine Übungen.", "This workout has no exercises yet."))
                Spacer(Modifier.height(8.dp))
                Button(onClick = onEdit) { Text(tr("Übungen auswählen", "Choose exercises")) }
            }
        } else {
            LazyColumn(
                modifier,
                state = listState,
                // unten Platz für den schwebenden Start-Button
                contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(workoutFacts(store, workout), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp))
                }
                // Bedienhinweis nur, bis einmal umsortiert wurde
                if (!selecting && !sorting && Hints.show(Hints.DRAG)) item {
                    Text(
                        tr(
                            "Tipp: Eine Übung lange gedrückt halten, um die Reihenfolge zu ändern.",
                            "Tip: press and hold an exercise to change the order."
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                shown.exercises.forEachIndexed { position, name ->
                // Über einer Gruppe: „🔗 Supersatz · Auflösen“ (beim Ziehen/Auswählen ausgeblendet)
                val group = groups.firstOrNull { it.first() == name }
                if (group != null) item(key = "grp_$name") {
                    if (!sorting && !selecting) SupersetHeader(group.size) {
                        val old = workout.links
                        store.setLinks(workout.id, old - group.toSet())
                        Undo.show(tr("Supersatz aufgelöst", "Superset unlinked")) { store.setLinks(workout.id, old) }
                    }
                }
                item(key = name) {
                    val dragging = name == dragKey
                    val lifted = dragging || name == settleKey
                    // Wichtig: die Modifier-Kette hat immer dieselbe Struktur (nur Werte ändern sich),
                    // sonst würde Compose den pointerInput-Knoten neu anlegen und die Geste abbrechen.
                    WorkoutExerciseRow(
                        store, workout, name, position + 1,
                        onClick = {
                            if (sorting) Unit
                            else if (selecting) selected = if (name in selected) selected - name else selected + name
                            else onOpen(name)
                        },
                        inSuperset = groups.any { name in it },
                        selection = if (selecting) name in selected else null,
                        sorting = sorting,
                        modifier = Modifier
                            // Andere Zeilen gleiten animiert an ihren neuen Platz; die gezogene folgt dem Finger
                            .animateItem(
                                placementSpec = if (lifted) null
                                else spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold)
                            )
                            .zIndex(if (lifted) 1f else 0f)
                            .graphicsLayer {
                                // nur in der Zeichenphase gelesen → Fingerbewegung baut nichts neu auf
                                translationY = when {
                                    dragging -> dragShift(name)
                                    name == settleKey -> settle.value
                                    else -> 0f
                                }
                                val s = if (dragging) 1.02f else 1f
                                scaleX = s; scaleY = s
                                shadowElevation = if (lifted) 24f else 0f
                            }
                            // Eine Geste für beide Fälle (der Schlüssel bleibt gleich, sonst bräche der Wechsel
                            // in den Sortiermodus das laufende Ziehen ab): im Sortiermodus sofort ziehen,
                            // sonst erst lange gedrückt halten → Sortiermodus an und die Zeile gleich mitnehmen
                            .pointerInput(name) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    if (selecting) return@awaitEachGesture
                                    val pointer = if (sorting) {
                                        awaitVerticalSlopEarly(down)
                                    } else if (awaitSlowLongPress(down)) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        startSorting()
                                        down.id
                                    } else null
                                    if (pointer == null) return@awaitEachGesture
                                    startDrag(name)
                                    // im Initial-Pass vor dem Antippen der Zeile und dem Scrollen der Liste verbrauchen
                                    // → kein Öffnen der Übung beim Loslassen, kein Mitscrollen
                                    while (true) {
                                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == pointer } ?: break
                                        if (!c.pressed) { c.consume(); break }
                                        dragBy(name, c.positionChange().y)
                                        c.consume()
                                    }
                                    endDrag()
                                }
                            }
                    )
                }
                }
                // Beschrifteter Knopf statt nur Stift oben: öffnet WorkoutPickerScreen
                if (!selecting && !sorting) item {
                    OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
                        AppIcon(Ico.ADD)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Übungen hinzufügen / bearbeiten", "Add / edit exercises"))
                    }
                }
                // Supersatz bilden → Auswahlmodus (Supersets.kt)
                if (!selecting && !sorting && workout.exercises.size >= 2) item {
                    OutlinedButton(
                        onClick = { selected = emptySet(); selecting = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SUPERSET_COLOR)
                    ) { Text(tr("🔗 Supersatz bilden", "🔗 Create superset")) }
                }
            }
        }
    }

    if (confirmDelete) {
        AppDialog(
            symbol = Ico.DELETE, destructive = true, scrollMessage = true,
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Workout löschen?", "Delete workout?")) },
            text = {
                Text(
                    tr(
                        "„${workout.name}“ wird gelöscht. Die Übungen und ihre Sätze bleiben erhalten.",
                        "\"${workout.name}\" will be deleted. The exercises and their sets are kept."
                    )
                )
            },
            confirmButton = {
                DangerButton(onClick = {
                    confirmDelete = false
                    store.deleteWorkout(workout.id)
                    onBack()
                }) { Text(tr("Löschen", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen", "Cancel")) }
            }
        )
    }
}

/** Reiter „Überblick“ eines Workouts: Trainingstage, beanspruchte Muskeln (Heatmap) und letzte Trainingseinheiten. */
@Composable
private fun WorkoutOverview(
    store: GymStore,
    workout: Workout,
    history: List<TrainingSession>,
    state: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier,
    onOpenSession: (Long) -> Unit
) {
    LazyColumn(
        modifier,
        state = state,
        // unten Platz für den schwebenden Start-Button
        contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(Modifier.fillMaxWidth()) { WorkoutDaysRow(store, workout, Modifier.padding(16.dp)) }
        }
        // Geschätzte Dauer (Roadmap 32)
        workoutDuration(store, workout)?.let { d ->
            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("⏱", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(tr("Dauer", "Duration") + " " + fmtWorkoutDuration(d), style = MaterialTheme.typography.titleMedium)
                            Text(workoutDurationNote(d), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        // Heatmap: welche Muskeln die Übungen dieses Workouts beanspruchen (gewichtet nach Ziel-Sätzen)
        if (workout.exercises.isNotEmpty()) item {
            MuscleHeatCard(
                title = tr("Beanspruchte Muskeln", "Muscles worked"),
                score = workoutRegionScore(workout),
                showSets = false,
                empty = tr("Für diese Übungen sind keine Muskeln hinterlegt.", "No muscles known for these exercises."),
                header = {
                    Text(
                        tr(
                            "Aus den Übungen dieses Workouts, gewichtet nach Ziel-Sätzen (Hilfsmuskel zählt ½).",
                            "From this workout's exercises, weighted by target sets (secondary counts ½)."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
        // Grund- vs. Isolationsübungen (Roadmap 95)
        item { CompoundMixCard(workout) }
        // Bisherige Trainings dieses Workouts
        item {
            Text(
                tr("Letzte Trainingseinheiten", "Recent sessions"),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 12.dp, start = 4.dp)
            )
        }
        if (history.isEmpty()) item {
            Text(
                tr("Mit diesem Workout wurde noch nicht trainiert.", "No sessions with this workout yet."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        items(history, key = { "s_${it.id}" }) { t ->
            SessionHistoryCard(t, sessionStats(store, t), onOpenSession)
        }
    }
}

/** Lange drücken, bis der Sortiermodus startet (länger als der System-Standard von ~0,4 s, damit es nicht versehentlich passiert). */
private const val SORT_PRESS_MS = 700L

/** Wartet, ob der Finger SORT_PRESS_MS liegen bleibt (ohne Bewegung/Loslassen). true = lange gedrückt. */
private suspend fun AwaitPointerEventScope.awaitSlowLongPress(down: PointerInputChange): Boolean {
    val ended = withTimeoutOrNull(SORT_PRESS_MS) {
        while (true) {
            val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!c.pressed || c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
        }
        true
    }
    return ended == null
}

/**
 * Sortiermodus: wartet, bis der Finger senkrecht über die Berührungsschwelle gewandert ist – im Initial-Pass,
 * also bevor die Liste daraus ein Scrollen macht. Rückgabe: Zeiger-ID zum Ziehen, null = losgelassen.
 */
private suspend fun AwaitPointerEventScope.awaitVerticalSlopEarly(down: PointerInputChange): PointerId? {
    var dy = 0f
    while (true) {
        val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return null
        if (!c.pressed) return null
        dy += c.positionChange().y
        if (kotlin.math.abs(dy) > viewConfiguration.touchSlop) { c.consume(); return c.id }
    }
}

/** Eine Übung im Workout als Listenzeile: Bild, Name, letzter Satz + Ziel-Sätze, im Sortiermodus rechts der Griff. */
@Composable
fun WorkoutExerciseRow(
    store: GymStore,
    workout: Workout,
    name: String,
    number: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Teil eines Supersatzes → orangefarbener Rahmen */
    inSuperset: Boolean = false,
    /** Auswahlmodus „Supersatz bilden“: angehakt ja/nein, null = kein Auswahlmodus (Griff) */
    selection: Boolean? = null,
    /** Sortiermodus: Griff zeigen, Ziel-Pille nicht antippbar */
    sorting: Boolean = false
) {
    val group = store.groupOf(name)
    val last = store.setsFor(name).firstOrNull()
    val target = store.targetFor(workout, name)
    var editTarget by remember { mutableStateOf(false) }
    if (editTarget) TargetDialog(store, workout, name) { editTarget = false }
    Card(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        // leicht in der Kategorie-Farbe getönt (wie die Kacheln)
        colors = CardDefaults.cardColors(
            containerColor = group.color.copy(alpha = 0.07f).compositeOver(MaterialTheme.colorScheme.surfaceContainerHigh)
        ),
        border = when {
            selection == true -> androidx.compose.foundation.BorderStroke(2.dp, SUPERSET_COLOR)
            inSuperset && selection == null -> androidx.compose.foundation.BorderStroke(2.dp, SUPERSET_COLOR.copy(alpha = 0.7f))
            else -> null
        }
    ) {
        Row(Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                ExerciseIcon(name, group, Modifier.size(80.dp))
                Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = Color.White,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(exName(name), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    last?.let { tr("Zuletzt ", "Last ") + fmtSet(it, group.isCardio) } ?: group.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                // Ziel oder „optional“ direkt antippbar
                Spacer(Modifier.height(4.dp))
                Surface(
                    onClick = { editTarget = true },
                    enabled = !sorting && selection == null,
                    shape = RoundedCornerShape(12.dp),
                    color = if (target > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = if (target > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Text(
                        targetSummary(store, workout, name) + if (selection == null && !sorting) " ✎" else "",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            if (selection != null) {
                // Auswahlmodus: Kästchen statt Griff (die ganze Zeile ist antippbar)
                Checkbox(
                    checked = selection, onCheckedChange = { onClick() },
                    colors = CheckboxDefaults.colors(checkedColor = SUPERSET_COLOR),
                    modifier = Modifier.padding(end = 4.dp)
                )
            } else if (sorting) {
                // Griff als Zeichen, dass die Zeile ziehbar ist (gezogen wird an der ganzen Zeile)
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    AppIcon(Ico.DRAG, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}

/**
 * Workout bearbeiten: oben die Übungen des Workouts, darunter die Kategorien; Kategorie antippen → ihre Übungen
 * (Katalog + eigene). Antippen öffnet [WorkoutExercisePage] mit Info, Ziel-Sätzen und Hinzufügen/Entfernen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutPickerScreen(store: GymStore, workout: Workout, onBack: () -> Unit) {
    val all = CATALOG.map { it.name } +
        store.customNames.filter { catalogOf(it) == null }
    var filter by remember { mutableStateOf(ExerciseFilter()) }
    val ui = rememberFilterUi(filter, persistentSearch = true)
    // Geöffnete Übung (null = Liste). rememberSaveable: übersteht Drehen; Zurück schließt erst die Seite.
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    // Kategorie antippen = Filter-Chip dieser Kategorie setzen (sichtbar, abwählbar); Zurück wählt ihn wieder ab.
    // Ohne Suche/Filter: Übersicht, sonst direkt alle Treffer.
    var fromCategory by rememberSaveable { mutableStateOf(false) }
    var favsOpen by rememberSaveable { mutableStateOf(false) } // Favoriten-Abschnitt in der Übersicht aufgeklappt
    val group = filter.groups.singleOrNull()
    val overview = !filter.isActive
    val inCategory = fromCategory && filter.groups.isNotEmpty()
    val closeCategory = { fromCategory = false; filter = ExerciseFilter() } // zurück zur Übersicht: auch Gerät/Suche leeren
    val visible = all.filter { filter.matches(it, store.groupOf(it)) && store.studioAllows(it) }
    val listState = rememberLazyListState() // außerhalb des if → Scroll-Position bleibt beim Zurückkehren erhalten

    detail?.let { name ->
        BackHandler { detail = null }
        WorkoutExercisePage(store, workout, name, onBack = { detail = null })
        return
    }
    if (inCategory) BackHandler { closeCategory() }
    // Grundübung, deren Ausführungen gerade im Blatt stehen (ExerciseVariants.kt); Auswahl öffnet die Übungsseite
    var sheetBase by rememberSaveable { mutableStateOf<String?>(null) }
    sheetBase?.let { b ->
        val names = visible.filter { catalogBase(it) == b }.sortedByName { exName(it) }.favoritesFirst(store) { it }
        if (names.size > 1) VariantSheet(
            store, PickItem(b, names),
            chosen = { it in workout.exercises },
            onPick = { detail = it },
            onDismiss = { sheetBase = null },
            detail = { n -> if (n in workout.exercises) targetLabel(store.targetFor(workout, n), store.groupOf(n)) else null }
        )
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(group?.label ?: (tr("Übungen: ", "Exercises: ") + workout.name)) },
            navigationIcon = { IconAction(Ico.BACK, onClick = { if (inCategory) closeCategory() else onBack() }) },
            actions = { FilterActions(ui, filter, { filter = it }) }
        )
    }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            FilterBar(
                filter, { filter = it },
                groups = all.map { store.groupOf(it) }.distinct().sortedBy { it.ordinal },
                equipment = Equipment.entries,
                ui = ui
            )
            StudioChip(store, Modifier.padding(start = 16.dp, top = 4.dp))
            if (visible.isEmpty()) NoFilterResults(onReset = { filter = ExerciseFilter() }, studio = store)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp)
            ) {
                if (overview) {
                    // Übersicht: oben die Übungen des Workouts, darunter die Kategorien zum Hinzufügen
                    if (workout.exercises.isNotEmpty()) {
                        item(key = "h_in") {
                            Text(
                                tr("In diesem Workout", "In this workout") + " (${workout.exercises.size})",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        items(workout.exercises, key = { "in_$it" }) { name -> PickerRow(store, workout, name, onClick = { detail = name }) }
                    }
                    item(key = "h_add") {
                        Column(Modifier.padding(top = if (workout.exercises.isEmpty()) 0.dp else 16.dp, bottom = 8.dp)) {
                            Text(tr("Übung hinzufügen", "Add exercise"), style = MaterialTheme.typography.titleMedium)
                            Text(
                                tr("Wähle eine Kategorie – oder suche oben nach einer Übung oder einem Gerät, z. B. „Technogym Low Row“.", "Pick a category – or search at the top for an exercise or a machine, e.g. \"Technogym Low Row\"."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    // Favoriten (★) vor den Kategorien – aufklappbar, standardmäßig zu (sonst schieben sie die Kategorien weg)
                    val favs = visible.filter { store.isFavorite(it) && it !in workout.exercises }.sortedByName { exName(it) } // schon im Workout → steht oben
                    if (favs.isNotEmpty()) {
                        item(key = "h_fav") { FavoritesHeader(count = favs.size, expanded = favsOpen, onToggle = { favsOpen = !favsOpen }) }
                        if (favsOpen) items(favs, key = { "fav_$it" }) { name -> PickerRow(store, workout, name, onClick = { detail = name }) }
                        item(key = "h_groups") {
                            Text(tr("Kategorien", "Categories"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                        }
                    }
                    catalogTiles(store, visible, { it in workout.exercises }) { g ->
                        fromCategory = true
                        filter = filter.copy(groups = setOf(g))
                    }
                } else {
                    item {
                        Text(
                            tr("Tippe auf eine Übung für Infos, Ziel-Sätze und zum Hinzufügen.", "Tap an exercise for info, target sets and to add it."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Kategorie bzw. Suchtreffer: alle passenden Übungen (die des Workouts mit ✓ und Ziel)
                    MuscleGroup.entries.forEach { g ->
                        val names = visible.filter { store.groupOf(it) == g }.sortedByName { exName(it) }.favoritesFirst(store) { it } // alphabetisch, Favoriten zuerst
                        if (names.isEmpty()) return@forEach
                        if (group == null) item(key = "h_${g.name}") { GroupHeader(g) }
                        items(groupVariants(names, filter.query), key = { it.key }) { pick ->
                            val single = pick.single
                            if (single != null) PickerRow(store, workout, single, query = filter.query, onClick = { detail = single })
                            else {
                                val n = pick.names.count { it in workout.exercises }
                                VariantGroupRow(store, pick, if (n > 0) tr("✓ $n im Workout", "✓ $n in workout") else null, onClick = { sheetBase = pick.base }, asCard = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Zeile der Auswahlliste: Bild, Name, bei Übungen im Workout das Ziel („✓ 3 Sätze“), Pfeil. */
@Composable
private fun PickerRow(store: GymStore, workout: Workout, name: String, query: String = "", onClick: () -> Unit) {
    val group = store.groupOf(name)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .catalogSurface(name in workout.exercises)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExerciseIcon(name, group, Modifier.size(72.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            NameWithStar(store, name)
            MachineHint(store, name, query)
            if (name in workout.exercises) Text(
                "✓ " + targetLabel(store.targetFor(workout, name), group),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        AppIcon(Ico.CHEVRON, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** „optional“ / „3 Sätze“ / bei Cardio „2×“ */
private fun targetLabel(target: Int, group: MuscleGroup): String = when {
    target == 0 -> tr("optional", "optional")
    group.isCardio -> "${target}×"
    else -> plural(target, tr("Satz", "set"), tr("Sätze", "sets"))
}

private fun targetSummary(store: GymStore, workout: Workout, name: String): String {
    val target = store.targetFor(workout, name)
    return (if (target > 0) tr("Ziel: ", "Goal: ") else "") +
        (store.repSchemeFor(workout, name)?.let { schemeLabel(it, target) } ?: targetLabel(target, store.groupOf(name))) +
        (workout.defaultWeights[name]?.takeIf { store.hasWeightField(name) }?.let { " · " + fmtKg(it) } ?: "") +
        (store.loadFor(workout, name)?.let { " · " + loadShort(it) } ?: "") +
        (workout.rests[name]?.let { " · ⏱ " + restLabel(it) } ?: "")
}

@Composable
private fun TargetDialog(store: GymStore, workout: Workout, name: String, onClose: () -> Unit) {
    val target = store.targetFor(workout, name)
    val colors = MaterialTheme.colorScheme
    AppDialog(
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(), onDismissRequest = onClose,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(exName(name), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(targetSummary(store, workout, name), color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TargetStepper(target, store.groupOf(name)) { store.setTarget(workout.id, name, it) }
                DefaultWeightEditor(store, workout, name)
                RepSchemeEditor(store, workout, name)
                HorizontalDivider()
                RestStepper(store, workout, name)
            }
        },
        confirmButton = { Button(onClick = onClose) { Text(tr("Fertig", "Done")) } }
    )
}

@Composable
private fun TargetControl(label: String, value: String, canDown: Boolean, canUp: Boolean,
                          down: () -> Unit, up: () -> Unit, hint: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            hint()
        }
        GoalStepper(value, canDown, canUp, down, up)
    }
}

/** Pause pro Übung (Roadmap 28): −/+ in 15-s-Schritten, 0 = keine Pause; Standard über „↺ Standard“. */
@Composable
fun RestStepper(store: GymStore, workout: Workout, name: String) {
    val own = workout.rests[name]
    val sec = own ?: store.restSeconds
    fun change(s: Int) = store.setExerciseRest(workout.id, name, s)
    TargetControl(tr("Pause", "Rest"), restLabel(sec), sec > 0, sec < MAX_REST_SECONDS,
        { change(sec - REST_STEP) }, { change(sec + REST_STEP) }) {
        if (own == null) Text(tr("Standard", "Default"), style = MaterialTheme.typography.bodySmall)
        else Text(tr("↺ Standard", "↺ Default") + " (" + restLabel(store.restSeconds) + ")",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { store.setExerciseRest(workout.id, name, null) }.padding(vertical = 6.dp))
    }
}

/** „1:30“ bzw. „Keine“ (0 = keine Pause, Roadmap 81) */
fun restLabel(sec: Int) = if (sec > 0) fmtDuration(sec * 1000L) else tr("Keine", "None")

/** „Ziel-Sätze  − 3 Sätze +“ (0 = optional, max. 20) – Workout bearbeiten und Ziel-Dialog in der Workout-Liste. */
@Composable
fun TargetStepper(target: Int, group: MuscleGroup, onChange: (Int) -> Unit) {
    TargetControl(tr("Ziel-Sätze", "Target sets"), targetLabel(target, group), target > 0, target < 20,
        { onChange(target - 1) }, { onChange(target + 1) }) {
        Text(tr("0 = optional", "0 = optional"), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * Übung beim Bearbeiten eines Workouts: wie der Reiter „Info“ der Übungsdetails (Bild im Hintergrund,
 * Muskeln vorne/hinten, Anleitung), unten eine feste Leiste: „Zum Workout hinzufügen“ bzw. Ziel-Sätze + Entfernen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutExercisePage(store: GymStore, workout: Workout, name: String, onBack: () -> Unit) {
    val group = store.groupOf(name)
    val added = name in workout.exercises
    var editTarget by rememberSaveable(name) { mutableStateOf(false) }
    if (added && editTarget) TargetDialog(store, workout, name) { editTarget = false }
    val img = hasExerciseImage(name)
    val muscles = musclesOf(name)

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ExerciseBackdrop(name)
        Scaffold(
            containerColor = if (img) Color.Transparent else MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            topBar = {
                TopAppBar(
                    colors = if (img) TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent)
                    else TopAppBarDefaults.topAppBarColors(),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExerciseIcon(name, group, Modifier.size(32.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(exName(name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    navigationIcon = { IconAction(Ico.BACK, onClick = onBack) },
                    actions = { FavoriteButton(store, name) }
                )
            },
            bottomBar = {
                // Feste Leiste: Ziel-Sätze bzw. Hinzufügen
                Surface(tonalElevation = 3.dp, shadowElevation = 8.dp) {
                    // imePadding + scrollbar: Gewichtsfeld bleibt über der Tastatur sichtbar
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        if (added) {
                            FilledTonalButton(onClick = { editTarget = true }, modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(tr("Satzvorgaben", "Set targets"), style = MaterialTheme.typography.labelMedium)
                                    Text(targetSummary(store, workout, name), style = MaterialTheme.typography.titleSmall)
                                }
                                AppIcon(Ico.EDIT, Modifier.size(20.dp))
                            }
                            TextButton(
                                onClick = { store.toggleInWorkout(workout.id, name) },
                                modifier = Modifier.align(Alignment.End)
                            ) { Text(tr("Aus dem Workout entfernen", "Remove from workout"), color = MaterialTheme.colorScheme.error) }
                        } else {
                            // Optional gleich ein Standardgewicht mitgeben (DefaultWeight.kt)
                            val withWeight = store.hasWeightField(name)
                            var weight by rememberSaveable(name) { mutableStateOf("") }
                            if (withWeight) {
                                DefaultWeightField(weight) { weight = it }
                                Spacer(Modifier.height(8.dp))
                            }
                            Button(enabled = weight.isBlank() || parseDefaultWeight(weight) != null, onClick = {
                                store.toggleInWorkout(workout.id, name)
                                store.setDefaultWeight(workout.id, name, if (withWeight) parseDefaultWeight(weight) else null)
                                // Standard-Ziel beim Hinzufügen: 3 Sätze (Cardio 1×) – lässt sich direkt danach ändern
                                store.setTarget(workout.id, name, if (group.isCardio) 1 else 3)
                            }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                                AppIcon(Ico.ADD)
                                Spacer(Modifier.width(8.dp))
                                Text(tr("Zum Workout hinzufügen", "Add to workout"))
                            }
                        }
                    }
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // wie der Reiter „Info“ in ExerciseDetailScreen
                if (muscles != null) {
                    // Vorder- und Rückseite nebeneinander, darunter die Muskelliste
                    item { MuscleSideCard(BodyView.BOTH, muscles.levels(), showList = true, colors = glassCardColors()) }
                } else item {
                    StatusNotice(tr("Noch keine Muskeln festgelegt.", "No muscles set yet."), Ico.BODY)
                }
                if (wikiFor(name) != null) item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WikiContent(name, showHeader = false, showMuscles = false)
                    }
                }
            }
        }
    }
}


