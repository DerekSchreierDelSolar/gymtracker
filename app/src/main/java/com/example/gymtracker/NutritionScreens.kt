package com.example.gymtracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// ---------- Ernährung: Oberfläche (Modell in Nutrition.kt) ----------
// NutritionCard (Tab „Körper“, oben): Tag wählen, Balken kcal/Eiweiß, Einträge nach Mahlzeit, „+“ je Mahlzeit.
// FoodPickerScreen (GymApp.foodDay): Lebensmittel/Vorlagen suchen und eintragen.  MealEditorScreen (GymApp.mealEdit): Vorlage bearbeiten.
// HomeNutritionCard: kompakte Zeile auf der Startseite. Web: nutrition.js.

private val OVER_COLOR = Color(0xFFE53935)
private val PROTEIN_COLOR = Color(0xFF43A047)

/** „Heute“, „Gestern“ oder Datum */
fun dayLabel(day: Int): String {
    val today = dayKey(System.currentTimeMillis())
    return when (day) {
        today -> tr("Heute", "Today")
        shiftDay(today, -1) -> tr("Gestern", "Yesterday")
        else -> fmtDate(timeForDay(day))
    }
}

/** Fortschrittsbalken für kcal bzw. Eiweiß. kcal über dem Ziel = rot, Eiweiß über dem Ziel = ✓. */
@Composable
private fun NutrientBar(value: Double, goal: Int, protein: Boolean) {
    val v = if (protein) fmtProtein(value) else fmtKcal(value)
    val unit = if (protein) tr("g Eiweiß", "g protein") else "kcal"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                (if (goal > 0) " / ${fmtKcal(goal)} " else " ") + unit,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp).weight(1f)
            )
            if (goal > 0) {
                val rest = goal - value
                val restText = if (protein) fmtProtein(kotlin.math.abs(rest)) + " g" else fmtKcal(kotlin.math.abs(rest))
                Text(
                    when {
                        rest > 0 -> tr("noch $restText", "$restText left")
                        protein -> tr("Ziel erreicht ✓", "Goal reached ✓")
                        Math.round(-rest) == 0L -> tr("Ziel erreicht ✓", "Goal reached ✓")
                        else -> tr("$restText drüber", "$restText over")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        rest > 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                        protein -> PROTEIN_COLOR
                        else -> OVER_COLOR
                    },
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
        if (goal > 0) LinearProgressIndicator(
            progress = { (value / goal).toFloat().coerceIn(0f, 1f) },
            color = when {
                !protein && value > goal + 0.5 -> OVER_COLOR
                protein -> PROTEIN_COLOR
                else -> MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.small)
        )
    }
}

