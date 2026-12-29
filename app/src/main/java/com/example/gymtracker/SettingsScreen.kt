package com.example.gymtracker

import com.example.gymtracker.ui.theme.Accent

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- Einstellungen als eigener Bildschirm (früher ein Dialog) ----------
//
// Übersicht ohne langes Scrollen: Darstellung (Design/Sprache/Einheit) je in einer Zeile, alles Größere als
// Zeile mit Kurz-Zusammenfassung → Unterseite mit den eigentlichen Einstellungen (ProfileSettings, CycleSettings …).
// Web: settingsScreen in screens/settings.js (nav.settings / nav.settingsPage).

private enum class SettingsPage { PROFILE, REST, CYCLE, REMINDER, HEALTH, BACKUP, HOME, STUDIO, DESIGN }

@Composable
private fun SettingsPage.title(): String = when (this) {
    SettingsPage.DESIGN -> tr("Design", "Theme")
    SettingsPage.PROFILE -> tr("Profil für Kalorien", "Profile for calories")
    SettingsPage.REST -> tr("Pausen-Timer", "Rest timer")
    SettingsPage.CYCLE -> tr("Trainingsblock mit Deload", "Training block with deload")
    SettingsPage.REMINDER -> tr("Erinnerungen", "Reminders")
    SettingsPage.HEALTH -> "Health Connect"
    SettingsPage.BACKUP -> tr("Automatisches Backup", "Automatic backup")
    SettingsPage.HOME -> tr("Startseite anpassen", "Customize home screen")
    SettingsPage.STUDIO -> tr("Mein Studio", "My gym")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: GymStore, onBack: () -> Unit, initialPage: String? = null) {
    // Unterseite als Name speichern (rememberSaveable kann Strings, übersteht Drehen)
    var pageName by rememberSaveable { mutableStateOf(initialPage?.takeIf { p -> SettingsPage.entries.any { it.name == p } }) }
    val page = pageName?.let { SettingsPage.valueOf(it) }
    // Direkt geöffnete Unterseite (z. B. „Startseite anpassen“ von der Startseite): Zurück führt dorthin zurück
    val direct = page != null && page.name == initialPage
    // Zurück auf einer Unterseite → Übersicht (dieser BackHandler steht nach dem in GymApp und hat daher Vorrang)
    BackHandler(enabled = page != null && !direct) { pageName = null }
    val backup = rememberBackupActions(store)
    var confirmReset by remember { mutableStateOf(false) }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                if (page == null) Text(tr("Einstellungen", "Settings"), fontWeight = FontWeight.Bold)
                else Column {
                    Text(when (page) {
                        SettingsPage.DESIGN, SettingsPage.HOME -> tr("Darstellung", "Appearance")
                        SettingsPage.HEALTH, SettingsPage.BACKUP -> tr("Verbindungen & Daten", "Connections & data")
                        else -> tr("Training", "Training")
                    }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    Text(page.title(), style = MaterialTheme.typography.titleLarge, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                }
            },
            navigationIcon = { IconAction(Ico.BACK, onClick = { if (page != null && !direct) pageName = null else onBack() }) }
        )
    }) { padding ->
        // eigene Scroll-Position je Seite (key = Seite)
        val overviewScroll = rememberScrollState()
        val scroll = if (page == null) overviewScroll else key(page) { rememberScrollState() }
        Column(
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (page == null) 6.dp else 14.dp)
        ) {
            when (page) {
                null -> SettingsOverview(store, backup, onPage = { pageName = it.name }, onReset = { confirmReset = true })
                SettingsPage.PROFILE -> SettingsPanel { ProfileSettings(store) }
                SettingsPage.DESIGN -> DesignSettings(store)
                SettingsPage.REST -> {
                    SettingsPanel { RestSettings(store) }
                    SettingsPanel { RestAlertSettings() }
                }
                SettingsPage.CYCLE -> SettingsPanel { CycleSettings(store) }
                SettingsPage.REMINDER -> {
                    SettingsPanel { ReminderSettings() }
                    SettingsPanel { MeasureReminderSettings(store) }
                }
                SettingsPage.HEALTH -> SettingsPanel { HealthSettings(store) }
                SettingsPage.BACKUP -> SettingsPanel { AutoBackupSettings(store) }
                SettingsPage.HOME -> HomeCardSettings(store)
                SettingsPage.STUDIO -> StudioSettings(store) // Machines.kt
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmReset) ResetProgressDialog(store, onDismiss = { confirmReset = false })
}

