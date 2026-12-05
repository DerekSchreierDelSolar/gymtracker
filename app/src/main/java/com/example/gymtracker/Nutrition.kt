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
        fun at(time: Long): MealSlot = when (nowCal().apply { timeInMillis = time }.get(Calendar.HOUR_OF_DAY)) {
            in 0..10 -> BREAKFAST
            in 11..14 -> LUNCH
            in 15..16 -> SNACK
            else -> DINNER
        }
    }
}

/**
 * Kategorie eines Lebensmittels (Gliederung der Zutaten-Seite). JSON "category" nur wenn gesetzt; fehlt = Sonstiges.
 * Aus Open Food Facts automatisch über categories_tags (fromTags), sonst im Lebensmittel-Dialog wählbar. Reihenfolge = Anzeige.
 */
enum class FoodCategory(private val de: String, private val en: String, val emoji: String) {
    DAIRY("Milch & Eier", "Dairy & eggs", "🥛"),
    MEAT("Fleisch & Fisch", "Meat & fish", "🍗"),
    GRAIN("Brot & Getreide", "Bread & grains", "🍞"),
    FRUIT_VEG("Obst & Gemüse", "Fruit & vegetables", "🥦"),
    FAT("Nüsse & Fette", "Nuts & fats", "🥜"),
    SWEETS("Süßes & Snacks", "Sweets & snacks", "🍫"),
    DRINKS("Getränke", "Drinks", "🥤"),
    SUPPLEMENT("Protein & Supplements", "Protein & supplements", "💪"),
    READY("Fertiggerichte", "Ready meals", "🍕"),
    OTHER("Sonstiges", "Other", "🧂");

    val label: String get() = tr(de, en)

    companion object {
        fun parse(s: String?): FoodCategory? = entries.firstOrNull { it.name == s }

        /** Reihenfolge = Vorrang (Whey ist auch „beverages“, Skyr auch „desserts“) */
        private val RULES: List<Pair<FoodCategory, List<String>>> = listOf(
            SUPPLEMENT to listOf("protein-powders", "dietary-supplements", "bodybuilding", "protein-bars"),
            READY to listOf("meals", "pizzas", "sandwiches", "prepared-salads", "soups"), // nicht „prepared“ allein: auch „prepared-meats“
            MEAT to listOf("meats", "fishes", "poultr", "seafood", "sausages", "hams", "salmons", "tunas"),
            DAIRY to listOf("dairies", "cheeses", "yogurts", "milks", "eggs", "quark", "skyrs", "dairy-substitutes"),
            // nicht „sweet“ allein: auch sweet-potatoes, sweet-corn, sweeteners
            SWEETS to listOf("sweets", "sugary", "chocolate", "biscuits", "confection", "candies", "snacks", "chips", "crisps", "ice-creams", "desserts", "pastries"),
            FAT to listOf("nuts", "fats", "oils", "butters", "seeds"),
            GRAIN to listOf("breads", "cereals", "pastas", "rices", "flakes", "oats", "flours", "potatoes", "noodles"),
            FRUIT_VEG to listOf("fruits", "vegetables", "legumes", "salads", "mushrooms")
        )
        private val DRINK_TAGS = setOf("beverages", "waters", "sodas", "juices", "coffees", "teas", "carbonated-drinks", "fruit-juices")

        /** Kategorie aus Open-Food-Facts-Tags („en:dairies“ …); null = keine passende */
        fun fromTags(tags: List<String>): FoodCategory? {
            val t = tags.map { it.substringAfter(':').lowercase() }
            for ((cat, words) in RULES) {
                if (cat == SWEETS && t.any { it in DRINK_TAGS }) return DRINKS // gesüßte Getränke sind Getränke
                if (t.any { tag -> words.any { tag.contains(it) } }) return cat
            }
            return if (t.any { it in DRINK_TAGS }) DRINKS else null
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
    val barcode: String? = null,
    val category: FoodCategory? = null
) {
    val cat: FoodCategory get() = category ?: FoodCategory.OTHER

    fun kcalFor(grams: Double) = kcal * grams / 100.0
    fun proteinFor(grams: Double) = protein * grams / 100.0

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("kcal", kcal).put("protein", protein).apply {
        portion?.let { put("portion", it) }
        barcode?.let { put("barcode", it) }
        category?.let { put("category", it.name) }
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
                o.optString("barcode").filter { it.isDigit() }.ifEmpty { null },
                FoodCategory.parse(o.optString("category"))
            )
        }
    }
}

