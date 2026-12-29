package com.example.gymtracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// ---------- Eigene Übung anlegen ----------

/**
 * Dialog: Name, Kategorie, Gerät und Messart (Wiederholungen oder Zeit).
 * FlowRow bricht die Chips automatisch in mehrere Zeilen um.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomExerciseDialog(store: GymStore, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var group by remember { mutableStateOf(MuscleGroup.BRUST) }
    var equipment by remember { mutableStateOf<Equipment?>(null) }
    var muscles by remember { mutableStateOf(MuscleSet(emptyList(), emptyList())) }
    var timed by remember { mutableStateOf(false) }
    val exists = name.isNotBlank() && (store.hasExercise(name) || catalogGroup(name.trim()) != null)

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Eigene Übung", "Custom exercise")) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("Name", "Name")) },
                    singleLine = true,
                    isError = exists,
                    supportingText = if (exists) {
                        { Text(tr("Gibt es schon", "Already exists")) }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(tr("Kategorie", "Category"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MuscleGroup.entries.forEach { g ->
                        FilterChip(
                            selected = group == g,
                            onClick = { group = g },
                            label = { Text(g.label) },
                            leadingIcon = { MuscleIcon(g, Modifier.size(18.dp)) }
                        )
                    }
                }
                Text(tr("Gerät", "Equipment"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Equipment.entries.forEach { e ->
                        FilterChip(
                            selected = equipment == e,
                            // erneutes Tippen hebt die Auswahl auf (Gerät ist optional)
                            onClick = { equipment = if (equipment == e) null else e },
                            label = { Text(e.label) }
                        )
                    }
                }
                if (!group.isCardio) {
                    Text(tr("Messung", "Measured by"), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = !timed, onClick = { timed = false },
                            label = { Text(tr("Wiederholungen", "Reps")) })
                        FilterChip(selected = timed, onClick = { timed = true },
                            label = { Text(tr("Zeit (Sekunden)", "Time (seconds)")) })
                    }
                } else {
                    Text(
                        tr("Cardio wird in Minuten erfasst.", "Cardio is logged in minutes."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(tr("Muskeln (optional)", "Muscles (optional)"), style = MaterialTheme.typography.titleSmall)
                MusclePicker(muscles) { muscles = it }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (store.addCustomExercise(name, group, equipment, timed, muscles)) onDismiss() },
                enabled = name.isNotBlank() && !exists
            ) { Text(tr("Anlegen", "Create")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}


// ---------- Bildschirm 3: Übungskatalog ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    store: GymStore,
    filter: ExerciseFilter,
    onFilter: (ExerciseFilter) -> Unit,
    onBack: () -> Unit
) {
    // Erst Kategorien zeigen, nach Antippen deren Übungen. Mit Suche/Filter: direkt alle Treffer.
    // Die angetippte Kategorie ist ein normaler Filter-Chip (sichtbar, abwählbar); Zurück wählt ihn wieder ab.
    var fromCategory by rememberSaveable { mutableStateOf(false) }
    val group = filter.groups.singleOrNull()
    val overview = !filter.isActive
    val inCategory = fromCategory && filter.groups.isNotEmpty()
    val closeCategory = { fromCategory = false; onFilter(ExerciseFilter()) } // zurück zur Übersicht: auch Gerät/Suche leeren
    if (inCategory) BackHandler { closeCategory() }
    val visible = CATALOG.filter { filter.matches(it.name, it.group) && store.studioAllows(it.name) }.sortedByName { exName(it.name) }.favoritesFirst(store) { it.name } // alphabetisch, Favoriten zuerst
    // Eigene Übungen = gespeicherte Übungen, die nicht im Katalog stehen (auch aus der Liste entfernte → wieder hinzufügbar)
    val customVisible = store.customNames
        .filter { catalogGroup(it) == null && filter.matches(it, store.groupOf(it)) }
        .sortedByName { it }.favoritesFirst(store) { it }
    val ui = rememberFilterUi(filter, persistentSearch = true)
    var showCustom by remember { mutableStateOf(false) }
    if (showCustom) CustomExerciseDialog(store, onDismiss = { showCustom = false })
    // Grundübung, deren Ausführungen gerade im Blatt stehen (ExerciseVariants.kt)
    var sheetBase by rememberSaveable { mutableStateOf<String?>(null) }
    sheetBase?.let { b ->
        val names = visible.map { it.name }.filter { catalogBase(it) == b }
        if (names.size > 1) VariantSheet(
            store, PickItem(b, names),
            chosen = { store.hasExercise(it) },
            onPick = { n -> if (store.hasExercise(n)) removeAgain(store, n) else store.addExercise(n, store.groupOf(n)) },
            onDismiss = { sheetBase = null },
            closeOnPick = false
        )
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(group?.label ?: tr("Übungskatalog", "Exercise catalog")) },
            navigationIcon = { IconAction(Ico.BACK, onClick = { if (inCategory) closeCategory() else onBack() }) },
            actions = {
                IconAction(Ico.ADD, onClick = { showCustom = true })
                FilterActions(ui, filter, onFilter)
            }
        )
    }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            FilterBar(
                filter, onFilter,
                groups = MuscleGroup.entries.filter { g -> CATALOG.any { it.group == g } },
                equipment = Equipment.entries,
                ui = ui
            )
            StudioChip(store, Modifier.padding(start = 16.dp, top = 4.dp))
            if (visible.isEmpty() && customVisible.isEmpty()) {
                NoFilterResults(onReset = { onFilter(ExerciseFilter()) }, studio = store)
                return@Column
            }
            // Kategoriekacheln mit Bild und Anzahl der ausgewählten Übungen
            if (overview) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text(
                            tr("Wähle eine Kategorie – oder suche oben nach einer Übung oder einem Gerät, z. B. „Technogym Low Row“.", "Pick a category – or search at the top for an exercise or a machine, e.g. \"Technogym Low Row\"."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    catalogTiles(store, visible.map { it.name } + customVisible, store::hasExercise) { g ->
                        fromCategory = true
                        onFilter(filter.copy(groups = setOf(g)))
                    }
                }
                return@Column
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    Text(plural(visible.size + customVisible.size, tr("Übung", "exercise"), tr("Übungen", "exercises")),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        tr(
                            "Tippe auf eine Übung, um sie zu deiner Liste hinzuzufügen – nochmal tippen entfernt sie wieder. Fehlt etwas? Oben mit + eine eigene Übung anlegen.",
                            "Tap an exercise to add it to your list – tap again to remove it. Missing one? Create your own with + at the top."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // Eigene Übungen (nicht im Katalog) zuerst
                if (customVisible.isNotEmpty()) {
                    item(key = "custom_header") {
                        Text(
                            tr("Eigene Übungen", "Custom exercises"),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
                        )
                    }
                    items(customVisible, key = { "custom_$it" }) { name ->
                        val g = store.groupOf(name)
                        val added = store.hasExercise(name)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .catalogSurface(added)
                                .clickable { if (added) removeAgain(store, name) else store.addExercise(name) } // Kategorie bleibt gespeichert
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExerciseIcon(name, g, Modifier.size(72.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                NameWithStar(store, name, name)
                                Text(
                                    listOfNotNull(
                                        g.label,
                                        equipmentOf(name)?.label,
                                        if (isTimed(name)) tr("Zeit", "Time") else null
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (added) AppIcon(Ico.CHECK, tint = MaterialTheme.colorScheme.primary)
                            else Text("+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                visible.groupBy { it.group }.toSortedMap().forEach { (g, list) -> // Kategorien in enum-Reihenfolge
                    if (group == null) item(key = g.name) { GroupHeader(g) } // bei genau einer Kategorie steht sie schon im Titel
                    items(groupVariants(list.map { it.name }, filter.query), key = { it.key }) { pick ->
                        val single = pick.single
                        if (single == null) {
                            val n = pick.names.count { store.hasExercise(it) }
                            VariantGroupRow(store, pick, if (n > 0) tr("✓ $n in deiner Liste", "✓ $n in your list") else null, onClick = { sheetBase = pick.base }, asCard = true)
                            return@items
                        }
                        val entry = catalogOf(single) ?: return@items
                        val added = store.hasExercise(entry.name)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .catalogSurface(added)
                                // antippen = hinzufügen, nochmal antippen (✓) = wieder aus der Liste entfernen
                                .clickable { if (added) removeAgain(store, entry.name) else store.addExercise(entry.name, entry.group) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExerciseIcon(entry.name, g, Modifier.size(72.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                NameWithStar(store, entry.name, exName(entry.name))
                                Text(
                                    entry.equipment.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                MachineHint(store, entry.name, filter.query)
                            }
                            WikiButton(entry.name)
                            Text(
                                if (added) "✓" else "+",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (added) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}



/** ✓ im Katalog antippen: wieder aus „Meine Übungen“ entfernen (Workouts und Verlauf bleiben), mit „Rückgängig“. */
private fun removeAgain(store: GymStore, name: String) {
    val index = store.removeFromList(name)
    Undo.show(tr("„${exName(name)}“ entfernt – bleibt in Workouts und Verlauf", "\"${exName(name)}\" removed – stays in workouts and history")) {
        store.restoreToList(name, index)
    }
}