/** Karte „Ernährung“ im Tab Körper. onAdd(Tag, Mahlzeit) öffnet den Bildschirm zum Hinzufügen. */
@Composable
fun NutritionCard(store: GymStore, day: Int, onDay: (Int) -> Unit, onAdd: (Int, MealSlot) -> Unit) {
    val today = dayKey(System.currentTimeMillis())
    var editGoal by remember { mutableStateOf(false) }
    var editEntry by remember { mutableStateOf<FoodEntry?>(null) }
    val entries = dayEntries(store, day)
    val total = totalsOf(entries)
    val goal = store.nutritionGoal

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Kopf: Titel + Tag wechseln (keine Zukunft)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("🍽 Ernährung", "🍽 Nutrition"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { onDay(shiftDay(day, -1)) }) { AppIcon(Ico.CHEVRON, Modifier.size(20.dp).rotate(180f)) }
                Text(dayLabel(day), style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = { onDay(shiftDay(day, 1)) }, enabled = day < today) {
                    AppIcon(Ico.CHEVRON, Modifier.size(20.dp), tint = if (day < today) LocalContentColor.current else Color.Transparent)
                }
            }
            // Balken (antippen = Ziele ändern)
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { editGoal = true }.padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NutrientBar(total.kcal, goal.kcal, protein = false)
                NutrientBar(total.protein, goal.protein, protein = true)
                if (goal.isEmpty) Text(
                    tr("🎯 Tippen, um Tagesziele für kcal und Eiweiß festzulegen", "🎯 Tap to set daily goals for calories and protein"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // Mahlzeiten mit ihren Einträgen
            MealSlot.entries.forEach { slot ->
                val list = entries.filter { it.slot == slot }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${slot.emoji}  ${slot.label}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (list.isNotEmpty()) {
                            val t = totalsOf(list)
                            Text("${fmtKcal(t.kcal)} kcal · ${fmtProtein(t.protein)} g", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onAdd(day, slot) }) { AppIcon(Ico.ADD, tint = MaterialTheme.colorScheme.primary) }
                    }
                    list.forEach { e -> EntryRow(e, onClick = { editEntry = e }) }
                }
            }
            if (store.foodLog.isEmpty()) Text(
                tr("Tipp: Leg deine Standard-Mahlzeiten einmal als Vorlage an – danach ist jeder Eintrag ein Tipp.",
                    "Tip: create your usual meals once as templates – after that, logging is a single tap."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (editGoal) NutritionGoalDialog(store) { editGoal = false }
    editEntry?.let { e -> EntryEditDialog(store, e) { editEntry = null } }
}

@Composable
private fun EntryRow(e: FoodEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(start = 30.dp, top = 4.dp, bottom = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        val amount = entryAmount(e)
        if (amount.isNotEmpty()) Text("$amount · ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${fmtKcal(e.kcal)} kcal · ${fmtProtein(e.protein)} g", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Kompakte Karte auf der Startseite (nur, wenn Ernährung genutzt wird). Antippen → Tab Körper. */
@Composable
fun HomeNutritionCard(store: GymStore, onOpen: () -> Unit) {
    val total = totalsOf(dayEntries(store, dayKey(System.currentTimeMillis())))
    val goal = store.nutritionGoal
    Card(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onOpen)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("🍽 Heute gegessen", "🍽 Eaten today"), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            NutrientBar(total.kcal, goal.kcal, protein = false)
            NutrientBar(total.protein, goal.protein, protein = true)
        }
    }
}

// ---------- Dialoge ----------

/** Tagesziele; Vorschlag aus Gewicht (+ Profil) */
@Composable
fun NutritionGoalDialog(store: GymStore, onDismiss: () -> Unit) {
    val g = store.nutritionGoal
    var kcal by remember { mutableStateOf(if (g.kcal > 0) g.kcal.toString() else "") }
    var protein by remember { mutableStateOf(if (g.protein > 0) g.protein.toString() else "") }
    val k = kcal.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it == 0 || it in 800..8000 }
    val p = protein.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it in 0..500 }
    val suggestion = suggestedNutritionGoal(store)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Tagesziele", "Daily goals")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(kcal, { kcal = it.filter(Char::isDigit) }, singleLine = true, isError = k == null,
                    label = { Text(tr("Kalorien (kcal)", "Calories (kcal)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(protein, { protein = it.filter(Char::isDigit) }, singleLine = true, isError = p == null,
                    label = { Text(tr("Eiweiß (g)", "Protein (g)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                if (suggestion != null) {
                    Text(
                        tr("Vorschlag zum Abnehmen: ${fmtKcal(suggestion.kcal)} kcal und ${suggestion.protein} g Eiweiß",
                            "Suggestion for losing weight: ${fmtKcal(suggestion.kcal)} kcal and ${suggestion.protein} g protein"),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        tr("Verbrauch ≈ Grundumsatz × 1,5 (Alltag + Training) minus 500 kcal – das sind etwa 0,5 kg pro Woche. Eiweiß 1,8 g pro kg Körpergewicht schützt die Muskeln. Mit vollständigem Profil (Einstellungen) wird der Grundumsatz genauer.",
                            "Expenditure ≈ basal metabolic rate × 1.5 (daily life + training) minus 500 kcal – about 0.5 kg per week. Protein of 1.8 g per kg body weight protects your muscles. With a complete profile (settings) the metabolic rate is more accurate."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { kcal = suggestion.kcal.toString(); protein = suggestion.protein.toString() }) {
                        Text(tr("Vorschlag übernehmen", "Use suggestion"))
                    }
                } else Text(
                    tr("Trag im Tab „Körper“ dein Gewicht ein, dann schlägt die App passende Ziele vor.",
                        "Log your weight in the Body tab and the app will suggest suitable goals."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(enabled = k != null && p != null, onClick = {
                store.changeNutritionGoal(NutritionGoal(k ?: 0, p ?: 0)); onDismiss()
            }) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

/** Auswahl-Chips in einer waagerecht scrollbaren Reihe */
@Composable
private fun ChipRow(options: List<Pair<String, () -> Unit>>, selected: Int = -1) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, (label, onClick) -> FilterChip(selected = i == selected, onClick = onClick, label = { Text(label) }) }
    }
}

@Composable
private fun DecimalField(value: String, onChange: (String) -> Unit, label: String, error: Boolean, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value, { onChange(it.filter { c -> c.isDigit() || c == ',' || c == '.' }) }, singleLine = true, isError = error,
        label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = modifier
    )
}

/** Menge eines Lebensmittels in Gramm, mit Live-Nährwerten. Portion vorhanden → Chips 1–3 Portionen. */
@Composable
fun FoodAmountDialog(food: Food, initialGrams: Double?, confirm: String, onConfirm: (Double) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initialGrams?.let { fmtW(it) } ?: "") }
    val g = parseAmount(text)?.takeIf { it > 0 && it <= NutritionLimits.MAX_GRAMS }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(food.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Pro 100 g: ", "Per 100 g: ") + fmtNutrients(food.kcal, food.protein),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DecimalField(text, { text = it }, tr("Menge (g)", "Amount (g)"), error = g == null && text.isNotEmpty())
                val p = food.portion
                if (p != null) ChipRow((1..3).map { n ->
                    plural(n, tr("Portion", "portion"), tr("Portionen", "portions")) + " (${fmtW(p * n)} g)" to { text = fmtW(p * n) }
                }) else ChipRow(listOf(50.0, 100.0, 150.0, 200.0, 250.0).map { "${fmtW(it)} g" to { text = fmtW(it) } })
                Text(g?.let { fmtNutrients(food.kcalFor(it), food.proteinFor(it)) } ?: "–", style = MaterialTheme.typography.titleMedium)
            }
        },
        confirmButton = { TextButton(enabled = g != null, onClick = { g?.let(onConfirm); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

private val FACTORS = listOf(0.5, 1.0, 1.5, 2.0)

/** Wie viel von der Vorlage? (Faktor, 1 = ganze Mahlzeit) */
@Composable
private fun MealFactorDialog(name: String, perOne: Nutrients, initial: Double, onConfirm: (Double) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(fmtW(initial)) }
    val f = parseAmount(text)?.takeIf { it > 0 && it <= NutritionLimits.MAX_FACTOR }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipRow(FACTORS.map { "${fmtW(it)} ×" to { text = fmtW(it) } }, FACTORS.indexOf(f))
                DecimalField(text, { text = it }, tr("Menge (1 = ganze Mahlzeit)", "Amount (1 = whole meal)"), error = f == null)
                Text(f?.let { (perOne * it).let { n -> fmtNutrients(n.kcal, n.protein) } } ?: "–", style = MaterialTheme.typography.titleMedium)
            }
        },
        confirmButton = { TextButton(enabled = f != null, onClick = { f?.let(onConfirm); onDismiss() }) { Text(tr("Hinzufügen", "Add")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

/** Felder für kcal + Eiweiß direkt (Schnelleintrag) */
private fun quickValues(kcal: String, protein: String): Nutrients? {
    val k = parseAmount(kcal)?.takeIf { it >= 0 && it <= NutritionLimits.MAX_ENTRY_KCAL } ?: return null
    val p = (if (protein.isBlank()) 0.0 else parseAmount(protein))?.takeIf { it >= 0 && it <= NutritionLimits.MAX_ENTRY_PROTEIN } ?: return null
    return Nutrients(k, p)
}

/** Schnelleintrag ohne Lebensmittel (z. B. Restaurant): Name optional, kcal + Eiweiß */
@Composable
private fun QuickEntryDialog(onConfirm: (String, Nutrients) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    val v = quickValues(kcal, protein)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Schnelleintrag", "Quick entry")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Bezeichnung (optional)", "Name (optional)")) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
                DecimalField(kcal, { kcal = it }, tr("Kalorien (kcal)", "Calories (kcal)"), error = v == null && kcal.isNotEmpty())
                DecimalField(protein, { protein = it }, tr("Eiweiß (g)", "Protein (g)"), error = v == null && protein.isNotEmpty())
            }
        },
        confirmButton = {
            TextButton(enabled = v != null, onClick = { v?.let { onConfirm(name.trim().ifEmpty { tr("Schnelleintrag", "Quick entry") }, it) }; onDismiss() }) {
                Text(tr("Hinzufügen", "Add"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

/** Tagebuch-Eintrag ändern: Menge (bzw. kcal/Eiweiß beim Schnelleintrag), Mahlzeit, Löschen mit Undo */
@Composable
fun EntryEditDialog(store: GymStore, e: FoodEntry, onDismiss: () -> Unit) {
    var amount by remember(e) { mutableStateOf(fmtW(e.grams ?: e.factor ?: 0.0)) }
    var kcal by remember(e) { mutableStateOf(fmtW(Math.round(e.kcal).toDouble())) }
    var protein by remember(e) { mutableStateOf(fmtW(Math.round(e.protein * 10) / 10.0)) }
    var slot by remember(e) { mutableStateOf(e.slot) }
    val updated: FoodEntry? = when {
        e.grams != null -> parseAmount(amount)?.takeIf { it > 0 && it <= NutritionLimits.MAX_GRAMS }?.let { e.withGrams(it) }
        e.factor != null -> parseAmount(amount)?.takeIf { it > 0 && it <= NutritionLimits.MAX_FACTOR }?.let { e.withFactor(it) }
        else -> quickValues(kcal, protein)?.let { e.copy(kcal = it.kcal, protein = it.protein) }
    }?.copy(slot = slot)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(e.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipRow(MealSlot.entries.map { s -> "${s.emoji} ${s.label}" to { slot = s } }, slot.ordinal)
                when {
                    e.grams != null -> DecimalField(amount, { amount = it }, tr("Menge (g)", "Amount (g)"), error = updated == null)
                    e.factor != null -> {
                        ChipRow(FACTORS.map { "${fmtW(it)} ×" to { amount = fmtW(it) } }, FACTORS.indexOf(parseAmount(amount)))
                        DecimalField(amount, { amount = it }, tr("Menge (1 = ganze Mahlzeit)", "Amount (1 = whole meal)"), error = updated == null)
                    }
                    else -> {
                        DecimalField(kcal, { kcal = it }, tr("Kalorien (kcal)", "Calories (kcal)"), error = updated == null)
                        DecimalField(protein, { protein = it }, tr("Eiweiß (g)", "Protein (g)"), error = updated == null)
                    }
                }
                if (!e.isQuick) Text(updated?.let { fmtNutrients(it.kcal, it.protein) } ?: "–", style = MaterialTheme.typography.titleMedium)
                Text(fmtDateTime(e.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = updated != null, onClick = { updated?.let { store.updateFoodEntry(it) }; onDismiss() }) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = {
            TextButton(onClick = {
                store.deleteFoodEntry(e)
                Undo.show(tr("Eintrag gelöscht", "Entry deleted")) { store.restoreFoodEntry(e) }
                onDismiss()
            }) { Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error) }
        }
    )
}

/** Lebensmittel anlegen/ändern (food = null → neu). Löschen entfernt es auch aus den Vorlagen (mit Undo). */
@Composable
fun FoodDialog(store: GymStore, food: Food?, onSaved: (Food) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(food?.name ?: "") }
    var kcal by remember { mutableStateOf(food?.let { fmtW(it.kcal) } ?: "") }
    var protein by remember { mutableStateOf(food?.let { fmtW(it.protein) } ?: "") }
    var portion by remember { mutableStateOf(food?.portion?.let { fmtW(it) } ?: "") }
    val k = parseAmount(kcal)?.takeIf { Food.validKcal(it) }
    val p = parseAmount(protein)?.takeIf { Food.validProtein(it) }
    val por = if (portion.isBlank()) null else parseAmount(portion)?.takeIf { Food.validPortion(it) }
    val portionOk = portion.isBlank() || por != null
    val ok = name.isNotBlank() && k != null && p != null && portionOk
    val usedIn = food?.let { f -> store.meals.count { m -> m.items.any { it.food == f.id } } } ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (food == null) tr("Neues Lebensmittel", "New food") else tr("Lebensmittel bearbeiten", "Edit food")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Name", "Name")) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
                Text(tr("Nährwerte pro 100 g (steht auf der Packung)", "Nutrition per 100 g (see the package)"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalField(kcal, { kcal = it }, "kcal", error = k == null && kcal.isNotEmpty(), modifier = Modifier.weight(1f))
                    DecimalField(protein, { protein = it }, tr("Eiweiß (g)", "Protein (g)"), error = p == null && protein.isNotEmpty(), modifier = Modifier.weight(1f))
                }
                DecimalField(portion, { portion = it }, tr("Portion in g (optional)", "Portion in g (optional)"), error = !portionOk)
                Text(tr("z. B. 1 Ei = 60 g – dann kannst du in Portionen eintragen", "e.g. 1 egg = 60 g – then you can log in portions"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                val saved = store.saveFood(Food(food?.id ?: 0L, name.trim(), k!!, p!!, por, food?.barcode))
                onSaved(saved)
                onDismiss()
            }) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = {
            if (food != null) TextButton(onClick = {
                store.deleteFood(food.id)?.let { snap ->
                    Undo.show(
                        if (usedIn > 0) tr("Gelöscht und aus $usedIn Vorlage(n) entfernt", "Deleted and removed from $usedIn template(s)")
                        else tr("Lebensmittel gelöscht", "Food deleted")
                    ) { store.restoreFood(snap) }
                }
                onDismiss()
            }) { Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error) }
            else TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) }
        }
    )
}

// ---------- Bildschirm „Hinzufügen“ ----------

/** Suche: Groß/Klein und Akzente egal */
private fun matchesQuery(name: String, q: String): Boolean = q.isBlank() || Bot.norm(name).contains(Bot.norm(q.trim()))

@Composable
private fun PickRow(title: String, subtitle: String, onClick: () -> Unit, onEdit: (() -> Unit)? = null, badge: String? = null) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text((badge?.let { "$it " } ?: "") + title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onEdit != null) IconAction(Ico.EDIT, onClick = onEdit, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else Spacer(Modifier.width(12.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodPickerScreen(
    store: GymStore,
    day: Int,
    slot: MealSlot,
    onSlot: (MealSlot) -> Unit,
    onEditMeal: (Long) -> Unit,   // 0 = neue Vorlage
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var amountFor by remember { mutableStateOf<Pair<Food, Double?>?>(null) }
    var factorFor by remember { mutableStateOf<Pair<Meal, Double>?>(null) }
    var foodEdit by remember { mutableStateOf<Food?>(null) }
    var newFood by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }
    var editEntry by remember { mutableStateOf<FoodEntry?>(null) }
    val added = dayEntries(store, day).filter { it.slot == slot }

    fun logged(e: FoodEntry) {
        val saved = store.addFoodEntry(e)
        Undo.show(tr("„${e.name}“ hinzugefügt", "“${e.name}” added")) { store.deleteFoodEntry(saved) }
    }
    fun logFood(f: Food, g: Double) = logged(FoodEntry(0, timeForDay(day), slot, f.name, f.kcalFor(g), f.proteinFor(g), food = f.id, grams = g))
    fun logMeal(m: Meal, factor: Double) {
        val t = mealTotals(store, m.items) * factor
        logged(FoodEntry(0, timeForDay(day), slot, m.name, t.kcal, t.protein, meal = m.id, factor = factor))
    }
    /** Letzte Menge dieses Lebensmittels, sonst Portion, sonst 100 g */
    fun lastGrams(f: Food) = store.foodLog.lastOrNull { it.food == f.id }?.grams ?: f.portion ?: 100.0

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text(tr("Hinzufügen", "Add"))
                    Text(dayLabel(day), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            navigationIcon = { IconAction(Ico.BACK, onClick = onBack) }
        )
    }) { padding ->
        val meals = store.meals.filter { matchesQuery(it.name, query) }.sortedBy { it.name.lowercase(appLocale()) }
        val foods = store.foods.filter { matchesQuery(it.name, query) }.sortedBy { it.name.lowercase(appLocale()) }
        val recent = if (query.isBlank()) recentEntries(store) else emptyList()
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp, bottom = 24.dp)
        ) {
            item {
                ChipRow(MealSlot.entries.map { s -> "${s.emoji} ${s.label}" to { onSlot(s) } }, slot.ordinal)
            }
            // Schon eingetragen (antippen = ändern)
            if (added.isNotEmpty()) item {
                Card(Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp)) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(slot.label + ": " + totalsOf(added).let { fmtNutrients(it.kcal, it.protein) },
                            style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
                        added.forEach { e -> EntryRow(e) { editEntry = e } }
                    }
                }
            }
            item {
                OutlinedTextField(
                    query, { query = it }, singleLine = true, placeholder = { Text(tr("Suchen", "Search")) },
                    leadingIcon = { AppIcon(Ico.SEARCH, Modifier.size(20.dp)) },
                    trailingIcon = { if (query.isNotEmpty()) IconAction(Ico.CLOSE, onClick = { query = "" }) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp)
                )
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { newFood = true }) { Text(tr("＋ Lebensmittel", "＋ Food")) }
                    OutlinedButton(onClick = { onEditMeal(0L) }) { Text(tr("＋ Vorlage", "＋ Template")) }
                    OutlinedButton(onClick = { quick = true }) { Text(tr("⚡ Nur kcal", "⚡ Calories only")) }
                }
            }
            if (recent.isNotEmpty()) {
                item { SectionTitle(tr("Zuletzt gegessen", "Recently eaten")) }
                items(recent, key = { "r${it.id}" }) { e ->
                    val f = e.food?.let { store.food(it) }
                    val m = e.meal?.let { store.meal(it) }
                    PickRow(
                        e.name, entryAmount(e) + " · " + fmtNutrients(e.kcal, e.protein),
                        onClick = { if (f != null) amountFor = f to e.grams else if (m != null) factorFor = m to (e.factor ?: 1.0) },
                        badge = if (m != null) "🍱" else null
                    )
                }
            }
            if (meals.isNotEmpty()) {
                item { SectionTitle(tr("Meine Vorlagen", "My templates")) }
                items(meals, key = { "m${it.id}" }) { m ->
                    val t = mealTotals(store, m.items)
                    PickRow(m.name, plural(m.items.size, tr("Zutat", "ingredient"), tr("Zutaten", "ingredients")) + " · " + fmtNutrients(t.kcal, t.protein),
                        onClick = { factorFor = m to 1.0 }, onEdit = { onEditMeal(m.id) }, badge = "🍱")
                }
            }
            if (foods.isNotEmpty()) {
                item { SectionTitle(tr("Lebensmittel", "Foods")) }
                items(foods, key = { "f${it.id}" }) { f ->
                    PickRow(f.name, tr("pro 100 g: ", "per 100 g: ") + fmtNutrients(f.kcal, f.protein),
                        onClick = { amountFor = f to lastGrams(f) }, onEdit = { foodEdit = f })
                }
            }
            if (meals.isEmpty() && foods.isEmpty()) item {
                Text(
                    if (query.isNotBlank()) tr("Nichts gefunden. Leg das Lebensmittel mit „＋ Lebensmittel“ an.", "Nothing found. Create the food with “＋ Food”.")
                    else tr("Noch keine Lebensmittel. Leg zuerst an, was du oft isst (Nährwerte pro 100 g stehen auf der Packung), und fasse es zu Vorlagen zusammen, z. B. „Haferflocken mit Quark“.",
                        "No foods yet. First create what you eat often (nutrition per 100 g is on the package) and combine it into templates, e.g. “Oats with quark”."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp, end = 8.dp)
                )
            }
        }
    }

    amountFor?.let { (f, g) -> FoodAmountDialog(f, g, tr("Hinzufügen", "Add"), onConfirm = { logFood(f, it) }, onDismiss = { amountFor = null }) }
    factorFor?.let { (m, factor) ->
        MealFactorDialog(m.name, mealTotals(store, m.items), factor, onConfirm = { logMeal(m, it) }, onDismiss = { factorFor = null })
    }
    if (newFood) FoodDialog(store, null, onSaved = { amountFor = it to (it.portion ?: 100.0) }, onDismiss = { newFood = false })
    foodEdit?.let { f -> FoodDialog(store, f, onSaved = {}, onDismiss = { foodEdit = null }) }
    if (quick) QuickEntryDialog(onConfirm = { name, n -> logged(FoodEntry(0, timeForDay(day), slot, name, n.kcal, n.protein)) }, onDismiss = { quick = false })
    editEntry?.let { e -> EntryEditDialog(store, e) { editEntry = null } }
}

