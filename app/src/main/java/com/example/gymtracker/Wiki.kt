package com.example.gymtracker

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

// ---------- Übungs-Wiki: Ausführung + worauf man achten muss ----------
//
// Inhalte liegen als JSON in app/src/main/assets/wiki/*.json (eine Datei pro Muskelgruppe),
// Schlüssel = Grundübung (CatalogExercise.base). Die Web-Version liest dieselben Dateien
// (web/tools/gen-data.mjs). Format pro Eintrag:
//   "Bankdrücken": { "muscles": [de, en], "how": [[de, en], …], "tips": [[de, en], …],
//                    "variants": { "Kurzhantel": [de, en], … },   // Schlüssel = Text in der Klammer
//                    "variantMuscles": { "Kabelzug, breiter Griff": { "muscles"?, "primary"?, "secondary"?, "regions"? } } }
// variantMuscles: andere Muskeln je Variante (z. B. Griffbreite) – genannte Felder ersetzen die der Grundübung.

/** Ein Text in beiden Sprachen; `text` liefert die aktuelle. */
data class WikiText(val de: String, val en: String) {
    val text: String get() = tr(de, en)
}

data class WikiEntry(
    val muscles: WikiText,
    val how: List<WikiText>,
    val tips: List<WikiText>,
    /** Hinweise zu einzelnen Geräte-Varianten, Schlüssel = Klammertext im Katalog-Namen. */
    val variants: Map<String, WikiText>,
    /** Muskel-IDs (siehe MUSCLES in BodyMap.kt): Haupt- und Hilfsmuskeln fürs Körperdiagramm. */
    val primary: List<String> = emptyList(),
    val secondary: List<String> = emptyList(),
    /** Genauer: Region (REGION_NAMES in BodyMap.kt) → Stufe 1 / 0,6 / 0,3 – überschreibt primary/secondary für diese Muskeln. */
    val regions: Map<String, Float> = emptyMap(),
    /** Eigene Muskeln einzelner Varianten (Schlüssel = Klammertext), siehe variantMuscles oben. */
    val variantMuscles: Map<String, VariantMuscles> = emptyMap(),
    /** Grund- (true) bzw. Isolationsübung (false), null = kein Etikett (Roadmap 95, Compound.kt) */
    val compound: Boolean? = null,
    /** Sicherheitshinweis (Roadmap 44, Safety.kt), null = keiner */
    val warning: WikiText? = null
)

/** Abweichende Muskeln einer Variante; null = wie die Grundübung. */
data class VariantMuscles(
    val muscles: WikiText? = null,
    val primary: List<String>? = null,
    val secondary: List<String>? = null,
    val regions: Map<String, Float>? = null
)

object Wiki {
    /** Grundübung → Eintrag. Wird einmal beim App-Start aus den Assets geladen. */
    var entries: Map<String, WikiEntry> = emptyMap()
        private set

    fun load(context: Context) {
        if (entries.isNotEmpty()) return
        val result = LinkedHashMap<String, WikiEntry>()
        val files = context.assets.list("wiki")?.sorted().orEmpty()
        for (f in files) {
            val json = JSONObject(context.assets.open("wiki/$f").bufferedReader().use { it.readText() })
            for (base in json.keys()) result[base] = parse(json.getJSONObject(base))
        }
        entries = result
    }