@Composable
private fun SettingsPanel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
fun SettingsSymbol(emoji: String) {
    Box(Modifier.size(30.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center) {
        Text(emoji, style = MaterialTheme.typography.titleSmall)
    }
    Spacer(Modifier.width(10.dp))
}

@Composable
fun SettingsChoice(label: String, selected: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(selected = selected, onClick = onSelect, modifier = modifier, shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.primary else colors.surfaceContainerHigh) {
        Box(Modifier.heightIn(min = 40.dp).padding(horizontal = 4.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun designModes() = listOf(
    "system" to tr("System", "System"), "light" to tr("Hell", "Light"),
    "dark" to tr("Dunkel", "Dark"), "oled" to "OLED"
)

@Composable
private fun DesignSettings(store: GymStore) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    DesignGrid(designModes(), store.themeMode, preview = { mode ->
        val bg = when (mode) {
            "light" -> Color(0xFFF5F6FB)
            "dark" -> Color(0xFF151B2B)
            "oled" -> Color.Black
            else -> MaterialTheme.colorScheme.background
        }
        val accent = if (bg.luminance() < 0.5f) store.accent.dark else store.accent.light
        val ink = if (bg.luminance() < 0.5f) Color.White else Color.Black
        Box(Modifier.fillMaxWidth().height(62.dp).background(
            if (mode == "system") Brush.horizontalGradient(0f to Color(0xFFF5F6FB), 0.5f to Color(0xFFF5F6FB),
                0.5f to Color(0xFF151B2B), 1f to Color(0xFF151B2B))
            else Brush.horizontalGradient(listOf(bg, bg)), RoundedCornerShape(10.dp))) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val line = if (mode == "system") Color(0xFF80879B) else ink.copy(alpha = 0.6f)
                Spacer(Modifier.fillMaxWidth(0.55f).height(5.dp).background(line, CircleShape))
                Spacer(Modifier.fillMaxWidth(0.78f).height(4.dp).background(line.copy(alpha = 0.35f), CircleShape))
                Spacer(Modifier.fillMaxWidth().height(18.dp).background(accent, RoundedCornerShape(6.dp)))
            }
        }
    }, onSelect = store::setTheme)
    Text(tr("Akzentfarbe", "Accent color"), style = MaterialTheme.typography.titleMedium)
    DesignGrid(Accent.entries.map { it to it.label }, store.accent,
        swatch = { if (dark) it.dark else it.light }, onSelect = store::chooseAccent)
}

@Composable
private fun <T> DesignGrid(
    options: List<Pair<T, String>>, selected: T,
    swatch: ((T) -> Color)? = null, preview: (@Composable (T) -> Unit)? = null, onSelect: (T) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (pair in options.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((value, label) in pair) {
                    val active = value == selected
                    val shape = RoundedCornerShape(16.dp)
                    Column(
                        Modifier.weight(1f).clip(shape)
                            .background(if (active) colors.primaryContainer else colors.surfaceContainerHighest)
                            .border(if (active) 2.dp else 1.dp, if (active) colors.primary else colors.outlineVariant, shape)
                            .selectable(active, role = Role.RadioButton) { onSelect(value) }
                            .heightIn(min = 56.dp).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                    ) {
                        preview?.invoke(value)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (swatch != null) {
                                Box(Modifier.size(24.dp).background(swatch(value), CircleShape), contentAlignment = Alignment.Center) {
                                    if (active) AppIcon(Ico.CHECK, Modifier.size(18.dp), colors.onPrimary)
                                }
                            }
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                                color = if (active) colors.onPrimaryContainer else colors.onSurface)
                            if (active && swatch == null) AppIcon(Ico.CHECK, Modifier.size(18.dp), colors.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsOverview(store: GymStore, backup: BackupActions, onPage: (SettingsPage) -> Unit, onReset: () -> Unit) {
    val context = LocalContext.current
    val off = tr("Aus", "Off")

    SettingsGroup(tr("Darstellung", "Appearance")) {
        val mode = designModes().first { it.first == store.themeMode }.second
        NavRow("🎨", SettingsPage.DESIGN.title(), "$mode · ${store.accent.label}") { onPage(SettingsPage.DESIGN) }
        LanguageRow(store)
        // nur Anzeige/Eingabe – gespeichert wird immer in kg, Umschalten ändert keine Daten
        ChoiceRow(tr("Einheit", "Unit"), listOf("kg" to "kg", "lb" to "lbs"), weightUnit) { store.setUnit(it) }
        // Sprechblase im Summary (Quotes.kt, Roadmap 64)
        SwitchRow("🐹", tr("Meerschweinchen-Sprüche", "Guinea pig quotes"),
            if (store.quotesOn) tr("An – Spruch nach dem Training", "On – a quote after each workout") else tr("Aus", "Off"),
            store.quotesOn) { store.setQuotes(!store.quotesOn) }
        // Karten der Startseite anordnen/ausblenden (HomeCards.kt, Roadmap 41)
        NavRow("🏠", SettingsPage.HOME.title(), homeCardsSummary(store)) { onPage(SettingsPage.HOME) }
    }

    SettingsGroup(tr("Training", "Training")) {
        val p = store.profile
        NavRow("👤", SettingsPage.PROFILE.title(),
            listOfNotNull(
                p.sex?.let { if (it == "m") tr("Männlich", "Male") else tr("Weiblich", "Female") },
                p.birthYear?.toString(),
                p.heightCm?.let { "$it cm" }
            ).joinToString(" · ").ifEmpty { tr("Nicht ausgefüllt – für genauere kcal", "Not set – for more accurate calories") }
        ) { onPage(SettingsPage.PROFILE) }
        NavRow("🏢", SettingsPage.STUDIO.title(),
            store.knownStudioBrands.joinToString(" · ").ifEmpty { tr("Marken der Geräte wählen", "Choose machine brands") }
        ) { onPage(SettingsPage.STUDIO) }
        NavRow("⏱️", SettingsPage.REST.title(),
            (if (store.restSeconds > 0) tr("Standard: ", "Default: ") + fmtRest(store.restSeconds) else off) +
                " · " + RestAlert.mode.label.substringBefore(' ') // Symbol des Signals (🔔📳 / 📳 / 🔔 / 🔕)
        ) { onPage(SettingsPage.REST) }
        val c = store.cycle
        NavRow("📆", SettingsPage.CYCLE.title(),
            if (c == null) off
            else cycleWeek(c)?.let { w -> tr("An · Woche $w von ${c.length}", "On · week $w of ${c.length}") } ?: tr("An", "On")
        ) { onPage(SettingsPage.CYCLE) }
        val minutes = Reminder.minutes(context)
        NavRow("🔔", SettingsPage.REMINDER.title(),
            listOfNotNull(
                if (Reminder.enabled(context)) tr("An · ", "On · ") + "%02d:%02d".format(minutes / 60, minutes % 60) else null,
                if (MeasureReminder.enabled(context)) plural(MeasureReminder.weeks(context), tr("Woche", "week"), tr("Wochen", "weeks")).let { "📏 " + tr("alle $it", "every $it") } else null
            ).joinToString(" · ").ifEmpty { off }
        ) { onPage(SettingsPage.REMINDER) }
        // Nach erreichtem Satzziel automatisch weiter (AutoNext.kt, Roadmap 33)
        SwitchRow("⏭", tr("Automatisch zur nächsten Übung", "Auto-advance to next exercise"),
            if (store.autoNextOn) tr("An – wenn das Satzziel erreicht ist", "On – when the set target is reached") else tr("Aus", "Off"),
            store.autoNextOn) { store.setAutoNext(!store.autoNextOn) }
        PauseRow(store) // Pause-Modus (Pause.kt)
    }

    SettingsGroup(tr("Verbindungen & Daten", "Connections & data")) {
        NavRow("❤", "Health Connect",
            when {
                !HealthSync.available(context) -> tr("Ab Android 14", "From Android 14")
                !HealthSync.enabled -> off
                HealthSync.lastSync > 0 -> tr("An · zuletzt ", "On · last ") + fmtDateTime(HealthSync.lastSync)
                else -> tr("An", "On")
            }
        ) { onPage(SettingsPage.HEALTH) }
        NavRow("💾", SettingsPage.BACKUP.title(),
            AutoBackup.folderLabel()?.let { label ->
                "📁 $label" + if (AutoBackup.last > 0) " · " + fmtDate(AutoBackup.last) else ""
            } ?: off
        ) { onPage(SettingsPage.BACKUP) }
        NavRow("📤", tr("Daten exportieren", "Export data"),
            if (store.lastExport == 0L) tr("Noch nie exportiert", "Never exported")
            else tr("Letzter Export: ", "Last export: ") + fmtDate(store.lastExport),
            chevron = false
        ) { backup.export() }
        NavRow("📥", tr("Daten importieren", "Import data"), tr("Ersetzt die aktuellen Daten", "Replaces the current data"),
            chevron = false) { backup.import() }
        // Fortschritt zurücksetzen (rot, mit Nachfrage und danach „Rückgängig“) – in der Daten-Gruppe, damit die Übersicht auf einen Bildschirm passt
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        NavRow("🗑", tr("Fortschritt zurücksetzen", "Reset progress"),
            tr("Übungen und Workouts bleiben erhalten", "Exercises and workouts are kept"),
            color = MaterialTheme.colorScheme.error, chevron = false, onClick = onReset)
    }
}

/** Vorschläge für die Pausenlänge in Sekunden (0 = aus). */
private val REST_PRESETS = listOf(0, 30, 45, 60, 90, 120, 150, 180, 240, 300)

/** Pausenlänge als „1:30“ (0 = „Aus“). */
@Composable
private fun fmtRest(sec: Int) = if (sec > 0) fmtDuration(sec * 1000L) else tr("Aus", "Off")

/** Unterseite Pausen-Timer: Standard-Pause nach jedem Satz (im Training per Pausen-Kreis weiter änderbar). */
@Composable
private fun RestSettings(store: GymStore) {
    val sec = store.restSeconds
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            tr("So lange läuft nach jedem Satz der Pausen-Countdown. Im Training lässt er sich über den Pausen-Kreis weiterhin ändern.",
                "The rest countdown runs this long after every set. During training you can still change it via the rest circle."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        GoalStepper(fmtRest(sec), sec > 0, sec < 600,
            { store.setRest((sec - 15).coerceAtLeast(0)) }, { store.setRest(sec + 15) })
        // Vorschläge in 2 Reihen à 5 gleich breiten Knöpfen
        REST_PRESETS.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { p -> SettingsChoice(fmtRest(p), sec == p, { store.setRest(p) }, Modifier.weight(1f)) }
            }
        }
    }
}

/** Karte mit kleiner Überschrift darüber (null = ohne). */
@Composable
private fun SettingsGroup(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (title != null) Text(
            title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp)
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 2.dp), content = content)
        }
    }
}

