package com.example.gymtracker

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// ---------- Open Food Facts (offene Lebensmittel-Datenbank, https://openfoodfacts.org) ----------
// Einzige Netzwerk-Funktion der App (Berechtigung INTERNET). Gesendet wird nur der Suchbegriff bzw. die EAN –
// keine Daten über den Nutzer. Treffer werden als `Food` lokal gespeichert, danach geht alles offline.
// Abfrage nur auf Knopfdruck (Rate-Limit der API: Suche ca. 10/min). Web: off.js (gleich, per fetch – CORS erlaubt).
// Aufrufe blockieren → nur außerhalb des Main-Threads (withContext(Dispatchers.IO)).

/** Ein Produkt aus Open Food Facts; Nährwerte pro 100 g (null = fehlt in der Datenbank) */
data class OffProduct(
    val code: String,
    val name: String,
    val brand: String?,
    val kcal: Double?,
    val protein: Double?,
    val serving: Double?,
    val category: FoodCategory? = null
) {
    /** Name fürs Lebensmittel: „Speisequark Magerstufe (Milsani)“ */
    val displayName: String get() = (if (brand.isNullOrBlank() || name.contains(brand, ignoreCase = true)) name else "$name ($brand)").take(80)
}

/** Open Food Facts ist überlastet bzw. drosselt (HTTP 429/5xx) – eigene Meldung statt „keine Verbindung“ */
class OffBusyException(code: Int) : IOException("HTTP $code")

/** Fehlertext für die Oberfläche (Android + Web gleich) */
fun offErrorText(e: Throwable): String =
    if (e is OffBusyException) tr("Open Food Facts ist gerade überlastet. Versuch es gleich nochmal.", "Open Food Facts is busy right now. Please try again in a moment.")
    else tr("Keine Verbindung zu Open Food Facts. Bist du online?", "No connection to Open Food Facts. Are you online?")

object OpenFoodFacts {
    /** Höchstgröße einer Antwort (Schutz vor riesigen/fehlerhaften Antworten) */
    private const val MAX_RESPONSE_CHARS = 2_000_000

    private const val BASE = "https://world.openfoodfacts.org"
    /** Neue Such-API („search-a-licious“); die alte cgi/search.pl antwortet oft mit 503 (überlastet/Rate-Limit) */
    private const val SEARCH = "https://search.openfoodfacts.org/search"
    private const val USER_AGENT = "GymTracker/1.0 (private fitness app; Android)"

    private fun fields() = "code,product_name,product_name_$appLanguage,product_name_en,brands,nutriments,serving_quantity,categories_tags"

    /** Kategorie aus categories_tags (Produkt) bzw. categories (Suchindex) */
    private fun categoryOf(p: JSONObject): FoodCategory? {
        val a = p.optJSONArray("categories_tags") ?: p.optJSONArray("categories") ?: return null
        return FoodCategory.fromTags((0 until a.length()).map { a.optString(it) })
    }

    /**
     * Suche nach Name (Relevanz). Der Suchindex hat keine `nutriments` – kcal/Eiweiß kommen, falls vorhanden, aus
     * `nutriscore_data` (pro 100 g); genaue Werte holt `byBarcode` beim Antippen. Wirft IOException ohne Verbindung.
     */
    fun search(query: String): List<OffProduct> {
        // Produkte aus dem Land der App-Sprache zuerst (sonst viele ausländische Treffer); zu wenige → weltweit
        // Zeichen der Suchsyntax (Lucene) entfernen, sonst lehnt die API die Anfrage ab
        val clean = query.replace(Regex("""[":()\[\]{}^~*?\\/!+&|<>=-]"""), " ").trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return emptyList()
        val country = COUNTRY_OF[appLanguage]
        val local = if (country != null) searchRaw("$clean countries:\"en:$country\"") else emptyList()
        if (local.size >= 5) return local
        return (local + searchRaw(clean)).distinctBy { it.code }
    }

    /** Land je App-Sprache (Englisch = weltweit) */
    private val COUNTRY_OF = mapOf("de" to "germany", "fr" to "france", "it" to "italy", "es" to "spain", "tr" to "turkey")

