package com.example.gymtracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

// Übungen nach Grundübung zusammengefasst auswählen: In Listen zum Hinzufügen steht pro Grundübung eine Zeile
// („Brustpresse · 4 Ausführungen“), antippen öffnet das Blatt „Ausführung wählen“ (Maschine, Kabelzug …).
// Gilt für Workout bearbeiten, Katalog, „＋ Übung“ im freien Training und die Übungsauswahl bei Zielen.
// Gespeichert wird weiter immer der volle Name. Web: variants.js.

/** Eine Zeile der Auswahl: eine einzelne Übung (`base` = null bzw. nur eine Ausführung sichtbar) oder eine Grundübung mit mehreren. */
data class PickItem(val base: String?, val names: List<String>) {
    val single: String? get() = names.singleOrNull()
    val key: String get() = single ?: "base:$base"
}

/** Grundübung einer Katalog-Übung (null bei eigenen Übungen). */
fun catalogBase(name: String): String? = catalogOf(name)?.base

/**
 * Fasst [names] nach Grundübung zusammen (Reihenfolge = erstes Vorkommen, also z. B. Favoriten zuerst). Eigene Übungen
 * und Grundübungen mit nur einer sichtbaren Ausführung bleiben einzeln (z. B. wenn der Geräte-Filter alle anderen ausblendet).
 * Trifft der Suchbegriff [query] nicht die Grundübung, sondern nur eine Ausführung („Multipresse“), bleiben die Treffer einzeln.
 */
fun groupVariants(names: List<String>, query: String = ""): List<PickItem> {
    val q = query.trim()
    val byBase = names.groupBy { catalogBase(it) }
    val done = HashSet<String>()
    val matches = HashMap<String, Boolean>() // einmal pro Grundübung prüfen, nicht für jede ihrer Ausführungen
    val out = ArrayList<PickItem>()
    for (n in names) {
        val base = catalogBase(n)
        val group = base?.let { byBase[it] }
        if (base == null || group == null || group.size < 2 || (q.isNotEmpty() && !matches.getOrPut(base) { baseMatches(base, group, q) })) {
            out += PickItem(null, listOf(n)); continue
        }
        if (done.add(base)) out += PickItem(base, group)
    }
    return out
}

private fun baseMatches(base: String, names: List<String>, q: String): Boolean =
    base.contains(q, ignoreCase = true) || baseName(base).contains(q, ignoreCase = true) ||
        names.any { n ->
            splitExerciseName(exName(n)).first.contains(q, ignoreCase = true) ||
                splitExerciseName(catalogOf(n)?.en ?: "").first.contains(q, ignoreCase = true)
        }

/** Ausführung einer Übung = Klammertext des angezeigten Namens („Maschine“, „Kabelzug, liegend“). */
fun variantLabel(name: String): String = splitExerciseName(exName(name)).second ?: exName(name)

/** „4 Ausführungen“ (Gruppen haben immer mindestens 2) */
fun variantCount(n: Int): String = tr("$n Ausführungen", "$n variations")

/** Zeile einer Grundübung mit mehreren Ausführungen; [status] z. B. „✓ 1 im Workout“ (null = nichts davon gewählt). */
@Composable
fun VariantGroupRow(store: GymStore, item: PickItem, status: String?, onClick: () -> Unit, iconSize: Int = 72, asCard: Boolean = false) {
    val first = item.names.first()
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (asCard) Modifier.padding(vertical = 3.dp).catalogSurface(status != null) else Modifier.clip(MaterialTheme.shapes.medium))
            .clickable(onClick = onClick)
            .padding(if (asCard) 8.dp else 0.dp, if (asCard) 8.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExerciseIcon(first, store.groupOf(first), Modifier.size(iconSize.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(baseName(item.base ?: first), Modifier.weight(1f, fill = false))
                if (item.names.any { store.isFavorite(it) }) { Spacer(Modifier.width(6.dp)); FavoriteMark() }
            }
            Text(
                variantCount(item.names.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (status != null) Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        AppIcon(Ico.CHEVRON, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Blatt „Brustpresse – Ausführung wählen“. [chosen] = schon gewählt (✓, z. B. im Workout), [onPick] = Ausführung angetippt.
 * [closeOnPick] = false hält das Blatt offen (Katalog: mehrere nacheinander hinzufügen/entfernen).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VariantSheet(
    store: GymStore,
    item: PickItem,
    chosen: (String) -> Boolean,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    closeOnPick: Boolean = true,
    /** Zusatz unter der Ausführung, z. B. Ziel-Sätze im Workout */
    detail: (String) -> String? = { null }
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(baseName(item.base ?: item.names.first()), style = MaterialTheme.typography.titleLarge)
            Text(
                tr("Ausführung wählen", "Choose a variation"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
                // nach Ausführung sortiert („Kurzhantel“ vor „Kurzhantel, einarmig“), Favoriten zuerst
                items(item.names.sortedByName { variantLabel(it) }.favoritesFirst(store) { it }, key = { it }) { name ->
                    val isChosen = chosen(name)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onPick(name); if (closeOnPick) onDismiss() }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            ProvideTextStyle(MaterialTheme.typography.bodyLarge) { NameWithStar(store, name, variantLabel(name)) }
                            val sub = listOfNotNull(equipmentOf(name)?.label?.takeIf { !variantLabel(name).startsWith(it) }, detail(name))
                            if (sub.isNotEmpty()) Text(
                                sub.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            MachineHint(store, name)
                        }
                        WikiButton(name)
                        Text(
                            if (isChosen) "✓" else "+",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