/** Sprache: ein Feld mit der aktuellen Sprache, antippen = Liste aller Sprachen (6 passen nicht als Chips in eine Zeile). */
@Composable
private fun LanguageRow(store: GymStore) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(tr("Sprache", "Language"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(76.dp))
        Box(Modifier.weight(1f)) {
            SettingsChoice("🌐 " + (LANGUAGES.firstOrNull { it.first == appLanguage }?.second ?: appLanguage) + "  ▾", true, { open = true },
                Modifier.fillMaxWidth().heightIn(min = 40.dp))
            DropdownMenu(open, onDismissRequest = { open = false }) {
                LANGUAGES.forEach { (code, name) ->
                    DropdownMenuItem(
                        text = { Text(name, fontWeight = if (code == appLanguage) FontWeight.Bold else null) },
                        trailingIcon = if (code == appLanguage) ({ Text("✓") }) else null,
                        onClick = { open = false; store.setLanguage(code) }
                    )
                }
            }
        }
    }
}

/** Eine Zeile: Beschriftung links, gleich breite Auswahl-Knöpfe rechts (statt Überschrift + Chip-Reihe darunter). */
@Composable
private fun ChoiceRow(label: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(76.dp))
        options.forEach { (key, text) ->
            SettingsChoice(text, selected == key, { onSelect(key) }, Modifier.weight(1f).heightIn(min = 40.dp))
        }
    }
}