// ---------- Vorlage bearbeiten ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealEditorScreen(store: GymStore, mealId: Long, onBack: () -> Unit) {
    val original = store.meal(mealId)
    var name by rememberSaveable { mutableStateOf(original?.name ?: "") }
    val items = remember { mutableStateListOf<MealItem>().apply { original?.let { addAll(it.items) } } }
    var pickIngredient by remember { mutableStateOf(false) }
    var newFood by remember { mutableStateOf(false) }
    var amountFor by remember { mutableStateOf<Pair<Food, Int>?>(null) } // Lebensmittel + Index (-1 = neue Zutat)
    val total = mealTotals(store, items)
    val canSave = name.isNotBlank() && items.isNotEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (original == null) tr("Neue Vorlage", "New template") else tr("Vorlage bearbeiten", "Edit template")) },
                navigationIcon = { IconAction(Ico.BACK, onClick = onBack) },
                actions = {
                    if (original != null) IconAction(Ico.DELETE, onClick = {
                        store.deleteMeal(original.id)?.let { (m, i) -> Undo.show(tr("Vorlage gelöscht", "Template deleted")) { store.restoreMeal(m, i) } }
                        onBack()
                    })
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text(tr("Abbrechen", "Cancel")) }
                    Button(enabled = canSave, onClick = {
                        store.saveMeal(Meal(original?.id ?: 0L, name.trim(), items.toList()))
                        onBack()
                    }, modifier = Modifier.weight(1f)) { Text(tr("Speichern", "Save")) }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(tr("Name der Mahlzeit", "Meal name")) },
                    placeholder = { Text(tr("z. B. Haferflocken mit Quark", "e.g. Oats with quark")) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
            }
            item {
                Text(fmtNutrients(total.kcal, total.protein), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            }
            item { SectionTitle(tr("Zutaten", "Ingredients")) }
            itemsIndexedCompat(items) { i, it ->
                val f = store.food(it.food)
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(enabled = f != null) { f?.let { amountFor = it to i } }.padding(start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(f?.name ?: tr("(gelöscht)", "(deleted)"), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${fmtW(it.grams)} g" + (f?.let { food -> " · " + fmtNutrients(food.kcalFor(it.grams), food.proteinFor(it.grams)) } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconAction(Ico.CLOSE, onClick = { items.removeAt(i) }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                OutlinedButton(onClick = { pickIngredient = true }, modifier = Modifier.padding(top = 8.dp)) {
                    AppIcon(Ico.ADD, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Zutat hinzufügen", "Add ingredient"))
                }
            }
        }
    }

    if (pickIngredient) IngredientPickerDialog(
        store,
        onPick = { amountFor = it to -1 },
        onNew = { newFood = true },
        onDismiss = { pickIngredient = false }
    )
    if (newFood) FoodDialog(store, null, onSaved = { amountFor = it to -1 }, onDismiss = { newFood = false })
    amountFor?.let { (f, i) ->
        FoodAmountDialog(
            f, if (i >= 0) items.getOrNull(i)?.grams else (f.portion ?: 100.0),
            if (i >= 0) tr("Übernehmen", "Apply") else tr("Hinzufügen", "Add"),
            onConfirm = { g -> if (i in items.indices) items[i] = items[i].copy(grams = g) else items.add(MealItem(f.id, g)) },
            onDismiss = { amountFor = null }
        )
    }
}

