package com.example.gymtracker

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/**
 * Studio-Geräte von Herstellern (Technogym, Hammer Strength …) → Katalog-Übungen, aus assets/machines.json.
 * Suche: „Technogym Low Row“ findet „Rudern sitzend (Maschine)“. „Mein Studio“ (unten): Marken wählen → Gerätename unter der
 * Übung + Filter. Gespeichert wird weiter die Katalog-Übung.
 * Web: machines.js.
 */
object Machines {
    class Machine(val brand: String, val label: String, val words: List<String>, val exercises: List<String>)

    private var list: List<Machine> = emptyList()

    /** Marken in der Reihenfolge der Datei */
    var brands: List<String> = emptyList()
        private set
    private var byExercise: Map<String, List<Machine>> = emptyMap()

    // machine-rules.json: Übungen an Geräten, die es überall gibt, und Ausführungen am selben Gerät („einbeinig“ → normale Beinpresse)
    private var general: Set<String> = emptySet()
    private var sameAs: Map<String, String> = emptyMap()

    // Ergebnis der letzten Suche – die Listen fragen für jede Übung einzeln
    private var lastKey: Pair<String, String>? = null
    private var lastHits: Map<String, List<String>> = emptyMap()

    fun load(context: Context) {
        if (list.isNotEmpty()) return
        val json = JSONObject(context.assets.open("machines.json").bufferedReader().use { it.readText() })
        list = json.keys().asSequence().flatMap { brand ->
            val o = json.getJSONObject(brand)
            o.keys().asSequence().map { name ->
                val a = o.getJSONArray(name)
                Machine(brand, "$brand $name", words("$brand $name"), List(a.length()) { a.getString(it) })
            }
        }.toList()
        brands = list.map { it.brand }.distinct()
        byExercise = list.flatMap { m -> m.exercises.map { it to m } }.groupBy({ it.first }, { it.second })
        val rules = JSONObject(context.assets.open("machine-rules.json").bufferedReader().use { it.readText() })
        general = rules.getJSONArray("general").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
        sameAs = rules.getJSONObject("sameAs").let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
    }

    /** Geräte der Marken [of], an denen die Übung geht (eigene zuerst, sonst die der normalen Ausführung). */
    fun machinesOf(name: String, of: List<String>): List<Machine> {
        val own = byExercise[name].orEmpty().filter { it.brand in of }
        return own.ifEmpty { sameAs[name]?.let { b -> byExercise[b].orEmpty().filter { it.brand in of } }.orEmpty() }
    }

    /** Maschinen-Übung ohne Gerät dieser Marken? Freihantel, Kabel, Körpergewicht, Multipresse und eigene Übungen gehen immer. */
    fun available(name: String, of: List<String>): Boolean =
        catalogOf(name)?.equipment != Equipment.MASCHINE || "(Multipresse" in name || name in general || machinesOf(name, of).isNotEmpty()

    /** „Technogym Selection 700 Low Row · Hammer Strength … +3“: je Marke das erste Gerät, höchstens 2 */
    fun studioHint(name: String, of: List<String>): String? {
        val m = machinesOf(name, of)
        if (m.isEmpty()) return null
        val shown = m.distinctBy { it.brand }.take(2)
        return shown.joinToString(" · ") { it.label } + if (m.size > shown.size) " +${m.size - shown.size}" else ""
    }

