package com.example.gymtracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// ---------- Sicherheitshinweise pro Übung (Roadmap 44) ----------
// Optionales Feld "warning": [de, en] je Grundübung in assets/wiki/*.json (34 Übungen mit echtem Risiko: Wirbelsäule,
// Langhantel über/auf dem Körper, Schulter, Sprünge, olympische Übungen). Getrennt von den Technik-Tipps („Darauf achten“).
// Texte nicht fachlich geprüft – vor Veröffentlichung gegenlesen lassen. Web: safetyBox/safetyLine in wiki.js.

/** Farbig hinterlegter Kasten „⚠ Sicherheit“ (Wiki-Blatt, Info-Reiter, Übungsseite im Workout) */
@Composable
fun SafetyBox(text: String) {
    Card(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("⚠ Sicherheit", "⚠ Safety"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Zeile „⚠ Sicherheitshinweis“ im Training, nur bis die Übung HINT_UNTIL_SETS Arbeitssätze hat; antippen = Text */
@Composable
fun SafetyLine(store: GymStore, exercise: String) {
    val warning = wikiFor(exercise)?.warning ?: return
    if (store.setsOf(exercise).count { it.isWork } >= HINT_UNTIL_SETS) return
    var open by remember { mutableStateOf(false) }
    Text(
        tr("⚠ Sicherheitshinweis – antippen", "⚠ Safety note – tap to read"),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error,
        modifier = Modifier.clickable { open = true }.padding(vertical = 4.dp)
    )
    if (open) AppDialog(
        symbol = Ico.INFO, scrollMessage = true,
        onDismissRequest = { open = false },
        title = { Text(tr("⚠ Sicherheit", "⚠ Safety")) },
        text = { Text(warning.text) },
        confirmButton = { Button(onClick = { open = false }) { Text("OK") } }
    )
}
