package com.example.gymtracker

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

// ---------- Ernährung: Datenmodell + Berechnungen (UI in NutritionScreens.kt) ----------
// Drei Ebenen wie Stammdaten → Vorlage → Buchung:
//   Food      = Lebensmittel mit Nährwerten pro 100 g (eigene Eingabe, später Open Food Facts)
//   Meal      = Mahlzeit-Vorlage: Zutaten (Lebensmittel + Gramm), Summen werden berechnet
//   FoodEntry = Tagebuch-Eintrag mit KOPIE der Nährwerte (wie TrainingSession) → spätere Änderungen an
//               Lebensmittel/Vorlage verändern alte Tage nicht.
// JSON: "foods", "meals", "foodLog" (je nur wenn nicht leer), Ziele in settings "kcalGoal"/"proteinGoal".
// Web: nutrition.js (gleich).

enum class MealSlot(private val de: String, private val en: String, val emoji: String) {
    BREAKFAST("Frühstück", "Breakfast", "🍳"),
    LUNCH("Mittagessen", "Lunch", "🍝"),
    DINNER("Abendessen", "Dinner", "🍲"),
    SNACK("Snacks", "Snacks", "🍎");

    val label: String get() = tr(de, en)

    companion object {
        fun parse(s: String?): MealSlot? = entries.firstOrNull { it.name == s }

        /** Vorschlag nach Uhrzeit: bis 11 Uhr Frühstück, bis 15 Uhr Mittag, bis 17 Uhr Snack, danach Abendessen. */
        fun at(time: Long): MealSlot = when (Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.HOUR_OF_DAY)) {
            in 0..10 -> BREAKFAST
            in 11..14 -> LUNCH
            in 15..16 -> SNACK
            else -> DINNER
        }
    }
}

/** Grenzen für Eingaben (Tippfehler-Schutz) */
object NutritionLimits {
    const val MAX_KCAL_100 = 900.0      // reines Fett ≈ 900 kcal / 100 g
    const val MAX_PROTEIN_100 = 100.0
    const val MAX_GRAMS = 5000.0
    const val MAX_FACTOR = 10.0
    const val MAX_ENTRY_KCAL = 5000.0
    const val MAX_ENTRY_PROTEIN = 500.0
}

/** Lebensmittel, Nährwerte pro 100 g (bzw. ml). portion = Gramm einer Portion (z. B. 1 Ei = 60 g), optional. */
data class Food(
    val id: Long,
    val name: String,
    val kcal: Double,
    val protein: Double,
    val portion: Double? = null,
    val barcode: String? = null
) {
    fun kcalFor(grams: Double) = kcal * grams / 100.0
    fun proteinFor(grams: Double) = protein * grams / 100.0

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("kcal", kcal).put("protein", protein).apply {
        portion?.let { put("portion", it) }
        barcode?.let { put("barcode", it) }
    }

    companion object {
        fun validKcal(v: Double?) = v != null && v >= 0 && v <= NutritionLimits.MAX_KCAL_100
        fun validProtein(v: Double?) = v != null && v >= 0 && v <= NutritionLimits.MAX_PROTEIN_100
        fun validPortion(v: Double?) = v != null && v > 0 && v <= NutritionLimits.MAX_GRAMS

        fun fromJson(o: JSONObject): Food? {
            val name = o.optString("name").trim()
            val kcal = o.optDouble("kcal", Double.NaN)
            val protein = o.optDouble("protein", Double.NaN)
            if (!o.has("id") || name.isEmpty() || !validKcal(kcal) || !validProtein(protein)) return null
            return Food(
                o.getLong("id"), name, kcal, protein,
                o.optDouble("portion", Double.NaN).takeIf { validPortion(it) },
                o.optString("barcode").filter { it.isDigit() }.ifEmpty { null }
            )
        }
    }
}

data class MealItem(val food: Long, val grams: Double)

