package com.example.gymtracker

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding

// ---------- Eingabe-Hinweis pro Gerät (Roadmap 75) ----------
// Kleine graue Zeile über den Feldern kg/Wdh. in SetInput: welches Gewicht eingetragen wird (z. B. „Gewicht einer Hantel“).
// Nur bis die Übung HINT_UNTIL_SETS Arbeitssätze hat – danach weiß man es (ergibt sich aus den Sätzen, nichts gespeichert).
// Web: inputHint in exercise.js.

const val HINT_UNTIL_SETS = 3

/** Grundübungen, bei denen nur die Scheiben zählen (Schlitten nicht) */
private val PLATES_ONLY = setOf("Beinpresse", "Hackenschmidt-Kniebeugen")

/** Hinweis-Text für die Übung, null = keiner (Cardio, Zeitübung, unbekanntes Gerät) */
fun inputHint(store: GymStore, exercise: String): String? {
    if (store.groupOf(exercise).isCardio || isTimed(exercise)) return null
    val base = CATALOG.firstOrNull { it.name.equals(exercise, ignoreCase = true) }?.base
    val text = if (base in PLATES_ONLY) tr("Nur die Scheiben, Schlitten nicht mitzählen", "Plates only, don't count the sled")
    else when (equipmentOf(exercise)) {
        Equipment.KURZHANTEL -> tr("Gewicht einer Hantel", "Weight of one dumbbell")
        Equipment.LANGHANTEL -> (if (isLb) "45 lbs" else "20 kg").let {
            tr("Gesamtgewicht inkl. Stange (meist $it)", "Total weight incl. bar (usually $it)")
        }
        Equipment.MASCHINE -> tr("Wie auf dem Gerät angezeigt", "As shown on the machine")
        Equipment.KABEL -> tr("Gewicht am Stapel", "Weight on the stack")
        Equipment.KETTLEBELL -> tr("Gewicht einer Kettlebell", "Weight of one kettlebell")
        Equipment.KOERPER -> tr("Nur Zusatzgewicht – 0 = ohne", "Added weight only – 0 = none")
        Equipment.BAND -> tr("Gewicht leer lassen oder 0 – Stärke gern als Notiz", "Leave weight empty or 0 – note the band strength if you like")
        Equipment.CARDIO_GERAET, null -> null
    }
    // einseitige Varianten („…, einarmig“ / „…, einbeinig“)
    val oneSided = exercise.contains("einarmig") || exercise.contains("einbeinig")
    val side = tr("Wdh. pro Seite", "reps per side")
    return when {
        text != null && oneSided -> "$text · $side"
        oneSided -> side
        else -> text
    }
}

/** Die graue Zeile über den Eingabefeldern; verschwindet ab 3 Arbeitssätzen der Übung */
@Composable
fun InputHintLine(store: GymStore, exercise: String) {
    if (store.setsOf(exercise).count { it.isWork } >= HINT_UNTIL_SETS) return
    val hint = inputHint(store, exercise) ?: return
    Text(
        "ⓘ $hint", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
    )
}