/** items mit Index für LazyColumn (eine Zeile je Zutat) */
private inline fun <T> androidx.compose.foundation.lazy.LazyListScope.itemsIndexedCompat(
    list: List<T>, crossinline content: @Composable (Int, T) -> Unit
) = items(list.size) { i -> content(i, list[i]) }

/** Zutat wählen: Suche + Liste der Lebensmittel, „Neues Lebensmittel“ */
@Composable
private fun IngredientPickerDialog(store: GymStore, onPick: (Food) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val foods = store.foods.filter { matchesQuery(it.name, query) }.sortedBy { it.name.lowercase(appLocale()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Zutat wählen", "Choose ingredient")) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text(tr("Suchen", "Search")) },
                    leadingIcon = { AppIcon(Ico.SEARCH, Modifier.size(20.dp)) }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                    items(foods, key = { it.id }) { f ->
                        PickRow(f.name, tr("pro 100 g: ", "per 100 g: ") + fmtNutrients(f.kcal, f.protein), onClick = { onPick(f); onDismiss() })
                    }
                    if (foods.isEmpty()) item {
                        Text(tr("Keine Lebensmittel gefunden.", "No foods found."), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onNew(); onDismiss() }) { Text(tr("＋ Neues Lebensmittel", "＋ New food")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}