data class MealItem(val food: Long, val grams: Double)

/**
 * Mahlzeit-Vorlage: Name + Zutaten + Mahlzeit, unter der sie erscheint (null = bei allen, ältere Vorlagen).
 * Nährwerte immer aus den aktuellen Lebensmitteln berechnet (mealTotals).
 */
data class Meal(val id: Long, val name: String, val items: List<MealItem>, val slot: MealSlot? = null, val category: FoodCategory? = null) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("items", JSONArray().also { arr ->
        items.forEach { arr.put(JSONObject().put("food", it.food).put("grams", it.grams)) }
    }).apply { slot?.let { put("slot", it.name) }; category?.let { put("category", it.name) } }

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
            return Meal(o.getLong("id"), name, items, MealSlot.parse(o.optString("slot")), FoodCategory.parse(o.optString("category")))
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
    val now = nowMs()
    if (day == dayKey(now)) return now
    return nowCal().apply {
        clear()
        set(day / 10000, day / 100 % 100 - 1, day % 100, 12, 0, 0)
    }.timeInMillis
}

/**
 * Entwurf für „Als Vorlage speichern“ (Roadmap 27): Einträge einer Mahlzeit → Zutaten. Lebensmittel-Einträge = Zutat mit Gramm,
 * Vorlagen-Einträge werden in ihre Zutaten × Faktor aufgelöst, gleiche Lebensmittel zusammengezählt (Reihenfolge des ersten Auftretens).
 * Schnelleinträge und Einträge mit gelöschtem Lebensmittel/gelöschter Vorlage fallen weg (`skipped`, Hinweis im Editor).
 */
data class MealDraft(val name: String, val slot: MealSlot, val items: List<MealItem>, val skipped: Int, val skippedKcal: Double)

fun mealDraftFrom(store: GymStore, day: Int, slot: MealSlot): MealDraft {
    val grams = LinkedHashMap<Long, Double>()
    var skipped = 0
    var skippedKcal = 0.0
    for (e in dayEntries(store, day).filter { it.slot == slot }) {
        val parts: List<MealItem>? = when {
            e.food != null && e.grams != null -> store.food(e.food)?.let { listOf(MealItem(it.id, e.grams)) }
            e.meal != null && e.factor != null -> store.meal(e.meal)?.items?.filter { store.food(it.food) != null }
                ?.map { MealItem(it.food, it.grams * e.factor) }?.takeIf { it.isNotEmpty() }
            else -> null
        }
        if (parts == null) { skipped++; skippedKcal += e.kcal; continue }
        parts.forEach { grams[it.food] = (grams[it.food] ?: 0.0) + it.grams }
    }
    val items = grams.map { (food, g) -> MealItem(food, Math.round(g * 10) / 10.0) }
    return MealDraft("${slot.label} ${fmtDate(timeForDay(day))}", slot, items, skipped, skippedKcal)
}

/** Tag ± n (dayKey-Arithmetik über den Kalender, Monats-/Jahreswechsel inklusive). */
fun shiftDay(day: Int, n: Int): Int = dayKey(nowCal().apply {
    timeInMillis = timeForDay(day)
    add(Calendar.DAY_OF_MONTH, n)
}.timeInMillis)

/**
 * Vorschlag für die Tagesziele aus dem aktuellen Gewicht:
 * Eiweiß 1,8 g/kg (auf 5 g gerundet). kcal = Verbrauch wie in der Bilanz (Grundumsatz × 1,4 + Ø aktive Trainings-kcal
 * pro Tag der letzten 4 Wochen, Balance.kt) − 500 kcal (≈ 0,5 kg pro Woche), auf 50 gerundet;
 * Grundumsatz nach Mifflin-St-Jeor mit vollständigem Profil, sonst grob 22 kcal/kg. null ohne Gewicht.
 */
