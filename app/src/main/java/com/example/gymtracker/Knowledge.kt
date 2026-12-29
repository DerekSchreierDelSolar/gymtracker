package com.example.gymtracker

import android.content.Context
import androidx.compose.foundation.clickable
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

// ---------- Wissensartikel (Roadmap 43): Wiki-Reiter „Wissen“ ----------
//
// Inhalte in app/src/main/assets/knowledge.json, Schlüssel = feste ID (z. B. "deload"). Format pro Eintrag:
//   { "group": progress|technique|planning|body, "emoji", "title"/"summary": [de, en], "text"/"steps": [[de, en], …],
//     "app": [de, en] (optional, „In der App“), "keys": [Suchbegriffe ohne Umlaute, für Suche und Bot] }
// Web: gen-data.mjs → web/js/knowledge-data.js (KNOWLEDGE), Logik in wiki.js. Texte selbst geschrieben, nicht fachlich geprüft.
// Verlinkt aus der App über KnowledgeLink („📚 Mehr dazu“) und Explanation.more.

data class Article(
    val id: String,
    val group: String,
    val emoji: String,
    val title: WikiText,
    val summary: WikiText,
    val text: List<WikiText>,
    val steps: List<WikiText>,
    val app: WikiText?,
    val keys: List<String>
)

/** Gruppen in Anzeige-Reihenfolge */
val KNOWLEDGE_GROUPS = listOf("progress", "technique", "planning", "body")

fun knowledgeGroupLabel(group: String): String = when (group) {
    "progress" -> tr("📈 Fortschritt", "📈 Progress")
    "technique" -> tr("🏋 Techniken", "🏋 Techniques")
    "planning" -> tr("🗓 Planung", "🗓 Planning")
    else -> tr("❤️ Körper", "❤️ Body")
}

object Knowledge {
    var entries: List<Article> = emptyList()
        private set

    fun load(context: Context) {
        if (entries.isNotEmpty()) return
        val json = JSONObject(context.assets.open("knowledge.json").bufferedReader().use { it.readText() })
        fun pair(a: JSONArray) = WikiText(a.getString(0), a.getString(1))
        fun pairs(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { pair(a.getJSONArray(it)) }
        entries = json.keys().asSequence().map { id ->
            val o = json.getJSONObject(id)
            val k = o.optJSONArray("keys") ?: JSONArray()
            Article(
                id = id,
                group = o.getString("group"),
                emoji = o.optString("emoji"),
                title = pair(o.getJSONArray("title")),
                summary = pair(o.getJSONArray("summary")),
                text = pairs(o.optJSONArray("text")),
                steps = pairs(o.optJSONArray("steps")),
                app = o.optJSONArray("app")?.let(::pair),
                keys = List(k.length()) { k.getString(it) }
            )
        }.toList()
    }

    fun byId(id: String) = entries.firstOrNull { it.id == id }
}

/** Suche über Titel, Kurzfassung und Suchbegriffe (Umlaute egal, wie im Bot) */
fun knowledgeSearch(query: String): List<Article> {
    val q = Bot.norm(query)
    return Knowledge.entries.filter { a ->
        q.isEmpty() || listOf(a.title.de, a.title.en, a.title.text, a.summary.text).any { Bot.norm(it).contains(q) } ||
            a.keys.any { Bot.norm(it).contains(q) }
    }
}

/** Reiter „Wissen“ im Wiki: nach Gruppen, in Datei-Reihenfolge */
fun LazyListScope.knowledgeWikiItems(query: String, onOpen: (String) -> Unit) {
    val list = knowledgeSearch(query)
    if (list.isEmpty()) item {
        StatusNotice(tr("Kein Artikel gefunden.", "No article found."), Ico.SEARCH)
    }
    for (group in KNOWLEDGE_GROUPS) {
        val articles = list.filter { it.group == group }
        if (articles.isEmpty()) continue
        item(key = "k-h$group") {
            WikiGroup(knowledgeGroupLabel(group), articles.size)
        }
        items(articles, key = { "k-" + it.id }) { a ->
            WikiRow(a.title.text, a.summary.text, { onOpen(a.id) },
                leading = { Text(a.emoji, style = MaterialTheme.typography.titleLarge) })
        }
    }
}

/** Artikel als Blatt von unten */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeSheet(id: String, onDismiss: () -> Unit) {
    val a = Knowledge.byId(id) ?: return
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("${a.emoji} ${a.title.text}", style = MaterialTheme.typography.titleLarge)
            Text(knowledgeGroupLabel(a.group), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            WikiPanel {
                Text(tr("Kurz gesagt", "In short"), style = MaterialTheme.typography.labelLarge)
                Text(a.summary.text, style = MaterialTheme.typography.bodyLarge)
            }
            a.text.forEach { Text(it.text, style = MaterialTheme.typography.bodyMedium) }
            if (a.steps.isNotEmpty()) {
                WikiHeading(tr("So setzt du es um", "How to apply it"))
                a.steps.forEach { s -> WikiLine("✓", s.text) }
            }
            a.app?.let {
                WikiHeading(tr("In der App", "In the app"))
                Text("📱 " + it.text, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                tr("Allgemeine Informationen, keine Beratung. Bei Schmerzen oder gesundheitlichen Problemen ärztlich abklären.",
                    "General information, not advice. With pain or health problems, see a doctor."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

/** Kleiner Knopf „📚 Mehr dazu“ an Stellen in der App, öffnet den Artikel direkt darüber */
@Composable
fun KnowledgeLink(id: String, modifier: Modifier = Modifier) {
    if (Knowledge.byId(id) == null) return
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }, modifier = modifier, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
        Text(tr("📚 Mehr dazu", "📚 Learn more"), style = MaterialTheme.typography.labelLarge)
    }
    if (open) KnowledgeSheet(id) { open = false }
}
