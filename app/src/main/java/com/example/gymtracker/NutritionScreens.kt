package com.example.gymtracker

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

// ---------- Ernährung: Oberfläche (Modell in Nutrition.kt) ----------
// NutritionCard (Tab „Körper“, oben): Tag wählen, Balken kcal/Eiweiß, Einträge nach Mahlzeit, „+“ je Mahlzeit.
// FoodPickerScreen (GymApp.foodDay): Lebensmittel/Vorlagen suchen und eintragen.  MealEditorScreen (GymApp.mealEdit): Vorlage bearbeiten.
// HomeNutritionCard: kompakte Zeile auf der Startseite. Web: nutrition.js.


/**
 * Heutiger Tag (dayKey), der sich um Mitternacht von selbst weiterschaltet – sonst bliebe eine über Nacht offene App
 * auf „gestern“ stehen. delay läuft auch im Hintergrund; die Anzeige aktualisiert sich beim nächsten Zeichnen.
 */
@Composable
fun rememberToday(): Int {
    var today by remember { mutableIntStateOf(dayKey(nowMs())) }
    LaunchedEffect(today) {
        val next = timeForDay(shiftDay(today, 1)) - 12 * 3_600_000L // Mitternacht (timeForDay liefert 12:00)
        kotlinx.coroutines.delay((next - nowMs()).coerceAtLeast(0L) + 1_000L)
        today = dayKey(nowMs())
    }
    return today
}

/** „Heute“, „Gestern“ oder Datum */
fun dayLabel(day: Int): String {
    val today = dayKey(nowMs())
    return when (day) {
        today -> tr("Heute", "Today")
        shiftDay(today, -1) -> tr("Gestern", "Yesterday")
        else -> fmtDate(timeForDay(day))
    }
}

