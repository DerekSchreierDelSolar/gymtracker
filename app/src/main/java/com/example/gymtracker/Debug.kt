package com.example.gymtracker

// Debug-Menü (Roadmap 67): nur im Debug-Build erreichbar (⋮-Menü, BuildConfig.DEBUG). Web: screens/debug.js (?debug in der URL).
// Texte bewusst ohne tr(): reines Entwickler-Werkzeug, wird nicht übersetzt.

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** Verstellte App-Uhr dauerhaft merken (SharedPreferences `debug`, gerätegebunden, nicht im Backup). */
object DebugClock {
    private const val PREFS = "debug"

    /** Beim Start (GymStore) laden – im Release-Build immer echte Zeit. */
    fun load(context: Context) {
        clockOffset = if (BuildConfig.DEBUG) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("clock", 0L) else 0L
    }

    /** App-Uhr auf `time` stellen (null = echte Zeit) und die App neu starten, damit alle Bildschirme den neuen Tag sehen. */
    fun set(context: Context, time: Long?) {
        val offset = time?.let { it - System.currentTimeMillis() } ?: 0L
        // commit statt apply: der Prozess wird gleich beendet
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("clock", offset).commit()
        restartApp(context)
    }
}

/** App frisch starten (neuer Prozess) – wie ein Neuladen der Seite im Browser. */
fun restartApp(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    context.startActivity(Intent.makeRestartActivityTask(launch.component))
    Runtime.getRuntime().exit(0)
}

/**
 * Testdaten: ersetzt Sätze, Trainings, Körpergewicht, Maße und Ernährungs-Tagebuch durch ~6 Monate erfundene Daten
 * (Workouts, Lebensmittel, Ziele und Einstellungen bleiben). Web: `generateTestData` in screens/debug.js (gleiche Regeln).
 * - Mo/Mi/Fr ~18–19 Uhr (5 % um 6:30, 10 % ausgelassen), Woche 10 ganz ohne Training (Joker), Workouts reihum
 * - je Übung 1 Aufwärmsatz + Ziel-Sätze (Ziel 0 → 3) mit 8–12 Wdh., Gewicht steigt über den Zeitraum um 30 %
 * - Gewicht alle 3 Tage 86 → 81 kg, Taille/Körperfett alle 4 Wochen, Ernährung der letzten 21 Tage
 */
object TestData {
    const val BACKUP = "gym_data_before_testdata.json"
    private const val DAY = 24 * 3600 * 1000L
    private const val MIN = 60 * 1000L

    private fun baseWeight(eq: Equipment?) = when (eq) {
        Equipment.LANGHANTEL -> 40.0
        Equipment.KURZHANTEL, Equipment.KETTLEBELL -> 12.0
        Equipment.MASCHINE -> 35.0
        Equipment.KABEL -> 20.0
        Equipment.KOERPER, Equipment.BAND, Equipment.CARDIO_GERAET -> 0.0
        null -> 20.0
    }