fun suggestedNutritionGoal(store: GymStore): NutritionGoal? {
    val kg = store.weights.lastOrNull()?.kg ?: return null
    val now = nowMs()
    val bmr = bmrKcalPerDay(store.profile, kg, now) ?: (22.0 * kg)
    // gemessener Verbrauch (Balance.kt), sobald genug Daten da sind, sonst die Formel
    val burn = measuredBurn(store)?.takeIf { it.status == BurnStatus.OK }?.kcal ?: (bmr * ACTIVITY_FACTOR + avgTrainingKcalPerDay(store))
    val protein = Math.round(kg * 1.8 / 5.0).toInt() * 5
    return NutritionGoal(kcalGoalFor(store, burn), protein)
}

/** Menge eines Eintrags als Text: „150 g“, „2 ×“, „3/16“, „1 1/2“ bzw. leer (Schnelleintrag). */
fun entryAmount(e: FoodEntry): String = when {
    e.grams != null -> "${fmtW(e.grams)} g"
    e.factor != null -> fmtFactor(e.factor)
    else -> ""
}

/** Vorlagen teilen: höchstens in so viele Stücke (z. B. ein Kuchen in 16) */
const val MAX_PARTS = 16

/** Menge einer Vorlage als Bruch (Stücke, Teile) mit Nenner 1–16; null, wenn keiner genau passt (ältere Einträge wie 0,33) */
fun factorFraction(f: Double): Pair<Int, Int>? {
    for (d in 1..MAX_PARTS) {
        val n = Math.round(f * d)
        if (n > 0 && kotlin.math.abs(f * d - n) < 1e-6) return n.toInt() to d
    }
    return null
}

/** Nächster Bruch mit Nenner 1–16 (für Werte, die factorFraction nicht genau trifft) */
fun nearestFraction(f: Double): Pair<Int, Int> = factorFraction(f) ?: (1..MAX_PARTS)
    .map { d -> maxOf(1L, Math.round(f * d)).toInt() to d }
    .minBy { (n, d) -> kotlin.math.abs(n.toDouble() / d - f) }

/** „2 ×“ (ganze Mahlzeiten), „3/16“, „1 1/2“; ohne passenden Bruch „0,3 ×“ */
fun fmtFactor(f: Double): String {
    val (n, d) = factorFraction(f) ?: return "${fmtW(f)} ×"
    if (d == 1) return "$n ×"
    val whole = n / d
    return if (whole > 0) "$whole ${n % d}/$d" else "$n/$d"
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

/** Zuletzt benutzte Lebensmittel: aus dem Tagebuch (neueste zuerst), danach Zutaten der zuletzt angelegten Vorlagen */
fun recentFoods(store: GymStore, limit: Int): List<Food> {
    val ids = LinkedHashSet<Long>()
    store.foodLog.asReversed().forEach { e -> e.food?.let { ids += it } }
    store.meals.asReversed().forEach { m -> m.items.forEach { ids += it.food } }
    return ids.mapNotNull { store.food(it) }.take(limit)
}

/** Neue ID: Zeitstempel, aber garantiert größer als alle vorhandenen (schnelles Anlegen hintereinander). */
fun nextId(existing: Iterable<Long>): Long = maxOf(nowMs(), (existing.maxOrNull() ?: 0L) + 1)

/** Kategorie einer Vorlage ohne eigene Wahl: die der Hauptzutaten (meiste Gramm je Kategorie), sonst Sonstiges */
fun autoMealCategory(store: GymStore, items: List<MealItem>): FoodCategory =
    items.mapNotNull { item -> store.food(item.food)?.let { f -> f.cat to item.grams } }
        .groupBy({ it.first }, { it.second }).maxByOrNull { it.value.sum() }?.key ?: FoodCategory.OTHER

/** Kategorie, unter der eine Vorlage in der Auswahl steht: eigene Wahl, sonst automatisch */
fun mealCategory(store: GymStore, m: Meal): FoodCategory = m.category ?: autoMealCategory(store, m.items)

/** Zuletzt in dieser Mahlzeit eingetragene Vorlagen (neueste zuerst); noch keine → Vorlagen, die zu dieser Mahlzeit gehören */
fun recentMeals(store: GymStore, slot: MealSlot, limit: Int): List<Meal> {
    val ids = LinkedHashSet<Long>()
    store.foodLog.asReversed().forEach { e -> if (e.slot == slot) e.meal?.let { ids += it } }
    val logged = ids.mapNotNull { store.meal(it) }
    return (logged.ifEmpty { store.meals.filter { it.slot == slot }.sortedBy { it.name.lowercase(appLocale()) } }).take(limit)
}
