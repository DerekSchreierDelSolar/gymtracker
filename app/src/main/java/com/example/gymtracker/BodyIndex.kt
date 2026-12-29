package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.abs
import kotlin.math.pow

// ---------- BMI + FFMI (Roadmap 94) und Δ zur vorherigen Messung (Roadmap 93) ----------
// Zeile „BMI 24,1 · FFMI 21,3 ⓘ“ in der Gewichtskarte im Tab Körper (braucht die Größe im Profil; FFMI zusätzlich einen
// Körperfett-Wert der letzten FFMI_FAT_DAYS Tage). Bewusst ohne Bewertung/Rot – Einordnung nur im ⓘ-Dialog.
// Web: bodyIndex / bodyIndexLine / fmtDelta / previousDeltaText in measures.js.

const val FFMI_FAT_DAYS = 30

data class BodyIndex(val bmi: Double, val ffmi: Double?, val fatPct: Double?)

fun bmiOf(kg: Double, heightCm: Int): Double = kg / (heightCm / 100.0).pow(2)

/** Normierter FFMI: fettfreie Masse / m² + 6,1 × (1,8 − m) */
fun ffmiOf(kg: Double, heightCm: Int, fatPct: Double): Double {
    val m = heightCm / 100.0
    return kg * (1 - fatPct / 100) / m.pow(2) + 6.1 * (1.8 - m)
}

/** Aus letztem Gewicht, Größe (Profil) und Körperfett (≤ 30 Tage); null ohne Gewicht oder Größe */
fun bodyIndex(store: GymStore): BodyIndex? {
    val kg = store.weights.lastOrNull()?.kg ?: return null
    val height = store.profile.heightCm ?: return null
    val fat = store.measures.lastOrNull { it.type == MeasureType.BODYFAT }
        ?.takeIf { nowMs() - it.time <= FFMI_FAT_DAYS * 86_400_000L }?.value
    return BodyIndex(bmiOf(kg, height), fat?.let { ffmiOf(kg, height, it) }, fat)
}

/** „+0,4 cm“ / „±0 cm“: Vorzeichen nach dem Runden; `fmt` formatiert den Betrag samt Einheit (Gewicht: fmtKg wegen lbs) */
fun fmtDelta(diff: Double, fmt: (Double) -> String): String {
    val r = Math.round(abs(diff) * 10) / 10.0
    return (if (r == 0.0) "±" else if (diff > 0) "+" else "−") + fmt(r)
}

/** „−0,2 kg zur vorherigen Messung (02.12.2026)“ – erst ab 3 Werten, bei 2 steht dasselbe schon in „seit …“ */
fun previousDeltaText(values: List<Pair<Long, Double>>, fmt: (Double) -> String): String? {
    if (values.size < 3) return null
    val (prevTime, prev) = values[values.size - 2]
    val d = fmtDelta(values.last().second - prev, fmt)
    return tr("$d zur vorherigen Messung (${fmtDate(prevTime)})", "$d vs. previous entry (${fmtDate(prevTime)})")
}

@Composable
fun BodyIndexLine(store: GymStore) {
    var info by remember { mutableStateOf(false) }
    if (store.weights.isEmpty()) return
    val idx = bodyIndex(store)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                idx == null -> tr("BMI/FFMI: Größe unter Einstellungen → Profil eintragen", "BMI/FFMI: add your height under Settings → Profile")
                idx.ffmi == null -> "BMI ${fmtW(round1(idx.bmi))} · " + tr("FFMI braucht einen Körperfett-Wert", "FFMI needs a body fat value")
                else -> "BMI ${fmtW(round1(idx.bmi))} · FFMI ${fmtW(round1(idx.ffmi))}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        IconAction(Ico.INFO, onClick = { info = true }, tint = MaterialTheme.colorScheme.primary)
    }
    if (info) AppDialog(
        symbol = Ico.INFO,
        onDismissRequest = { info = false },
        title = { Text("BMI & FFMI") },
        text = { Text(bodyIndexInfo()) },
        confirmButton = { Button(onClick = { info = false }) { Text("OK") } }
    )
}

private fun round1(v: Double) = Math.round(v * 10) / 10.0

fun bodyIndexInfo(): String = listOf(
    tr("BMI = Gewicht ÷ Größe². Er unterscheidet nicht zwischen Muskeln und Fett – mit viel Muskulatur ist er schnell „hoch“, ohne dass das etwas Schlechtes bedeutet.",
        "BMI = weight ÷ height². It doesn't distinguish muscle from fat – with a lot of muscle it quickly looks \"high\" without that meaning anything bad."),
    tr("FFMI = fettfreie Masse ÷ Größe² (auf 1,80 m normiert). Er zeigt, wie viel Muskulatur du im Verhältnis zur Größe hast. Grobe Einordnung für Männer: ~18–20 durchschnittlich trainiert, 20–22 gut trainiert, 22–25 sehr gut trainiert; bei Frauen etwa 3 Punkte weniger.",
        "FFMI = fat-free mass ÷ height² (normalised to 1.80 m). It shows how much muscle you carry relative to your height. Rough guide for men: ~18–20 average trained, 20–22 well trained, 22–25 very well trained; for women about 3 points lower."),
    tr("Größe kommt aus dem Profil (Einstellungen), Körperfett aus den Körpermaßen bzw. Health Connect (höchstens 30 Tage alt).",
        "Height comes from your profile (Settings), body fat from body measurements or Health Connect (at most 30 days old).")
).joinToString("\n\n")
