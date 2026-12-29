package com.example.gymtracker

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

// ---------- Muskel-Wiki: Anatomie + medizinische Infos je Muskel ----------
//
// Inhalte in app/src/main/assets/muscles.json, Schlüssel = Muskel-ID aus MUSCLES (BodyMap.kt).
// Die Web-Version liest dieselbe Datei (gen-data.mjs → wiki-data.js, MUSCLE_INFO). Format pro Eintrag:
//   "chest": { "latin": "M. pectoralis major", "parts": [de, en], "origin": [de, en], "insertion": [de, en],
//              "nerve": [de, en], "everyday": [de, en], "function"/"problems"/"stretch"/"facts": [[de, en], …] }

data class MuscleInfo(
    val latin: String,
    val parts: WikiText,
    val origin: WikiText,
    val insertion: WikiText,
    val nerve: WikiText,
    val everyday: WikiText?,
    val function: List<WikiText>,
    val problems: List<WikiText>,
    val stretch: List<WikiText>,
    val facts: List<WikiText>
)

object MuscleWiki {
    /** Muskel-ID → Eintrag (Reihenfolge wie in der Datei). */
    var entries: Map<String, MuscleInfo> = emptyMap()
        private set

    fun load(context: Context) {
        if (entries.isNotEmpty()) return
        val json = JSONObject(context.assets.open("muscles.json").bufferedReader().use { it.readText() })
        fun pair(a: JSONArray) = WikiText(a.getString(0), a.getString(1))
        fun pairs(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { pair(a.getJSONArray(it)) }
        entries = json.keys().asSequence().filter { it in MUSCLES }.associateWith { id ->
            val o = json.getJSONObject(id)
            MuscleInfo(
                latin = o.getString("latin"),
                parts = pair(o.getJSONArray("parts")),
                origin = pair(o.getJSONArray("origin")),
                insertion = pair(o.getJSONArray("insertion")),
                nerve = pair(o.getJSONArray("nerve")),
                everyday = o.optJSONArray("everyday")?.let(::pair),
                function = pairs(o.optJSONArray("function")),
                problems = pairs(o.optJSONArray("problems")),
                stretch = pairs(o.optJSONArray("stretch")),
                facts = pairs(o.optJSONArray("facts"))
            )
        }
    }
}

/** Grundübungen (ohne Cardio), bei denen der Muskel Hauptarbeit leistet – alphabetisch. */
fun mainExercisesFor(muscle: String): List<String> =
    Wiki.entries.keys
        .filter { b -> CATALOG.any { it.base == b && !it.group.isCardio && !it.group.isStretch } }
        .filter { b -> musclesOf(b)?.levels()?.any { (k, v) -> muscleOfRegion(k) == muscle && v >= 0.8f } == true }
        .sortedByName { baseName(it) }

/** Muskel-Blatt (von unten), z. B. aus dem Wiki oder durch Antippen der Figur. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MuscleSheet(id: String, onDismiss: () -> Unit) {
    if (id !in MuscleWiki.entries) return
    var exercise by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) { MuscleContent(id, onExercise = { exercise = it }) }
    }
    exercise?.let { WikiSheet(it, onDismiss = { exercise = null }) }
}

@Composable
fun ColumnScope.MuscleContent(id: String, onExercise: (String) -> Unit) {
    val m = MuscleWiki.entries[id] ?: return
    WikiPanel {
        Text(muscleLabel(id), style = MaterialTheme.typography.titleLarge)
        Text(m.latin, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        BodyFigure({ key -> if (muscleOfRegion(key) == id) PRIMARY_COLOR else null },
            Modifier.padding(vertical = 8.dp).align(Alignment.CenterHorizontally))
        Text(m.parts.text, style = MaterialTheme.typography.bodyMedium)
    }

    WikiHeading(tr("Anatomie", "Anatomy"))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MuscleFact(tr("Ursprung", "Origin"), m.origin.text)
            MuscleFact(tr("Ansatz", "Insertion"), m.insertion.text)
            MuscleFact(tr("Nerv", "Nerve"), m.nerve.text)
        }
    }

    if (m.function.isNotEmpty()) {
        WikiHeading(tr("Funktion", "Function"))
        m.function.forEach { WikiLine("•", it.text) }
    }
    m.everyday?.let {
        WikiHeading(tr("Im Alltag", "In everyday life"))
        Text(it.text, style = MaterialTheme.typography.bodyMedium)
    }
    if (m.problems.isNotEmpty()) {
        WikiHeading(tr("Häufige Beschwerden & Verletzungen", "Common problems & injuries"))
        m.problems.forEach { WikiLine("⚠", it.text, MaterialTheme.colorScheme.error) }
    }
    if (m.stretch.isNotEmpty()) {
        WikiHeading(tr("Dehnen", "Stretching"))
        m.stretch.forEach { WikiLine("↔", it.text) }
    }
    if (m.facts.isNotEmpty()) {
        WikiHeading(tr("Wissenswertes", "Good to know"))
        m.facts.forEach { WikiLine("💡", it.text) }
    }
    val exercises = mainExercisesFor(id)
    if (exercises.isNotEmpty()) {
        WikiHeading(tr("Übungen (Hauptarbeit)", "Exercises (main work)"))
        exercises.forEach { base ->
            val first = wikiVariants.getValue(base).first()
            WikiRow(baseName(base), null, { onExercise(base) }, leading = {
                ExerciseIcon(first.name, first.group, Modifier.size(52.dp))
            })
        }
    }
    Text(
        tr(
            "Allgemeine Informationen, keine Diagnose und kein Ersatz für ärztlichen Rat. Bei starken oder anhaltenden Schmerzen, Taubheit oder Lähmungen ärztlich abklären.",
            "General information, not a diagnosis or a substitute for medical advice. See a doctor for severe or persistent pain, numbness or weakness."
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp)
    )
}

/** „Ursprung: …“ – Titel fett über dem Text */
@Composable
private fun MuscleFact(label: String, text: String) {
    Column(Modifier.padding(bottom = 2.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Muskeln, die zur Suche passen (Name DE/EN, Lateinname, Teile). */
fun muscleSearch(query: String): List<String> {
    val q = query.trim()
    return MuscleWiki.entries.filter { (id, m) ->
        q.isEmpty() || listOf(MUSCLES.getValue(id).de, MUSCLES.getValue(id).en, MUSCLES.getValue(id).text, m.latin, m.parts.de, m.parts.en, m.parts.text).any { it.contains(q, true) }
    }.keys.toList().sortedByName { muscleLabel(it) }
}

/** Reiter „Muskeln“ im Wiki: antippbare Figur (ohne Suche) + Liste. */
fun LazyListScope.muscleWikiItems(query: String, onOpen: (String) -> Unit) {
    val list = muscleSearch(query)
    if (query.isBlank()) item(key = "figure") {
        WikiPanel {
            BodyFigure({ null }, modifier = Modifier.align(Alignment.CenterHorizontally), widthFraction = 0.84f, onTapMuscle = { if (it in MuscleWiki.entries) onOpen(it) })
            Text(
                tr("Muskel antippen oder aus der Liste wählen", "Tap a muscle or pick one from the list"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)
            )
        }
    }
    if (list.isEmpty()) item {
        StatusNotice(tr("Kein Muskel gefunden.", "No muscle found."), Ico.SEARCH)
    }
    if (list.isNotEmpty()) item { WikiGroup(tr("Muskeln", "Muscles"), list.size) }
    items(list, key = { "m-$it" }) { id ->
        WikiRow(muscleLabel(id), MuscleWiki.entries.getValue(id).latin, { onOpen(id) })
    }
}