/** Mahlzeit-Vorlage: Name + Zutaten. Nährwerte immer aus den aktuellen Lebensmitteln berechnet (mealTotals). */
data class Meal(val id: Long, val name: String, val items: List<MealItem>) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("items", JSONArray().also { arr ->
        items.forEach { arr.put(JSONObject().put("food", it.food).put("grams", it.grams)) }
    })

    companion object {
        fun fromJson(o: JSONObject): Meal? {
            val name = o.optString("name").trim()
            if (!o.has("id") || name.isEmpty()) return null
            val a = o.optJSONArray("items") ?: JSONArray()
            val items = (0 until a.length()).mapNotNull { i ->
                val it = a.optJSONObject(i) ?: return@mapNotNull null
                val g = it.optDouble("grams", Double.NaN)
                if (!it.has("food") || !(g > 0 && g <= NutritionLimits.MAX_GRAMS)) null else MealItem(it.getLong("food"), g)
            }
            return Meal(o.getLong("id"), name, items)
        }
    }
}

/**
 * Tagebuch-Eintrag. kcal/protein = Summe dieses Eintrags (Kopie). Herkunft optional:
 * food + grams (Lebensmittel), meal + factor (Vorlage, 1 = ganze Mahlzeit) oder nichts (Schnelleintrag).
 */
data class FoodEntry(
    val id: Long,
    val time: Long,
    val slot: MealSlot,
    val name: String,
    val kcal: Double,
    val protein: Double,
    val food: Long? = null,
    val grams: Double? = null,
    val meal: Long? = null,
    val factor: Double? = null
) {
    val isQuick get() = grams == null && factor == null

    /** Menge ändern: Nährwerte im Verhältnis (die Kopie bleibt unabhängig vom heutigen Lebensmittel). */
    fun withGrams(g: Double) = if (grams != null && grams > 0) copy(grams = g, kcal = kcal * g / grams, protein = protein * g / grams) else this
    fun withFactor(f: Double) = if (factor != null && factor > 0) copy(factor = f, kcal = kcal * f / factor, protein = protein * f / factor) else this

    fun toJson(): JSONObject = JSONObject().put("id", id).put("time", time).put("slot", slot.name).put("name", name)
        .put("kcal", kcal).put("protein", protein).apply {
            food?.let { put("food", it) }
            grams?.let { put("grams", it) }
            meal?.let { put("meal", it) }
            factor?.let { put("factor", it) }
        }

    companion object {
        fun fromJson(o: JSONObject): FoodEntry? {
            val kcal = o.optDouble("kcal", Double.NaN)
            val protein = o.optDouble("protein", Double.NaN)
            if (!o.has("id") || !o.has("time") || !(kcal >= 0 && kcal <= NutritionLimits.MAX_ENTRY_KCAL * NutritionLimits.MAX_FACTOR) ||
                !(protein >= 0 && protein <= NutritionLimits.MAX_ENTRY_PROTEIN * NutritionLimits.MAX_FACTOR)) return null
            val grams = o.optDouble("grams", Double.NaN).takeIf { it > 0 && it <= NutritionLimits.MAX_GRAMS }
            val factor = o.optDouble("factor", Double.NaN).takeIf { it > 0 && it <= NutritionLimits.MAX_FACTOR }
            return FoodEntry(
                o.getLong("id"), o.getLong("time"), MealSlot.parse(o.optString("slot")) ?: MealSlot.at(o.getLong("time")),
                o.optString("name").trim().ifEmpty { tr("Schnelleintrag", "Quick entry") }, kcal, protein,
                food = if (o.has("food") && grams != null) o.getLong("food") else null,
                grams = grams.takeIf { o.has("food") },
                meal = if (o.has("meal") && factor != null) o.getLong("meal") else null,
                factor = factor.takeIf { o.has("meal") }
            )
        }
    }
}

/** Tagesziele; 0 = nicht gesetzt. */
data class NutritionGoal(val kcal: Int = 0, val protein: Int = 0) {
    val isEmpty get() = kcal <= 0 && protein <= 0
}

data class Nutrients(val kcal: Double = 0.0, val protein: Double = 0.0) {
    operator fun plus(o: Nutrients) = Nutrients(kcal + o.kcal, protein + o.protein)
    operator fun times(f: Double) = Nutrients(kcal * f, protein * f)
}

/** Summe einer Mahlzeit-Vorlage aus den aktuellen Lebensmitteln (gelöschte Zutaten zählen nicht). */
fun mealTotals(store: GymStore, items: List<MealItem>): Nutrients =
    items.fold(Nutrients()) { acc, it ->
        val f = store.food(it.food) ?: return@fold acc
        acc + Nutrients(f.kcalFor(it.grams), f.proteinFor(it.grams))
    }