/** Zeile mit Symbol, Titel, Zusammenfassung und › (öffnet eine Unterseite bzw. führt eine Aktion aus). */
@Composable
private fun NavRow(
    emoji: String,
    title: String,
    summary: String,
    color: Color = Color.Unspecified,
    chevron: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsSymbol(emoji)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = color)
            Text(
                summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (compactLayout()) 3 else 2, overflow = TextOverflow.Ellipsis
            )
        }
        if (chevron) AppIcon(Ico.CHEVRON, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

/** Nachfrage „Fortschritt zurücksetzen?“; danach „Rückgängig“ über die UndoBar. */
@Composable
private fun ResetProgressDialog(store: GymStore, onDismiss: () -> Unit) {
    AppDialog(
        symbol = Ico.DELETE, destructive = true,
        onDismissRequest = onDismiss,
        title = { Text(tr("Fortschritt zurücksetzen?", "Reset progress?")) },
        text = {
            val sets = plural(store.sets.size, tr("Satz", "set"), tr("Sätze", "sets"))
            val units = plural(store.sessions.size, tr("Trainingseinheit", "workout"), tr("Trainingseinheiten", "workouts"))
            val weights = plural(store.weights.size, tr("Gewichtseintrag", "weight entry"), tr("Gewichtseinträge", "weight entries"))
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Diese Daten werden gelöscht", "This data will be deleted"),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                Text(listOf(sets, units, weights).joinToString(" · "))
                Text(tr("Auch Notizen, Körpermaße und Ernährungseinträge werden gelöscht.",
                    "Notes, body measurements and food log entries will also be deleted."))
                HorizontalDivider()
                Text(tr("Übungen und Workouts bleiben erhalten", "Exercises and workouts are kept"))
                Text(tr("Tipp: vorher „Daten exportieren“.", "Tip: export your data first."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = {
            DangerButton(
                onClick = {
                    val snap = store.resetProgress()
                    onDismiss()
                    Undo.show(tr("Fortschritt zurückgesetzt", "Progress reset")) { store.restoreProgress(snap) }
                }
            ) { Text(tr("Zurücksetzen", "Reset")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

// ---------- Export / Import (⋮-Menü der Startseite und Einstellungen) ----------

/** Auslöser für die Android-Dateidialoge „Speichern unter …“ bzw. „Öffnen …“. */
class BackupActions(val export: () -> Unit, val import: () -> Unit)

/**
 * Richtet Export/Import ein und zeigt bei Bedarf die Nachfrage „Sicherung importieren?“.
 * (Ausnahmsweise eine Composable mit Rückgabewert – wie rememberLauncherForActivityResult, nur mit Dialog.)
 */
@Composable
fun rememberBackupActions(store: GymStore): BackupActions {
    val context = LocalContext.current
    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    var failure by rememberSaveable { mutableStateOf<String?>(null) }
    failure?.let { message ->
        AppDialog(
            onDismissRequest = { failure = null },
            title = { Text(tr("Fehler", "Error")) },
            text = { StatusNotice(message, Ico.INFO, error = true) },
            scrollMessage = true,
            confirmButton = { Button(onClick = { failure = null }) { Text("OK") } }
        )
    }
    // Inhalt einer gewählten Backup-Datei, die noch bestätigt werden muss
    var pendingImport by remember { mutableStateOf<String?>(null) }

    // Die App braucht dafür keine Speicher-Berechtigung: der Nutzer wählt den Ort selbst.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val out = context.contentResolver.openOutputStream(uri)
                ?: error(tr("Datei nicht beschreibbar", "File not writable"))
            out.use { it.write(store.exportJson().toByteArray(Charsets.UTF_8)) }
        }.onSuccess {
            store.markExported()
            toast(tr("Backup gespeichert", "Backup saved"))
        }.onFailure { failure = tr("Export fehlgeschlagen: ", "Export failed: ") + (it.localizedMessage ?: it.javaClass.simpleName) }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Höchstens 20 MB lesen (echte Sicherungen sind weit kleiner): eine riesige Datei würde sonst
        // den Arbeitsspeicher sprengen und die App abstürzen lassen
        val maxBytes = 20 * 1024 * 1024
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(maxBytes + 1) }
        }.getOrNull()
        when {
            bytes == null -> failure = tr("Die Datei konnte nicht gelesen werden. Prüfe den Zugriff und versuche es erneut.", "The file could not be read. Check access and try again.")
            bytes.size > maxBytes -> failure = tr("Die Sicherung ist größer als 20 MB. Wähle eine kleinere Datei.", "The backup exceeds 20 MB. Choose a smaller file.")
            else -> {
                val text = String(bytes, Charsets.UTF_8)
                if (store.inspectBackup(text) != null) pendingImport = text
                else failure = tr("Das ist keine gültige GymTracker-Sicherung.", "This is not a valid GymTracker backup.")
            }
        }
    }

    val importText = pendingImport
    val info = importText?.let { store.inspectBackup(it) }
    if (importText != null && info != null) {
        AppDialog(
            symbol = Ico.DOWNLOAD, scrollMessage = true,
            onDismissRequest = { pendingImport = null },
            title = { Text(tr("Sicherung importieren?", "Import backup?")) },
            text = {
                Text(
                    tr("Die Sicherung enthält:", "The backup contains:") + "\n" +
                        "• ${plural(info.exercises, tr("Übung", "exercise"), tr("Übungen", "exercises"))}\n" +
                        "• ${plural(info.sets, tr("Satz", "set"), tr("Sätze", "sets"))}\n" +
                        "• ${plural(info.workouts, tr("Workout", "workout"), tr("Workouts", "workouts"))}\n" +
                        "• ${plural(info.sessions, tr("Trainingseinheit", "session"), tr("Trainingseinheiten", "sessions"))}\n\n" +
                        tr(
                            "Deine aktuellen Daten werden dadurch ersetzt. Eine Kopie davon wird vorher in der App abgelegt.",
                            "Your current data will be replaced. A copy of it is kept in the app first."
                        )
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingImport = null
                    runCatching { store.importJson(importText) }
                        .onSuccess { toast(tr("Sicherung importiert", "Backup imported")) }
                        .onFailure { failure = tr("Import fehlgeschlagen: ", "Import failed: ") + (it.localizedMessage ?: it.javaClass.simpleName) }
                }) { Text(tr("Importieren", "Import")) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(tr("Abbrechen", "Cancel")) } }
        )
    }

    return BackupActions(
        export = {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(Date())
            exportLauncher.launch("gymtracker-backup-$date.json")
        },
        // */*: manche Dateimanager kennzeichnen .json nicht als application/json
        import = { importLauncher.launch(arrayOf("*/*")) }
    )
}
