package com.example.gymtracker

import kotlinx.coroutines.delay
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date

// ---------- Eingabezeile für einen Satz (Detailansicht und Trainingsmodus) ----------

/**
 * kg + Wdh. (bzw. Minuten bei Cardio, Sekunden bei Zeitübungen) mit Button.
 * Felder sind leer und werden nach jedem Satz geleert; nur der erste Aufwärmsatz ist mit dem letzten Aufwärmsatz der Übung vorbelegt.
 * `remember(exercise)` setzt die Felder zurück, sobald eine andere Übung angezeigt wird.
 * `weightOverride`: wird gesetzt, wenn der Nutzer einen Gewichts-Vorschlag übernimmt.
 * `startWithWarmup`: erster Satz ist vorausgewählt „Aufwärmen“ (Training: Übung im Training noch nicht gemacht; freies Training: heute noch nicht).
 */
@Composable
fun SetInput(
    store: GymStore,
    exercise: String,
    onAdded: () -> Unit = {},
    weightOverride: Double? = null,
    startWithWarmup: Boolean = false,
    /** hochzählen, damit dasselbe Gewicht erneut eingetragen wird (z. B. 🎯 je Satz antippen) */
    weightApplyKey: Int = 0,
    /** ab wann Sätze zu „jetzt“ zählen (Trainingsstart) – davor ist „letztes Mal“ */
    since: Long = startOfToday(),
    /** Standardgewicht (kg) aus dem Workout: steht im Gewichtsfeld, „Wie letztes Mal“ entfällt (DefaultWeight.kt) */
    defaultWeight: Double? = null
) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(20.dp)).padding(12.dp)) {
    val cardio = store.groupOf(exercise).isCardio
    val timed = isTimed(exercise)
    // Satz-Typ des nächsten Satzes; springt nach jedem Satz auf Normal zurück (erster Satz im Training ggf. Aufwärmen)
    var type by remember(exercise) { mutableStateOf(if (startWithWarmup) SetType.WARMUP else SetType.NORMAL) }
    // Leer; nur der erste Satz als Aufwärmen bekommt den letzten Aufwärmsatz der Übung (falls es einen gibt)
    // Mit Standardgewicht steht dieses im Feld (nur ein früherer Aufwärmsatz geht vor)
    val defaultText = defaultWeight?.takeIf { store.hasWeightField(exercise) }?.let(::fmtWU) ?: ""
    val initial = remember(exercise, defaultText) {
        if (!startWithWarmup) defaultText to "" else store.setsFor(exercise).firstOrNull { it.type == SetType.WARMUP }
            ?.let { fmtWU(it.weight) to it.reps.toString() } ?: (defaultText to "")
    }
    var weightText by remember(exercise, defaultText) { mutableStateOf(initial.first) }
    var repsText by remember(exercise, defaultText) { mutableStateOf(initial.second) }
    // „+“ mit ungültiger Eingabe getippt → Felder rot markieren (bis zum nächsten gültigen Satz)
    var tried by remember(exercise) { mutableStateOf(false) }
    // Ungewöhnlicher Wert (Tippfehler?) → Nachfrage: Gewicht, Wdh. und Hinweistext
    var confirmOdd by remember(exercise) { mutableStateOf<Triple<Double, Int, String>?>(null) }
    // Nach einem Arbeitssatz: freiwillige Abfrage „Wdh. in Reserve“ (Effort.kt); ID des Satzes, null = keine Abfrage
    var rirFor by remember(exercise) { mutableStateOf<Long?>(null) }
    // Übernommener Vorschlag überschreibt das Gewichtsfeld
    LaunchedEffect(weightOverride, weightApplyKey) { if (weightOverride != null) weightText = fmtWU(weightOverride) }
    // Früheren Satz übernehmen (Roadmap 30): füllt nur die Felder, „filled“ zeigt den Hinweis bis zum Speichern
    var filled by remember(exercise) { mutableStateOf(false) }
    val weightShown = !cardio && (!timed || equipmentOf(exercise) != Equipment.KOERPER)
    fun fill(s: GymSet) {
        if (weightShown) weightText = if (timed && s.weight == 0.0) "" else fmtWU(s.weight)
        repsText = s.reps.toString()
        tried = false
        filled = true
    }
    val repeatRequest = RepeatFill.requests[exercise]
    LaunchedEffect(repeatRequest) { repeatRequest?.let { fill(it); RepeatFill.requests.remove(exercise) } }

    // Stoppuhr für Zeitübungen: Startzeitpunkt (null = steht)
    // Läuft global je Übung (stopwatchStarts), damit sie beim Wischen im Training nicht zurückgesetzt wird
    val watchStart = stopwatchStarts[exercise]
    fun setWatch(v: Long?) { if (v == null) stopwatchStarts.remove(exercise) else stopwatchStarts[exercise] = v }
    var watchNow by remember { mutableLongStateOf(nowMs()) }
    LaunchedEffect(watchStart) {
        while (watchStart != null) {
            watchNow = nowMs()
            delay(100)
        }
    }

    if (timed) {
        val running = watchStart != null
        val elapsedSec = watchStart?.let { ((watchNow - it) / 1000).toInt().coerceAtLeast(0) }
            ?: (repsText.toIntOrNull() ?: 0)
        Card(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Stoppuhr", "Stopwatch"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${elapsedSec / 60}:${(elapsedSec % 60).toString().padStart(2, '0')}",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = {
                        if (running) {
                            // Stopp: gemessene Sekunden ins Feld übernehmen
                            val sec = ((nowMs() - watchStart!!) / 1000).toInt()
                            repsText = sec.coerceAtLeast(1).toString()
                            setWatch(null)
                        } else {
                            watchNow = nowMs()
                            setWatch(watchNow)
                        }
                    },
                    colors = if (running) ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ) else ButtonDefaults.buttonColors()
                ) {
                    if (!running) AppIcon(Ico.PLAY, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (running) tr("Stopp", "Stop") else tr("Start", "Start"))
                }
            }
        }
    }

    // Satz speichern (nach gültiger Eingabe bzw. nach Bestätigung eines ungewöhnlichen Werts)
    fun add(w: Double, r: Int) {
        val added = store.addSet(exercise, w, r, type)
        rirFor = added.id.takeIf { type != SetType.WARMUP && !cardio && !timed }
        weightText = defaultText; repsText = "" // nach jedem Satz leeren (bzw. wieder Standardgewicht)
        type = SetType.NORMAL
        setWatch(null)
        tried = false
        filled = false
        onAdded()
    }

    // Welches Gewicht eintragen? (Roadmap 75, nur bis 3 Arbeitssätze)
    InputHintLine(store, exercise)
    // Drop-Satz / Versagen gewählt → Artikel dazu (Roadmap 43)
    when (type) {
        SetType.DROP -> KnowledgeLink("dropset")
        SetType.FAILURE -> KnowledgeLink("rir")
        else -> {}
    }
    // ↻ Wie letztes Mal, passend zum aktuellen Satz – nur bei leeren Feldern, damit nichts Getipptes überschrieben wird.
    // Der Platz bleibt stehen (danach „✓ Übernommen“ bzw. leer), damit die Felder beim Tippen nicht springen.
    // Mit Standardgewicht entfällt er.
    (if (defaultText.isEmpty()) repeatCandidate(store, exercise, type == SetType.WARMUP, since) else null)?.let { s ->
        val blank = weightText.isBlank() && repsText.isBlank()
        RepeatSlot {
            if (blank && watchStart == null) RepeatChip(s, cardio) { fill(s.set) }
            else if (filled && !blank) RepeatFilledLine()
        }
    } ?: if (filled && (weightText.isNotBlank() || repsText.isNotBlank())) RepeatFilledLine() else Unit
    // Beim Öffnen der Tastatur auch die untere Aktionszeile sichtbar halten.
    val inputArea = remember { BringIntoViewRequester() }
    var editing by remember { mutableStateOf(false) }
    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(editing, keyboardHeight) {
        if (editing && keyboardHeight > 0) {
            delay(60) // erst nach der Größenänderung scrollen
            inputArea.bringIntoView()
        }
    }
    Column(Modifier.bringIntoViewRequester(inputArea).onFocusChanged { editing = it.hasFocus }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Gewicht: bei Kraftübungen immer, bei Zeitübungen nur, wenn ein Gerät im Spiel ist
            if (!cardio && (!timed || equipmentOf(exercise) != Equipment.KOERPER)) {
                OutlinedTextField(
                    value = weightText,
                    textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    shape = RoundedCornerShape(14.dp),
                    onValueChange = { weightText = it; tried = false },
                    label = { Text(wUnit) },
                    singleLine = true,
                    isError = tried && parseW(weightText).let { (it == null && !timed) || (it != null && it < 0) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
            }
            OutlinedTextField(
                value = repsText,
                textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                shape = RoundedCornerShape(14.dp),
                onValueChange = { repsText = it; tried = false },
                isError = tried && (repsText.trim().toIntOrNull() ?: 0) <= 0,
                label = {
                    Text(
                        when {
                            cardio -> tr("Minuten", "Minutes")
                            timed -> tr("Sekunden", "Seconds")
                            else -> tr("Wdh.", "Reps")
                        }
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }
        // Schnell ändern ohne Tastatur: −/+ unter den Feldern (Gewicht ±2,5 kg; Wdh. ±1, Minuten ±1, Sekunden ±5)
        val showWeight = !cardio && (!timed || equipmentOf(exercise) != Equipment.KOERPER)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showWeight) {
                StepButtons(Modifier.weight(1f), if (isLb) "5" else tr("2,5", "2.5")) { d ->
                    // in der angezeigten Einheit rechnen (5 lbs bzw. 2,5 kg pro Tipp)
                    val v = (weightText.replace(',', '.').toDoubleOrNull() ?: 0.0) + d * (if (isLb) 5.0 else 2.5)
                    weightText = fmtW(v.coerceAtLeast(0.0))
                }
                Spacer(Modifier.width(8.dp))
            }
            StepButtons(Modifier.weight(1f), if (timed) "5" else "1") { d ->
                val v = (repsText.trim().toIntOrNull() ?: 0) + d * (if (timed) 5 else 1)
                repsText = v.coerceAtLeast(1).toString()
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Satz-Typ: antippen = nächster Typ (N → A → D → V); bei Cardio nicht sinnvoll
            if (!cardio) {
                SetTypeButton(type, Modifier.weight(0.9f)) {
                    // unverändert vorbelegter Aufwärmsatz → Arbeitssatz: Standardgewicht einsetzen
                    if (type == SetType.WARMUP && defaultText.isNotEmpty() && weightText == initial.first && repsText == initial.second) {
                        weightText = defaultText; repsText = ""
                    }
                    type = SetType.entries[(type.ordinal + 1) % SetType.entries.size]
                }
                Spacer(Modifier.width(8.dp))
            }
            Button(onClick = {
                // Komma als Dezimaltrenner erlauben; bei Cardio (und Zeitübungen ohne Gerät) ist das Gewicht 0
                val w = if (cardio) 0.0 else parseW(weightText) ?: if (timed) 0.0 else null
                val r = repsText.trim().toIntOrNull()
                if (w != null && w >= 0 && r != null && r > 0) { // wie EditSetDialog: kein negatives Gewicht
                    val odd = implausibleSet(store, exercise, w, r)
                    if (odd != null) confirmOdd = Triple(w, r, odd) else add(w, r)
                } else tried = true // statt still nichts zu tun: Felder rot markieren
            }, modifier = Modifier.weight(1.35f).heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
                AppIcon(Ico.ADD, Modifier.size(20.dp))
                Spacer(Modifier.width(5.dp))
                Text(if (cardio) tr("Eintragen", "Log") else tr("Satz hinzufügen", "Add set"))
            }
        }
    }
    if (tried) StatusNotice(
        when {
            cardio -> tr("Bitte Minuten eintragen.", "Please enter minutes.")
            timed -> tr("Bitte Sekunden eintragen (oder Stoppuhr nutzen).", "Please enter seconds (or use the stopwatch).")
            else -> tr("Bitte Gewicht und Wiederholungen eintragen.", "Please enter weight and reps.")
        },
        symbol = Ico.INFO, error = true, modifier = Modifier.padding(top = 4.dp)
    )
    rirFor?.let { id -> RirPrompt(onPick = { store.setRir(id, it); rirFor = null }, onSkip = { rirFor = null }) }
    confirmOdd?.let { (w, r, text) ->
        AppDialog(
            symbol = Ico.INFO, scrollMessage = true,
            onDismissRequest = { confirmOdd = null },
            title = { Text(tr("Wirklich eintragen?", "Log this set?")) },
            text = { Text(text) },
            confirmButton = { Button(onClick = { confirmOdd = null; add(w, r) }) { Text(tr("Ja, eintragen", "Yes, log it")) } },
            dismissButton = { TextButton(onClick = { confirmOdd = null }) { Text(tr("Korrigieren", "Fix it")) } }
        )
    }
    }
}

/**
 * Tippfehler-Schutz: Hinweistext, wenn ein Satz ungewöhnlich ist (z. B. 800 statt 80 kg) – sonst null.
 * Ein falscher Rekord bliebe sonst dauerhaft (Rekorde, XP, Abzeichen, Diagramme). Web: implausibleSet in exercise.js.
 * Gewicht: mehr als 1,5× und mindestens 10 kg über dem bisherigen Höchstgewicht der Übung aus Arbeitssätzen
 * (Aufwärmsätze zählen nicht; ohne Verlauf: über 300 kg).
 */
fun implausibleSet(store: GymStore, exercise: String, weight: Double, reps: Int): String? {
    val cardio = store.groupOf(exercise).isCardio
    val timed = isTimed(exercise)
    if (cardio) return if (reps > 300) tr("$reps Minuten sind über 5 Stunden. Tippfehler?", "$reps minutes is over 5 hours. Typo?") else null
    if (timed && reps > 1800) return tr("$reps Sekunden sind über 30 Minuten. Tippfehler?", "$reps seconds is over 30 minutes. Typo?")
    if (!timed && reps > 100) return tr("$reps Wiederholungen in einem Satz? Tippfehler?", "$reps reps in one set? Typo?")
    // nur Arbeitssätze: nach einem leichten Aufwärmsatz ist der Sprung zum Arbeitsgewicht normal
    val best = store.setsOf(exercise).filter { it.isWork }.maxOfOrNull { it.weight } ?: 0.0
    return when {
        best > 0 && weight > best * 1.5 && weight - best >= 10 -> tr(
            "${fmtKg(weight)} ist deutlich mehr als dein bisheriges Höchstgewicht (${fmtKg(best)}). Tippfehler?",
            "${fmtKg(weight)} is far more than your heaviest so far (${fmtKg(best)}). Typo?"
        )
        best == 0.0 && weight > 300 -> tr("${fmtKg(weight)}? Tippfehler?", "${fmtKg(weight)}? Typo?")
        else -> null
    }
}

/** Zwei kleine Knöpfe „− x“ / „+ x“; onStep(−1 oder +1). */
@Composable
private fun StepButtons(modifier: Modifier, step: String, onStep: (Int) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(-1 to "−", 1 to "+").forEach { (d, sign) ->
            FilledTonalButton(
                onClick = { onStep(d) },
                modifier = Modifier.weight(1f).height(42.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(0.dp)
            ) { Text("$sign$step", style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    }
}

// ---------- Einzelner Satz: Zeile + Bearbeiten-Dialog ----------

/**
 * Eine Zeile „1. 60 kg × 8“ mit Stift-Icon. Der Stift öffnet einen Dialog zum Ändern oder Löschen.
 * Wird im Übungs-Verlauf und in der „Heute“-Liste des Trainingsmodus verwendet.
 */
/** Satztyp neben dem Speichern-Knopf wechseln. */
@Composable
fun SetTypeButton(type: SetType, modifier: Modifier, onClick: () -> Unit) {
    val color = if (type == SetType.NORMAL) MaterialTheme.colorScheme.primary else type.color
    Row(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
        .background(color.copy(alpha = 0.1f))
        .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(type.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(6.dp))
        Text("↻", color = color, style = MaterialTheme.typography.titleMedium)
    }
}

/** Kleiner farbiger Hinweis „Drop“/„Versagen“/„Aufwärmen“ hinter einem Satz (Normal: nichts). */
@Composable
fun SetTypeTag(type: SetType) {
    if (type == SetType.NORMAL) return
    Text(
        type.label,
        style = MaterialTheme.typography.labelSmall,
        color = type.color,
        modifier = Modifier
            .padding(start = 8.dp)
            .border(1.dp, type.color, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

/** `label` = „1.“, „2.“ … bzw. „A“ bei Aufwärmsätzen (siehe setLabels). */
@Composable
fun SetRow(store: GymStore, set: GymSet, label: String, cardio: Boolean, onRepeat: (() -> Unit)? = null) {
    var editing by remember { mutableStateOf(false) }
    // Ganze Zeile antippen = bearbeiten (kein Stift-Symbol)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { editing = true; Hints.used(Hints.SET) }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Aufwärmsätze grau, damit die Arbeitssätze hervorstechen
        val muted = if (set.isWork) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant
        Text(label, color = if (set.isWork) Color.Unspecified else set.type.color, fontWeight = if (set.isWork) null else FontWeight.Bold)
        Text(" ${fmtSet(set, cardio)}", color = muted)
        if (set.type != SetType.WARMUP) SetTypeTag(set.type)
        set.rir?.let { Text(" · " + rirLabel(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.weight(1f))
        Text(
            SimpleDateFormat("HH:mm", appLocale()).format(Date(set.time)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // ↻ = diesen Satz in die Eingabefelder holen (Roadmap 30)
        if (onRepeat != null) Text(
            "↻",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(start = 8.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRepeat)
                .padding(horizontal = 10.dp, vertical = 0.dp)
        )
    }
    if (editing) {
        EditSetDialog(
            set = set,
            cardio = cardio,
            onDismiss = { editing = false },
            onSave = { w, r, t, rir -> store.updateSet(set, w, r, t, rir); editing = false },
            onDelete = {
                store.deleteSet(set)
                editing = false
                Undo.show(tr("Satz gelöscht", "Set deleted")) { store.restoreSet(set) }
            }
        )
    }
}

/**
 * Dialog zum Ändern eines Satzes. „Löschen“ löscht sofort; unten erscheint „Rückgängig“ (Undo.kt).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditSetDialog(
    set: GymSet,
    cardio: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double, Int, SetType, Int?) -> Unit,
    onDelete: () -> Unit
) {
    var weightText by remember { mutableStateOf(fmtWU(set.weight)) }
    var repsText by remember { mutableStateOf(set.reps.toString()) }
    var type by remember { mutableStateOf(set.type) }
    var rir by remember { mutableStateOf(set.rir) }

    val w = if (cardio) 0.0 else parseW(weightText)
    val r = repsText.trim().toIntOrNull()
    val valid = w != null && w >= 0 && r != null && r > 0

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Eintrag bearbeiten", "Edit entry")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    fmtDateTime(set.time),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!cardio) {
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = { Text(wUnit) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = repsText,
                        onValueChange = { repsText = it },
                        label = {
                            Text(
                                when {
                                    cardio -> tr("Minuten", "Minutes")
                                    isTimed(set.exercise) -> tr("Sekunden", "Seconds")
                                    else -> tr("Wdh.", "Reps")
                                }
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                // Satz-Typ (nicht bei Cardio)
                if (!cardio) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SetType.entries.forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                        }
                    }
                }
                // Wdh. in Reserve (optional, nur Kraft mit Wiederholungen)
                if (!cardio && !isTimed(set.exercise) && type != SetType.WARMUP) {
                    Text(tr("Wdh. in Reserve (optional)", "Reps in reserve (optional)"), style = MaterialTheme.typography.labelLarge)
                    RirChips(rir) { rir = it }
                }
                // Löschen: rot, sofort (mit „Rückgängig“ in der Leiste unten)
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    AppIcon(Ico.DELETE, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Eintrag löschen", "Delete entry"))
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(w!!, r!!, type, rir.takeIf { type != SetType.WARMUP }) }, enabled = valid) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

// ---------- Bildschirm 2: Übung mit Sätzen & Fortschritt ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailScreen(store: GymStore, exercise: String, onBack: () -> Unit, initialTab: Int = 0) {
    val group = store.groupOf(exercise)
    val cardio = group.isCardio
    val timed = isTimed(exercise)
    val history = store.setsFor(exercise)
    var confirmDelete by remember { mutableStateOf(false) }
    var editMuscles by remember { mutableStateOf(false) }
    // Vom Nutzer übernommener Gewichts-Vorschlag (füllt das kg-Feld)
    var appliedWeight by remember { mutableStateOf<Double?>(null) }

    // Reiter: Training (Eingabe + Verlauf), Fortschritt, Info (Muskeln + Wiki)
    val tabs = listOf(tr("Training", "Training"), tr("Fortschritt", "Progress"), tr("Info", "Info"))
    var tab by rememberSaveable(exercise) { mutableIntStateOf(initialTab) }

    // Nach Tag gruppiert, neuester Tag zuerst
    val days = history.groupBy { fmtDate(it.time) }
    val scrollStates = List(tabs.size) { rememberLazyListState() }
    val (title, detail) = splitExerciseName(exName(exercise))
    val subtitle = listOfNotNull(group.label, detail ?: equipmentOf(exercise)?.label).distinct().joinToString(" · ")

    // Übungsbild als durchsichtiger Hintergrund; Kopfzeile und Reiter dann ebenfalls durchsichtig
    val img = hasExerciseImage(exercise)
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    ExerciseBackdrop(exercise)
    Scaffold(
        containerColor = if (img) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
        Column {
            TopAppBar(
                colors = if (img) TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent)
                else TopAppBarDefaults.topAppBarColors(),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ExerciseIcon(exercise, group, Modifier.size(32.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                navigationIcon = { IconAction(Ico.BACK, onClick = onBack) },
                actions = {
                    FavoriteButton(store, exercise)
                    IconAction(Ico.DELETE, onClick = { confirmDelete = true })
                }
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp)).padding(4.dp)
                .height(IntrinsicSize.Min)) {
                tabs.forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i },
                        modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                            .background(if (tab == i) MaterialTheme.colorScheme.primary else Color.Transparent),
                        selectedContentColor = MaterialTheme.colorScheme.onPrimary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                        Box(Modifier.heightIn(min = 40.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
        }
    }) { padding ->
        LazyColumn(
            state = scrollStates[tab],
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding() // Tastatur verdeckt sonst die Satz-Eingabe (Edge-to-Edge)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (tab) {
                // ----- Training: Rekord-Zeile, Vorschlag, Eingabe, Verlauf pro Tag -----
                0 -> {
                    item { RecordLine(history, cardio, timed) }
                    item { ProgressionHint(store, exercise, onApply = { appliedWeight = it }) }
                    // Freies Training: Übung heute noch nicht gemacht → erster Satz „Aufwärmen“ (nicht Cardio/Zeit)
                    item {
                        val todayKey = dayKey(nowMs())
                        SetInput(
                            store, exercise, weightOverride = appliedWeight,
                            startWithWarmup = !cardio && !timed && history.none { dayKey(it.time) == todayKey }
                        )
                    }
                    item { NoteButton(store, exercise) }
                    if (days.isNotEmpty()) item {
                        Column(Modifier.padding(top = 8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("Verlauf", "History"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text(plural(history.size, tr("Satz", "set"), tr("Sätze", "sets")),
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            if (Hints.show(Hints.SET)) Text(
                                tr("Satz antippen zum Bearbeiten", "Tap a set to edit"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    days.forEach { (day, daySets) ->
                        item(key = day) { HistoryDayCard(store, day, daySets, cardio, timed, repeatable = true) }
                    }
                }

                // ----- Fortschritt: Rekord, Zuwachs, Diagramm -----
                1 -> item { ExerciseProgress(history, cardio, timed) }

                // ----- Info: Muskeln (Vorder-/Rückseite) + Wiki (Ausführung, Hinweise) -----
                else -> {
                    val muscles = musclesOf(exercise)
                    val custom = catalogGroup(exercise) == null
                    item {
                        Card(Modifier.fillMaxWidth(), colors = glassCardColors()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(exName(exercise), style = MaterialTheme.typography.titleMedium)
                                Text(wikiFor(exercise)?.muscles?.text?.takeIf { it.isNotBlank() } ?: subtitle,
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (muscles != null) {
                        item { MuscleSideCard(BodyView.FRONT, muscles.levels(), colors = glassCardColors()) }
                        item { MuscleSideCard(BodyView.BACK, muscles.levels(), showList = true, colors = glassCardColors()) }
                    } else item {
                        StatusNotice(tr("Noch keine Muskeln festgelegt.", "No muscles set yet."), Ico.BODY)
                    }
                    if (custom) item {
                        TextButton(onClick = { editMuscles = true }) {
                            Text(if (muscles != null) tr("Muskeln bearbeiten", "Edit muscles") else tr("Muskeln festlegen", "Set muscles"))
                        }
                    }
                    if (wikiFor(exercise) != null) item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            WikiContent(exercise, showHeader = false, showMuscles = false)
                        }
                    }
                }
            }
        }
    }

    }

    if (editMuscles) MuscleEditDialog(store, exercise, onDismiss = { editMuscles = false })

    if (confirmDelete) {
        AppDialog(
            symbol = Ico.DELETE, destructive = true, scrollMessage = true,
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Übung löschen?", "Delete exercise?")) },
            text = {
                Text(
                    tr(
                        "„${exName(exercise)}“ und alle zugehörigen Sätze werden gelöscht.",
                        "\"${exName(exercise)}\" and all of its sets will be deleted."
                    )
                )
            },
            confirmButton = {
                DangerButton(onClick = {
                    confirmDelete = false
                    store.deleteExercise(exercise)
                    onBack()
                }) { Text(tr("Löschen", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen", "Cancel")) }
            }
        )
    }
}



// ---------- Reiter „Fortschritt“ ----------

/** Gruppierung der Fortschritts-Werte. */
private enum class ProgressBucket(val de: String, val en: String) { DAY("Tage", "Days"), WEEK("Wochen", "Weeks"), MONTH("Monate", "Months") }

/** Kennzahl im Diagramm (Kraftübungen). */
private enum class ProgressMetric(val de: String, val en: String) { MAX("Max. Gewicht", "Max weight"), ORM("Geschätztes 1RM", "Estimated 1RM"), VOLUME("Volumen", "Volume") }

/**
 * Rekord, Zuwachs seit dem ersten Training und Verlaufsdiagramm.
 * Kraft: Max. Gewicht / geschätztes 1RM / Volumen; Cardio: Minuten; Zeitübungen: längste Zeit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseProgress(allSets: List<GymSet>, cardio: Boolean, timed: Boolean) {
    // Aufwärm- und Drop-Sätze zählen nicht für Rekord und Fortschritt
    val history = allSets.top()
    var bucket by rememberSaveable { mutableStateOf(ProgressBucket.DAY) }
    var metric by rememberSaveable { mutableStateOf(ProgressMetric.MAX) }
    if (history.isEmpty()) {
        StatusNotice(tr("Noch keine Sätze eingetragen.", "No sets logged yet."), Ico.DUMBBELL)
        return
    }
    val strength = !cardio && !timed
    val unit = when { cardio -> "min"; timed -> "s"; else -> wUnit }

    // Wert eines Zeitabschnitts
    fun value(l: List<GymSet>): Double = when {
        cardio -> l.sumOf { it.reps }.toDouble()
        timed -> l.maxOf { it.reps }.toDouble()
        metric == ProgressMetric.ORM -> toUnit(Math.round(l.maxOf { oneRepMax(it.weight, it.reps) } * 2) / 2.0)
        metric == ProgressMetric.VOLUME -> toUnit(l.sumOf { it.weight * it.reps })
        else -> toUnit(l.maxOf { it.weight })
    }
    // Zeitabschnitte, älteste zuerst
    val key: (Long) -> Int = when (bucket) {
        ProgressBucket.DAY -> { t -> dayKey(t) }
        ProgressBucket.WEEK -> { t -> dayKey(startOfWeek(t)) }
        ProgressBucket.MONTH -> { t -> monthIndex(t) }
    }
    val groups = history.sortedBy { it.time }.groupBy { key(it.time) }.values.toList()
    val values = groups.map(::value)

    // Rekord und Zuwachs (Tageswerte, unabhängig von der Gruppierung)
    val perDay = history.sortedBy { it.time }.groupBy { dayKey(it.time) }.values.map(::value)
    val record = perDay.max()
    val gain = record - perDay.first()
    // Kennzahl antippen = Erklärung (Roadmap 84)
    var explain by remember { mutableStateOf<Explanation?>(null) }
    explain?.let { ExplainDialog(it) { explain = null } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(Modifier.fillMaxWidth(), colors = glassCardColors()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { explain = Explain.progressRecord(cardio, timed, metric.name) }) {
                    Text(tr("Rekord", "Record"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("🏆 ${fmtW(record)} $unit", style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f).clickable { explain = Explain.gain() }, horizontalAlignment = Alignment.End) {
                    Text(tr("seit dem ersten Training", "since first session"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        (if (gain > 0) "+" else "") + "${fmtW(gain)} $unit" + if (gain > 0) " ↑" else "",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (gain > 0) completionColor(1f) else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (strength) {
                val best = history.maxBy { it.weight }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Text(
                    tr("Bester Satz: ", "Best set: ") + fmtSet(best, false) + " · " + tr("geschätztes 1RM ", "estimated 1RM ") +
                        "${fmtKg(Math.round(history.maxOf { oneRepMax(it.weight, it.reps) } * 2) / 2.0)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().clickable { explain = Explain.oneRm() }.padding(16.dp)
                )
            }
        }
        if (strength) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ProgressMetric.entries.forEach { m ->
                    FilterChip(selected = metric == m, onClick = { metric = m }, label = { Text(tr(m.de, m.en)) })
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProgressBucket.entries.forEach { b ->
                FilterChip(selected = bucket == b, onClick = { bucket = b }, modifier = Modifier.weight(1f), label = { Text(tr(b.de, b.en)) })
            }
        }
        if (values.isNotEmpty()) {
            val title = when {
                cardio -> tr("Minuten", "Minutes")
                timed -> tr("Längste Zeit", "Longest hold")
                else -> tr(metric.de, metric.en)
            } + " " + when (bucket) {
                ProgressBucket.DAY -> tr("pro Trainingstag", "per training day")
                ProgressBucket.WEEK -> tr("pro Woche", "per week")
                ProgressBucket.MONTH -> tr("pro Monat", "per month")
            }
            ProgressChart(values, title = title, unit = unit, colors = glassCardColors()) { index ->
                val t = groups[index].first().time
                when (bucket) {
                    ProgressBucket.DAY -> fmtDate(t)
                    ProgressBucket.WEEK -> {
                        val monday = startOfWeek(t)
                        val sunday = nowCal().apply { timeInMillis = monday; add(java.util.Calendar.DAY_OF_MONTH, 6) }
                        fmtShortDate(monday) + " – " + fmtDate(sunday.timeInMillis)
                    }
                    ProgressBucket.MONTH -> SimpleDateFormat("LLLL yyyy", appLocale()).format(Date(t))
                }
            }
            if (values.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                fun axisLabel(t: Long) = when (bucket) {
                    ProgressBucket.DAY -> fmtShortDate(t)
                    ProgressBucket.WEEK -> fmtShortDate(startOfWeek(t))
                    ProgressBucket.MONTH -> SimpleDateFormat("LLL yyyy", appLocale()).format(Date(t))
                }
                Text(axisLabel(groups.first().first().time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(axisLabel(groups.last().last().time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Prozente vom 1RM (Effort.kt)
        if (strength) OneRmTable(Math.round(history.maxOf { oneRepMax(it.weight, it.reps) } * 2) / 2.0)
    }
}

/** Leicht durchsichtige Karten (Übungsdetails mit Hintergrundbild) – überall gleich. */
@Composable
fun glassCardColors(): CardColors =
    CardDefaults.cardColors(
        containerColor = CardDefaults.cardColors().containerColor.copy(alpha = 0.82f),
        // Schriftfarbe ausdrücklich setzen: bei durchsichtigem Hintergrund kann Compose sie nicht ableiten (sonst Schwarz)
        contentColor = MaterialTheme.colorScheme.onSurface
    )

/**
 * Motivierende Zeile mit dem Rekord (oben im Reiter „Training“):
 * erstes Mal / neuer Rekord heute / bisheriger Rekord mit Ansporn.
 * Kraft: schwerster Satz (bei Gleichstand mehr Wdh.); Cardio und Zeitübungen: längste Einheit.
 */
@Composable
fun RecordLine(allSets: List<GymSet>, cardio: Boolean, timed: Boolean) {
    val history = allSets.top() // ohne Aufwärm-/Drop-Sätze
    val today = dayKey(nowMs())
    val best = if (cardio || timed) history.maxByOrNull { it.reps }
    else history.maxWithOrNull(compareBy<GymSet>({ it.weight }, { it.reps }))
    val before = history.filter { dayKey(it.time) != today }
    val beatsOld = best != null && dayKey(best.time) == today && before.isNotEmpty() &&
        before.none { if (cardio || timed) it.reps >= best.reps else it.weight > best.weight || (it.weight == best.weight && it.reps >= best.reps) }

    val (emoji, text) = when {
        best == null -> "💪" to tr("Erstes Mal – heute setzt du deinen ersten Rekord!", "First time – today you set your first record!")
        beatsOld -> "🔥" to tr("Neuer Rekord heute: ", "New record today: ") + fmtSet(best, cardio) + tr(" – stark!", " – great job!")
        else -> "🏆" to tr("Rekord: ", "Record: ") + fmtSet(best, cardio) + " (${fmtDate(best.time)})" +
            tr(" – schaffst du heute mehr?", " – can you beat it today?")
    }
    Card(Modifier.fillMaxWidth(), colors = glassCardColors()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/**
 * Karte eines Trainingstags im Verlauf (Übungsdetails und Trainingsmodus):
 * Kopfzeile mit Sätzen/Volumen, darunter die Sätze – neuester oben, Zeile antippen = bearbeiten.
 */
@Composable
fun HistoryDayCard(store: GymStore, day: String, daySets: List<GymSet>, cardio: Boolean, timed: Boolean, repeatable: Boolean = false) {
    val work = daySets.work() // Kopfzeile ohne Aufwärmsätze
    Card(Modifier.fillMaxWidth(), colors = glassCardColors()) {
        Column(Modifier.padding(12.dp)) {
            Text(
                if (cardio)
                    "$day · " + plural(work.size, tr("Einheit", "session"), tr("Einheiten", "sessions")) +
                        " · ${work.sumOf { it.reps }} " + tr("Min gesamt", "min total")
                else if (timed)
                    "$day · " + plural(work.size, tr("Satz", "set"), tr("Sätze", "sets")) +
                        " · " + tr("gesamt ", "total ") + fmtSeconds(work.sumOf { it.reps })
                else
                    "$day · " + plural(work.size, tr("Satz", "set"), tr("Sätze", "sets")) +
                        " · ${fmtVol(work.sumOf { it.weight * it.reps })} " + tr("Volumen", "volume"),
                style = MaterialTheme.typography.titleSmall
            )
            daySets.firstOrNull()?.let { store.noteFor(it.exercise, dayKey(it.time)) }?.let { note ->
                Text(
                    "📝 $note",
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            // Neuester Satz oben; Nummer bleibt die Reihenfolge im Training
            val sorted = daySets.sortedBy { it.time }
            val labels = setLabels(sorted)
            // ↻ nur an früheren Tagen – für heute gibt es den Chip über den Feldern
            val today = dayKey(nowMs())
            sorted.indices.reversed().forEach { i ->
                val s = sorted[i]
                SetRow(store, s, labels[i], cardio, if (repeatable && dayKey(s.time) != today) rememberRepeatAction(s) else null)
            }
        }
    }
}

/**
 * „📝 Notiz“ für heute: zeigt die Notiz der Übung (Tag = heute) oder „Notiz hinzufügen“;
 * Tippen öffnet einen Dialog. Gespeichert pro Übung und Tag (GymStore.setNote).
 */
@Composable
fun NoteButton(store: GymStore, exercise: String) {
    val today = dayKey(nowMs())
    val note = store.noteFor(exercise, today)
    var editing by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { editing = true }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("📝", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(10.dp))
        Text(
            note ?: tr("Notiz für heute hinzufügen", "Add a note for today"),
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = if (note != null) FontStyle.Italic else FontStyle.Normal,
            color = if (note != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary
        )
    }
    if (editing) {
        var text by remember { mutableStateOf(note ?: "") }
        AppDialog(
            onDismissRequest = { editing = false },
            title = { Text(tr("Notiz", "Note")) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(tr("z. B. Schulter zwickt, Sitz Stufe 4 …", "e.g. shoulder twinge, seat level 4 …")) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = { Button(onClick = { store.setNote(exercise, today, text); editing = false }) { Text(tr("Speichern", "Save")) } },
            dismissButton = {
                Row {
                    if (note != null) TextButton(onClick = { store.setNote(exercise, today, ""); editing = false }) {
                        Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { editing = false }) { Text(tr("Abbrechen", "Cancel")) }
                }
            }
        )
    }
}

/** Laufende Stoppuhren (Zeitübungen) je Übung: Startzeit. Außerhalb von SetInput, weil der Pager im Training
 *  weggewischte Seiten verwirft – die Stoppuhr liefe sonst nicht weiter. (Web: inputState in exercise.js) */
private val stopwatchStarts = mutableStateMapOf<String, Long>()