    /** Eine Suchanfrage, beliebteste Produkte zuerst (Relevanz allein liefert oft Exoten ohne Nährwerte) */
    private fun searchRaw(query: String): List<OffProduct> {
        val q = URLEncoder.encode(query, "UTF-8")
        val f = "code,product_name,product_name_$appLanguage,product_name_en,brands,serving_quantity,nutriscore_data,categories"
        val root = get("$SEARCH?q=$q&page_size=25&langs=$appLanguage&sort_by=-unique_scans_n&fields=$f")
        val arr = root.optJSONArray("hits") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseHit) }.distinctBy { it.code }
    }

    /** Treffer der Suche: Marke als Tag („xx:aldi_bio“ → „Aldi bio“), Nährwerte aus nutriscore_data (Energie in kJ) */
    private fun parseHit(p: JSONObject): OffProduct? {
        val code = p.optString("code").filter { it.isDigit() }
        if (code.isEmpty()) return null
        val name = listOf("product_name_$appLanguage", "product_name", "product_name_en")
            .map { p.optString(it).trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val brandTag = p.optJSONArray("brands")?.optString(0) ?: p.optString("brands").split(',').firstOrNull()
        val brand = brandTag?.substringAfter(':')?.replace('_', ' ')?.replace('-', ' ')?.trim()
            ?.replaceFirstChar { it.titlecase(appLocale()) }?.ifEmpty { null }
        var kcal: Double? = null
        var protein: Double? = null
        val comp = p.optJSONObject("nutriscore_data")?.optJSONObject("components")
        for (side in listOf("positive", "negative")) {
            val a = comp?.optJSONArray(side) ?: continue
            for (i in 0 until a.length()) {
                val c = a.optJSONObject(i) ?: continue
                val v = c.optDouble("value", Double.NaN).takeIf { !it.isNaN() && it >= 0 } ?: continue
                when (c.optString("id")) {
                    "energy" -> kcal = if (c.optString("unit") == "kJ") v / 4.184 else v
                    "proteins" -> protein = v
                }
            }
        }
        val serving = p.optDouble("serving_quantity", Double.NaN).takeIf { Food.validPortion(it) }
        return OffProduct(code, name, brand, kcal?.takeIf { Food.validKcal(it) }?.let { Math.round(it * 10) / 10.0 },
            protein?.takeIf { Food.validProtein(it) }?.let { Math.round(it * 10) / 10.0 }, serving, categoryOf(p))
    }

    /** Produkt zur EAN; null = nicht gefunden (oder ohne kcal). Wirft IOException ohne Verbindung. */
    fun byBarcode(ean: String): OffProduct? {
        val code = ean.filter { it.isDigit() }
        if (code.isEmpty()) return null
        val root = get("$BASE/api/v2/product/$code?fields=${fields()}")
        if (root.optInt("status") != 1) {
            // UPC-A (12 Ziffern) steht in der Datenbank oft als EAN-13 mit führender 0
            return if (code.length == 12) byBarcode("0$code") else null
        }
        return root.optJSONObject("product")?.let(::parse)
    }

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept", "application/json")
            val code = c.responseCode
            if (code == 429 || code >= 500) throw OffBusyException(code)
            // 404 = Produkt unbekannt (Antwort trotzdem JSON mit status 0)
            val stream = if (code in 200..299) c.inputStream else c.errorStream ?: throw IOException("HTTP $code")
            val text = stream.bufferedReader().use { r ->
                val sb = StringBuilder()
                val buf = CharArray(8192)
                while (true) {
                    val k = r.read(buf)
                    if (k < 0) break
                    sb.append(buf, 0, k)
                    if (sb.length > MAX_RESPONSE_CHARS) throw IOException("Antwort zu groß")
                }
                sb.toString()
            }
            return runCatching { JSONObject(text) }.getOrElse { throw IOException("HTTP $code") }
        } finally {
            c.disconnect()
        }
    }

    private fun parse(p: JSONObject): OffProduct? {
        val name = listOf("product_name_$appLanguage", "product_name", "product_name_en")
            .map { p.optString(it).trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val n = p.optJSONObject("nutriments") ?: JSONObject()
        fun num(key: String) = n.optDouble(key, Double.NaN).takeIf { !it.isNaN() && it >= 0 }
        // kcal fehlt manchmal, nur kJ angegeben → umrechnen
        val kcal = (num("energy-kcal_100g") ?: num("energy_100g")?.let { it / 4.184 })
            ?.takeIf { Food.validKcal(it) } ?: return null
        val protein = num("proteins_100g")?.takeIf { Food.validProtein(it) }
        val serving = p.optDouble("serving_quantity", Double.NaN).takeIf { Food.validPortion(it) }
        val brand = p.optString("brands").split(',').map { it.trim() }.firstOrNull { it.isNotEmpty() }
        return OffProduct(p.optString("code"), name, brand, Math.round(kcal * 10) / 10.0, protein?.let { Math.round(it * 10) / 10.0 }, serving, categoryOf(p))
    }
}
