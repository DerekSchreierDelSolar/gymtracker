package com.example.gymtracker

import com.example.gymtracker.ui.theme.Accent

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class GymStore(context: Context) {
    private val appContext = context.applicationContext.also { Translations.assets = it.assets; DebugClock.load(it) } // vor load(): setzt die Sprache
    private val file = File(context.filesDir, "gym_data.json")

    /**
     * Zählt jede Änderung der Daten hoch (save, Import, Laden). Auswertungen, die alle Sätze/Trainings durchgehen
     * (allSessions, sessionStats, recordEvents, Abzeichen, XP …), werden über `memo` nur einmal pro Stand berechnet
     * statt bei jedem Neuzeichnen – wie ein Cache mit Versionsnummer (vgl. useMemo mit Abhängigkeit).
     * Vor init { load() }!
     */
    var revision by mutableIntStateOf(0)
        private set
    private val memoCache = HashMap<Any, Any?>()
    private var memoRev = -1
    private var memoDay = -1

    /**
     * Ergebnis von `compute` für `key`, zwischengespeichert bis zur nächsten Änderung (oder bis Mitternacht).
     * Liest `revision` (Compose-State) → wer memo im Composable aufruft, wird bei jeder Änderung neu gezeichnet.
     * compute darf nur von den gespeicherten Daten abhängen (und der Sprache – setLanguage speichert ebenfalls).
     */
    fun <T> memo(key: Any, compute: () -> T): T {
        val rev = revision
        val day = dayKey(nowMs())
        if (rev != memoRev || day != memoDay) { memoCache.clear(); memoRev = rev; memoDay = day }
        if (memoCache.containsKey(key)) {
            @Suppress("UNCHECKED_CAST")
            return memoCache[key] as T
        }
        return compute().also { memoCache[key] = it }
    }

    private fun changed() { revision++ }
    /** Zwischenspeicher verwerfen (Debug-Menü). */
    fun invalidate() = changed()
    val exercises = mutableStateListOf<String>()
    val sets = mutableStateListOf<GymSet>()
    /** Muskelgruppe pro Übung (Übungsname → Gruppe). */
    private val groups = mutableStateMapOf<String, MuscleGroup>()
    val workouts = mutableStateListOf<Workout>()
    val sessions = mutableStateListOf<TrainingSession>()
    /** Gewichtsverlauf, älteste zuerst */
    val weights = mutableStateListOf<WeightEntry>()
    /** Körpermaße + Körperfett (Measures.kt), älteste zuerst. Vor init { load() }! */
    val measures = mutableStateListOf<Measure>()
    /** Ernährung (Nutrition.kt): Lebensmittel, Mahlzeit-Vorlagen, Tagebuch (älteste zuerst). Vor init { load() }! */
    val foods = mutableStateListOf<Food>()
    val meals = mutableStateListOf<Meal>()
    val foodLog = mutableStateListOf<FoodEntry>()
    /** Tagesziele kcal/Eiweiß (0 = keins), JSON settings.kcalGoal/proteinGoal. Vor init { load() }! */
    var nutritionGoal by mutableStateOf(NutritionGoal())
        private set
    /** Langfristige Ziele (Goals.kt), Reihenfolge = Anlegen. Vor init { load() }! */
    val goals = mutableStateListOf<Goal>()
    /** Pausen (Urlaub/krank, Pause.kt), älteste zuerst; to = null = läuft noch. JSON `pauses` nur wenn nicht leer. Vor init { load() }! */
    val pauses = mutableStateListOf<Pause>()
    /** Übersprungene Trainings (Skip.kt), JSON `skips` nur wenn nicht leer. Vor init { load() }! */
    val skips = mutableStateListOf<Skip>()
    /** Lieblingsübungen (★, in Listen zuerst), Reihenfolge = Markieren. JSON `favorites` nur wenn nicht leer. Vor init { load() }! */
    val favorites = mutableStateListOf<String>()
    /** Notizen pro Übung und Tag: "Übung|Tag" (Tag = dayKey) → Text. Vor init { load() }! */
    private val notes = mutableStateMapOf<String, String>()
    /** Standard-Pausenlänge in Sekunden (0 = kein Pausen-Timer). `private set`: nur über setRest() änderbar. */
    var restSeconds by mutableIntStateOf(90)
        private set

    fun setRest(seconds: Int) {
        restSeconds = seconds
        save()
    }

    /** Meerschweinchen-Sprüche im Summary (Roadmap 64, Quotes.kt); JSON settings.quotes = false nur wenn aus. */
    var quotesOn by mutableStateOf(true)
        private set

    fun setQuotes(on: Boolean) {
        quotesOn = on
        save()
    }

    /** Automatisch zur nächsten Übung, wenn das Satzziel erreicht ist (Roadmap 33, AutoNext.kt); JSON settings.autoNext = false nur wenn aus. */
    var autoNextOn by mutableStateOf(true)
        private set

    fun setAutoNext(on: Boolean) {
        autoNextOn = on
        save()
    }

    /** „Mein Studio“ (Machines.kt): Marken der Geräte; JSON settings.studio nur wenn nicht leer. */
    var studioBrands by mutableStateOf<List<String>>(emptyList())
        private set

    /** Übungslisten auf diese Marken filtern; JSON settings.studioOnly = true nur wenn an. */
    var studioOnly by mutableStateOf(false)
        private set

    fun toggleStudioBrand(brand: String) {
        studioBrands = if (brand in studioBrands) studioBrands - brand else studioBrands + brand
        if (studioBrands.isEmpty()) studioOnly = false
        save()
    }

    fun changeStudioOnly(on: Boolean) {
        studioOnly = on
        save()
    }

    /** Reihenfolge der Startseiten-Karten (Roadmap 70, HomeCards.kt): IDs, leer = Standard. JSON settings.homeCards nur wenn abweichend. */
    var homeCards by mutableStateOf<List<String>>(emptyList())
        private set

    fun changeHomeCards(ids: List<String>) {
        homeCards = if (orderedHomeCards(ids) == HomeCardId.entries) emptyList() else orderedHomeCards(ids).map { it.key }
        save()
    }

    /** Ausgeblendete Startseiten-Karten (Roadmap 41): IDs; JSON settings.homeHidden nur wenn nicht leer. */
    var homeHidden by mutableStateOf<List<String>>(emptyList())
        private set

    fun setHomeCardHidden(id: HomeCardId, hidden: Boolean) {
        homeHidden = if (hidden) (homeHidden + id.key).distinct() else homeHidden - id.key
        save()
    }

    /** Reihenfolge und Sichtbarkeit auf Standard */
    fun resetHomeCards() {
        homeCards = emptyList()
        homeHidden = emptyList()
        save()
    }

    /** Zeitpunkt des letzten Exports (0 = noch nie). */
    var lastExport by mutableLongStateOf(0L)
        private set

    fun markExported() {
        lastExport = nowMs()
        save()
    }

    /**
     * Wochenziel: so viele Trainings pro Woche (für das Dashboard).
     * Muss VOR `init { load() }` stehen – Kotlin initialisiert Properties in Reihenfolge.
     */
    var weeklyGoal by mutableIntStateOf(3)
        private set

    /** Trainingsblock mit Deload (Cycle.kt), null = aus. Vor init { load() }! */
    var cycle by mutableStateOf<TrainingCycle?>(null)
        private set

    fun changeCycle(c: TrainingCycle?) { cycle = c; save() }

    /** Optionales Profil für genauere Kalorien (Stats.kt). Vor init { load() }! */
    var profile by mutableStateOf(Profile())
        private set

    fun updateProfile(p: Profile) {
        profile = p
        save()
    }

    /** Design: "system" (folgt dem Handy), "light", "dark" oder "oled". */
    var themeMode by mutableStateOf("system")
        private set

    var accent by mutableStateOf(Accent.INDIGO)
        private set

    fun chooseAccent(value: Accent) {
        accent = value
        save()
    }

    fun setTheme(mode: String) {
        themeMode = mode
        save()
    }

    /** Sprache: Code aus LANGUAGES (I18n.kt). Setzt auch den globalen State appLanguage. */
    fun setLanguage(lang: String) {
        appLanguage = lang
        save()
    }

    /** Gewichtseinheit: "kg" oder "lb" (nur Anzeige/Eingabe, gespeichert wird immer kg). Setzt weightUnit. */
    fun setUnit(unit: String) {
        weightUnit = unit
        save()
    }

    init { load() }

    private fun load() {
        changed()
        if (!file.exists()) return
        try {
            val text = file.readText()
            readFrom(JSONObject(text))
            // Alte Übungsnamen wurden beim Lesen umbenannt → gleich in neuer Form speichern
            if (RENAMED_EXERCISES.keys.any { "\"$it\"" in text }) save()
        } catch (e: Exception) {
            e.printStackTrace()
            // Datei ist beschädigt: Kopie aufheben, bevor der nächste save() sie überschreibt
            runCatching {
                file.copyTo(File(file.parentFile, "gym_data_corrupt_${System.currentTimeMillis()}.json"))
                // Nur die 3 neuesten Kopien behalten (sonst wächst der Speicher bei wiederholten Fehlern)
                file.parentFile?.listFiles { f -> f.name.startsWith("gym_data_corrupt_") }
                    ?.sortedByDescending { it.name }?.drop(3)?.forEach { it.delete() }
            }
        }
    }

    /**
     * Speichert atomar: erst in eine temporäre Datei schreiben, dann umbenennen.
     * Stürzt die App mitten im Schreiben ab, bleibt die alte Datei vollständig erhalten.
     */
    private fun save() {
        changed()
        try {
            val tmp = File(file.parentFile, "gym_data.json.tmp")
            tmp.writeText(toJson().toString())
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        } catch (e: Exception) {
            // z. B. Speicher voll: nicht abstürzen, aber deutlich melden (die Daten sind nur im Arbeitsspeicher)
            e.printStackTrace()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(
                    appContext,
                    tr("Speichern fehlgeschlagen – ist der Speicher voll?", "Saving failed – is the storage full?"),
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ----- Export / Import -----

    /** Alle Daten als formatiertes JSON (für die Backup-Datei). */
    fun exportJson(): String = toJson().toString(2)

    /** Was in einer Backup-Datei steckt – null, wenn es keine gültige GymTracker-Sicherung ist. */
    data class BackupInfo(val exercises: Int, val sets: Int, val workouts: Int, val sessions: Int)

    fun inspectBackup(text: String): BackupInfo? = runCatching {
        val root = JSONObject(text)
        // Mindestens die beiden Kernlisten müssen vorhanden sein
        val ex = root.getJSONArray("exercises")
        val s = root.getJSONArray("sets")
        BackupInfo(
            exercises = ex.length(),
            sets = s.length(),
            workouts = root.optJSONArray("workouts")?.length() ?: 0,
            sessions = root.optJSONArray("sessions")?.length() ?: 0
        )
    }.getOrNull()

    /**
     * Ersetzt alle Daten durch die Sicherung. Die bisherigen Daten werden vorher
     * nach gym_data_before_import.json kopiert. Wirft eine Exception bei ungültigem JSON –
     * in dem Fall bleibt alles unverändert.
     */
    fun importJson(text: String) {
        val root = JSONObject(text)           // zuerst parsen: bei Fehler wird nichts verändert
        if (file.exists()) {
            file.copyTo(File(file.parentFile, "gym_data_before_import.json"), overwrite = true)
        }
        clearAll()
        try {
            readFrom(root)
        } catch (e: Exception) {
            // Fehlerhafte Sicherung (z. B. Satz ohne Zeit): halb eingelesene Daten verwerfen und den alten
            // Stand aus der Datei zurückholen – sonst würde der nächste save() ihn überschreiben.
            clearAll()
            load()
            throw e
        }
        save()
    }

    private fun clearAll() {
        changed()
        exercises.clear(); sets.clear(); groups.clear(); workouts.clear(); sessions.clear(); weights.clear(); notes.clear(); goals.clear(); measures.clear(); favorites.clear(); pauses.clear(); skips.clear()
        CustomMeta.equipment.clear(); CustomMeta.timed.clear(); CustomMeta.muscles.clear()
        profile = Profile()
        cycle = null
        weeklyGoal = 3 // Sicherung ohne „settings“ → Standard statt des alten Werts
        quotesOn = true
        autoNextOn = true
        studioBrands = emptyList()
        studioOnly = false
        homeCards = emptyList()
        homeHidden = emptyList()
        foods.clear(); meals.clear(); foodLog.clear()
        nutritionGoal = NutritionGoal()
    }

    private fun readFrom(root: JSONObject) {
        run {
            val ex = root.optJSONArray("exercises") ?: JSONArray()
            for (i in 0 until ex.length()) migrateName(ex.getString(i)).let { if (it !in exercises) exercises.add(it) }
            val fav = root.optJSONArray("favorites") ?: JSONArray()
            for (i in 0 until fav.length()) migrateName(fav.optString(i)).let { if (it.isNotEmpty() && it !in favorites) favorites.add(it) }
            val g = root.optJSONObject("groups") ?: JSONObject()
            val oldArms = mutableListOf<String>() // frühere Kategorie „ARME“ → nach den Muskeln aufteilen (unten)
            g.keys().forEach { key ->
                val n = migrateName(key)
                // Katalog-Übungen: Kategorie kommt immer aus dem Katalog (nicht speichern, sonst wirken alte Zuordnungen weiter)
                if (catalogGroup(n) != null) return@forEach
                if (g.getString(key) == "ARME") { oldArms += n; return@forEach }
                runCatching { MuscleGroup.valueOf(g.getString(key)) }
                    .onSuccess { groups[n] = it }
            }
            // Eigene Übungen: Gerät und Zeit-Messung
            val eq = root.optJSONObject("customEquipment") ?: JSONObject()
            eq.keys().forEach { key ->
                runCatching { Equipment.valueOf(eq.getString(key)) }
                    .onSuccess { CustomMeta.equipment[migrateName(key)] = it }
            }
            val tm = root.optJSONArray("customTimed") ?: JSONArray()
            for (i in 0 until tm.length()) CustomMeta.timed.add(migrateName(tm.getString(i)))
            // Eigene Übungen: Muskeln fürs Körperdiagramm { "Name": { "primary": [...], "secondary": [...] } }
            val mu = root.optJSONObject("customMuscles") ?: JSONObject()
            mu.keys().forEach { key ->
                val o = mu.optJSONObject(key) ?: return@forEach
                fun ids(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getString(it) }.filter { it in MUSCLES }
                CustomMeta.muscles[migrateName(key)] = MuscleSet(ids(o.optJSONArray("primary")), ids(o.optJSONArray("secondary")))
            }
            // Eigene Übungen der früheren Kategorie „Arme“: nach dem Hauptmuskel aufteilen (sonst Bizeps)
            for (n in oldArms) groups[n] = migrateArmGroup(CustomMeta.muscles[n])
            val settings = root.optJSONObject("settings")
            accent = Accent.from(settings?.optString("accent"))
            themeMode = settings?.optString("theme")?.takeIf { it in listOf("light", "dark", "oled") } ?: "system"
            settings?.let {
                weeklyGoal = it.optInt("weeklyGoal", 3)
                nutritionGoal = NutritionGoal(it.optInt("kcalGoal", 0).coerceIn(0, 10000), it.optInt("proteinGoal", 0).coerceIn(0, 1000))
            }
            // Ernährung: Ungültiges überspringen, doppelte IDs nur einmal
            fun objs(name: String): List<JSONObject> = root.optJSONArray(name)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
            objs("foods").mapNotNull { Food.fromJson(it) }.distinctBy { it.id }.let { foods.addAll(it) }
            objs("meals").mapNotNull { Meal.fromJson(it) }.distinctBy { it.id }.let { meals.addAll(it) }
            objs("foodLog").mapNotNull { FoodEntry.fromJson(it) }.distinctBy { it.id }.sortedBy { it.time }.let { foodLog.addAll(it) }
            // Profil (optional): ungültige Werte werden ignoriert
            profile = root.optJSONObject("profile")?.let { p ->
                Profile(
                    sex = p.optString("sex").takeIf { it == "m" || it == "f" },
                    birthYear = p.optInt("birthYear", 0).takeIf { Profile.validYear(it) },
                    heightCm = p.optInt("height", 0).takeIf { Profile.validHeight(it) }
                )
            } ?: Profile()
            cycle = root.optJSONObject("cycle")?.let { c ->
                val w = c.optInt("weeks", 0)
                if (c.has("start") && w in 2..8) TrainingCycle(c.getLong("start"), w) else null
            }
            // Ziele: unbekannter Typ, fehlende Übung oder Zielwert ≤ 0 → überspringen
            // Pausen: ohne Beginn oder Ende vor Beginn → überspringen; nur die letzte darf noch laufen
            val pa = root.optJSONArray("pauses") ?: JSONArray()
            for (i in 0 until pa.length()) {
                val o = pa.optJSONObject(i) ?: continue
                val from = o.optLong("from", 0L)
                val to = if (o.has("to") && !o.isNull("to")) o.optLong("to", 0L) else null // "to": null = läuft noch (wie Web)
                if (from <= 0 || (to != null && to < from)) continue
                pauses.add(Pause(from, to))
            }
            pauses.sortBy { it.from }
            pauses.dropLast(1).forEachIndexed { i, p -> if (p.to == null) pauses[i] = p.copy(to = pauses[i + 1].from) }
            // Übersprungene Trainings: nur die letzten SKIP_KEEP_DAYS Tage behalten
            val oldest = dayKey(nowMs() - SKIP_KEEP_DAYS * 86_400_000L)
            val sk = root.optJSONArray("skips") ?: JSONArray()
            for (i in 0 until sk.length()) {
                val o = sk.optJSONObject(i) ?: continue
                val id = o.optLong("workoutId", 0L)
                val day = o.optInt("day", 0)
                if (id != 0L && day >= oldest && skips.none { it.workoutId == id && it.day == day }) skips.add(Skip(id, day))
            }
            val go = root.optJSONArray("goals") ?: JSONArray()
            for (i in 0 until go.length()) {
                val o = go.optJSONObject(i) ?: continue
                val type = GoalType.parse(o.optString("type")) ?: continue
                val ex = o.optString("exercise").ifEmpty { null }?.let { migrateName(it) }
                val target = o.optDouble("target", 0.0)
                if ((type.needsExercise && ex == null) || !(target > 0)) continue
                goals.add(Goal(o.optLong("id", i.toLong()), type, ex.takeIf { type.needsExercise }, target,
                    o.optDouble("start", 0.0).takeIf { !it.isNaN() } ?: 0.0, o.optLong("created", 0L)))
            }
            val wo = root.optJSONArray("workouts") ?: JSONArray()
            for (i in 0 until wo.length()) {
                val o = wo.getJSONObject(i)
                val list = o.optJSONArray("exercises") ?: JSONArray()
                workouts.add(
                    Workout(
                        id = o.getLong("id"),
                        name = o.getString("name"),
                        exercises = (0 until list.length()).map { migrateName(list.getString(it)) },
                        targets = o.optJSONObject("targets").toIntMap().mapKeys { migrateName(it.key) },
                        days = o.optJSONArray("days")?.let { d -> (0 until d.length()).map { d.getInt(it) }.filter { it in 1..7 }.toSet() }.orEmpty(),
                        links = o.optJSONArray("links")?.let { l -> (0 until l.length()).map { migrateName(l.getString(it)) }.toSet() }.orEmpty(),
                        // nur echte Zahlen (toIntMap machte aus Text 1 s); Web gleich
                        rests = o.optJSONObject("rests")?.let { r -> r.keys().asSequence().mapNotNull { k -> (r.opt(k) as? Number)?.toInt()?.takeIf { it in 0..MAX_REST_SECONDS }?.let { migrateName(k) to it } }.toMap() }.orEmpty(),
                        // Wdh.-Schema (Roadmap 29): Ungültiges fällt weg
                        reps = o.optJSONObject("reps").toStringMap().mapKeys { migrateName(it.key) }.filterValues { parseRepScheme(it) != null },
                        // % vom 1RM (Roadmap 76)
                        load = o.optJSONObject("load").toStringMap().mapKeys { migrateName(it.key) }.filterValues { parseLoad(it) != null },
                        // Standardgewicht in kg: nur echte Zahlen
                        defaultWeights = o.optJSONObject("defaultWeights")?.let { r -> r.keys().asSequence().mapNotNull { k -> (r.opt(k) as? Number)?.toDouble()?.takeIf { it in 0.0..MAX_DEFAULT_WEIGHT }?.let { migrateName(k) to it } }.toMap() }.orEmpty()
                    )
                )
            }
            settings?.let {
                restSeconds = it.optInt("restSeconds", 90)
                quotesOn = it.optBoolean("quotes", true)
                autoNextOn = it.optBoolean("autoNext", true)
                studioBrands = it.optJSONArray("studio")?.let { a -> (0 until a.length()).mapNotNull { i -> (a.opt(i) as? String)?.takeIf { s -> s.isNotEmpty() } }.distinct() } ?: emptyList()
                studioOnly = it.optBoolean("studioOnly", false) && studioBrands.isNotEmpty()
                homeCards = it.optJSONArray("homeCards")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optString(i).takeIf { s -> s.isNotEmpty() } } } ?: emptyList()
                homeHidden = it.optJSONArray("homeHidden")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optString(i).takeIf { s -> s.isNotEmpty() } }.distinct() } ?: emptyList()
                lastExport = it.optLong("lastExport", 0L)
                appLanguage = it.optString("language", "de")
                weightUnit = if (it.optString("unit") == "lb") "lb" else "kg"
            }
            val we = root.optJSONArray("weights") ?: JSONArray()
            weights.addAll(
                (0 until we.length()).map {
                    val o = we.getJSONObject(it)
                    WeightEntry(o.getLong("time"), o.getDouble("kg"))
                }.sortedBy { it.time }
            )
            // Körpermaße: unbekannter Typ oder Wert außerhalb des Bereichs → überspringen
            val me = root.optJSONArray("measures") ?: JSONArray()
            for (i in 0 until me.length()) {
                val o = me.optJSONObject(i) ?: continue
                val t = MeasureType.parse(o.optString("type")) ?: continue
                val v = o.optDouble("value", Double.NaN)
                if (!o.has("time") || v.isNaN() || v !in t.min..t.max) continue
                measures.add(Measure(o.getLong("time"), t, v))
            }
            measures.sortBy { it.time }
            // Notizen: { "Übung": { "20261119": "Text" } }
            val no = root.optJSONObject("notes") ?: JSONObject()
            no.keys().forEach { ex ->
                val days = no.optJSONObject(ex) ?: return@forEach
                days.keys().forEach { d -> d.toIntOrNull()?.let { notes["${migrateName(ex)}|$it"] = days.getString(d) } }
            }
            val se = root.optJSONArray("sessions") ?: JSONArray()
            for (i in 0 until se.length()) {
                val o = se.getJSONObject(i)
                val list = o.optJSONArray("exercises") ?: JSONArray()
                sessions.add(
                    TrainingSession(
                        id = o.getLong("id"),
                        workoutId = o.getLong("workoutId"),
                        workoutName = o.getString("workoutName"),
                        exercises = (0 until list.length()).map { migrateName(list.getString(it)) },
                        start = o.getLong("start"),
                        end = o.getLong("end"),
                        targets = o.optJSONObject("targets").toIntMap().mapKeys { migrateName(it.key) },
                        reps = o.optJSONObject("reps").toStringMap().mapKeys { migrateName(it.key) }.filterValues { parseRepScheme(it) != null },
                        hr = HeartRate.fromJson(o.optJSONObject("hr"))
                    )
                )
            }
            val s = root.optJSONArray("sets") ?: JSONArray()
            for (i in 0 until s.length()) {
                val o = s.getJSONObject(i)
                sets.add(
                    GymSet(
                        id = o.getLong("id"),
                        exercise = migrateName(o.getString("exercise")),
                        weight = o.getDouble("weight"),
                        reps = o.getInt("reps"),
                        time = o.getLong("time"),
                        type = SetType.parse(o.optString("type").ifEmpty { null }),
                        rir = if (o.has("rir")) o.optInt("rir", -1).takeIf { it in 0..10 } else null
                    )
                )
            }
        }
    }

    private fun toJson(): JSONObject {
        val root = JSONObject()
        root.put("app", "GymTracker")
        root.put("version", 1)
        root.put("exercises", JSONArray(exercises.toList()))
        val g = JSONObject()
        groups.forEach { (name, group) -> g.put(name, group.name) }
        root.put("groups", g)
        root.put("customEquipment", JSONObject().also { o -> CustomMeta.equipment.forEach { (k, v) -> o.put(k, v.name) } })
        root.put("customTimed", JSONArray(CustomMeta.timed.toList()))
        root.put("customMuscles", JSONObject().also { o ->
            CustomMeta.muscles.forEach { (k, m) ->
                o.put(k, JSONObject().put("primary", JSONArray(m.primary)).put("secondary", JSONArray(m.secondary)))
            }
        })
        val wo = JSONArray()
        workouts.forEach { w ->
            val o = JSONObject()
            o.put("id", w.id)
            o.put("name", w.name)
            o.put("exercises", JSONArray(w.exercises))
            o.put("targets", w.targets.toJson())
            if (w.days.isNotEmpty()) o.put("days", JSONArray(w.days.sorted()))
            w.links.filter { it in w.exercises }.takeIf { it.isNotEmpty() }?.let { o.put("links", JSONArray(it)) }
            w.rests.filterKeys { it in w.exercises }.takeIf { it.isNotEmpty() }?.let { o.put("rests", it.toJson()) }
            w.reps.filterKeys { it in w.exercises }.takeIf { it.isNotEmpty() }?.let { r -> o.put("reps", JSONObject().also { j -> r.forEach { (k, v) -> j.put(k, v) } }) }
            w.load.filterKeys { it in w.exercises }.takeIf { it.isNotEmpty() }?.let { r -> o.put("load", JSONObject().also { j -> r.forEach { (k, v) -> j.put(k, v) } }) }
            w.defaultWeights.filterKeys { it in w.exercises }.takeIf { it.isNotEmpty() }?.let { r -> o.put("defaultWeights", JSONObject().also { j -> r.forEach { (k, v) -> j.put(k, v) } }) }
            wo.put(o)
        }
        root.put("workouts", wo)
        val se = JSONArray()
        sessions.forEach { t ->
            val o = JSONObject()
            o.put("id", t.id)
            o.put("workoutId", t.workoutId)
            o.put("workoutName", t.workoutName)
            o.put("exercises", JSONArray(t.exercises))
            o.put("start", t.start)
            o.put("end", t.end)
            o.put("targets", t.targets.toJson())
            t.reps.takeIf { it.isNotEmpty() }?.let { r -> o.put("reps", JSONObject().also { j -> r.forEach { (k, v) -> j.put(k, v) } }) }
            t.hr?.let { o.put("hr", it.toJson()) }
            se.put(o)
        }
        root.put("sessions", se)
        root.put("weights", JSONArray().also { arr ->
            weights.forEach { arr.put(JSONObject().put("time", it.time).put("kg", it.kg)) }
        })
        if (measures.isNotEmpty()) root.put("measures", JSONArray().also { arr ->
            measures.forEach { arr.put(JSONObject().put("time", it.time).put("type", it.type.name).put("value", it.value)) }
        })
        root.put("notes", JSONObject().also { o ->
            notes.forEach { (key, text) ->
                val ex = key.substringBeforeLast('|')
                val day = key.substringAfterLast('|')
                (o.optJSONObject(ex) ?: JSONObject().also { o.put(ex, it) }).put(day, text)
            }
        })
        root.put(
            "settings",
            JSONObject()
                .put("restSeconds", restSeconds)
                .put("lastExport", lastExport)
                .put("theme", themeMode)
                .apply { if (accent != Accent.INDIGO) put("accent", accent.id) }
                .put("language", appLanguage)
                .apply { if (isLb) put("unit", "lb") }
                .put("weeklyGoal", weeklyGoal)
                .apply { if (!quotesOn) put("quotes", false) }
                .apply { if (!autoNextOn) put("autoNext", false) }
                .apply { if (studioBrands.isNotEmpty()) put("studio", JSONArray(studioBrands)) }
                .apply { if (studioOnly) put("studioOnly", true) }
                .apply { if (homeCards.isNotEmpty()) put("homeCards", JSONArray(homeCards)) }
                .apply { if (homeHidden.isNotEmpty()) put("homeHidden", JSONArray(homeHidden)) }
                .apply {
                    if (nutritionGoal.kcal > 0) put("kcalGoal", nutritionGoal.kcal)
                    if (nutritionGoal.protein > 0) put("proteinGoal", nutritionGoal.protein)
                }
        )
        if (foods.isNotEmpty()) root.put("foods", JSONArray().also { a -> foods.forEach { a.put(it.toJson()) } })
        if (meals.isNotEmpty()) root.put("meals", JSONArray().also { a -> meals.forEach { a.put(it.toJson()) } })
        if (foodLog.isNotEmpty()) root.put("foodLog", JSONArray().also { a -> foodLog.forEach { a.put(it.toJson()) } })
        if (!profile.isEmpty) root.put("profile", JSONObject().apply {
            profile.sex?.let { put("sex", it) }
            profile.birthYear?.let { put("birthYear", it) }
            profile.heightCm?.let { put("height", it) }
        })
        cycle?.let { root.put("cycle", JSONObject().put("start", it.start).put("weeks", it.weeks)) }
        if (favorites.isNotEmpty()) root.put("favorites", JSONArray(favorites.toList()))
        if (pauses.isNotEmpty()) root.put("pauses", JSONArray().also { arr ->
            pauses.forEach { p -> arr.put(JSONObject().put("from", p.from).apply { p.to?.let { put("to", it) } }) }
        })
        if (skips.isNotEmpty()) root.put("skips", JSONArray().also { arr ->
            skips.forEach { s -> arr.put(JSONObject().put("workoutId", s.workoutId).put("day", s.day)) }
        })
        if (goals.isNotEmpty()) root.put("goals", JSONArray().also { arr ->
            goals.forEach { g ->
                arr.put(JSONObject().put("id", g.id).put("type", g.type.name).apply { g.exercise?.let { put("exercise", it) } }
                    .put("target", g.target).put("start", g.start).put("created", g.created))
            }
        })
        val s = JSONArray()
        sets.forEach { set ->
            val o = JSONObject()
            o.put("id", set.id)
            o.put("exercise", set.exercise)
            o.put("weight", set.weight)
            o.put("reps", set.reps)
            o.put("time", set.time)
            if (set.type != SetType.NORMAL) o.put("type", set.type.name) // nur abweichende Typen speichern
            set.rir?.let { o.put("rir", it) }
            s.put(o)
        }
        root.put("sets", s)
        return root
    }

    // ----- Favoriten (★) -----
    fun isFavorite(name: String): Boolean = name in favorites

    /** Favorit an/aus. Gibt den neuen Zustand zurück. */
    fun toggleFavorite(name: String): Boolean {
        val now = if (favorites.remove(name)) false else { favorites.add(name); true }
        save()
        return now
    }

    fun hasExercise(name: String): Boolean =
        exercises.any { it.equals(name.trim(), ignoreCase = true) }

    fun addExercise(name: String, group: MuscleGroup? = null) {
        val n = name.trim()
        if (n.isEmpty() || hasExercise(n)) return
        exercises.add(n)
        (group ?: catalogGroup(n))?.let { groups[n] = it }
        save()
    }

    /**
     * Eigene Übung anlegen. Gibt false zurück, wenn der Name leer ist oder schon existiert
     * (als eigene Übung oder im Katalog).
     */
    fun addCustomExercise(name: String, group: MuscleGroup, equipment: Equipment?, timed: Boolean, muscles: MuscleSet? = null): Boolean {
        val n = name.trim()
        if (n.isEmpty() || hasExercise(n) || catalogGroup(n) != null) return false
        exercises.add(n)
        groups[n] = group
        if (equipment != null) CustomMeta.equipment[n] = equipment
        if ((timed || group.isStretch) && !group.isCardio) CustomMeta.timed.add(n)
        if (muscles != null && !muscles.isEmpty) CustomMeta.muscles[n] = muscles
        save()
        return true
    }

    /** Muskeln einer eigenen Übung festlegen (leere Auswahl = entfernen). */
    fun setCustomMuscles(name: String, muscles: MuscleSet) {
        if (muscles.isEmpty) CustomMeta.muscles.remove(name) else CustomMeta.muscles[name] = muscles
        save()
    }

    fun changeWeeklyGoal(n: Int) {
        weeklyGoal = n.coerceIn(1, 14)
        save()
    }

    /** Gespeicherte Gruppe, sonst aus dem Katalog, sonst „Sonstige“. */
    /** Katalog-Übungen: Kategorie aus dem Katalog; eigene Übungen: gespeicherte Kategorie. */
    fun groupOf(name: String): MuscleGroup =
        catalogGroup(name) ?: groups[name] ?: MuscleGroup.SONSTIGE

    /** Notiz einer Übung an einem Tag (dayKey), null = keine. */
    fun noteFor(exercise: String, day: Int): String? = notes["$exercise|$day"]

    /** Notiz setzen; leerer Text löscht sie. */
    fun setNote(exercise: String, day: Int, text: String) {
        val t = text.trim()
        if (t.isEmpty()) notes.remove("$exercise|$day") else notes["$exercise|$day"] = t
        save()
    }

    /**
     * Übung nur aus „Meine Übungen“ (Tab Übungen) entfernen. Verlauf, Notizen, Kategorie und alle Workouts
     * behalten sie – über den Katalog lässt sie sich wieder hinzufügen. (deleteExercise löscht dagegen alles.)
     */
    fun removeFromList(name: String): Int {
        val index = exercises.indexOf(name)
        exercises.remove(name)
        save()
        return index
    }

    /** Aus der Liste entfernte Übung an ihren alten Platz zurück („Rückgängig“). */
    fun restoreToList(name: String, index: Int) {
        if (hasExercise(name)) return
        exercises.add(index.coerceIn(0, exercises.size), name)
        save()
    }

    /** Eigene Übungen (nicht im Katalog): in der Liste, in einem Workout oder mit Verlauf – auch aus der Liste entfernte. */
    val customNames: List<String>
        get() = (exercises + workouts.flatMap { it.exercises } + sets.map { it.exercise })
            .distinct().filter { catalogGroup(it) == null }

    /** Übung komplett löschen: auch Verlauf, Notizen und aus allen Workouts. */
    fun deleteExercise(name: String) {
        exercises.remove(name)
        notes.keys.filter { it.substringBeforeLast('|') == name }.forEach { notes.remove(it) }
        groups.remove(name)
        CustomMeta.equipment.remove(name)
        CustomMeta.muscles.remove(name)
        CustomMeta.timed.remove(name)
        sets.removeAll { it.exercise == name }
        // Ziele zu dieser Übung hätten sonst keine Übung mehr (Fortschritt immer 0)
        goals.removeAll { it.exercise == name }
        favorites.remove(name)
        // Übung auch aus allen Workouts entfernen
        for (i in workouts.indices) {
            workouts[i] = workouts[i].copy(
                exercises = workouts[i].exercises - name,
                targets = workouts[i].targets - name,
                rests = workouts[i].rests - name,
                reps = workouts[i].reps - name,
                load = workouts[i].load - name,
                defaultWeights = workouts[i].defaultWeights - name,
                links = workouts[i].links - name
            )
        }
        save()
    }

    // ----- Workouts -----

    fun workout(id: Long): Workout? = workouts.firstOrNull { it.id == id }

    fun addWorkout(name: String): Workout? {
        val n = name.trim()
        if (n.isEmpty()) return null
        val w = Workout(nowMs(), n, emptyList())
        workouts.add(w)
        save()
        return w
    }

    /** Ziel-Sätze einer Übung im Workout (gespeichert oder Standard). */
    fun targetFor(w: Workout, exercise: String): Int =
        w.targets[exercise] ?: defaultTarget(groupOf(exercise))

    /** Pause einer Übung im Workout in Sekunden: eigene (Roadmap 28) oder Standard restSeconds. */
    fun restFor(w: Workout, exercise: String): Int = w.rests[exercise] ?: restSeconds

    /** Eigene Pause setzen; null = Eintrag entfällt (folgt dann wieder dem Standard). Gleich dem Standard bleibt bewusst stehen,
     *  sonst änderte sich die Übung mit, wenn später der Standard verstellt wird. */
    fun setExerciseRest(workoutId: Long, exercise: String, seconds: Int?) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0) return
        val w = workouts[i]
        val s = seconds?.coerceIn(0, MAX_REST_SECONDS)
        workouts[i] = w.copy(rests = if (s == null) w.rests - exercise else w.rests + (exercise to s))
        save()
    }

    /** Gewicht als % vom 1RM setzen (Roadmap 76); null = aus, Pyramide = ein Wert je Satz */
    fun setLoad(workoutId: Long, exercise: String, values: List<Int>?) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0) return
        val w = workouts[i]
        workouts[i] = w.copy(load = if (values.isNullOrEmpty()) w.load - exercise else w.load + (exercise to encodeLoad(values)))
        save()
    }

    /** Standardgewicht (kg) einer Übung im Workout setzen; null = keins (DefaultWeight.kt) */
    fun setDefaultWeight(workoutId: Long, exercise: String, kg: Double?) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0) return
        val w = workouts[i]
        if (w.defaultWeights[exercise] == kg) return
        workouts[i] = w.copy(defaultWeights = if (kg == null) w.defaultWeights - exercise else w.defaultWeights + (exercise to kg))
        save()
    }

    /** Wdh.-Schema setzen (null = keins); eine Pyramide legt die Ziel-Sätze fest (Roadmap 29) */
    fun setRepScheme(workoutId: Long, exercise: String, scheme: RepScheme?) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0) return
        val w = workouts[i]
        workouts[i] = w.copy(
            reps = if (scheme == null) w.reps - exercise else w.reps + (exercise to scheme.encode()),
            targets = if (scheme?.kind == RepKind.PYRAMID) w.targets + (exercise to scheme.values.size) else w.targets
        )
        save()
    }

    fun setTarget(workoutId: Long, exercise: String, target: Int) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0) return
        val w = workouts[i]
        val t = target.coerceIn(0, 20)
        // Pyramide wächst/schrumpft mit (unter 2 Sätzen wird sie zum festen Schema mit der ersten Zahl)
        val reps = parseRepScheme(w.reps[exercise])?.takeIf { it.kind == RepKind.PYRAMID }?.let { p ->
            val next = if (t >= 2) RepScheme(RepKind.PYRAMID, pyramidOf(p.values, t.coerceAtMost(MAX_PYRAMID_SETS)))
                else RepScheme(RepKind.FIXED, listOf(p.values[0]))
            w.reps + (exercise to next.encode())
        } ?: w.reps
        // 0 = optional: zählt nicht in den Prozentsatz
        workouts[i] = w.copy(targets = w.targets + (exercise to t), reps = reps)
        save()
    }

    /** Trainingstag (1 = Mo … 7 = So) im Plan des Workouts an-/abwählen. */
    fun toggleDay(workoutId: Long, day: Int) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0) return
        val w = workouts[i]
        workouts[i] = w.copy(days = if (day in w.days) w.days - day else w.days + day)
        save()
    }

    /** Supersatz-Verbindungen eines Workouts setzen (Auflösen + Rückgängig). */
    fun setLinks(workoutId: Long, links: Set<String>) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0) return
        workouts[i] = workouts[i].copy(links = links)
        save()
    }

    /** Gewählte Übungen zu einem Supersatz verbinden (rückt sie zusammen, siehe [groupedWorkout]). */
    fun linkSuperset(workoutId: Long, selected: Set<String>) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0) return
        workouts[i] = groupedWorkout(workouts[i], selected)
        save()
    }

    /**
     * Drag & Drop: Reihenfolge + Verbindungen setzen (nur im Speicher; gespeichert wird beim Loslassen per saveNow).
     * Die Verbindungen berechnet der Aufrufer mit movedLinks() gegenüber dem Stand beim Greifen.
     */
    fun reorderWorkout(workoutId: Long, exercises: List<String>, links: Set<String>) {
        val i = workouts.indexOfFirst { it.id == workoutId }
        if (i < 0 || exercises.toSet() != workouts[i].exercises.toSet()) return
        workouts[i] = workouts[i].copy(exercises = exercises, links = links)
    }

    /** Aktuellen Stand sofort in die Datei schreiben. */
    fun saveNow() = save()

    /** Gesicherter Stand vor dem Zurücksetzen (für „Rückgängig“) */
    class ProgressSnapshot(
        val sets: List<GymSet>, val sessions: List<TrainingSession>,
        val weights: List<WeightEntry>, val notes: Map<String, String>,
        val measures: List<Measure> = emptyList(),
        val foodLog: List<FoodEntry> = emptyList()
    )

    /**
     * Fortschritt zurücksetzen: alle Sätze, Trainings, Notizen und Gewichtseinträge löschen.
     * Übungen, Workouts (Ziele, Plan) und Einstellungen bleiben. Vorher wird die Datei nach
     * gym_data_before_reset.json kopiert (wie beim Import). Gibt den alten Stand zurück.
     */
    fun resetProgress(): ProgressSnapshot {
        val snap = ProgressSnapshot(sets.toList(), sessions.toList(), weights.toList(), notes.toMap(), measures.toList(), foodLog.toList())
        if (file.exists()) runCatching { file.copyTo(File(file.parentFile, "gym_data_before_reset.json"), overwrite = true) }
        sets.clear(); sessions.clear(); weights.clear(); notes.clear(); measures.clear(); foodLog.clear()
        save()
        return snap
    }

    /** „Rückgängig“ nach resetProgress() */
    fun restoreProgress(s: ProgressSnapshot) {
        sets.clear(); sets.addAll(s.sets)
        sessions.clear(); sessions.addAll(s.sessions)
        weights.clear(); weights.addAll(s.weights)
        notes.clear(); notes.putAll(s.notes)
        measures.clear(); measures.addAll(s.measures)
        foodLog.clear(); foodLog.addAll(s.foodLog)
        save()
    }

    /** Kopie eines Workouts (gleiche Übungen, Reihenfolge und Ziele) mit Namenszusatz. */
    fun duplicateWorkout(id: Long): Workout? {
        val w = workout(id) ?: return null
        val copy = w.copy(id = nowMs(), name = w.name + tr(" (Kopie)", " (copy)"), days = emptySet()) // Plan-Tage nicht doppelt belegen
        workouts.add(copy)
        save()
        return copy
    }

    /**
     * Workout aus einer Vorlage anlegen. Fehlende Übungen kommen automatisch in „Meine Übungen“.
     * Ziele: 3 Sätze (Kraft/Zeit) bzw. 1 Einheit (Cardio) – so zeigt der Prozentsatz echten Fortschritt.
     */
    fun addWorkoutFromTemplate(t: WorkoutTemplate): Workout {
        t.exercises.forEach { addExercise(it) }
        val w = Workout(
            id = nowMs(),
            name = t.label,
            exercises = t.exercises,
            targets = t.exercises.associateWith { if (groupOf(it).isCardio) 1 else 3 }
        )
        workouts.add(w)
        save()
        return w
    }

    /**
     * Workout aus einem Training anlegen („Als Workout speichern“ nach einem freien Training, SummaryScreen):
     * Übungen in der Reihenfolge des Trainings, Ziel-Sätze = dort gemachte Arbeitssätze.
     */
    fun addWorkoutFrom(name: String, exercises: List<String>, targets: Map<String, Int>): Workout? {
        val n = name.trim()
        if (n.isEmpty() || exercises.isEmpty()) return null
        exercises.forEach { addExercise(it) }
        val w = Workout(nowMs(), n, exercises, targets.mapValues { it.value.coerceIn(0, 20) })
        workouts.add(w)
        save()
        return w
    }

    fun deleteWorkout(id: Long) {
        workouts.removeAll { it.id == id }
        save()
    }

    /**
     * Übung zum Workout hinzufügen bzw. daraus entfernen.
     * Ist die Übung noch nicht in „Meine Übungen“, wird sie dort ebenfalls angelegt.
     */
    fun toggleInWorkout(id: Long, exercise: String) {
        val i = workouts.indexOfFirst { it.id == id }
        if (i < 0) return
        val w = workouts[i]
        if (exercise in w.exercises) {
            workouts[i] = w.copy(exercises = w.exercises - exercise)
        } else {
            addExercise(exercise)
            workouts[i] = w.copy(exercises = w.exercises + exercise)
        }
        save()
    }

    fun addSet(exercise: String, weight: Double, reps: Int, type: SetType = SetType.NORMAL): GymSet {
        val now = nowMs()
        val s = GymSet(now, exercise, weight, reps, now, type)
        sets.add(s)
        closePause(now) // trainiert → Pause vorbei
        save()
        return s
    }

    /** Wdh. in Reserve eines Satzes setzen (null = entfernen). */
    fun setRir(id: Long, rir: Int?) {
        val i = sets.indexOfFirst { it.id == id }
        if (i >= 0) { sets[i] = sets[i].copy(rir = rir); save() }
    }

    /** Gewicht/Wiederholungen/Typ eines bestehenden Satzes ändern (Zeitpunkt bleibt gleich). */
    fun updateSet(set: GymSet, weight: Double, reps: Int, type: SetType = set.type, rir: Int? = set.rir) {
        val i = sets.indexOf(set)
        if (i < 0) return
        sets[i] = set.copy(weight = weight, reps = reps, type = type, rir = rir)
        save()
    }

    /** Gelöschten Satz zurückholen („Rückgängig“). */
    fun restoreSet(set: GymSet) {
        if (sets.none { it.id == set.id }) sets.add(set)
        save()
    }

    fun deleteSet(set: GymSet) {
        sets.remove(set)
        save()
    }

    // ----- Trainings -----

    /** Sätze einer Übung in einem Zeitraum, älteste zuerst. */
    fun setsBetween(exercise: String, start: Long, end: Long): List<GymSet> =
        setsOf(exercise).filter { it.time in start..end }

    /** Alle Sätze einer Übung, älteste zuerst (Index pro Übung, einmal pro Stand berechnet). */
    fun setsOf(exercise: String): List<GymSet> =
        memo("setsByExercise") { sets.groupBy { it.exercise }.mapValues { (_, l) -> l.sortedBy { it.time } } }[exercise].orEmpty()

    /**
     * Training abschließen. Gibt die gespeicherte Session zurück,
     * oder null, wenn kein einziger Satz eingetragen wurde (dann wird nichts gespeichert).
     */
    /** Nach jedem abgeschlossenen Training (MainActivity: Health-Connect-Abgleich). */
    var onTrainingFinished: (() -> Unit)? = null

    /** `endAt` = Ende des Trainings; null = jetzt (früher = letzter Satz, wenn das Beenden vergessen wurde). */
    fun finishTraining(workout: Workout, start: Long, endAt: Long? = null): TrainingSession? {
        val end = (endAt ?: nowMs()).coerceAtLeast(start)
        if (workout.exercises.all { setsBetween(it, start, end).isEmpty() }) return null
        val t = TrainingSession(
            start, workout.id, workout.name, workout.exercises, start, end,
            targets = workout.exercises.associateWith { targetFor(workout, it) },
            // Kopie des Wdh.-Schemas (Roadmap 91): spätere Änderungen am Workout ändern alte Ringe nicht
            reps = workout.exercises.mapNotNull { e -> repSchemeFor(workout, e)?.let { e to it.encode() } }.toMap()
        )
        sessions.add(t)
        closePause(end)
        save()
        onTrainingFinished?.invoke()
        return t
    }

    fun session(id: Long): TrainingSession? = sessions.firstOrNull { it.id == id }

    // ----- Training überspringen (Skip.kt) -----

    /** Workout für heute als ausgelassen markieren */
    fun skipToday(workoutId: Long) {
        val today = dayKey(nowMs())
        if (skips.any { it.workoutId == workoutId && it.day == today }) return
        val oldest = dayKey(nowMs() - SKIP_KEEP_DAYS * 86_400_000L)
        skips.removeAll { it.day < oldest }
        skips.add(Skip(workoutId, today))
        save()
    }

    /** Überspringen für heute zurücknehmen (alle bzw. nur dieses Workout) */
    fun unskipToday(workoutId: Long? = null) {
        val today = dayKey(nowMs())
        if (skips.removeAll { it.day == today && (workoutId == null || it.workoutId == workoutId) }) save()
    }

    // ----- Pause-Modus (Pause.kt) -----

    fun startPause() {
        if (isPaused) return
        pauses.add(Pause(nowMs()))
        save()
    }

    fun endPause() {
        if (closePause(nowMs())) save()
    }

    /** Laufende Pause beenden (ohne save); versehentlich nur kurz eingeschaltet (< 10 min) → ganz verwerfen. */
    private fun closePause(at: Long): Boolean {
        val i = pauses.indexOfLast { it.to == null }
        if (i < 0) return false
        val p = pauses[i]
        if (at - p.from < 10 * 60_000L) pauses.removeAt(i) else pauses[i] = p.copy(to = at.coerceAtLeast(p.from))
        return true
    }

    /** Puls zu einem Training speichern (aus Health Connect). */
    fun setHeartRate(id: Long, hr: HeartRate) {
        val i = sessions.indexOfFirst { it.id == id }
        if (i < 0 || sessions[i].hr == hr) return
        sessions[i] = sessions[i].copy(hr = hr)
        save()
    }

    // ----- Freies Training (Sätze ohne gestartetes Workout) -----

    /** Sätze, die zu keinem gespeicherten Training gehören, gruppiert nach Tag (JJJJMMTT). */
    fun freeSetsByDay(): Map<Int, List<GymSet>> = memo("freeSetsByDay") {
        sets.filter { s -> sessions.none { t -> s.time in t.start..t.end && s.exercise in t.exercises } }
            .groupBy { dayKey(it.time) }
    }

    /**
     * Baut aus den freien Sätzen eines Tages ein „virtuelles“ Training.
     * Die negative ID (-JJJJMMTT) unterscheidet es von gespeicherten Trainings.
     * Ziel = tatsächliche Satzzahl → immer 100 %.
     */
    fun freeSession(day: Int): TrainingSession? {
        val list = freeSetsByDay()[day]?.sortedBy { it.time } ?: return null
        val exs = list.map { it.exercise }.distinct()
        return TrainingSession(
            id = -day.toLong(),
            workoutId = -1,
            workoutName = tr("Freies Training", "Free workout"),
            exercises = exs,
            start = list.first().time,
            end = list.last().time,
            targets = exs.associateWith { e -> list.count { it.exercise == e && it.isWork } }
        )
    }

    // ----- Körpergewicht -----

    /**
     * Wird bei jeder Gewichtsänderung durch den Nutzer aufgerufen (alt, neu; null = nicht vorhanden).
     * Setzt MainActivity für den Health-Connect-Abgleich – GymStore selbst kennt Health Connect nicht.
     */
    var onWeightChange: ((WeightEntry?, WeightEntry?) -> Unit)? = null

    /** Gewicht eintragen; `time` = gewählter Tag (Nachtragen), Liste bleibt nach Zeit sortiert. */
    fun addWeight(kg: Double, time: Long = nowMs()) {
        val e = WeightEntry(time, kg)
        weights.add(e)
        weights.sortBy { it.time }
        save()
        onWeightChange?.invoke(null, e)
    }

    // ----- Körpermaße (Measures.kt) -----

    fun addMeasure(type: MeasureType, value: Double, time: Long = nowMs()) {
        measures.add(Measure(time, type, value)); measures.sortBy { it.time }; save()
    }

    fun updateMeasure(m: Measure, value: Double, time: Long = m.time) {
        val i = measures.indexOf(m)
        if (i < 0) return
        measures[i] = m.copy(value = value, time = time); measures.sortBy { it.time }; save()
    }

    fun deleteMeasure(m: Measure) { measures.remove(m); save() }

    fun restoreMeasure(m: Measure) { measures.add(m); measures.sortBy { it.time }; save() }

    /** Werte aus Health Connect übernehmen (Duplikate werden vorher aussortiert). */
    fun importMeasures(list: List<Measure>) {
        if (list.isEmpty()) return
        measures.addAll(list); measures.sortBy { it.time }; save()
    }

    // ----- Ernährung (Nutrition.kt) -----

    fun food(id: Long): Food? = foods.firstOrNull { it.id == id }
    fun meal(id: Long): Meal? = meals.firstOrNull { it.id == id }

    /** Lebensmittel anlegen (id = 0) oder ändern. Gibt das gespeicherte Lebensmittel zurück. */
    fun saveFood(f: Food): Food {
        val i = foods.indexOfFirst { it.id == f.id }
        val saved = if (i >= 0) f.also { foods[i] = it } else f.copy(id = nextId(foods.map { it.id })).also { foods.add(it) }
        save()
        return saved
    }

    /**
     * Gelöschtes Lebensmittel + die daraus entfernten Zutaten (Vorlage, Position, Zutat) für „Rückgängig“ –
     * nur diese werden wieder eingefügt, spätere Änderungen an den Vorlagen bleiben erhalten.
     */
    class FoodSnapshot(val food: Food, val index: Int, val removed: List<Triple<Long, Int, MealItem>>)

    /** Löscht das Lebensmittel und entfernt es aus allen Vorlagen. Tagebuch-Einträge bleiben (eigene Kopie). */
    fun deleteFood(id: Long): FoodSnapshot? {
        val i = foods.indexOfFirst { it.id == id }
        if (i < 0) return null
        val removed = meals.flatMap { m -> m.items.withIndex().filter { it.value.food == id }.map { Triple(m.id, it.index, it.value) } }
        val snap = FoodSnapshot(foods[i], i, removed)
        foods.removeAt(i)
        for (m in meals.indices) if (meals[m].items.any { it.food == id }) meals[m] = meals[m].copy(items = meals[m].items.filter { it.food != id })
        save()
        return snap
    }

    fun restoreFood(s: FoodSnapshot) {
        if (foods.none { it.id == s.food.id }) foods.add(s.index.coerceIn(0, foods.size), s.food)
        // Zutaten in aufsteigender Position wieder einsetzen (gelöschte Vorlagen bleiben gelöscht)
        for ((mealId, pos, item) in s.removed.sortedBy { it.second }) {
            val m = meals.indexOfFirst { it.id == mealId }
            if (m < 0) continue
            val items = meals[m].items.toMutableList()
            items.add(pos.coerceIn(0, items.size), item)
            meals[m] = meals[m].copy(items = items)
        }
        save()
    }

    /** Vorlage anlegen (id = 0) oder ändern. */
    fun saveMeal(m: Meal): Meal {
        val i = meals.indexOfFirst { it.id == m.id }
        val saved = if (i >= 0) m.also { meals[i] = it } else m.copy(id = nextId(meals.map { it.id })).also { meals.add(it) }
        save()
        return saved
    }

    fun deleteMeal(id: Long): Pair<Meal, Int>? {
        val i = meals.indexOfFirst { it.id == id }
        if (i < 0) return null
        val m = meals.removeAt(i)
        save()
        return m to i
    }

    fun restoreMeal(m: Meal, index: Int) {
        if (meals.none { it.id == m.id }) meals.add(index.coerceIn(0, meals.size), m)
        save()
    }

    /** Eintrag ins Tagebuch (id wird vergeben) */
    fun addFoodEntry(e: FoodEntry): FoodEntry {
        val saved = e.copy(id = nextId(foodLog.map { it.id }))
        foodLog.add(saved); foodLog.sortBy { it.time }
        save()
        return saved
    }

    fun updateFoodEntry(e: FoodEntry) {
        val i = foodLog.indexOfFirst { it.id == e.id }
        if (i < 0) return
        foodLog[i] = e; foodLog.sortBy { it.time }
        save()
    }

    fun deleteFoodEntry(e: FoodEntry) { foodLog.removeAll { it.id == e.id }; save() }

    /** „Wie gestern“ / „Auf heute kopieren“ (Roadmap 27): Kopien am Tag `day` in derselben Mahlzeit, Reihenfolge bleibt; liefert die neuen Einträge */
    fun copyFoodEntries(entries: List<FoodEntry>, day: Int): List<FoodEntry> {
        val t = timeForDay(day)
        val added = entries.sortedBy { it.time }.mapIndexed { i, e -> e.copy(id = nextId(foodLog.map { it.id }), time = t + i).also { foodLog.add(it) } }
        foodLog.sortBy { it.time }
        save()
        return added
    }

    fun deleteFoodEntries(entries: List<FoodEntry>) { val ids = entries.map { it.id }.toSet(); foodLog.removeAll { it.id in ids }; save() }

    fun restoreFoodEntry(e: FoodEntry) {
        if (foodLog.none { it.id == e.id }) { foodLog.add(e); foodLog.sortBy { it.time } }
        save()
    }

    fun changeNutritionGoal(g: NutritionGoal) { nutritionGoal = g; save() }

    // ----- Ziele (Goals.kt) -----

    fun addGoal(g: Goal) { goals.add(g); save() }

    fun updateGoal(g: Goal) {
        val i = goals.indexOfFirst { it.id == g.id }
        if (i >= 0) { goals[i] = g; save() }
    }

    /** Löscht das Ziel und gibt seine Position zurück (für „Rückgängig“). */
    fun deleteGoal(g: Goal): Int {
        val i = goals.indexOfFirst { it.id == g.id }
        if (i >= 0) { goals.removeAt(i); save() }
        return i
    }

    fun restoreGoal(g: Goal, index: Int) {
        if (goals.any { it.id == g.id }) return
        goals.add(index.coerceIn(0, goals.size), g)
        save()
    }

    /** Gelöschten Eintrag zurückholen („Rückgängig“). */
    fun restoreWeight(entry: WeightEntry) {
        weights.add(entry)
        weights.sortBy { it.time }
        save()
        onWeightChange?.invoke(null, entry)
    }

    fun deleteWeight(entry: WeightEntry) {
        weights.remove(entry)
        save()
        onWeightChange?.invoke(entry, null)
    }

    /** Gewicht und ggf. Datum eines Eintrags ändern; Liste bleibt nach Zeit sortiert. */
    fun updateWeight(entry: WeightEntry, kg: Double, time: Long = entry.time) {
        val i = weights.indexOf(entry)
        if (i < 0) return
        val e = WeightEntry(time, kg)
        weights[i] = e
        weights.sortBy { it.time }
        save()
        onWeightChange?.invoke(entry, e)
    }

    /** Einträge aus Health Connect übernehmen (ohne onWeightChange – sie kommen ja von dort). */
    fun importWeights(list: List<WeightEntry>) {
        if (list.isEmpty()) return
        weights.addAll(list)
        weights.sortBy { it.time }
        save()
    }

    /**
     * Gewicht zum Zeitpunkt t: der letzte Eintrag davor. Gibt es keinen,
     * nehmen wir den ersten danach (besser als gar keine Schätzung). null = nie eingetragen.
     */
    fun weightAt(t: Long): Double? =
        weights.lastOrNull { it.time <= t }?.kg ?: weights.firstOrNull()?.kg

    /** Trainings eines Workouts, neuestes zuerst. */
    fun sessionsFor(workoutId: Long): List<TrainingSession> =
        sessions.filter { it.workoutId == workoutId }.sortedByDescending { it.start }

    /** Alle Sätze einer Übung, neueste zuerst. */
    fun setsFor(exercise: String): List<GymSet> =
        memo("setsFor" to exercise) { setsOf(exercise).asReversed().toList() }
}