/** Die Treffer bleiben als ganze Zeile antippbar, auch bei mehrzeiligen Namen. */
@Composable
internal fun Modifier.catalogSurface(added: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    val background = if (added) colors.primary.copy(alpha = 0.1f).compositeOver(colors.surfaceContainerHighest)
        else colors.surfaceContainerHighest
    return clip(MaterialTheme.shapes.medium).background(background)
}

/** Gemeinsame Kategorieauswahl für den Katalog und das Bearbeiten eines Workouts. */
internal fun LazyListScope.catalogTiles(
    store: GymStore, names: List<String>, chosen: (String) -> Boolean, onGroup: (MuscleGroup) -> Unit
) {
    val grouped = names.groupBy { store.groupOf(it) }
    val rows = MuscleGroup.entries.filter { it in grouped }.chunked(2)
    items(rows, key = { "categories_" + it.first().name }) { groups ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (g in groups) {
                val entries = grouped.getValue(g)
                val added = entries.count(chosen)
                val image = entries.firstOrNull { ExerciseImages.keyFor(it) != null }
                val colors = MaterialTheme.colorScheme
                Card(onClick = { onGroup(g) }, modifier = Modifier.weight(1f).fillMaxHeight(),
                    colors = CardDefaults.cardColors(containerColor = g.color.copy(alpha = 0.09f)
                        .compositeOver(colors.surfaceContainerHighest))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (image != null) ExerciseIcon(image, g, Modifier.size(58.dp))
                            else MuscleIcon(g, Modifier.size(58.dp))
                            Spacer(Modifier.weight(1f))
                            if (added > 0) Text("✓ $added", style = MaterialTheme.typography.labelMedium,
                                color = colors.onPrimaryContainer,
                                modifier = Modifier.background(colors.primaryContainer, MaterialTheme.shapes.small)
                                    .padding(horizontal = 7.dp, vertical = 4.dp))
                            else AppIcon(Ico.CHEVRON, Modifier.size(18.dp), colors.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(g.label, style = MaterialTheme.typography.titleMedium)
                        Text(plural(entries.size, tr("Übung", "exercise"), tr("Übungen", "exercises")),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            if (groups.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