/** Fortschrittsbalken für kcal bzw. Eiweiß. kcal über dem Ziel = rot, Eiweiß über dem Ziel = ✓. */
@Composable
private fun NutrientBar(value: Double, goal: Int, protein: Boolean, compact: Boolean = false, diary: Boolean = false) {
    val v = if (protein) fmtProtein(value) else fmtKcal(value)
    val unit = if (protein) tr("g Eiweiß", "g protein") else "kcal"
    val remaining: @Composable () -> Unit = {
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
                    protein -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.error
                },
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
    }
    val tint = when {
        !protein && goal > 0 && value > goal + 0.5 -> MaterialTheme.colorScheme.error
        protein -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    if (diary) {
        val compactRow = compactLayout()
        Row(Modifier.fillMaxWidth().background(tint.copy(alpha = 0.09f), RoundedCornerShape(16.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (goal > 0) {
                val ratio = (value / goal).toFloat()
                CompletionRing(ratio, Modifier.size(52.dp), tint) {
                    Text(Math.round(ratio * 100).toString() + "%", style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(v + " " + unit, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (goal > 0) Text(tr("Ziel: ", "Goal: ") + fmtKcal(goal) + if (protein) " g" else " kcal",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (compactRow) remaining()
            }
            if (goal > 0 && !compactRow) Box(Modifier.widthIn(max = 100.dp)) { remaining() }
            else if (goal == 0) AppIcon(Ico.EDIT, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                (if (goal > 0) " / ${fmtKcal(goal)} " else " ") + unit,
                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp).weight(1f)
            )
            if (!compact) remaining()
        }
        if (goal > 0) LinearProgressIndicator(
            progress = { (value / goal).toFloat().coerceIn(0f, 1f) },
            color = tint,
            modifier = Modifier.fillMaxWidth().height(if (compact) 6.dp else 8.dp).clip(MaterialTheme.shapes.small)
        )
        if (compact) remaining()
    }
}

/**
 * Karte „Ernährung“ im Tab Körper. selectedDay = null → heute (wechselt um Mitternacht mit), onDay(null) = zurück zu heute.
 * onAdd(Tag, Mahlzeit) öffnet den Bildschirm zum Hinzufügen.
 */
@Composable
fun NutritionCard(store: GymStore, selectedDay: Int?, onDay: (Int?) -> Unit, onAdd: (Int, MealSlot) -> Unit, onSaveAsMeal: (Int, MealSlot) -> Unit) {
    val today = rememberToday()
    val day = (selectedDay ?: today).coerceAtMost(today)
    val goTo: (Int) -> Unit = { d -> onDay(if (d >= today) null else d) }
    var editGoal by remember { mutableStateOf(false) }
    var editEntry by remember { mutableStateOf<FoodEntry?>(null) }
    var menuSlot by remember { mutableStateOf<MealSlot?>(null) } // ⋮-Menü einer Mahlzeit
    val entries = dayEntries(store, day)
    // Einträge kopieren (Roadmap 27) + Undo
    val copyTo: (List<FoodEntry>, Int, String) -> Unit = { src, d, msg ->
        val added = store.copyFoodEntries(src, d)
        Undo.show(msg) { store.deleteFoodEntries(added) }
    }
    val total = totalsOf(entries)
    val goal = store.nutritionGoal

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val stackDate = compactLayout()
            val heading = tr("🍽 Ernährung", "🍽 Nutrition")
            if (stackDate) Text(heading, style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                if (!stackDate) Text(heading, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { goTo(shiftDay(day, -1)) }) { AppIcon(Ico.CHEVRON, Modifier.size(20.dp).rotate(180f)) }
                // Datum antippen = zurück zu heute
                Text(dayLabel(day), style = MaterialTheme.typography.labelLarge,
                    color = if (day < today) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    modifier = Modifier.clip(MaterialTheme.shapes.small).clickable(enabled = day < today) { onDay(null) }.padding(4.dp))
                IconButton(onClick = { goTo(shiftDay(day, 1)) }, enabled = day < today) {
                    AppIcon(Ico.CHEVRON, Modifier.size(20.dp), tint = if (day < today) LocalContentColor.current else Color.Transparent)
                }
            }
            // Balken (antippen = Ziele ändern)
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { editGoal = true }.padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NutrientBar(total.kcal, goal.kcal, protein = false, diary = true)
                NutrientBar(total.protein, goal.protein, protein = true, diary = true)
                if (goal.isEmpty) Text(
                    tr("🎯 Tippen, um Tagesziele für kcal und Eiweiß festzulegen", "🎯 Tap to set daily goals for calories and protein"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary
                )
            }
            // Mahlzeiten mit ihren Einträgen
            MealSlot.entries.forEach { slot ->
                val list = entries.filter { it.slot == slot }
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${slot.emoji}  ${slot.label}", style = MaterialTheme.typography.titleSmall)
                            if (list.isNotEmpty()) {
                                val t = totalsOf(list)
                                Text("${fmtKcal(t.kcal)} kcal · ${fmtProtein(t.protein)} g", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        // ⋮ = Auf heute kopieren (andere Tage) / Als Vorlage speichern
                        if (list.isNotEmpty()) Box {
                            IconButton(onClick = { menuSlot = slot }) { AppIcon(Ico.MORE, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            DropdownMenu(expanded = menuSlot == slot, onDismissRequest = { menuSlot = null }) {
                                if (day < today) DropdownMenuItem(
                                    text = { Text(tr("Auf heute kopieren", "Copy to today")) },
                                    onClick = { menuSlot = null; copyTo(list, today, tr("Auf heute kopiert", "Copied to today")); onDay(null) }
                                )
                                DropdownMenuItem(
                                    text = { Text(tr("Als Vorlage speichern", "Save as template")) },
                                    onClick = { menuSlot = null; onSaveAsMeal(day, slot) }
                                )
                            }
                        }
                        FilledTonalIconButton(onClick = { onAdd(day, slot) }) { AppIcon(Ico.ADD, Modifier.size(20.dp)) }
                    }
                    list.forEach { e -> EntryRow(e, onClick = { editEntry = e }) }
                    // Mahlzeit noch leer, am Vortag gab es etwas → „Wie gestern“ (ein Tipp)
                    if (list.isEmpty()) {
                        val before = dayEntries(store, shiftDay(day, -1)).filter { it.slot == slot }
                        if (before.isNotEmpty()) {
                            val count = plural(before.size, tr("Eintrag", "entry"), tr("Einträge", "entries"))
                            val kcal = fmtKcal(totalsOf(before).kcal)
                            Text(
                                tr("↻ Wie gestern · $count · $kcal kcal", "↻ Same as yesterday · $count · $kcal kcal"),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                                    .clickable { copyTo(before, day, tr("Eingetragen", "Logged")) }
                                    .padding(start = 30.dp, top = 4.dp, bottom = 6.dp)
                            )
                        }
                    }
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
    val total = totalsOf(dayEntries(store, rememberToday()))
    val goal = store.nutritionGoal
    Card(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onOpen)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("🍽 Heute gegessen", "🍽 Eaten today"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                AppIcon(Ico.CHEVRON, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 304.dp * LocalDensity.current.fontScale) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.weight(1f)) { NutrientBar(total.kcal, goal.kcal, protein = false, compact = true) }
                        Box(Modifier.weight(1f)) { NutrientBar(total.protein, goal.protein, protein = true, compact = true) }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NutrientBar(total.kcal, goal.kcal, protein = false)
                        NutrientBar(total.protein, goal.protein, protein = true)
                    }
                }
            }
            // Bilanz der letzten 7 Tage (Balance.kt), sobald ein abgeschlossener Tag erfasst ist
            val done = recentBalances(store).filter { it.counts }
            if (done.isNotEmpty()) {
                val sum = done.sumOf { it.diff }
                Text(
                    tr("⚖️ Letzte 7 Tage: ${fmtSignedKcal(sum)} kcal ≈ ${fmtSignedKg(sum / KCAL_PER_KG)}",
                        "⚖️ Last 7 days: ${fmtSignedKcal(sum)} kcal ≈ ${fmtSignedKg(sum / KCAL_PER_KG)}"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (sum < 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

// ---------- Dialoge ----------

/** Tagesziele; Vorschlag aus Gewicht (+ Profil) */
@Composable
fun NutritionGoalDialog(store: GymStore, onDismiss: () -> Unit) {
    val g = store.nutritionGoal
    var kcal by rememberSaveable { mutableStateOf(if (g.kcal > 0) g.kcal.toString() else "") }
    var protein by rememberSaveable { mutableStateOf(if (g.protein > 0) g.protein.toString() else "") }
    val k = kcal.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it == 0 || it in 800..8000 }
    val p = protein.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it in 0..500 }
    val suggestion = suggestedNutritionGoal(store)
    val training = fmtKcal(avgTrainingKcalPerDay(store))
    val measured = measuredBurn(store)?.takeIf { it.status == BurnStatus.OK }
    val gain = weightTrend(store)?.let { it.target != null && it.target > it.trend } == true
    AppDialog(
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(tr("Tagesziele", "Daily goals")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GoalField(kcal, { kcal = it }, tr("Kalorien (kcal)", "Calories (kcal)"), k == null, "800–8000 kcal")
                GoalField(protein, { protein = it }, tr("Eiweiß (g)", "Protein (g)"), p == null, "0–500 g")
                Text(tr("Leer oder 0 deaktiviert das jeweilige Ziel.", "Leave blank or enter 0 to disable that goal."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (suggestion != null) {
                    AmountPreview(if (gain) tr("Vorschlag zum Zunehmen", "Suggested for weight gain")
                        else tr("Vorschlag zum Abnehmen", "Suggested for weight loss"),
                        Nutrients(suggestion.kcal.toDouble(), suggestion.protein.toDouble()))
                    val matches = k == suggestion.kcal && p == suggestion.protein
                    FilledTonalButton(modifier = Modifier.fillMaxWidth(), enabled = !matches,
                        onClick = { kcal = suggestion.kcal.toString(); protein = suggestion.protein.toString() }) {
                        Text(if (matches) tr("Entspricht dem Vorschlag", "Matches suggestion")
                            else tr("Vorschlag übernehmen", "Use suggestion"))
                    }
                    val basis = if (measured != null) {
                        val burn = fmtKcal(measured.kcal ?: 0.0)
                        val days = plural(measured.logged, tr("Tag", "day"), tr("Tage", "days"))
                        tr("Gemessener Verbrauch ($days) · $burn kcal", "Measured expenditure ($days) · $burn kcal")
                    } else tr("Grundumsatz × 1,4 + Training (Ø $training kcal/Tag über 4 Wochen)",
                        "Basal metabolic rate × 1.4 + training (avg. $training kcal/day over 4 weeks)")
                    Text(basis + (if (gain) " + 250 kcal" else " − 500 kcal") + "\n" +
                        tr("Eiweiß · 1,8 g pro kg Körpergewicht", "Protein · 1.8 g per kg body weight"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else Text(
                    tr("Trag im Tab „Körper“ dein Gewicht ein, dann schlägt die App passende Ziele vor.",
                        "Log your weight in the Body tab and the app will suggest suitable goals."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(enabled = k != null && p != null, onClick = {
                store.changeNutritionGoal(NutritionGoal(k ?: 0, p ?: 0)); onDismiss()
            }) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

@Composable
private fun GoalField(value: String, onChange: (String) -> Unit, label: String, error: Boolean, range: String) {
    OutlinedTextField(value, { onChange(it.filter(Char::isDigit)) }, singleLine = true, isError = error,
        shape = RoundedCornerShape(14.dp), label = { Text(label) },
        supportingText = if (error) ({ Text(range) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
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
        value, { onChange(it.filter { c -> c.isDigit() || c == ',' || c == '.' }) }, singleLine = true, isError = error, shape = RoundedCornerShape(14.dp),
        label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = modifier
    )
}

@Composable
private fun AmountPreview(label: String, nutrients: Nutrients?) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(colors.primaryContainer,
        colors.surfaceContainerHigh)), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelLarge)
        Text(nutrients?.let { fmtNutrients(it.kcal, it.protein) } ?: "–",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AmountChoices(labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        labels.forEachIndexed { index, label ->
            Surface(onClick = { onPick(index) }, modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(12.dp),
                color = if (index == selected) colors.primary else colors.surfaceContainerHighest,
                contentColor = if (index == selected) colors.onPrimary else colors.onSurface) {
                Box(Modifier.heightIn(min = 46.dp).padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                    Text(label, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun GramChoices(portion: Double?, grams: Double?, onPick: (String) -> Unit) {
    val choices = if (portion == null) listOf(50.0, 100.0, 150.0, 200.0, 250.0)
        else (1..3).map { it * portion }.filter { it <= NutritionLimits.MAX_GRAMS }
    AmountChoices(choices.mapIndexed { i, g ->
        (if (portion == null) "" else "${i + 1} ×\n") + fmtW(g) + " g"
    }, choices.indexOfFirst { parseAmount(fmtW(it)) == grams }) { onPick(fmtW(choices[it])) }
}

/** Menge eines Lebensmittels in Gramm, mit Live-Nährwerten. Portion vorhanden → Chips 1–3 Portionen. */
@Composable
fun FoodAmountDialog(food: Food, initialGrams: Double?, confirm: String, onConfirm: (Double) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initialGrams?.let { fmtW(it) } ?: "") }
    val g = parseAmount(text)?.takeIf { it > 0 && it <= NutritionLimits.MAX_GRAMS }
    AppDialog(
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(food.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("Pro 100 g: ", "Per 100 g: ") + fmtNutrients(food.kcal, food.protein),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DecimalField(text, { text = it }, tr("Menge (g)", "Amount (g)"), error = g == null && text.isNotEmpty())
                GramChoices(food.portion, g) { text = it }
                AmountPreview(g?.let { fmtW(it) + " g" } ?: "", g?.let { Nutrients(food.kcalFor(it), food.proteinFor(it)) })
            }
        },
        confirmButton = { Button(enabled = g != null, onClick = { g?.let(onConfirm); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

/** Schnellwahl der Menge einer Vorlage als (Stücke, Teile) mit kurzer Beschriftung */
private val QUICK_FRACTIONS = listOf(Triple(1, 4, "¼"), Triple(1, 2, "½"), Triple(1, 1, "1"), Triple(3, 2, "1½"), Triple(2, 1, "2"))
/** Gewählte Menge ungekürzt: „2/16“ (so wie man den Kuchen geteilt hat), ganze Mahlzeiten „2 ד */
private fun fractionText(n: Int, d: Int) = if (d == 1) "$n ×" else "$n/$d"

/** − Wert + in einer Zeile (Menge einer Vorlage) */
@Composable
private fun CountStepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { onChange(value - 1) }, enabled = value > min) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text("$value", style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(44.dp))
        FilledTonalIconButton(onClick = { onChange(value + 1) }, enabled = value < max) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}

/**
 * Menge einer Vorlage als „Stücke von Teilen“: z. B. Kuchen in 16 Teile geteilt, davon 2 gegessen = 2/16.
 * Teile 1–16, Stücke bis zum MAX_FACTOR-Fachen (1 Teil = ganze Mahlzeit → 1–10 ×).
 */
@Composable
private fun FactorPicker(pieces: Int, parts: Int, onChange: (Int, Int) -> Unit) {
    val maxPieces = (parts * NutritionLimits.MAX_FACTOR).toInt()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AmountChoices(QUICK_FRACTIONS.map { it.third },
            QUICK_FRACTIONS.indexOfFirst { (n, d, _) -> n * parts == pieces * d }) { index ->
            val (n, d) = QUICK_FRACTIONS[index]
            onChange(n, d)
        }
        CountStepper(tr("Geteilt in", "Divided into"), parts, 1, MAX_PARTS) { p ->
            onChange(pieces.coerceAtMost((p * NutritionLimits.MAX_FACTOR).toInt()), p)
        }
        CountStepper(tr("Davon gegessen", "Eaten"), pieces, 1, maxPieces) { onChange(it, parts) }
    }
}

/** Wie viel von der Vorlage? (Faktor = Stücke / Teile, 1 = ganze Mahlzeit) */
@Composable
private fun MealFactorDialog(name: String, perOne: Nutrients, initial: Double, onConfirm: (Double) -> Unit, onDismiss: () -> Unit) {
    var fraction by remember { mutableStateOf(nearestFraction(initial)) }
    val f = fraction.first.toDouble() / fraction.second
    AppDialog(
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FactorPicker(fraction.first, fraction.second) { n, d -> fraction = n to d }
                AmountPreview(fractionText(fraction.first, fraction.second), perOne * f)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(f); onDismiss() }) { Text(tr("Hinzufügen", "Add")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

private class QuickValues(kcal: String, protein: String) {
    val energy = parseAmount(kcal)?.takeIf { it in 0.0..NutritionLimits.MAX_ENTRY_KCAL }
    val grams = if (protein.isBlank()) 0.0 else parseAmount(protein)?.takeIf { it in 0.0..NutritionLimits.MAX_ENTRY_PROTEIN }
    val nutrients = if (energy != null && grams != null) Nutrients(energy, grams) else null
}

@Composable
private fun QuickFields(name: String, onName: (String) -> Unit, kcal: String, onKcal: (String) -> Unit,
                        protein: String, onProtein: (String) -> Unit, values: QuickValues) {
    val badEnergy = kcal.isNotBlank() && values.energy == null
    DecimalField(kcal, onKcal, tr("Kalorien (kcal)", "Calories (kcal)"), badEnergy)
    if (badEnergy) Text("0–" + fmtKcal(NutritionLimits.MAX_ENTRY_KCAL) + " kcal",
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    DecimalField(protein, onProtein, tr("Eiweiß in g (optional)", "Protein in g (optional)"), values.grams == null)
    if (values.grams == null) Text("0–" + fmtW(NutritionLimits.MAX_ENTRY_PROTEIN) + " g",
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(name, onName, singleLine = true, shape = RoundedCornerShape(14.dp),
        label = { Text(tr("Bezeichnung (optional)", "Name (optional)")) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
}

@Composable
private fun MealSlots(selected: String?, onSelect: (MealSlot) -> Unit) {
    Column {
        MealSlot.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { slot ->
                    FilterChip(selected = selected == slot.name, onClick = { onSelect(slot) },
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                        label = { Text(slot.emoji + " " + slot.label) })
                }
            }
        }
    }
}

/** Tagebuch-Eintrag ändern: Menge (bzw. kcal/Eiweiß beim Schnelleintrag), Mahlzeit, Löschen mit Undo */
@Composable
fun EntryEditDialog(store: GymStore, e: FoodEntry, onDismiss: () -> Unit) {
    var amount by remember(e) { mutableStateOf(fmtW(e.grams ?: 0.0)) }
    // Vorlage: Stücke von Teilen; ältere Werte ohne passenden Bruch (z. B. 0,33) bleiben, bis man die Menge ändert
    var fraction by remember(e) { mutableStateOf(nearestFraction(e.factor ?: 1.0)) }
    var fractionTouched by remember(e) { mutableStateOf(false) }
    var kcal by remember(e) { mutableStateOf(fmtW(e.kcal)) }
    var protein by remember(e) { mutableStateOf(fmtW(Math.round(e.protein * 10) / 10.0)) }
    var slot by remember(e) { mutableStateOf(e.slot) }
    var name by remember(e) { mutableStateOf(e.name) }
    val values = QuickValues(kcal, protein)
    val updated: FoodEntry? = when {
        e.grams != null -> parseAmount(amount)?.takeIf { it > 0 && it <= NutritionLimits.MAX_GRAMS }?.let { e.withGrams(it) }
        e.factor != null -> if (fractionTouched) e.withFactor(fraction.first.toDouble() / fraction.second) else e
        else -> values.nutrients?.let {
            e.copy(name = name.trim().ifEmpty { tr("Schnelleintrag", "Quick entry") },
                kcal = if (kcal == fmtW(e.kcal)) e.kcal else it.kcal,
                protein = if (protein == fmtW(e.protein)) e.protein else it.protein)
        }
    }?.copy(slot = slot)
    AppDialog(
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(if (e.isQuick) tr("Schnelleintrag", "Quick entry") else e.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(fmtDateTime(e.time), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                MealSlots(slot.name) { slot = it }
                when {
                    e.grams != null -> {
                        DecimalField(amount, { amount = it }, tr("Menge (g)", "Amount (g)"), error = updated == null)
                        GramChoices(e.food?.let { store.food(it)?.portion }, updated?.grams) { amount = it }
                    }
                    e.factor != null -> FactorPicker(fraction.first, fraction.second) { n, d -> fraction = n to d; fractionTouched = true }
                    else -> QuickFields(name, { name = it }, kcal, { kcal = it }, protein, { protein = it }, values)
                }
                if (!e.isQuick) AmountPreview(
                    updated?.factor?.let { if (fractionTouched) fractionText(fraction.first, fraction.second) else fmtFactor(it) }
                        ?: updated?.grams?.let { fmtW(it) + " g" }.orEmpty(),
                    updated?.let { Nutrients(it.kcal, it.protein) })
            }
        },
        confirmButton = {
            Button(enabled = updated != null, onClick = { updated?.let { store.updateFoodEntry(it) }; onDismiss() }) { Text(tr("Speichern", "Save")) }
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

/**
 * Lebensmittel anlegen/ändern (food = null → neu). Löschen entfernt es auch aus den Vorlagen (mit Undo).
 * prefill = Treffer aus Open Food Facts: Felder vorausgefüllt, Barcode wird mitgespeichert.
 */
@Composable
fun FoodDialog(
    store: GymStore, food: Food?, initialName: String = "", prefill: OffProduct? = null,
    initialCategory: FoodCategory? = null, onSaved: (Food) -> Unit, onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(food?.name ?: prefill?.displayName ?: initialName) }
    var kcal by remember { mutableStateOf(food?.let { fmtW(it.kcal) } ?: prefill?.kcal?.let { fmtW(it) } ?: "") }
    var protein by remember { mutableStateOf(food?.let { fmtW(it.protein) } ?: prefill?.protein?.let { fmtW(it) } ?: "") }
    var portion by remember { mutableStateOf((food?.portion ?: prefill?.serving)?.let { fmtW(it) } ?: "") }
    // Kategorie: vorhandene, aus Open Food Facts erkannte oder die gerade gefilterte (initialCategory)
    var category by remember { mutableStateOf(food?.category ?: prefill?.category ?: initialCategory) }
    val k = parseAmount(kcal)?.takeIf { Food.validKcal(it) }
    val p = parseAmount(protein)?.takeIf { Food.validProtein(it) }
    val por = if (portion.isBlank()) null else parseAmount(portion)?.takeIf { Food.validPortion(it) }
    val portionOk = portion.isBlank() || por != null
    val ok = name.isNotBlank() && k != null && p != null && portionOk
    val usedIn = food?.let { f -> store.meals.count { m -> m.items.any { it.food == f.id } } } ?: 0
    AppDialog(
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(if (food == null) tr("Neues Lebensmittel", "New food") else tr("Lebensmittel bearbeiten", "Edit food")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, shape = RoundedCornerShape(14.dp), label = { Text(tr("Name", "Name")) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
                var chooseCategory by remember { mutableStateOf(false) }
                Box {
                    Surface(onClick = { chooseCategory = true }, color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            val c = category ?: FoodCategory.OTHER
                            Text(c.emoji + " " + c.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            AppIcon(Ico.CHEVRON, Modifier.size(18.dp).rotate(90f))
                        }
                    }
                    DropdownMenu(expanded = chooseCategory, onDismissRequest = { chooseCategory = false }) {
                        FoodCategory.entries.forEach { c ->
                            DropdownMenuItem(text = { Text(c.emoji + " " + c.label) },
                                onClick = { category = c; chooseCategory = false })
                        }
                    }
                }
                (food?.barcode ?: prefill?.code)?.takeIf { it.isNotBlank() }?.let { code ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppIcon(Ico.BARCODE, Modifier.size(22.dp))
                        Text(code, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(tr("Nährwerte pro 100 g (steht auf der Packung)", "Nutrition per 100 g (see the package)"),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalField(kcal, { kcal = it }, "kcal", error = k == null && kcal.isNotEmpty(), modifier = Modifier.weight(1f))
                    DecimalField(protein, { protein = it }, tr("Eiweiß (g)", "Protein (g)"), error = p == null && protein.isNotEmpty(), modifier = Modifier.weight(1f))
                }
                // Ampel rechnet live mit (Getränke ohne Sättigungspunkt)
                RatingLine(if (k != null && p != null) foodRating(k, p, category == FoodCategory.DRINKS) else null)
                DecimalField(portion, { portion = it }, tr("Portion in g (optional)", "Portion in g (optional)"), error = !portionOk)
                if (por != null && k != null && p != null) AmountPreview(
                    plural(1, tr("Portion", "portion"), tr("Portionen", "portions")) + " · " + fmtW(por) + " g",
                    Nutrients(k, p) * (por / 100.0))
                else Text(tr("z. B. 1 Ei = 60 g – dann kannst du in Portionen eintragen", "e.g. 1 egg = 60 g – then you can log in portions"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (prefill != null && prefill.name.isNotBlank()) Text(
                    tr("🌍 Aus Open Food Facts (Werte von der Community) – bitte kurz mit der Packung vergleichen.",
                        "🌍 From Open Food Facts (community data) – please check against the package."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(enabled = ok, onClick = {
                val saved = store.saveFood(Food(food?.id ?: 0L, name.trim(), k!!, p!!, por, food?.barcode ?: prefill?.code?.ifEmpty { null }, category))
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


// ---------- Bildschirm „Hinzufügen“ (eine Mahlzeit) ----------

/** Suche: Groß/Klein und Akzente egal */
private fun matchesQuery(name: String, q: String): Boolean = q.isBlank() || Bot.norm(name).contains(Bot.norm(q.trim()))

@Composable
private fun PickRow(
    title: String, subtitle: String, onClick: () -> Unit, onEdit: (() -> Unit)? = null,
    rating: FoodRating? = null, emoji: String = "🌍", detail: String? = null
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
        shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            FoodBadge(emoji)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f))
                    RatingDots(rating, Modifier.padding(start = 4.dp))
                }
            }
            if (onEdit != null) IconAction(Ico.EDIT, onClick = onEdit, tint = MaterialTheme.colorScheme.primary)
            else AppIcon(Ico.CHEVRON, Modifier.padding(horizontal = 10.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FoodBadge(emoji: String) {
    Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center) {
        Text(emoji, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun FoodCategories(categories: List<FoodCategory>, subtitle: (FoodCategory) -> String, onPick: (FoodCategory) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(end = 8.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        categories.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { c ->
                    Card(onClick = { onPick(c) }, modifier = Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                FoodBadge(c.emoji)
                                AppIcon(Ico.CHEVRON, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(c.label, style = MaterialTheme.typography.titleMedium)
                            Text(subtitle(c), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        query, onQuery, singleLine = true, shape = RoundedCornerShape(20.dp), placeholder = { Text(tr("Suchen", "Search")) },
        leadingIcon = { AppIcon(Ico.SEARCH, Modifier.size(20.dp)) },
        trailingIcon = { if (query.isNotEmpty()) IconAction(Ico.CLOSE, onClick = { onQuery("") }) },
        modifier = modifier.fillMaxWidth()
    )
}

/** Runder ＋-Knopf unten rechts (etwas größer als ein normaler FAB) */
@Composable
private fun RoundAddButton(onClick: () -> Unit) {
    FloatingActionButton(onClick = onClick, shape = CircleShape, modifier = Modifier.size(64.dp)) { AppIcon(Ico.ADD, Modifier.size(30.dp)) }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
}

/**
 * Vorlagen eintragen (vom „+“ der Mahlzeit in der Karte), gegliedert wie die Lebensmittel-Auswahl: ohne Suche oben
 * „🕘 Zuletzt verwendet“ (in dieser Mahlzeit, `recentMeals`) und darunter eine Karte je Kategorie (`mealCategory`: eigene Wahl
 * im Editor, sonst nach den Hauptzutaten); Karte antippen = Liste mit Kategorie-Chips, Zurück = Übersicht. Mit Suche alle passenden.
 * Eingetragen wird immer unter `slot`. Oben rechts „Lebensmittel“ = Zutaten-Seite (einzelnes Lebensmittel eintragen).
 * Runder ＋ = Auswahl: neue Vorlage, einzelnes Lebensmittel oder Schnelleintrag (nur kcal + Eiweiß).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodPickerScreen(
    store: GymStore,
    day: Int,
    slot: MealSlot,
    onEditMeal: (Long) -> Unit,   // 0 = neue Vorlage
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Kategorie-Filter (null = Übersicht); fromCategory = per Karte geöffnet → Zurück führt zur Übersicht
    var catName by rememberSaveable { mutableStateOf<String?>(null) }
    var fromCategory by rememberSaveable { mutableStateOf(false) }
    val cat = FoodCategory.parse(catName)
    var factorFor by remember { mutableStateOf<Pair<Meal, Double>?>(null) }
    var editEntry by remember { mutableStateOf<FoodEntry?>(null) }
    var addMenu by remember { mutableStateOf(false) }
    var pickingFood by rememberSaveable { mutableStateOf(false) }   // Zutaten-Seite für ein einzelnes Lebensmittel
    var amountFor by remember { mutableStateOf<Food?>(null) }
    var quick by remember { mutableStateOf(false) }
    val added = dayEntries(store, day).filter { it.slot == slot }

    fun logged(e: FoodEntry) {
        val saved = store.addFoodEntry(e)
        Undo.show(tr("„${e.name}“ hinzugefügt", "“${e.name}” added")) { store.deleteFoodEntry(saved) }
    }
    fun logMeal(m: Meal, factor: Double) {
        val t = mealTotals(store, m.items) * factor
        logged(FoodEntry(0, timeForDay(day), slot, m.name, t.kcal, t.protein, meal = m.id, factor = factor))
    }
    /** Letzte Menge dieses Lebensmittels, sonst Portion, sonst 100 g */
    fun lastGrams(f: Food) = store.foodLog.lastOrNull { it.food == f.id }?.grams ?: f.portion ?: 100.0

    // Einzelnes Lebensmittel: Zutaten-Seite liegt über „Hinzufügen“, Zurück schließt nur sie
    BackHandler(enabled = pickingFood) { pickingFood = false }
    // Menge des gewählten Lebensmittels – hier oben, damit der Dialog nach dem Schließen der Zutaten-Seite bleibt
    amountFor?.let { f ->
        FoodAmountDialog(f, lastGrams(f), tr("Hinzufügen", "Add"),
            onConfirm = { g -> logged(FoodEntry(0, timeForDay(day), slot, f.name, f.kcalFor(g), f.proteinFor(g), food = f.id, grams = g)) },
            onDismiss = { amountFor = null })
    }
    if (pickingFood) {
        IngredientPage(store, title = tr("Lebensmittel wählen", "Choose food"),
            onPick = { pickingFood = false; amountFor = it }, onBack = { pickingFood = false })
        return
    }
    // per Kategorie-Karte geöffnet: Zurück = Übersicht, Filter + Suche leeren (Chip schon abgewählt → Bildschirm schließen)
    BackHandler(enabled = fromCategory) {
        fromCategory = false
        if (cat != null) { catName = null; query = "" } else onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("${slot.emoji} ${slot.label}")
                        Text(dayLabel(day), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconAction(Ico.BACK, onClick = onBack) },
                // schnell zu den eigenen Lebensmitteln (ansehen, ändern, einzeln eintragen)
                actions = { TextButton(onClick = { pickingFood = true }) { Text(tr("🥚 Lebensmittel", "🥚 Foods")) } }
            )
        },
        floatingActionButton = { RoundAddButton { addMenu = true } }
    ) { padding ->
        val searching = query.isNotBlank()
        val catOf = store.meals.associate { it.id to mealCategory(store, it) }
        val counts = store.meals.groupingBy { catOf[it.id] }.eachCount()
        val used = FoodCategory.entries.filter { counts.containsKey(it) }
        val overview = !searching && cat == null && used.size > 1
        val recent = if (overview) recentMeals(store, slot, 5) else emptyList()
        val meals = store.meals.filter { matchesQuery(it.name, query) && (cat == null || catOf[it.id] == cat) }
            .sortedBy { it.name.lowercase(appLocale()) }
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp, bottom = 96.dp)
        ) {
            // Schon eingetragen (antippen = ändern)
            if (added.isNotEmpty()) item {
                Card(Modifier.fillMaxWidth().padding(end = 8.dp)) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(slot.label + ": " + totalsOf(added).let { fmtNutrients(it.kcal, it.protein) },
                            style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 12.dp, bottom = 4.dp))
                        added.forEach { e -> EntryRow(e) { editEntry = e } }
                    }
                }
            }
            item { SearchField(query, { query = it }, Modifier.padding(top = 8.dp, end = 8.dp, bottom = 4.dp)) }
            // Kategorie-Chips nur in der Liste (in der Übersicht stehen dafür die Karten); abwählen = zurück zur Übersicht
            if (!overview && used.size > 1) item {
                ChipRow(listOf(tr("Alle", "All") + " ${store.meals.size}" to { catName = null }) +
                    used.map { c -> "${c.emoji} ${c.label} ${counts[c]}" to { catName = if (cat == c) null else c.name } },
                    if (cat == null) 0 else 1 + used.indexOf(cat))
            }
            val row: @Composable (Meal) -> Unit = { m ->
                val t = mealTotals(store, m.items)
                // nur noch vorhandene Zutaten zählen; ohne Zutaten (alle Lebensmittel gelöscht) → bearbeiten statt 0 kcal eintragen
                val ingredients = m.items.mapNotNull { store.food(it.food)?.name }
                val count = ingredients.size
                val emoji = catOf.getValue(m.id).emoji
                if (count == 0) PickRow(
                    m.name, tr("⚠ Keine Zutaten – antippen zum Bearbeiten", "⚠ No ingredients – tap to edit"),
                    onClick = { onEditMeal(m.id) }, onEdit = { onEditMeal(m.id) }, emoji = emoji
                ) else PickRow(
                    m.name, fmtNutrients(t.kcal, t.protein), emoji = emoji,
                    detail = plural(count, tr("Zutat", "ingredient"), tr("Zutaten", "ingredients")) + " · " + ingredients.take(3).joinToString(", ") + if (count > 3) " …" else "",
                    onClick = { factorFor = m to 1.0 }, onEdit = { onEditMeal(m.id) }, rating = mealRating(store, m.items)
                )
            }
            if (recent.isNotEmpty()) {
                item { SectionTitle(tr("🕘 Zuletzt verwendet", "🕘 Recently used")) }
                items(recent, key = { "r" + it.id }) { m -> row(m) }
            }
            if (overview) {
                if (recent.isNotEmpty()) item { SectionTitle(tr("Kategorien", "Categories")) }
                item {
                    FoodCategories(used, { c -> plural(counts[c] ?: 0, tr("Vorlage", "template"), tr("Vorlagen", "templates")) }) {
                        catName = it.name; fromCategory = true
                    }
                }
            } else items(meals, key = { it.id }) { m -> row(m) }
            if (store.meals.isEmpty() || (!overview && meals.isEmpty())) item {
                StatusNotice(if (store.meals.isNotEmpty()) tr("Keine Vorlage gefunden.", "No template found.")
                    else tr("Noch keine Vorlagen für ${slot.label}. Tippe unten rechts auf ＋, um eine anzulegen – z. B. „Haferflocken mit Quark“. Dort kannst du auch einzelne Lebensmittel oder nur kcal eintragen.",
                        "No templates for ${slot.label} yet. Tap ＋ at the bottom right to create one – e.g. “Oats with quark”. There you can also log single foods or just calories."), Ico.LIST)
            }
        }
    }

    factorFor?.let { (m, factor) ->
        MealFactorDialog(m.name, mealTotals(store, m.items), factor, onConfirm = { logMeal(m, it) }, onDismiss = { factorFor = null })
    }
    editEntry?.let { e -> EntryEditDialog(store, e) { editEntry = null } }
    if (quick) QuickEntryDialog(slot, day, onConfirm = { name, n -> logged(FoodEntry(0, timeForDay(day), slot, name, n.kcal, n.protein)) }, onDismiss = { quick = false })
    // Auswahl am runden ＋
    if (addMenu) ModalBottomSheet(onDismissRequest = { addMenu = false }) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            AddOption("🍱", tr("Neue Vorlage", "New template"), tr("Mahlzeit aus Zutaten, danach mit einem Tipp eintragen", "Meal from ingredients, then log it with one tap")) {
                addMenu = false; onEditMeal(0L)
            }
            AddOption("🥚", tr("Einzelnes Lebensmittel", "Single food"), tr("z. B. eine Banane – suchen, scannen oder neu anlegen", "e.g. a banana – search, scan or create")) {
                addMenu = false; pickingFood = true
            }
            AddOption("⚡", tr("Nur kcal", "Calories only"), tr("Schnelleintrag ohne Lebensmittel, z. B. im Restaurant", "Quick entry without a food, e.g. at a restaurant")) {
                addMenu = false; quick = true
            }
        }
    }
}

/** Zeile in der Auswahl am runden ＋ */
@Composable
private fun AddOption(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(emoji, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Schnelleintrag ohne Lebensmittel (z. B. Restaurant): Name optional, kcal + Eiweiß */
@Composable
private fun QuickEntryDialog(slot: MealSlot, day: Int, onConfirm: (String, Nutrients) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    val values = QuickValues(kcal, protein)
    AppDialog(
        properties = DialogProperties(decorFitsSystemWindows = false),
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(tr("Schnelleintrag", "Quick entry")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(slot.emoji + " " + slot.label + " · " + dayLabel(day), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
                QuickFields(name, { name = it }, kcal, { kcal = it }, protein, { protein = it }, values)
            }
        },
        confirmButton = {
            Button(enabled = values.nutrients != null, onClick = {
                values.nutrients?.let { onConfirm(name.trim().ifEmpty { tr("Schnelleintrag", "Quick entry") }, it) }
            }) {
                Text(tr("Hinzufügen", "Add"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

// ---------- Vorlage bearbeiten ----------

/** Zutaten als flache Liste speichern (übersteht Drehen und das Beenden der App, z. B. während der Kamera-Scanner offen ist) */
// als Text „id:gramm;…“ (eine leere Liste würde sonst beim Wiederherstellen verworfen → wieder der alte Stand)
private val MealItemsSaver = androidx.compose.runtime.saveable.Saver<List<MealItem>, String>(
    save = { list -> "v1;" + list.joinToString(";") { "${it.food}:${it.grams}" } },
    restore = { s ->
        s.removePrefix("v1;").split(';').filter { it.isNotEmpty() }.mapNotNull { p ->
            val (id, g) = p.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
            MealItem(id.toLongOrNull() ?: return@mapNotNull null, g.toDoubleOrNull() ?: return@mapNotNull null)
        }
    }
)

/** Vorlage anlegen/bearbeiten (mealId 0 = neu, dann mit Mahlzeit `defaultSlot`). „Zutat hinzufügen“ öffnet eine eigene Seite. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealEditorScreen(store: GymStore, mealId: Long, defaultSlot: MealSlot?, onBack: () -> Unit, draft: MealDraft? = null) {
    val original = store.meal(mealId)
    // Entwurf aus dem Tagebuch („Als Vorlage speichern“, Roadmap 27) – nur für neue Vorlagen
    val start = draft?.takeIf { original == null }
    val startSlot = (if (original != null) original.slot else start?.slot ?: defaultSlot)?.name
    val startName = original?.name ?: start?.name ?: ""
    val startItems = original?.items ?: start?.items ?: emptyList()
    var name by rememberSaveable { mutableStateOf(startName) }
    var slotName by rememberSaveable { mutableStateOf(startSlot) }
    // Kategorie (wie bei Lebensmitteln); null = automatisch nach den Hauptzutaten
    val startCategory = original?.category?.name
    var categoryName by rememberSaveable { mutableStateOf(startCategory) }
    var items by rememberSaveable(stateSaver = MealItemsSaver) { mutableStateOf(startItems) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // Mengen-Dialog: Lebensmittel-ID + Index (-1 = neue Zutat)
    var amountFood by rememberSaveable { mutableStateOf<Long?>(null) }
    var amountIndex by rememberSaveable { mutableIntStateOf(-1) }
    var confirmLeave by remember { mutableStateOf(false) }
    val total = mealTotals(store, items)
    // gelöschte Lebensmittel werden beim Speichern entfernt
    val validItems = items.filter { store.food(it.food) != null }
    val canSave = name.isNotBlank() && validItems.isNotEmpty()
    // Entwurf = noch nicht gespeichert → beim Verlassen immer nachfragen
    val dirty = start != null || name.trim() != startName || slotName != startSlot || categoryName != startCategory || items != startItems
    val leave = { if (dirty) confirmLeave = true else onBack() }

    // Zurück: erst die Seite „Zutat wählen“ schließen, sonst bei Änderungen nachfragen (Vorrang vor dem BackHandler in GymApp)
    BackHandler { if (picking) picking = false else leave() }
    if (picking) {
        IngredientPage(store, onPick = { picking = false; amountFood = it.id; amountIndex = -1 }, onBack = { picking = false })
    } else Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (original == null) tr("Neue Vorlage", "New template") else tr("Vorlage bearbeiten", "Edit template")) },
                navigationIcon = { IconAction(Ico.BACK, onClick = leave) },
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
                    OutlinedButton(onClick = leave, modifier = Modifier.weight(1f)) { Text(tr("Abbrechen", "Cancel")) }
                    Button(enabled = canSave, onClick = {
                        store.saveMeal(Meal(original?.id ?: 0L, name.trim(), validItems, MealSlot.parse(slotName), FoodCategory.parse(categoryName)))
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
                OutlinedTextField(name, { name = it }, singleLine = true, shape = RoundedCornerShape(16.dp), label = { Text(tr("Name der Mahlzeit", "Meal name")) },
                    placeholder = { Text(tr("z. B. Haferflocken mit Quark", "e.g. Oats with quark")) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
            }
            item {
                MealSlots(slotName) { slotName = it.name }
            }
            item {
                var expanded by rememberSaveable { mutableStateOf(false) }
                val category = FoodCategory.parse(categoryName)
                val effective = category ?: autoMealCategory(store, validItems)
                val label = effective.emoji + " " + effective.label
                Box {
                    Surface(onClick = { expanded = true }, shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (category == null) tr("Kategorie automatisch nach den Zutaten: $label", "Category from the ingredients: $label")
                                else tr("Kategorie", "Category") + " · " + label,
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            AppIcon(Ico.CHEVRON, Modifier.size(18.dp).rotate(90f))
                        }
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(text = { Text(tr("Automatisch", "Automatic")) },
                            onClick = { categoryName = null; expanded = false })
                        FoodCategory.entries.forEach { c ->
                            DropdownMenuItem(text = { Text(c.emoji + " " + c.label) },
                                onClick = { categoryName = c.name; expanded = false })
                        }
                    }
                }
            }
            item {
                val colors = MaterialTheme.colorScheme
                Column(Modifier.fillMaxWidth().padding(top = 8.dp).background(Brush.linearGradient(listOf(
                    colors.primaryContainer, colors.surfaceContainerHigh)), RoundedCornerShape(18.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(plural(validItems.size, tr("Zutat", "ingredient"), tr("Zutaten", "ingredients")) +
                        " · " + fmtW(validItems.sumOf { it.grams }) + " g", style = MaterialTheme.typography.labelLarge)
                    Text(fmtNutrients(total.kcal, total.protein), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold)
                }
            }
            if (start != null && start.skipped > 0) item {
                val count = plural(start.skipped, tr("Eintrag", "entry"), tr("Einträge", "entries"))
                val kcal = fmtKcal(start.skippedKcal)
                Text(
                    tr("⚠ Nicht übernommen: $count ohne Lebensmittel ($kcal kcal, z. B. „Nur kcal“)", "⚠ Not included: $count without a food ($kcal kcal, e.g. \"Calories only\")"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(items.size) { i ->
                val it = items[i]
                val f = store.food(it.food)
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(enabled = f != null) { amountFood = it.food; amountIndex = i }
                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FoodBadge(f?.cat?.emoji ?: "–")
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f?.name ?: tr("(gelöscht)", "(deleted)"), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${fmtW(it.grams)} g" + (f?.let { food -> " · " + fmtNutrients(food.kcalFor(it.grams), food.proteinFor(it.grams)) } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconAction(Ico.CLOSE, onClick = { items = items.filterIndexed { j, _ -> j != i } }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
                    AppIcon(Ico.ADD, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Zutat hinzufügen", "Add ingredient"))
                }
            }
        }
    }

    amountFood?.let { store.food(it) }?.let { f ->
        val i = amountIndex
        FoodAmountDialog(
            f, if (i >= 0) items.getOrNull(i)?.grams else (f.portion ?: 100.0),
            if (i >= 0) tr("Übernehmen", "Apply") else tr("Hinzufügen", "Add"),
            onConfirm = { g ->
                items = if (i in items.indices) items.mapIndexed { j, it -> if (j == i) it.copy(grams = g) else it } else items + MealItem(f.id, g)
            },
            onDismiss = { amountFood = null }
        )
    }
    if (confirmLeave) AppDialog(
        symbol = Ico.DELETE, destructive = true, scrollMessage = true,
        onDismissRequest = { confirmLeave = false },
        title = { Text(tr("Änderungen verwerfen?", "Discard changes?")) },
        text = { Text(tr("Die Vorlage wurde noch nicht gespeichert.", "The template hasn’t been saved yet.")) },
        confirmButton = { DangerButton(onClick = { confirmLeave = false; onBack() }) { Text(tr("Verwerfen", "Discard")) } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(tr("Weiter bearbeiten", "Keep editing")) } }
    )
}

/**
 * Seite „Zutat wählen“: alle bisher angelegten Lebensmittel (Suche, ✎ = Nährwerte ändern), runder ＋ = neues Lebensmittel.
 * Ohne Suche: „Zuletzt verwendet“ + eine Karte je Kategorie (antippen = Liste mit Kategorie-Chip, Zurück = Übersicht).
 * Mit Suchbegriff zusätzlich „In Open Food Facts suchen“ (erst auf Knopfdruck); Barcode-Suche per Scan (BarcodeScan.kt) oder Eingabe.
 * Treffer → FoodDialog vorausgefüllt → speichern → onPick (im Editor folgt die Menge).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IngredientPage(store: GymStore, title: String = tr("Zutat wählen", "Choose ingredient"), onPick: (Food) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var newFood by remember { mutableStateOf(false) }
    var foodEdit by remember { mutableStateOf<Food?>(null) }
    var prefill by remember { mutableStateOf<OffProduct?>(null) }
    // Barcode nicht in Open Food Facts (Wert = EAN) bzw. Fehlermeldung (keine Verbindung, Scanner fehlt)
    var notFound by remember { mutableStateOf<String?>(null) }
    var barcodeError by remember { mutableStateOf<String?>(null) }
    var enteringCode by rememberSaveable { mutableStateOf(false) }
    var manualCode by rememberSaveable { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Online-Suche: Ergebnis gehört zu offQuery; ändert sich der Suchbegriff, wird es ausgeblendet
    var offQuery by remember { mutableStateOf<String?>(null) }
    var offResults by remember { mutableStateOf<List<OffProduct>>(emptyList()) }
    var offLoading by remember { mutableStateOf(false) }
    var offError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    // Kategorie-Filter (null = alle); Chips nur für Kategorien, in denen es Lebensmittel gibt
    var catName by rememberSaveable { mutableStateOf<String?>(null) }
    // per Kategorie-Karte geöffnet → Zurück führt zur Übersicht und leert Filter + Suche (wie beim Hinzufügen von Übungen)
    var fromCategory by rememberSaveable { mutableStateOf(false) }
    val cat = FoodCategory.parse(catName)
    val foods = store.foods.filter { matchesQuery(it.name, query) && (cat == null || it.cat == cat) }.sortedBy { it.name.lowercase(appLocale()) }
    val counts = store.foods.groupingBy { it.cat }.eachCount()
    // ohne Suche/Filter: zuletzt benutzte Lebensmittel (Tagebuch + Vorlagen) oben, darunter eine Karte je Kategorie
    val overview = query.isBlank() && cat == null && counts.size > 1
    val recent = if (query.isBlank() && cat == null && store.foods.size > 6) recentFoods(store, 5) else emptyList()
    val showOff = offQuery != null && offQuery == query.trim()
    BackHandler(enabled = fromCategory) {
        fromCategory = false
        if (cat != null) { catName = null; query = "" } else onBack() // Chip schon abgewählt → Seite schließen
    }

    var detailLoading by remember { mutableStateOf(false) }
    // laufende Abfrage für einen Treffer/Barcode – „Abbrechen“ im Lade-Dialog beendet sie, danach öffnet sich nichts mehr
    var detailJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    /** Gibt es die EAN schon als Lebensmittel, direkt dieses nehmen – sonst Dialog vorausgefüllt */
    fun useProduct(p: OffProduct) {
        val existing = store.foods.firstOrNull { p.code.isNotEmpty() && it.barcode == p.code }
        if (existing != null) onPick(existing) else prefill = p
    }

    /** Suchtreffer antippen: genaue Werte (inkl. Portion, Marke) über die EAN nachladen; klappt das nicht, Werte aus der Liste */
    fun takeProduct(p: OffProduct) {
        if (store.foods.any { p.code.isNotEmpty() && it.barcode == p.code }) { useProduct(p); return }
        detailLoading = true
        detailJob = scope.launch {
            val full = try {
                runInterruptible(Dispatchers.IO) { OpenFoodFacts.byBarcode(p.code) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e // abgebrochen → nichts öffnen
            } catch (e: Exception) {
                android.util.Log.w("OpenFoodFacts", "Produkt laden fehlgeschlagen", e); null
            } finally {
                detailLoading = false
            }
            useProduct(full ?: p)
        }
    }

    /**
     * Barcode (gescannt) nachschlagen: erst eigene Lebensmittel (geht offline), dann Open Food Facts;
     * unbekannt → anbieten, es mit diesem Barcode selbst anzulegen (dann findet der nächste Scan es sofort).
     */
    fun lookupCode(code: String) {
        store.foods.firstOrNull { it.barcode == code || it.barcode == "0$code" }?.let { onPick(it); return }
        detailLoading = true
        detailJob = scope.launch {
            try {
                val p = runInterruptible(Dispatchers.IO) { OpenFoodFacts.byBarcode(code) }
                if (p != null) useProduct(p) else notFound = code
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("OpenFoodFacts", "Barcode-Abfrage fehlgeschlagen", e)
                barcodeError = offErrorText(e)
            } finally {
                detailLoading = false
            }
        }
    }

    fun searchOnline() {
        val q = query.trim()
        if (q.isEmpty() || offLoading) return
        focus.clearFocus() // Tastatur zu, damit die Treffer sichtbar sind
        offQuery = q; offLoading = true; offError = null; offResults = emptyList()
        scope.launch {
            try {
                offResults = runInterruptible(Dispatchers.IO) { OpenFoodFacts.search(q) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("OpenFoodFacts", "Abfrage fehlgeschlagen", e)
                offError = offErrorText(e)
            } finally {
                offLoading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconAction(Ico.BACK, onClick = onBack) }
            )
        },
        floatingActionButton = { RoundAddButton { newFood = true } }
    ) { padding ->
        val row: @Composable (Food) -> Unit = { f ->
            PickRow(f.name, tr("pro 100 g: ", "per 100 g: ") + fmtNutrients(f.kcal, f.protein), onClick = { onPick(f) }, onEdit = { foodEdit = f }, rating = f.rating(), emoji = f.cat.emoji)
        }
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp, bottom = 96.dp)
        ) {
            item { SearchField(query, { query = it }, Modifier.padding(end = 8.dp, bottom = 4.dp)) }
            item {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = {
                        focus.clearFocus()
                        BarcodeScan.start(context, onResult = { lookupCode(it) }, onError = { barcodeError = it })
                    }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
                        AppIcon(Ico.BARCODE, Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Scannen", "Scan"))
                    }
                    OutlinedButton(onClick = { focus.clearFocus(); enteringCode = true }, modifier = Modifier.weight(1.25f),
                        contentPadding = PaddingValues(8.dp)) { Text(tr("Barcode eingeben", "Enter barcode")) }
                }
            }
            // Kategorie-Chips nur in der Liste (in der Übersicht stehen dafür die Karten); abwählen = zurück zur Übersicht
            if (!overview && counts.size > 1) item {
                val used = FoodCategory.entries.filter { counts.containsKey(it) }
                ChipRow(listOf(tr("Alle", "All") + " ${store.foods.size}" to { catName = null }) +
                    used.map { c -> "${c.emoji} ${c.label} ${counts[c]}" to { catName = if (cat == c) null else c.name } },
                    if (cat == null) 0 else 1 + used.indexOf(cat))
            }
            if (recent.isNotEmpty()) {
                item { SectionTitle(tr("🕘 Zuletzt verwendet", "🕘 Recently used")) }
                items(recent, key = { "r" + it.id }) { f -> row(f) }
            }
            if (overview) {
                if (recent.isNotEmpty()) item { SectionTitle(tr("Kategorien", "Categories")) }
                item {
                    FoodCategories(FoodCategory.entries.filter { counts.containsKey(it) }, { c ->
                        val n = counts.getValue(c)
                        if (n == 1) tr("1 Lebensmittel", "1 food") else tr("$n Lebensmittel", "$n foods")
                    }) { catName = it.name; fromCategory = true }
                }
            } else items(foods, key = { it.id }) { f -> row(f) }
            if (foods.isEmpty() && query.isBlank()) item {
                StatusNotice(tr("Noch keine Zutaten. Tippe unten rechts auf ＋ und leg ein Lebensmittel mit den Nährwerten pro 100 g von der Packung an.",
                        "No ingredients yet. Tap ＋ at the bottom right and create a food with the nutrition per 100 g from the package."), Ico.LIST)
            }
            // Online in Open Food Facts suchen (nur mit Suchbegriff, nur auf Knopfdruck)
            if (query.isNotBlank()) {
                item { SectionTitle("🌍 Open Food Facts") }
                if (!showOff) item {
                    OutlinedButton(onClick = { searchOnline() }, modifier = Modifier.padding(vertical = 4.dp)) {
                        Text(tr("„${query.trim()}“ online suchen", "Search “${query.trim()}” online"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                when {
                    !showOff -> {}
                    offLoading -> item {
                        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(tr("Suche läuft …", "Searching …"), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    offError != null -> item {
                        Column {
                            StatusNotice(offError ?: "", Ico.INFO, error = true)
                            TextButton(onClick = { offQuery = null; searchOnline() }) { Text(tr("Nochmal versuchen", "Try again")) }
                        }
                    }
                    offResults.isEmpty() -> item {
                        StatusNotice(tr("Nichts gefunden – leg es mit ＋ selbst an.", "Nothing found – create it yourself with ＋."), Ico.SEARCH)
                    }
                    else -> items(offResults, key = { "off" + it.code }) { p ->
                        PickRow(
                            p.displayName,
                            if (p.kcal == null) tr("Nährwerte beim Antippen", "Nutrition on tap")
                            else tr("pro 100 g: ", "per 100 g: ") + "${fmtKcal(p.kcal)} kcal · " +
                                (p.protein?.let { fmtProtein(it) + tr(" g Eiweiß", " g protein") } ?: tr("Eiweiß ?", "protein ?")),
                            onClick = { takeProduct(p) }
                        )
                    }
                }
                if (showOff && !offLoading && offError == null) item {
                    Text(tr("Daten: Open Food Facts (ODbL). Gesendet wird nur der Suchbegriff.", "Data: Open Food Facts (ODbL). Only the search term is sent."),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, end = 8.dp))
                }
            }
        }
    }
    // Neues Lebensmittel: Name aus der Suche vorbelegen, danach direkt als Zutat übernehmen
    if (newFood) FoodDialog(store, null, initialName = query.trim(), initialCategory = cat, onSaved = { onPick(it) }, onDismiss = { newFood = false })
    prefill?.let { p -> FoodDialog(store, null, prefill = p, onSaved = { onPick(it) }, onDismiss = { prefill = null }) }
    foodEdit?.let { f -> FoodDialog(store, f, onSaved = {}, onDismiss = { foodEdit = null }) }
    if (enteringCode) AppDialog(
        onDismissRequest = { enteringCode = false },
        icon = { AppIcon(Ico.BARCODE, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary) },
        title = { Text(tr("Barcode eingeben", "Enter barcode")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("EAN (Zahl unter dem Strichcode)", "EAN (number below the barcode)"),
                    style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(manualCode, { manualCode = it.filter { c -> c in '0'..'9' }.take(14) },
                    singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.titleLarge, placeholder = { Text("EAN") })
                Text(tr("Zuerst in deinen Lebensmitteln, dann bei Open Food Facts.", "Searches your foods first, then Open Food Facts."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(enabled = manualCode.length >= 8, onClick = {
            enteringCode = false
            lookupCode(manualCode)
        }) { Text(tr("Suchen", "Search")) } },
        dismissButton = { TextButton(onClick = { enteringCode = false }) { Text(tr("Abbrechen", "Cancel")) } }
    )
    notFound?.let { code ->
        AppDialog(
            onDismissRequest = { notFound = null },
            title = { Text(tr("Barcode unbekannt", "Unknown barcode")) },
            text = {
                Text(tr("$code ist nicht in Open Food Facts (oder ohne Nährwerte). Leg das Lebensmittel selbst an – mit diesem Barcode findet der nächste Scan es sofort.",
                    "$code is not in Open Food Facts (or has no nutrition data). Create the food yourself – with this barcode the next scan finds it right away."))
            },
            confirmButton = {
                Button(onClick = { notFound = null; prefill = OffProduct(code, "", null, null, null, null) }) { Text(tr("Selbst anlegen", "Create it")) }
            },
            dismissButton = { TextButton(onClick = { notFound = null }) { Text(tr("Abbrechen", "Cancel")) } }
        )
    }
    barcodeError?.let { msg ->
        AppDialog(
            onDismissRequest = { barcodeError = null },
            text = { StatusNotice(msg, Ico.BARCODE, error = true) }, scrollMessage = true,
            confirmButton = { Button(onClick = { barcodeError = null; enteringCode = true }) { Text(tr("Barcode eingeben", "Enter barcode")) } },
            dismissButton = { TextButton(onClick = { barcodeError = null }) { Text("OK") } }
        )
    }
    // Nährwerte eines Treffers werden geladen
    if (detailLoading) AppDialog(
        onDismissRequest = {}, confirmButton = {},
        dismissButton = { TextButton(onClick = { detailJob?.cancel(); detailLoading = false }) { Text(tr("Abbrechen", "Cancel")) } },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(tr("Lade Nährwerte …", "Loading nutrition …"))
            }
        }
    )
}