    fun generate(root: JSONObject, now: Long, seed: Long = 42): JSONObject {
        val rnd = java.util.Random(seed)
        // Workouts: vorhandene mit Übungen, sonst die ersten drei Vorlagen
        var workouts = root.optJSONArray("workouts") ?: JSONArray()
        val usable = (0 until workouts.length()).map { workouts.getJSONObject(it) }.filter { (it.optJSONArray("exercises")?.length() ?: 0) > 0 }
            .ifEmpty {
                workouts = JSONArray()
                TEMPLATES.take(3).mapIndexed { i, t ->
                    JSONObject().put("id", now + i).put("name", t.label).put("exercises", JSONArray(t.exercises)).put("targets", JSONObject())
                        .also { workouts.put(it) }
                }
            }
        root.put("workouts", workouts)

        val start = startOfWeek(now) - 25 * 7 * DAY // 26 Wochen inkl. der aktuellen
        val span = (now - start).toDouble()
        val sets = JSONArray()
        val sessions = JSONArray()
        var k = 0
        for (week in 0 until 26) {
            if (week == 9) continue // eine Woche Lücke → Joker
            for (dayOffset in listOf(0, 2, 4)) {
                if (rnd.nextDouble() < 0.1) continue
                val day = dayStart(start + (week * 7 + dayOffset) * DAY + 12 * 3600 * 1000L)
                val begin = if (rnd.nextDouble() < 0.05) day + 6 * 60 * MIN + 30 * MIN else day + 18 * 60 * MIN + rnd.nextInt(60) * MIN
                if (begin + 90 * MIN > now) continue
                val w = usable[k++ % usable.size]
                val exercises = w.getJSONArray("exercises").let { a -> (0 until a.length()).map { a.getString(it) } }
                val targets = w.optJSONObject("targets") ?: JSONObject()
                val progress = (begin - start) / span
                var t = begin
                fun add(ex: String, weight: Double, reps: Int, type: SetType = SetType.NORMAL, rir: Int? = null, minutes: Double = 2.5) {
                    t += (minutes * MIN).toLong()
                    sets.put(JSONObject().put("id", t).put("exercise", ex).put("weight", weight).put("reps", reps).put("time", t).apply {
                        if (type != SetType.NORMAL) put("type", type.name)
                        rir?.let { put("rir", it) }
                    })
                }
                for (ex in exercises) {
                    val cat = CATALOG.firstOrNull { it.name == ex }
                    when {
                        cat?.group?.isCardio == true -> (20 + rnd.nextInt(16)).let { add(ex, 0.0, it, minutes = it.toDouble()) }
                        isTimed(ex) -> repeat(3) { add(ex, 0.0, (30 + Math.round(progress * 6) * 5).toInt(), minutes = 2.0) }
                        else -> {
                            val base = baseWeight(cat?.equipment ?: equipmentOf(ex))
                            val weight = if (base > 0) roundPlate(base * (1 + 0.3 * progress)) else 0.0
                            if (weight > 0) add(ex, roundPlate(weight * 0.5), 10, SetType.WARMUP, minutes = 2.0)
                            val n = targets.optInt(ex, 0).takeIf { it > 0 } ?: 3
                            repeat(n) { add(ex, weight, 8 + rnd.nextInt(5), rir = if (rnd.nextDouble() < 0.3) 1 + rnd.nextInt(3) else null) }
                        }
                    }
                    t += MIN
                }
                sessions.put(
                    JSONObject().put("id", begin).put("workoutId", w.getLong("id")).put("workoutName", w.getString("name"))
                        .put("exercises", JSONArray(exercises)).put("start", begin).put("end", t + 3 * MIN).put("targets", targets)
                )
            }
        }
        root.put("sets", sets)
        root.put("sessions", sessions)

        val weights = JSONArray()
        var d = start
        while (d < now) {
            val time = dayStart(d) + 7 * 60 * MIN + 30 * MIN
            if (time < now) weights.put(JSONObject().put("time", time).put("kg", Math.round((86 - 5 * (d - start) / span + (rnd.nextDouble() - 0.5) * 0.8) * 10) / 10.0))
            d += 3 * DAY
        }
        root.put("weights", weights)

        val measures = JSONArray()
        d = start
        while (d < now) {
            val p = (d - start) / span
            val time = dayStart(d) + 8 * 60 * MIN
            measures.put(JSONObject().put("time", time).put("type", "WAIST").put("value", Math.round((94 - 4 * p) * 10) / 10.0))
            measures.put(JSONObject().put("time", time + MIN).put("type", "BODYFAT").put("value", Math.round((22 - 3 * p) * 10) / 10.0))
            d += 28 * DAY
        }
        root.put("measures", measures)

        val food = JSONArray()
        val meals = listOf(MealSlot.BREAKFAST to (8 * 60 to 450), MealSlot.LUNCH to (12 * 60 + 30 to 700), MealSlot.SNACK to (16 * 60 to 200), MealSlot.DINNER to (19 * 60 to 750))
        for (back in 20 downTo 0) {
            val day = dayStart(now - back * DAY)
            for ((slot, v) in meals) {
                val time = day + v.first * MIN
                if (time > now) continue
                val kcal = Math.round(v.second * (0.85 + rnd.nextDouble() * 0.3)).toDouble()
                food.put(JSONObject().put("id", time).put("time", time).put("slot", slot.name).put("name", "Testeintrag")
                    .put("kcal", kcal).put("protein", Math.round(kcal * 0.07).toDouble()))
            }
        }
        root.put("foodLog", food)
        return root
    }

    private fun dayStart(t: Long) = nowCal().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /**
     * Aktuellen Stand sichern, Testdaten einspielen. Gibt es schon eine Sicherung, bleibt sie (sonst würde ein zweites
     * Erzeugen die echten Daten mit Testdaten überschreiben); erst „wiederherstellen“ verbraucht sie.
     */
    fun apply(context: Context, store: GymStore) {
        val json = store.exportJson()
        val backup = File(context.filesDir, BACKUP)
        if (!backup.exists()) backup.writeText(json)
        store.importJson(generate(JSONObject(json), nowMs()).toString())
    }