    private fun pair(a: JSONArray) = WikiText(a.getString(0), a.getString(1))
    private fun pairs(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { pair(a.getJSONArray(it)) }

    private fun strings(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getString(it) }

    private fun parse(o: JSONObject): WikiEntry {
        val v = o.optJSONObject("variants")
        return WikiEntry(
            muscles = pair(o.getJSONArray("muscles")),
            how = pairs(o.optJSONArray("how")),
            tips = pairs(o.optJSONArray("tips")),
            variants = v?.keys()?.asSequence()?.associateWith { pair(v.getJSONArray(it)) }.orEmpty(),
            primary = strings(o.optJSONArray("primary")),
            secondary = strings(o.optJSONArray("secondary")),
            regions = regionsOf(o.optJSONObject("regions")).orEmpty(),
            warning = o.optJSONArray("warning")?.let(::pair),
            compound = if (o.has("compound") && !o.isNull("compound")) o.getBoolean("compound") else null,
            variantMuscles = o.optJSONObject("variantMuscles")?.let { vm ->
                vm.keys().asSequence().associateWith { k ->
                    val m = vm.getJSONObject(k)
                    VariantMuscles(
                        muscles = m.optJSONArray("muscles")?.let(::pair),
                        primary = m.optJSONArray("primary")?.let(::strings),
                        secondary = m.optJSONArray("secondary")?.let(::strings),
                        regions = regionsOf(m.optJSONObject("regions"))
                    )
                }
            }.orEmpty()
        )
    }

    private fun regionsOf(r: JSONObject?): Map<String, Float>? =
        r?.let { r.keys().asSequence().associateWith { r.getDouble(it).toFloat() } }
}

/** Klammertext eines Katalog-Namens: „Bankdrücken (Kurzhantel)“ → „Kurzhantel“. */
private fun variantKey(entry: CatalogExercise): String =
    entry.name.removePrefix(entry.base).trim().removeSurrounding("(", ")")

/** Wiki-Eintrag zu einer Übung (Katalog-Name oder Grundübung), null bei eigenen Übungen. */
fun wikiFor(name: String): WikiEntry? {
    val cat = catalogOf(name)
    val entry = Wiki.entries[cat?.base ?: name] ?: return null
    val vm = cat?.let { entry.variantMuscles[variantKey(it)] } ?: return entry
    // Variante mit eigenen Muskeln (z. B. Griff): genannte Felder ersetzen die der Grundübung
    return entry.copy(
        muscles = vm.muscles ?: entry.muscles,
        primary = vm.primary ?: entry.primary,
        secondary = vm.secondary ?: entry.secondary,
        regions = vm.regions ?: entry.regions
    )
}

internal val wikiVariants by lazy { CATALOG.groupBy { it.base } }

/** Übersetzter Anzeigename einer Grundübung. Englisch: kürzester EN-Name der Varianten (z. B. „Bench Press“). */
fun baseName(base: String): String {
    val variants = wikiVariants[base].orEmpty()
    return tr(base, variants.minByOrNull { it.en.length }?.en ?: base)
}

/** Kleiner ⓘ-Button, der das Wiki zu einer Übung öffnet (nur, wenn es einen Eintrag gibt). */
@Composable
fun WikiButton(name: String) {
    if (wikiFor(name) == null) return
    var open by remember { mutableStateOf(false) }
    IconAction(Ico.INFO, onClick = { open = true }, tint = MaterialTheme.colorScheme.primary)
    if (open) WikiSheet(name, onDismiss = { open = false })
}

/**
 * Wiki-Blatt, das von unten hereinfährt (ModalBottomSheet).
 * `name` = Katalog-Name (zeigt nur den Hinweis zu dieser Variante)
 * oder Grundübung (zeigt die Hinweise zu allen Varianten).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikiSheet(name: String, onDismiss: () -> Unit) {
    if (wikiFor(name) == null) return
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) { WikiContent(name, showHeader = true, showMuscles = true) }
    }
}

/**
 * Inhalt des Wikis (für das Blatt und den Reiter „Info“ der Übungsdetails).
 * showHeader = Symbol + Name, showMuscles = Körperdiagramm.
 */
@Composable
fun ColumnScope.WikiContent(name: String, showHeader: Boolean, showMuscles: Boolean) {
    val entry = wikiFor(name) ?: return
    val catalogEntry = catalogOf(name)
    val base = catalogEntry?.base ?: name
    val group = catalogEntry?.group ?: wikiVariants.getValue(base).first().group
    // Welche Varianten-Hinweise zeigen? Bei einer konkreten Übung nur deren, sonst alle (mit Gerät davor)
    val notes: List<Pair<String, WikiText>> =
        if (catalogEntry != null) listOfNotNull(entry.variants[variantKey(catalogEntry)]?.let { catalogEntry.equipment.label to it })
        else wikiVariants[base].orEmpty().mapNotNull { c ->
            entry.variants[variantKey(c)]?.let { exName(c.name) to it }
        }

    if (showHeader) WikiPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExerciseIcon(catalogEntry?.name ?: wikiVariants.getValue(base).first().name, group, Modifier.size(72.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    if (catalogEntry != null) exName(name) else baseName(base),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    entry.muscles.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
    if (showMuscles) musclesOf(name)?.let { MuscleMap(it.levels(), Modifier.padding(top = 8.dp)) }
    // Grund- oder Isolationsübung (Roadmap 95)
    entry.compound?.let { CompoundLabel(it) }
    // Sicherheitshinweis (Roadmap 44)
    entry.warning?.let { SafetyBox(it.text) }

    if (entry.how.isNotEmpty()) {
        WikiHeading(tr("Ausführung", "How to"))
        entry.how.forEachIndexed { i, t -> WikiLine("${i + 1}", t.text) }
    }
    if (entry.tips.isNotEmpty()) {
        WikiHeading(tr("Darauf achten", "Watch out"))
        entry.tips.forEach { WikiLine("⚠", it.text, MaterialTheme.colorScheme.error) }
    }
    if (notes.isNotEmpty()) {
        WikiHeading(if (catalogEntry != null) tr("Speziell mit diesem Gerät", "With this equipment") else tr("Varianten", "Variations"))
        notes.forEach { (label, t) ->
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(t.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
    Text(
        tr(
            "Allgemeine Hinweise – ersetzen keine Einweisung. Bei Schmerzen abbrechen.",
            "General guidance – not a substitute for coaching. Stop if it hurts."
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp)
    )
}

/** Eine Karte je Treffer, auch bei den verknüpften Übungen im Muskellexikon. */
@Composable
fun WikiRow(title: String, subtitle: String?, onClick: () -> Unit,
            leading: (@Composable () -> Unit)? = null, badge: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, color = colors.surfaceContainerHigh, shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = if (leading == null) 16.dp else 10.dp,
            end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            leading?.invoke()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                badge?.invoke()
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            AppIcon(Ico.CHEVRON, Modifier.size(18.dp), colors.primary)
        }
    }
}

@Composable
fun WikiGroup(label: String, count: Int, dot: Color? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (dot != null) LegendDot(dot)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun WikiPanel(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(colors.primaryContainer, colors.surfaceContainerHigh)),
        RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
fun WikiHeading(text: String) {
    HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 4.dp))
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
fun WikiLine(bullet: String, text: String, bulletColor: Color = MaterialTheme.colorScheme.primary) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(bullet, style = MaterialTheme.typography.labelLarge, color = bulletColor, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 26.dp).background(bulletColor.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                .padding(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp))
    }
}

@Composable
private fun WikiTabs(tab: Int, onTab: (Int) -> Unit) {
    val labels = listOf(tr("Übungen", "Exercises"), tr("Muskeln", "Muscles"), "Supplements", tr("Wissen", "Learn"))
    val icons = listOf(Ico.DUMBBELL, Ico.BODY, Ico.INFO, Ico.BOOK)
    val colors = MaterialTheme.colorScheme
    labels.indices.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { index ->
                Surface(selected = index == tab, onClick = { onTab(index) }, modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = if (index == tab) colors.primary else colors.surfaceContainerHigh) {
                    Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppIcon(icons[index], Modifier.size(18.dp))
                        Text(labels[index], style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Jeder Bereich behält Suche und Listenposition. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikiScreen(onBack: () -> Unit, onAsk: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val queries = List(4) { rememberSaveable { mutableStateOf("") } }
    val states = List(4) { rememberLazyListState() }
    val query = queries[tab].value
    var evidence by rememberSaveable { mutableStateOf<Int?>(null) }
    var article by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    fun search(value: String) {
        queries[tab].value = value
        states[tab].requestScrollToItem(0)
    }
    fun open(id: String) {
        focus.clearFocus()
        article = id
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(tr("Wiki", "Wiki"), fontWeight = FontWeight.Bold) },
            actions = { IconAction(Ico.CHAT, onClick = onAsk) },
            navigationIcon = { IconAction(Ico.BACK, onClick = onBack) }
        )
    }) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val short = LocalConfiguration.current.screenHeightDp < 480
            val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val tabs: @Composable () -> Unit = {
                WikiTabs(tab) { index -> focus.clearFocus(); tab = index }
            }
            if (!short && !typing) tabs()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = ::search, shape = RoundedCornerShape(18.dp),
                    placeholder = { Text(when (tab) { 1 -> tr("Muskel suchen", "Search muscle"); 2 -> tr("Supplement suchen", "Search supplement"); 3 -> tr("Artikel suchen", "Search articles"); else -> tr("Übung suchen", "Search exercise") }) },
                    leadingIcon = { AppIcon(Ico.SEARCH) },
                    trailingIcon = { if (query.isNotEmpty()) IconAction(Ico.CLOSE, onClick = { search("") }) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    singleLine = true, modifier = Modifier.weight(1f)
                )
                if (tab == 2) EvidenceFilter(evidence) { evidence = it; states[tab].requestScrollToItem(0) }
            }
            if (tab == 2) evidence?.let { level ->
                InputChip(selected = true, onClick = {
                    evidence = null; states[tab].requestScrollToItem(0)
                }, label = { Text(evidenceLabel(level)) }, trailingIcon = { AppIcon(Ico.CLOSE, Modifier.size(16.dp)) })
            }

            LazyColumn(state = states[tab], modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (short && !typing) item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { tabs() } }
                when (tab) {
                    1 -> muscleWikiItems(query, ::open)
                    2 -> supplementWikiItems(query, evidence, ::open)
                    3 -> knowledgeWikiItems(query, ::open)
                    else -> exerciseWikiItems(query, ::open)
                }
            }
        }
    }
    article?.let { id ->
        when (tab) {
            1 -> MuscleSheet(id) { article = null }
            2 -> SupplementSheet(id) { article = null }
            3 -> KnowledgeSheet(id) { article = null }
            else -> WikiSheet(id) { article = null }
        }
    }
}

private fun LazyListScope.exerciseWikiItems(query: String, onOpen: (String) -> Unit) {
    val q = query.trim()
    val hits = if (q.isEmpty()) null else Machines.hits(q)
    val matching = hits?.let { CATALOG.filter { nameMatches(it.name, q) || it.name in hits }.mapTo(hashSetOf()) { it.base } }
    val visible = wikiVariants.values.map { it.first() }.filter { it.base in Wiki.entries && (matching == null || it.base in matching) }
    if (visible.isEmpty()) item {
        StatusNotice(tr("Keine Übung gefunden.", "No exercise found."), Ico.SEARCH)
    }
    visible.sortedByName { baseName(it.base) }.groupBy { it.group }.toSortedMap().forEach { (group, list) ->
        item(key = "group-${group.name}") { WikiGroup(group.label, list.size, group.color) }
        items(list, key = { it.base }) { c ->
            WikiRow(baseName(c.base), Wiki.entries.getValue(c.base).muscles.text, { onOpen(c.base) },
                leading = { ExerciseIcon(c.name, group, Modifier.size(64.dp)) })
        }
    }
}
