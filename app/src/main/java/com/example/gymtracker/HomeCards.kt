package com.example.gymtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

// ---------- Startseite aus Bausteinen (Roadmap 70) + anpassen (Roadmap 41) ----------
// Jede Karte der Startseite (DashboardTab.kt) hat eine feste ID. Die Reihenfolge steht in store.homeCards
// (JSON settings.homeCards, nur wenn vom Standard abweichend), ausgeblendete Karten in store.homeHidden
// (JSON settings.homeHidden, nur wenn nicht leer). Einstellungen → Darstellung → „Startseite anpassen“ (HomeCardSettings)
// bzw. Knopf unten auf der Startseite. Web: homecards.js (gleiche IDs, damit Export/Import zwischen den Plattformen passt).

/** Karten der Startseite in der Standard-Reihenfolge. Texte vorn (für i18n.mjs), `key` = ID im JSON – nie ändern. */
enum class HomeCardId(private val de: String, private val en: String, val key: String, val emoji: String) {
    WEEK_GOAL("Wochenziel", "Weekly goal", "weekGoal", "🔥"),
    RECOVERY("Erholung", "Recovery", "recovery", "❤"),
    QUICK_START("Schnellstart", "Quick start", "quickStart", "▶"),
    NUTRITION("Ernährung", "Nutrition", "nutrition", "🍽"),
    LEVEL("Level & Abzeichen", "Level & badges", "level", "⭐"),
    GOALS("Ziele & Meilensteine", "Goals & milestones", "goals", "🎯"),
    REVIEW("Rückblick", "Review", "review", "📊"),
    MUSCLES("Muskel-Heatmap", "Muscle heatmap", "muscles", "💪"),
    TREND("Verlauf pro Woche", "Weekly trend", "trend", "📈"),
    RECORDS("Rekorde", "Records", "records", "🏆");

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

/** Warum eine Karte gerade nicht auf der Startseite steht (null = sie erscheint); grau in „Startseite anpassen“. */
fun homeCardHint(store: GymStore, id: HomeCardId): String? = when (id) {
    HomeCardId.RECOVERY -> if (Recovery.rating() == null)
        tr("Erscheint mit Health Connect und Werten von heute", "Shows with Health Connect and today's values") else null
    HomeCardId.NUTRITION -> if (store.nutritionGoal.isEmpty && store.foodLog.isEmpty())
        tr("Erscheint, sobald du ein Ernährungsziel setzt oder etwas einträgst", "Shows once you set a nutrition goal or log food") else null
    HomeCardId.REVIEW, HomeCardId.MUSCLES, HomeCardId.TREND -> if (store.sets.isEmpty())
        tr("Erscheint nach deinem ersten Satz", "Shows after your first set") else null
    HomeCardId.RECORDS -> if (recordEvents(store).isEmpty())
        tr("Erscheint mit deinem ersten Rekord", "Shows with your first record") else null
    else -> null
}

/** Kurz-Zusammenfassung für die Zeile in den Einstellungen */
fun homeCardsSummary(store: GymStore): String {
    val total = HomeCardId.entries.size
    val shown = total - store.homeHidden.count { HomeCardId.of(it) != null }
    return when {
        store.homeCards.isEmpty() && shown == total -> tr("Standard – alle Karten", "Default – all cards")
        else -> tr("$shown von $total Karten sichtbar", "$shown of $total cards visible")
    }
}

/**
 * Unterseite „Startseite anpassen“: alle Karten mit Ziehgriff (rechts, sofort ziehbar) und Schalter (sichtbar/ausgeblendet).
 * Gespeichert wird beim Loslassen bzw. beim Umschalten. 10 Zeilen passen ohne Scrollen auf den Bildschirm.
 */
@Composable
fun HomeCardSettings(store: GymStore) {
    var order by remember { mutableStateOf(orderedHomeCards(store.homeCards)) }
    var dragId by remember { mutableStateOf<HomeCardId?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<HomeCardId, Int>() }

    Text(homeCardsSummary(store), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    Text(
        tr("Reihenfolge am Griff ziehen, Karten mit dem Schalter ein- oder ausblenden.",
            "Drag the handle to reorder, use the switch to show or hide a card."),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 4.dp)) {
            order.forEach { id ->
                key(id) {
                    val dragging = id == dragId
                    val visible = id.key !in store.homeHidden
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .onSizeChanged { heights[id] = it.height }
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                            .background(if (dragging) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                            .padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsSymbol(id.emoji)
                        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            Text(id.title, style = MaterialTheme.typography.titleSmall,
                                color = if (visible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            homeCardHint(store, id)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Switch(checked = visible, onCheckedChange = { store.setHomeCardHidden(id, !it) })
                        // Griff: sofort ziehbar (wie die Griffe im Sortiermodus der Workout-Liste)
                        Box(
                            Modifier
                                .size(48.dp)
                                .pointerInput(id) {
                                    detectDragGestures(
                                        onDragStart = { dragId = id; dragOffset = 0f },
                                        onDragEnd = { dragId = null; dragOffset = 0f; store.changeHomeCards(order.map { it.key }) },
                                        onDragCancel = { dragId = null; dragOffset = 0f; store.changeHomeCards(order.map { it.key }) },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            val i = order.indexOf(id)
                                            // über die halbe Höhe des Nachbarn gezogen → Plätze tauschen
                                            val next = order.getOrNull(i + 1)
                                            val prev = order.getOrNull(i - 1)
                                            if (next != null && dragOffset > (heights[next] ?: 0) / 2f) {
                                                order = order.toMutableList().apply { add(i + 1, removeAt(i)) }
                                                dragOffset -= heights[next] ?: 0
                                            } else if (prev != null && dragOffset < -(heights[prev] ?: 0) / 2f) {
                                                order = order.toMutableList().apply { add(i - 1, removeAt(i)) }
                                                dragOffset += heights[prev] ?: 0
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            AppIcon(Ico.DRAG, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    TextButton(
        onClick = { store.resetHomeCards(); order = orderedHomeCards(emptyList()) },
        enabled = store.homeCards.isNotEmpty() || store.homeHidden.isNotEmpty()
    ) { Text(tr("↺ Standard wiederherstellen", "↺ Restore default")) }
}