    fun hasBackup(context: Context) = File(context.filesDir, BACKUP).exists()

    /** Stand vor den Testdaten zurückholen; danach ist die Sicherung verbraucht (nächstes Erzeugen sichert neu). */
    fun restore(context: Context, store: GymStore) {
        val backup = File(context.filesDir, BACKUP)
        store.importJson(backup.readText())
        backup.delete()
    }
}

/** Kleine Plakette oben, solange die App-Uhr verstellt ist – damit man es nicht vergisst. */
@Composable
fun DebugClockBadge(modifier: Modifier = Modifier) {
    if (clockOffset == 0L) return
    Surface(modifier, color = Color(0xFFC62828), shape = MaterialTheme.shapes.small) {
        Text("🕒 " + weekdayShort(weekdayOf(nowMs())) + " " + fmtDateTime(nowMs()), Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
            color = Color.White, fontSize = 11.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DebugScreen(store: GymStore, onBack: () -> Unit) {
    val context = LocalContext.current
    var pickDay by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var hasBackup by remember { mutableStateOf(TestData.hasBackup(context)) }
    var confirmTestData by remember { mutableStateOf(false) }

    /** Uhr auf Tag `day` (beliebige Zeit an dem Tag) um hh:mm stellen. */
    fun at(day: Long, h: Int, m: Int) = nowCal().apply {
        timeInMillis = day; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    fun setClock(t: Long?) = DebugClock.set(context, t)

    Scaffold(topBar = {
        TopAppBar(title = { Text("🛠 Debug") }, navigationIcon = { IconAction(Ico.BACK, onClick = onBack) })
    }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DebugCard("🕒 App-Uhr") {
                val now = nowMs()
                Text("App: " + weekdayShort(weekdayOf(now)) + " " + fmtDateTime(now), style = MaterialTheme.typography.titleMedium)
                if (clockOffset != 0L) Text("Echt: " + fmtDateTime(System.currentTimeMillis()) + " · Abstand " + fmtDuration(Math.abs(clockOffset)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Ändern startet die App neu. Neue Sätze/Trainings bekommen die App-Zeit.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val year = nowCal().get(Calendar.YEAR)
                    fun dateOf(y: Int, month: Int, day: Int) = nowCal().apply { set(y, month, day, 12, 0, 0) }.timeInMillis
                    DebugChip("−1 Tag") { setClock(now - 24 * 3600_000L) }
                    DebugChip("+1 Std") { setClock(now + 3600_000L) }
                    DebugChip("+1 Tag") { setClock(now + 24 * 3600_000L) }
                    DebugChip("+1 Woche") { setClock(now + 7 * 24 * 3600_000L) }
                    DebugChip("Datum wählen …") { pickDay = true }
                    DebugChip("Silvester 23:55") { setClock(at(dateOf(year, Calendar.DECEMBER, 31), 23, 55)) }
                    DebugChip("1. Januar 9:00") { setClock(at(dateOf(year + 1, Calendar.JANUARY, 1), 9, 0)) }
                    DebugChip("Nächster Montag 8:00") {
                        setClock(at(startOfWeek(now) + 7 * 24 * 3600_000L + 12 * 3600_000L, 8, 0))
                    }
                    DebugChip("Monatserster 9:00") {
                        setClock(at(nowCal().apply { add(Calendar.MONTH, 1); set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis, 9, 0))
                    }
                    DebugChip("Früh 6:30") { setClock(at(now, 6, 30)) }
                    DebugChip("Spät 21:30") { setClock(at(now, 21, 30)) }
                    if (clockOffset != 0L) DebugChip("✓ Echte Zeit", highlight = true) { setClock(null) }
                }
            }

            DebugCard("🧪 Testdaten") {
                Text("Ersetzt Sätze, Trainings, Gewicht, Maße und Ernährungs-Tagebuch durch ~6 Monate erfundene Daten " +
                    "(Mo/Mi/Fr, steigende Gewichte, eine Lücken-Woche). Workouts, Lebensmittel, Ziele und Einstellungen bleiben. " +
                    "Vorher wird der Stand nach ${TestData.BACKUP} gesichert (eine vorhandene Sicherung bleibt).",
                    style = MaterialTheme.typography.bodySmall)
                Button(onClick = { confirmTestData = true }, enabled = busy == null) { Text("6 Monate Testdaten erzeugen") }
                OutlinedButton(onClick = {
                    runCatching { TestData.restore(context, store) }
                        .onSuccess { message = "Stand vor den Testdaten wiederhergestellt"; hasBackup = false }
                        .onFailure { message = "Fehler: ${it.message}" }
                }, enabled = hasBackup && busy == null) { Text("Stand vor den Testdaten wiederherstellen") }
            }
            if (confirmTestData) AlertDialog(
                onDismissRequest = { confirmTestData = false },
                title = { Text("Testdaten erzeugen?") },
                text = {
                    Text(if (hasBackup) "Ersetzt Sätze, Trainings, Gewicht, Maße und Tagebuch. Die vorhandene Sicherung (Stand vor den ersten Testdaten) bleibt erhalten."
                        else "Ersetzt deine Sätze, Trainings, Gewicht, Maße und Tagebuch. Der jetzige Stand wird vorher gesichert.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmTestData = false
                        busy = "Erzeuge Testdaten …"
                        runCatching { TestData.apply(context, store) }
                            .onSuccess { message = "Testdaten erzeugt: ${store.sessions.size} Trainings, ${store.sets.size} Sätze"; hasBackup = true }
                            .onFailure { message = "Fehler: ${it.message}" }
                        busy = null
                    }) { Text("Ersetzen") }
                },
                dismissButton = { TextButton(onClick = { confirmTestData = false }) { Text("Abbrechen") } }
            )

            DebugCard("🔔 Auslösen") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // wie der Wecker um die eingestellte Uhrzeit: über den echten ReminderReceiver (beachtet Aus/Pause/Plan)
                    DebugChip("Erinnerung wie geplant") {
                        context.sendBroadcast(Intent(context, ReminderReceiver::class.java))
                        message = when {
                            !Reminder.enabled(context) -> "Erinnerung ist in den Einstellungen aus – nichts gezeigt"
                            store.isPaused -> "Pause-Modus an – keine Erinnerung (richtig so)"
                            dueToday(store) == null -> "Heute nichts geplant – keine Erinnerung"
                            else -> "Erinnerung gesendet (Benachrichtigung prüfen)"
                        }
                    }
                    DebugChip("Erinnerung erzwingen") {
                        val w = dueToday(store) ?: planPick(store)?.workout ?: store.workouts.firstOrNull()
                        if (w == null) message = "Kein Workout vorhanden" else { Reminder.notify(context, w, store); message = "Erinnerung für „${w.name}“ gezeigt" }
                    }
                    DebugChip("Maß-Erinnerung erzwingen") {
                        if (store.measures.isEmpty()) message = "Noch keine Messung – nichts gezeigt"
                        else { MeasureReminder.notify(context, store); message = "Maß-Erinnerung gezeigt" }
                    }
                    DebugChip("Pause 10 s (Benachrichtigung)") {
                        RestTimer.show(context, nowMs() + 10_000, store.workouts.firstOrNull()?.exercises?.firstOrNull() ?: "Bankdrücken (Langhantel)")
                        message = "Pausen-Benachrichtigung läuft (App in den Hintergrund legen, um „Pause vorbei“ zu sehen)"
                    }
                }
            }

            DebugCard("🧹 Sonstiges") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DebugChip("Bedienhinweise zurücksetzen") { Hints.reset(); message = "Hinweise werden wieder gezeigt" }
                    DebugChip("Zwischenspeicher leeren") { store.invalidate(); message = "Cache geleert" }
                }
                Text("revision ${store.revision} · ${store.sets.size} Sätze · ${store.sessions.size} Trainings · ${store.weights.size} Gewichte · " +
                    "${store.foodLog.size} Ernährungs-Einträge", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (pickDay) DayPickerDialog(nowMs(), onPicked = { day ->
        pickDay = false
        val c = nowCal()
        setClock(nowCal().apply {
            timeInMillis = day; set(Calendar.HOUR_OF_DAY, c.get(Calendar.HOUR_OF_DAY)); set(Calendar.MINUTE, c.get(Calendar.MINUTE))
        }.timeInMillis)
    }, onDismiss = { pickDay = false })
}

@Composable
private fun DebugCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun DebugChip(label: String, highlight: Boolean = false, onClick: () -> Unit) {
    if (highlight) Button(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(label) }
    else OutlinedButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(label) }
}