fun dayEntries(store: GymStore, day: Int): List<FoodEntry> = store.foodLog.filter { dayKey(it.time) == day }

fun totalsOf(entries: List<FoodEntry>) = entries.fold(Nutrients()) { acc, e -> acc + Nutrients(e.kcal, e.protein) }

/** Zeitpunkt für einen neuen Eintrag am Tag `day`: heute = jetzt, sonst 12:00 Ortszeit (wie beim Nachtragen des Gewichts). */
fun timeForDay(day: Int): Long {
    val now = System.currentTimeMillis()
    if (day == dayKey(now)) return now
    return Calendar.getInstance().apply {
        clear()
        set(day / 10000, day / 100 % 100 - 1, day % 100, 12, 0, 0)
    }.timeInMillis
}

/** Tag ± n (dayKey-Arithmetik über den Kalender, Monats-/Jahreswechsel inklusive). */
fun shiftDay(day: Int, n: Int): Int = dayKey(Calendar.getInstance().apply {
    timeInMillis = timeForDay(day)
    add(Calendar.DAY_OF_MONTH, n)
}.timeInMillis)

/**
 * Zuletzt gegessen: neueste Einträge je Lebensmittel bzw. Vorlage (ohne Schnelleinträge), höchstens `limit`.
 * Nur, was es noch gibt – für „noch mal dasselbe“ mit der letzten Menge.
 */
fun recentEntries(store: GymStore, limit: Int = 8): List<FoodEntry> {
    val seen = HashSet<String>()
    val out = ArrayList<FoodEntry>()
    for (e in store.foodLog.asReversed()) {
        val key = when {
            e.food != null -> if (store.food(e.food) != null) "f${e.food}" else continue
            e.meal != null -> if (store.meal(e.meal) != null) "m${e.meal}" else continue
            else -> continue
        }
        if (seen.add(key)) out += e
        if (out.size >= limit) break
    }
    return out
}

/**
 * Vorschlag für die Tagesziele aus dem aktuellen Gewicht:
 * Eiweiß 1,8 g/kg (auf 5 g gerundet). kcal = Grundumsatz × 1,5 (Alltag + Training) − 500 kcal (≈ 0,5 kg pro Woche),
 * auf 50 gerundet; Grundumsatz nach Mifflin-St-Jeor mit vollständigem Profil, sonst grob 22 kcal/kg.
 * null ohne Gewicht.
 */
fun suggestedNutritionGoal(store: GymStore): NutritionGoal? {
    val kg = store.weights.lastOrNull()?.kg ?: return null
    val now = System.currentTimeMillis()
    val bmr = bmrKcalPerDay(store.profile, kg, now) ?: (22.0 * kg)
    val kcal = Math.round((bmr * 1.5 - 500) / 50.0).toInt() * 50
    val protein = Math.round(kg * 1.8 / 5.0).toInt() * 5
    return NutritionGoal(kcal.coerceAtLeast(1200), protein)
}

/** Menge eines Eintrags als Text: „150 g“, „1,5 ×“ bzw. leer (Schnelleintrag). */
fun entryAmount(e: FoodEntry): String = when {
    e.grams != null -> "${fmtW(e.grams)} g"
    e.factor != null -> "${fmtW(e.factor)} ×"
    else -> ""
}

/** „520 kcal · 32 g Eiweiß“ */
fun fmtNutrients(kcal: Double, protein: Double): String {
    val k = fmtKcal(kcal)
    val p = fmtProtein(protein)
    return tr("$k kcal · $p g Eiweiß", "$k kcal · $p g protein")
}

/** Eiweiß in g: ganze Zahl, unter 10 g mit einer Nachkommastelle */
fun fmtProtein(p: Double): String = if (p < 10) fmtW(Math.round(p * 10) / 10.0) else fmtKcal(p)

/** Eingabe als Zahl (Komma oder Punkt), null wenn leer/ungültig */
fun parseAmount(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

/** Neue ID: Zeitstempel, aber garantiert größer als alle vorhandenen (schnelles Anlegen hintereinander). */
fun nextId(existing: Iterable<Long>): Long = maxOf(System.currentTimeMillis(), (existing.maxOrNull() ?: 0L) + 1)
