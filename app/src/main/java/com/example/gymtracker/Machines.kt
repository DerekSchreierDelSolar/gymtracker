package com.example.gymtracker

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import org.json.JSONObject

/**
 * Studio-Geräte von Herstellern (Technogym, Hammer Strength …) → Katalog-Übungen, aus assets/machines.json.
 * Nur für die Suche: „Technogym Low Row“ findet „Rudern sitzend (Maschine)“. Gespeichert wird weiter die Katalog-Übung.
 * Web: machines.js.
 */
object Machines {
    private class Machine(val label: String, val words: List<String>, val exercises: List<String>)

    private var list: List<Machine> = emptyList()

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
                Machine("$brand $name", words("$brand $name"), List(a.length()) { a.getString(it) })
            }
        }.toList()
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

/** Kleine Zeile unter einem Suchtreffer: über welches Gerät er gefunden wurde. */
@Composable
fun MachineHint(name: String, query: String) {
    val hint = Machines.hint(name, query) ?: return
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
}