    /** „Iso-Lateral D.Y. Row“ → [iso, lateral, dy, row] */
    private fun words(s: String): List<String> =
        s.lowercase().replace(".", "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /** Wortanfang („techno“) oder ab 5 Buchstaben zusammengeschrieben („hammerstrength“, „legpress“) */
    private fun hit(token: String, words: List<String>): Boolean =
        words.any { it.startsWith(token) } || (token.length >= 5 && words.joinToString("").contains(token))

    /**
     * Übung → passende Geräte zum Suchtext. Leer, sobald der Katalog selbst Treffer hat: „hammer“ soll weiter nur
     * Hammer Curls zeigen, erst „hammer strength“ die Maschinen.
     */
    fun hits(query: String): Map<String, List<String>> {
        val q = query.trim()
        val key = q to appLanguage
        if (key == lastKey) return lastHits
        val tokens = words(q)
        val result = LinkedHashMap<String, MutableList<String>>()
        if (tokens.isNotEmpty() && CATALOG.none { nameMatches(it.name, q) }) for (m in list) {
            if (tokens.none { hit(it, m.words) }) continue
            for (ex in m.exercises) {
                // auch gemischt: „Technogym Beinpresse“
                val all = m.words + words(ex) + words(exName(ex))
                if (tokens.all { hit(it, m.words) || hit(it, all) }) result.getOrPut(ex) { ArrayList() } += m.label
            }
        }
        lastKey = key
        lastHits = result
        return result
    }

    /** „Technogym Artis Low Row · Technogym Pure Strength Row +2“; null, wenn nicht über ein Gerät gefunden */
    fun hint(name: String, query: String): String? {
        val m = hits(query)[name] ?: return null
        return m.take(2).joinToString(" · ") + if (m.size > 2) " +${m.size - 2}" else ""
    }
}

/** Kleine Zeile unter einer Übung: über welches Gerät sie gefunden wurde, sonst wie das Gerät in „Mein Studio“ heißt. */
@Composable
fun MachineHint(store: GymStore, name: String, query: String = "") {
    val hint = Machines.hint(name, query) ?: Machines.studioHint(name, store.knownStudioBrands) ?: return
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
}

// ---------- „Mein Studio“ (Roadmap 123, Stufe 2) ----------

/** Gewählte Marken, die diese App-Version kennt (unbekannte aus einer neueren Sicherung bleiben gespeichert, zählen aber nicht). */
val GymStore.knownStudioBrands: List<String> get() = Machines.brands.filter { it in studioBrands }

/** Ist der Filter „Mein Studio“ gerade an? */
val GymStore.studioFilterOn: Boolean get() = studioOnly && knownStudioBrands.isNotEmpty()

/** Übung im eigenen Studio machbar? Ohne eingeschalteten Filter immer true. */
fun GymStore.studioAllows(name: String): Boolean = !studioFilterOn || Machines.available(name, knownStudioBrands)

/** Chip „🏢 Mein Studio“ über den Übungslisten; erscheint erst, wenn in den Einstellungen eine Marke gewählt ist. */
@Composable
fun StudioChip(store: GymStore, modifier: Modifier = Modifier) {
    if (store.knownStudioBrands.isEmpty()) return
    FilterChip(
        selected = store.studioOnly,
        onClick = { store.changeStudioOnly(!store.studioOnly) },
        label = { Text("🏢 " + tr("Mein Studio", "My gym")) },
        modifier = modifier
    )
}

/** Einstellungen → Training → „Mein Studio“: Marken ankreuzen + Filter-Schalter. */
@Composable
fun StudioSettings(store: GymStore) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            tr("Welche Marken stehen in deinem Studio? Unter jeder Maschinen-Übung steht dann, wie das Gerät dort heißt.",
                "Which brands does your gym have? Each machine exercise then shows what the machine is called there."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(Modifier.fillMaxWidth()) {
            Machines.brands.forEach { brand ->
                val selected = brand in store.studioBrands
                val colors = MaterialTheme.colorScheme
                Row(Modifier.fillMaxWidth()
                    .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
                    .toggleable(selected, role = Role.Checkbox, onValueChange = { store.toggleStudioBrand(brand) })
                    .heightIn(min = 50.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(brand, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        color = if (selected) colors.onPrimaryContainer else colors.onSurface)
                    Checkbox(checked = selected, onCheckedChange = null)
                }
            }
        }
        if (store.knownStudioBrands.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
            SwitchRow("🏢", tr("Nur Geräte aus meinem Studio", "Only machines from my gym"),
                if (store.studioOnly) tr("An", "On") else tr("Aus", "Off"), store.studioOnly) { store.changeStudioOnly(!store.studioOnly) }
        }
        Text(
            tr("Der Filter blendet beim Auswählen Maschinen-Übungen aus, für die bei deinen Marken kein Gerät hinterlegt ist. Freihanteln, Kabelzug, Multipresse, Körpergewicht und eigene Übungen bleiben sichtbar. Welche Geräte dein Studio wirklich hat, weiß die App nicht. Du schaltest den Filter auch direkt über der Übungsliste um.",
                "When picking exercises, the filter hides machine exercises with no known machine from your brands. Free weights, cables, Smith machine, bodyweight and custom exercises stay visible. The app doesn't know which machines your gym really has. You can also toggle the filter right above the exercise list."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
