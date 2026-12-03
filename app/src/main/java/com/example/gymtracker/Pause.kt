package com.example.gymtracker

// Pause-Modus (Roadmap 88): „Ich pausiere gerade“ für Urlaub/Krankheit. Web: pause.js.
// Wochen, in denen an mindestens einem Tag eine Pause lief, sind Pausen-Wochen: Die Serie bricht dort nicht,
// wächst aber auch nicht (streakFrom in DashboardTab.kt), keine Trainings-Erinnerung, kein „verpasst“ im Kalender,
// die Wochenziel-Quote in „Über dich“ lässt sie weg. Ein Training (Satz oder Beenden) beendet die Pause automatisch.
// Gespeichert als JSON `pauses` = [{ from, to? }] (to fehlt = läuft noch), damit es auch rückwirkend gilt.

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Calendar

/** Eine Pause von `from` bis `to` (null = läuft noch). */
data class Pause(val from: Long, val to: Long? = null)

/** Laufende Pause oder null. */
val GymStore.activePause: Pause? get() = pauses.lastOrNull { it.to == null }
val GymStore.isPaused: Boolean get() = activePause != null

/** Montage aller Wochen, in denen an mindestens einem Tag eine Pause lief (laufende Pause bis `now`). */
fun pauseWeeks(store: GymStore, now: Long = nowMs()): Set<Long> {
    val out = mutableSetOf<Long>()
    store.pauses.forEach { p ->
        val end = p.to ?: now
        var w = startOfWeek(p.from)
        while (w <= end) {
            out += w
            w = nowCal().apply { timeInMillis = w; add(Calendar.DAY_OF_MONTH, 7) }.timeInMillis
        }
    }
    return out
}

/** Text unter der Wochenziel-Karte bzw. in den Einstellungen: „seit 22.12.2026“. */
fun pauseSince(p: Pause): String = tr("seit ${fmtDate(p.from)}", "since ${fmtDate(p.from)}")

/** Einstellungen → Training: Schalter „Pause-Modus“ (Zeile wie NavRow, rechts ein Schalter). */
@Composable
fun PauseRow(store: GymStore) {
    val p = store.activePause
    SwitchRow("⏸", tr("Pause-Modus", "Break mode"),
        if (p == null) tr("Aus – für Urlaub oder Krankheit", "Off – for holidays or illness")
        else tr("An ", "On ") + pauseSince(p) + tr(" · Serie bleibt", " · streak kept"),
        p != null) { if (p == null) store.startPause() else store.endPause() }
}

/** Einstellungs-Zeile wie NavRow, rechts ein Schalter (Pause-Modus, Sprüche). */
@Composable
fun SwitchRow(emoji: String, title: String, summary: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onToggle() }.padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(emoji, style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(36.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

/** Schalter im Wochenziel-Dialog (DashboardTab.kt). */
@Composable
fun PauseSwitch(store: GymStore) {
    Row(Modifier.fillMaxWidth().clickable { if (store.isPaused) store.endPause() else store.startPause() },
        verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Ich pausiere gerade (Urlaub, krank)", "I'm taking a break (holiday, sick)"), Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium)
        Switch(checked = store.isPaused, onCheckedChange = { if (it) store.startPause() else store.endPause() })
    }
}
