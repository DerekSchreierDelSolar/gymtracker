package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// ---------- Körpermaße + Körperfett (Roadmap Schritt 15) ----------
// Karte im Tab „Körper“ unter dem Gewicht. JSON "measures" = [{ time, type, value }] (nur wenn vorhanden).
// Körperfett kommt zusätzlich aus Health Connect (HealthConnect.kt, readBodyFat). Web: measures.js (gleich).

/**
 * Maße (Roadmap 15 + 42). `group` = Rumpf/Arme/Beine für die Auswahl „＋ Weitere“, `standard` = immer als Chip sichtbar
 * (die übrigen erst, sobald sie einmal gemessen wurden). Links/rechts sind eigene Typen; ARM/THIGH/FOREARM/CALF = „eine Seite“.
 * Reihenfolge = Reihenfolge der Chips; gespeichert wird der Name, die Reihenfolge darf sich also ändern.
 */
enum class MeasureType(val unit: String, val min: Double, val max: Double, private val de: String, private val en: String,
                       val group: MeasureGroup, val standard: Boolean = false) {
    WAIST("cm", 40.0, 250.0, "Taille", "Waist", MeasureGroup.TORSO, true),
    CHEST("cm", 40.0, 250.0, "Brust", "Chest", MeasureGroup.TORSO, true),
    ARM("cm", 10.0, 80.0, "Arm", "Arm", MeasureGroup.ARMS, true),
    HIP("cm", 40.0, 250.0, "Hüfte", "Hips", MeasureGroup.TORSO, true),
    THIGH("cm", 20.0, 120.0, "Oberschenkel", "Thigh", MeasureGroup.LEGS, true),
    BODYFAT("%", 2.0, 70.0, "Körperfett", "Body fat", MeasureGroup.TORSO, true),
    NECK("cm", 20.0, 70.0, "Nacken", "Neck", MeasureGroup.TORSO),
    SHOULDERS("cm", 60.0, 200.0, "Schultern", "Shoulders", MeasureGroup.TORSO),
    ARM_L("cm", 10.0, 80.0, "Arm links", "Arm (left)", MeasureGroup.ARMS),
    ARM_R("cm", 10.0, 80.0, "Arm rechts", "Arm (right)", MeasureGroup.ARMS),
    FOREARM("cm", 10.0, 60.0, "Unterarm", "Forearm", MeasureGroup.ARMS),
    FOREARM_L("cm", 10.0, 60.0, "Unterarm links", "Forearm (left)", MeasureGroup.ARMS),
    FOREARM_R("cm", 10.0, 60.0, "Unterarm rechts", "Forearm (right)", MeasureGroup.ARMS),
    WRIST("cm", 10.0, 30.0, "Handgelenk", "Wrist", MeasureGroup.ARMS),
    THIGH_L("cm", 20.0, 120.0, "Oberschenkel links", "Thigh (left)", MeasureGroup.LEGS),
    THIGH_R("cm", 20.0, 120.0, "Oberschenkel rechts", "Thigh (right)", MeasureGroup.LEGS),
    CALF("cm", 15.0, 80.0, "Wade", "Calf", MeasureGroup.LEGS),
    CALF_L("cm", 15.0, 80.0, "Wade links", "Calf (left)", MeasureGroup.LEGS),
    CALF_R("cm", 15.0, 80.0, "Wade rechts", "Calf (right)", MeasureGroup.LEGS);

    val label: String get() = tr(de, en)

    /** Mess-Anleitung, graue Zeile unter der Eingabe (Roadmap 92) */
    val hint: String get() = when (this) {
        WAIST -> tr("Auf Höhe des Bauchnabels, morgens nüchtern, entspannt ausgeatmet – Bauch nicht einziehen",
            "At navel height, in the morning before eating, relaxed after breathing out – don't pull your belly in")
        CHEST -> tr("Über die Brustwarzen, Arme hängen locker, entspannt ausgeatmet", "Across the nipples, arms hanging loosely, relaxed after breathing out")
        ARM -> tr("Dickste Stelle des Oberarms, angespannt (Arm gebeugt) – immer derselbe Arm", "Thickest part of the upper arm, flexed (arm bent) – always the same arm")
        ARM_L, ARM_R -> tr("Dickste Stelle des Oberarms, angespannt (Arm gebeugt)", "Thickest part of the upper arm, flexed (arm bent)")
        NECK -> tr("Knapp unter dem Kehlkopf, Kopf gerade, Schultern locker", "Just below the larynx, head straight, shoulders relaxed")
        SHOULDERS -> tr("Um die breiteste Stelle der Schultern, Arme hängen locker, entspannt ausgeatmet",
            "Around the widest part of the shoulders, arms hanging loosely, relaxed after breathing out")
        FOREARM -> tr("Dickste Stelle unterhalb des Ellbogens, Arm gestreckt, Hand locker – immer derselbe Arm",
            "Thickest part below the elbow, arm straight, hand relaxed – always the same arm")
        FOREARM_L, FOREARM_R -> tr("Dickste Stelle unterhalb des Ellbogens, Arm gestreckt, Hand locker", "Thickest part below the elbow, arm straight, hand relaxed")
        WRIST -> tr("Direkt oberhalb des Handgelenkknochens (zum Ellbogen hin)", "Just above the wrist bone (towards the elbow)")
        THIGH_L, THIGH_R -> tr("Dickste Stelle, im Stehen, Bein entspannt", "Thickest part, standing, leg relaxed")
        CALF -> tr("Dickste Stelle, im Stehen, Gewicht auf beiden Beinen – immer dasselbe Bein",
            "Thickest part, standing, weight on both legs – always the same leg")
        CALF_L, CALF_R -> tr("Dickste Stelle, im Stehen, Gewicht auf beiden Beinen", "Thickest part, standing, weight on both legs")
        HIP -> tr("Breiteste Stelle des Gesäßes, Füße zusammen", "Widest part of the buttocks, feet together")
        THIGH -> tr("Dickste Stelle, im Stehen, Bein entspannt – immer dasselbe Bein", "Thickest part, standing, leg relaxed – always the same leg")
        BODYFAT -> tr("Immer gleiche Methode (Waage, Zange) und Tageszeit – Waagen schwanken mit dem Wasserhaushalt",
            "Always the same method (scale, calipers) and time of day – scales vary with your hydration")
    } + if (unit == "cm") tr(". Maßband waagerecht, anliegend, nicht einschnüren.", ". Tape level and snug, not tight.") else "."

    companion object {
        fun parse(s: String?): MeasureType? = entries.firstOrNull { it.name == s }
    }
}

