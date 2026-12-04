package com.example.gymtracker

// ---------- Startseite aus Bausteinen (Roadmap 70) ----------
// Jede Karte der Startseite (DashboardTab.kt) hat eine feste ID. Die Reihenfolge steht in store.homeCards
// (JSON settings.homeCards, nur wenn vom Standard abweichend). Grundlage für „Startseite anpassen“ (41) und
// angeheftete Übungen (86). Web: homecards.js (gleiche IDs, damit Export/Import zwischen den Plattformen passt).

/** Karten der Startseite in der Standard-Reihenfolge. Texte vorn (für i18n.mjs), `key` = ID im JSON – nie ändern. */
enum class HomeCardId(private val de: String, private val en: String, val key: String) {
    WEEK_GOAL("Wochenziel", "Weekly goal", "weekGoal"),
    RECOVERY("Erholung", "Recovery", "recovery"),
    QUICK_START("Schnellstart", "Quick start", "quickStart"),
    NUTRITION("Ernährung", "Nutrition", "nutrition"),
    LEVEL("Level & Abzeichen", "Level & badges", "level"),
    GOALS("Ziele & Meilensteine", "Goals & milestones", "goals"),
    REVIEW("Rückblick", "Review", "review"),
    MUSCLES("Muskel-Heatmap", "Muscle heatmap", "muscles"),
    TREND("Verlauf pro Woche", "Weekly trend", "trend"),
    RECORDS("Rekorde", "Records", "records");

    val title: String get() = tr(de, en)

    companion object {
        fun of(key: String): HomeCardId? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Anzeige-Reihenfolge aus den gespeicherten IDs: bekannte in gespeicherter Reihenfolge, unbekannte (z. B. von einer
 * entfernten Karte) ignoriert, fehlende (neue Karten) hinten in Standard-Reihenfolge angehängt.
 */
fun orderedHomeCards(saved: List<String>): List<HomeCardId> {
    val known = saved.mapNotNull { HomeCardId.of(it) }.distinct()
    return known + HomeCardId.entries.filter { it !in known }
}
