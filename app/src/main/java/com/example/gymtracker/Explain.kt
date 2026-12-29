package com.example.gymtracker

import androidx.compose.material3.Button

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

// ---------- Jede Kennzahl erklärbar (Roadmap 84) ----------
// Kennzahl antippen = kleiner Dialog mit 1–2 Sätzen: was die Zahl bedeutet und wie sie berechnet wird.
// Gilt für StatBox (Summary), WeekStat (Startseite), ReviewStat (Rückblick), Rekord/Zuwachs/1RM (Übung → Fortschritt).
// Die Kreise im Training sind ausgenommen (Antippen ändert dort die Pause). Web: explain.js (gleiche Texte).

/** Titel + Erklärung einer Kennzahl */
data class Explanation(val title: String, val text: String, /** Wissensartikel (Roadmap 43) → Knopf „Mehr dazu“ */ val more: String? = null)

/** Zeitraum, auf den sich eine Kennzahl bezieht – hängt einen passenden Satz an */
enum class ExplainScope { SESSION, WEEK, REVIEW_WEEK, REVIEW_MONTH }

object Explain {
    private fun scoped(title: String, text: String, scope: ExplainScope) = Explanation(title, text + when (scope) {
        ExplainScope.SESSION -> ""
        ExplainScope.WEEK -> " " + tr("Gezählt wird diese Woche ab Montag.", "Counted for this week since Monday.")
        ExplainScope.REVIEW_WEEK -> " " + tr("Darunter: Veränderung gegenüber der Woche davor.", "Below: change compared to the week before.")
        ExplainScope.REVIEW_MONTH -> " " + tr("Darunter: Veränderung gegenüber dem Monat davor.", "Below: change compared to the month before.")
    })

    fun duration() = Explanation(tr("Dauer", "Duration"),
        tr("Vom Start des Trainings bis „Beenden“.", "From starting the workout until \"Finish\"."))

    fun sets(scope: ExplainScope) = scoped(tr("Sätze", "Sets"),
        tr("Alle Arbeitssätze – Aufwärmsätze zählen nicht mit.", "All working sets – warm-up sets don't count."), scope)

    fun volume(scope: ExplainScope) = scoped(tr("Volumen", "Volume"),
        tr("Gewicht × Wiederholungen aller Arbeitssätze, ohne Aufwärmsätze. Cardio und Zeitübungen zählen nicht.",
            "Weight × reps of all working sets, without warm-ups. Cardio and timed exercises don't count."), scope)

    fun cardio() = Explanation(tr("Cardio", "Cardio"),
        tr("Minuten aller Cardio-Sätze in diesem Training.", "Minutes of all cardio sets in this workout."))

    fun avgRest() = Explanation(tr("Ø Pause", "Avg rest"),
        tr("Tatsächlicher Abstand zwischen zwei Sätzen derselben Übung. Übungswechsel, Supersätze, Cardio und Abstände unter 15 s oder über 10 min zählen nicht.",
            "Actual time between two sets of the same exercise. Switching exercises, supersets, cardio and gaps under 15 s or over 10 min don't count."))

    /**
     * Verbrauch: persönlich – sagt, womit gerechnet wurde (Puls, Profil oder Körpergewicht).
     * `fromHr` null = Summe mehrerer Trainings (Woche/Rückblick), dort je Training Puls oder MET.
     */
    fun kcal(store: GymStore, fromHr: Boolean?, at: Long, scope: ExplainScope): Explanation {
        val title = tr("Verbrauch", "Calories burned")
        if (fromHr == true) return Explanation(title,
            tr("Aus deinem Ø-Puls während des Trainings, mit Geschlecht, Alter und Gewicht (Keytel-Formel) – genauer als die MET-Schätzung.",
                "From your average heart rate during the workout, with sex, age and weight (Keytel formula) – more accurate than the MET estimate."))
        val kg = store.weightAt(at)
        val base = when {
            store.profile.isComplete -> tr("Geschätzt nach der MET-Methode: Intensität jeder Übung × Dauer × dein Grundumsatz aus dem Profil.",
                "Estimated with the MET method: intensity of each exercise × duration × your basal metabolic rate from the profile.")
            kg != null -> fmtKg(kg).let { w ->
                tr("Geschätzt nach der MET-Methode: Intensität jeder Übung × Dauer × dein Körpergewicht ($w). Mit vollständigem Profil (Einstellungen → Profil) wird es genauer.",
                    "Estimated with the MET method: intensity of each exercise × duration × your body weight ($w). A complete profile (Settings → Profile) makes it more accurate.")
            }
            else -> tr("Geschätzt nach der MET-Methode – dafür braucht die App dein Körpergewicht (Tab „Körper“).",
                "Estimated with the MET method – the app needs your body weight for this (\"Body\" tab).")
        }
        val sum = if (fromHr == null) " " + tr("Trainings mit Puls (❤) werden aus dem Puls berechnet.", "Workouts with heart rate (❤) are calculated from it.") else ""
        return scoped(title, base + sum, scope)
    }