enum class MeasureGroup(private val de: String, private val en: String) {
    TORSO("Rumpf", "Torso"), ARMS("Arme", "Arms"), LEGS("Beine", "Legs");
    val label: String get() = tr(de, en)
}

data class Measure(val time: Long, val type: MeasureType, val value: Double)

/** Sichtbare Chips: Standard-Maße + alle schon gemessenen + das gewählte (Roadmap 42) */
fun visibleMeasureTypes(store: GymStore, selected: MeasureType): List<MeasureType> {
    val used = store.measures.map { it.type }.toSet()
    return MeasureType.entries.filter { it.standard || it in used || it == selected }
}

/** Karte „Körpermaße“: Maß wählen, Wert eintragen (heute), Verlauf als Kurve (Punkt antippen = ändern/löschen). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeasuresCard(store: GymStore) {
    val focus = LocalFocusManager.current
    var typeName by rememberSaveable { mutableStateOf(MeasureType.WAIST.name) }
    val type = MeasureType.valueOf(typeName)
    var input by remember(type) { mutableStateOf("") }
    var edit by remember { mutableStateOf<Measure?>(null) }
    var more by remember { mutableStateOf(false) }
    val visible = visibleMeasureTypes(store, type)
    val list = store.measures.filter { it.type == type }
    val last = list.lastOrNull()
    val latest = store.measures.associateBy { it.type }
    val value = input.replace(',', '.').toDoubleOrNull()?.takeIf { it in type.min..type.max }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("📏 Körpermaße", "📏 Body measurements"), style = MaterialTheme.typography.titleMedium)
            // umbrechend statt scrollend, damit „＋ Weitere“ sichtbar bleibt
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                visible.forEach { t ->
                    FilterChip(selected = t == type, onClick = { typeName = t.name }, shape = RoundedCornerShape(16.dp),
                        label = { Text(t.label + (latest[t]?.let { " · " + fmtW(it.value) + " " + t.unit } ?: "")) })
                }
                if (visible.size < MeasureType.entries.size) AssistChip(onClick = { more = true }, label = { Text(tr("＋ Weitere", "＋ More")) })
            }
            if (last != null) {
                val first = list.first()
                val colors = MaterialTheme.colorScheme
                Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(colors.primaryContainer, colors.surfaceContainer)),
                    RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(type.label + " · " + fmtDate(last.time), style = MaterialTheme.typography.labelLarge)
                    Text(fmtW(last.value) + " " + type.unit, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    if (list.size >= 2) Text(
                        fmtDelta(last.value - first.value) { fmtW(it) + " " + type.unit } + " " + tr("seit ", "since ") + fmtDate(first.time),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    previousDeltaText(list.map { it.time to it.value }) { fmtW(it) + " " + type.unit }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it }, singleLine = true,
                    label = { Text("${type.label} (${type.unit})") },
                    placeholder = { last?.let { Text(fmtW(it.value)) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(enabled = value != null, modifier = Modifier.heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp), onClick = {
                    value?.let { store.addMeasure(type, it) }
                    input = ""
                    focus.clearFocus()
                }) { Text(tr("Eintragen", "Log")) }
            }
            Text("📐 " + type.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (list.isEmpty()) {
                Text(
                    if (type == MeasureType.BODYFAT) tr("Noch kein Wert. Mit Health Connect kommt das Körperfett auch automatisch von deiner Waage.",
                        "No value yet. With Health Connect body fat also comes in automatically from your scale.")
                    else tr("Noch kein Wert.", "No value yet."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val shown = list.takeLast(30)
                LineChart(shown.map { it.value }, type.unit, onTapPoint = { edit = shown[it] })
                Row(Modifier.fillMaxWidth()) {
                    Text(fmtShortDate(shown.first().time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    if (shown.size > 1) Text(fmtShortDate(shown.last().time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    edit?.let { m -> MeasureEditDialog(store, m) { edit = null } }
    if (more) MoreMeasuresDialog(MeasureType.entries - visible.toSet(), onPick = { typeName = it.name; more = false }) { more = false }
}

/** „＋ Weitere“: übrige Maße nach Rumpf/Arme/Beine; das gewählte erscheint danach als Chip */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoreMeasuresDialog(types: List<MeasureType>, onPick: (MeasureType) -> Unit, onDismiss: () -> Unit) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Weitere Maße", "More measurements")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MeasureGroup.entries.forEach { g ->
                    val inGroup = types.filter { it.group == g }
                    if (inGroup.isNotEmpty()) {
                        Text(g.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            inGroup.forEach { t -> AssistChip(onClick = { onPick(t) }, label = { Text(t.label) }) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

@Composable
private fun MeasureEditDialog(store: GymStore, m: Measure, onDismiss: () -> Unit) {
    var text by remember(m) { mutableStateOf(fmtW(m.value)) }
    var time by remember(m) { mutableLongStateOf(m.time) }
    var pickDay by remember { mutableStateOf(false) }
    val v = text.replace(',', '.').toDoubleOrNull()?.takeIf { it in m.type.min..m.type.max }
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("${m.type.label} bearbeiten", "Edit ${m.type.label}")) },
        text = {
            Column {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true, isError = v == null,
                    label = { Text("${m.type.label} (${m.type.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = { pickDay = true }) {
                    AppIcon(Ico.CALENDAR, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(fmtDate(time))
                }
            }
        },
        confirmButton = {
            Button(enabled = v != null, onClick = { v?.let { store.updateMeasure(m, it, time) }; onDismiss() }) { Text(tr("Speichern", "Save")) }
        },
        dismissButton = {
            TextButton(onClick = {
                store.deleteMeasure(m)
                Undo.show(tr("Eintrag gelöscht", "Entry deleted")) { store.restoreMeasure(m) }
                onDismiss()
            }) { Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error) }
        }
    )
    if (pickDay) DayPickerDialog(time, onPicked = { time = it }, onDismiss = { pickDay = false })
}