    fun sessions(scope: ExplainScope) = scoped(tr("Einheiten", "Workouts"),
        tr("Trainings im Zeitraum. „an … Tagen“ erscheint, wenn du an einem Tag mehrmals trainiert hast.",
            "Workouts in this period. \"on … days\" shows when you trained more than once on a day."), scope)

    fun trainingTime(scope: ExplainScope) = scoped(tr("Trainingszeit", "Training time"),
        tr("Summe der Trainingsdauer – nur gestartete Workouts, einzeln eingetragene Sätze haben keine Dauer.",
            "Total workout duration – only started workouts, sets logged on their own have no duration."), scope)

    fun records() = Explanation(tr("Rekorde", "Records"),
        tr("Trainingstage, an denen du bei einer Übung dein bisher schwerstes Gewicht (bei Cardio/Zeitübungen die längste Zeit) übertroffen hast. Aufwärm- und Drop-Sätze zählen nicht.",
            "Training days on which you beat your heaviest weight so far for an exercise (longest time for cardio/timed exercises). Warm-up and drop sets don't count."))

    /** Rekord im Reiter Fortschritt – je nach Übungsart bzw. gewählter Kennzahl */
    fun progressRecord(cardio: Boolean, timed: Boolean, metric: String) = Explanation(tr("Rekord", "Record"), when {
        cardio -> tr("Meiste Cardio-Minuten an einem Trainingstag.", "Most cardio minutes on one training day.")
        timed -> tr("Längste Zeit am Stück.", "Longest hold in one go.")
        metric == "ORM" -> tr("Höchstes geschätztes 1RM eines Trainingstags.", "Highest estimated 1RM of a training day.")
        metric == "VOLUME" -> tr("Größtes Volumen (Gewicht × Wdh.) an einem Trainingstag.", "Largest volume (weight × reps) on one training day.")
        else -> tr("Schwerstes Gewicht eines Satzes – ohne Aufwärm- und Drop-Sätze.", "Heaviest weight of a set – without warm-up and drop sets.")
    })

    fun gain() = Explanation(tr("Zuwachs", "Gain"),
        tr("Unterschied zwischen deinem Rekord und dem Wert deines ersten Trainingstags dieser Übung.",
            "Difference between your record and the value of your first training day with this exercise."))

    fun compound(compound: Boolean) = if (compound) Explanation(tr("Grundübung", "Compound exercise"),
        tr("Bewegt mehrere Gelenke und trainiert mehrere große Muskeln zugleich – bringt am meisten für die Zeit und steht meist am Anfang des Trainings.",
            "Moves several joints and trains several large muscles at once – gives the most for your time and usually comes first in a workout."), "compound")
    else Explanation(tr("Isolationsübung", "Isolation exercise"),
        tr("Bewegt ein Gelenk und zielt auf einen Muskel – ergänzt die Grundübungen gezielt, meist gegen Ende des Trainings.",
            "Moves one joint and targets one muscle – adds focused work on top of compound exercises, usually towards the end of a workout."), "compound")

    fun oneRm() = Explanation(tr("Geschätztes 1RM", "Estimated 1RM"),
        tr("Gewicht, das du rechnerisch genau einmal schaffen würdest – geschätzt aus deinem besten Satz (Epley-Formel: Gewicht × (1 + Wdh. ÷ 30)).",
            "The weight you could theoretically lift exactly once – estimated from your best set (Epley formula: weight × (1 + reps ÷ 30))."))
}

/** Dialog zu einer Kennzahl; merkt sich, dass die Geste benutzt wurde (Hinweis im Summary verschwindet) */
@Composable
fun ExplainDialog(e: Explanation, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { Hints.used(Hints.STATS) }
    var more by remember { mutableStateOf(false) }
    if (more && e.more != null) { KnowledgeSheet(e.more, onDismiss = onDismiss); return }
    AppDialog(
        symbol = Ico.INFO, scrollMessage = true,
        onDismissRequest = onDismiss,
        title = { Text(e.title) },
        text = { Text(e.text) },
        confirmButton = { Button(onClick = onDismiss) { Text("OK") } },
        dismissButton = if (e.more != null && Knowledge.byId(e.more) != null) {
            { TextButton(onClick = { more = true }) { Text(tr("📚 Mehr dazu", "📚 Learn more")) } }
        } else null
    )
}
