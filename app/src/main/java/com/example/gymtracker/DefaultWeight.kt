package com.example.gymtracker

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

// ---------- Standardgewicht pro Übung im Workout (optional) ----------
// Eingetragen beim Hinzufügen bzw. Bearbeiten (WorkoutExercisePage, Ziel-Dialog). Im Training steht es dann im
// Gewichtsfeld (SetInput) und der Knopf „Wie letztes Mal“ entfällt; ohne Eintrag bleibt alles wie gehabt.
// Gespeichert in Workout.defaultWeights (immer kg). Web: defaultWeightField in screens/workout.js.

/** Größtes erlaubtes Standardgewicht in kg (Schutz vor kaputten Dateien) */
const val MAX_DEFAULT_WEIGHT = 2000.0

/** Hat die Übung ein Gewichtsfeld? (nicht Cardio, nicht Zeitübungen mit Körpergewicht – wie SetInput) */
fun GymStore.hasWeightField(exercise: String): Boolean =
    !groupOf(exercise).isCardio && (!isTimed(exercise) || equipmentOf(exercise) != Equipment.KOERPER)

/** Eingegebener Text → kg; null = leer oder ungültig */
fun parseDefaultWeight(text: String): Double? = parseW(text.trim())?.takeIf { it in 0.0..MAX_DEFAULT_WEIGHT }

/** Eingabefeld „Standardgewicht (kg, optional)“; der Text gehört dem Aufrufer. */
@Composable
fun DefaultWeightField(text: String, onChange: (String) -> Unit) {
    val invalid = text.isNotBlank() && parseDefaultWeight(text) == null
    val unit = wUnit
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(tr("Standardgewicht ($unit, optional)", "Default weight ($unit, optional)")) },
        supportingText = {
            Text(
                if (invalid) tr("Bitte eine gültige Zahl eintragen.", "Please enter a valid number.")
                else tr("Steht im Training schon im Gewichtsfeld.", "Pre-filled in the weight field during workouts.")
            )
        },
        isError = invalid,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Feld für eine Übung, die schon im Workout ist: speichert bei jeder Änderung (leer/ungültig = kein Standardgewicht). */
@Composable
fun DefaultWeightEditor(store: GymStore, workout: Workout, name: String) {
    if (!store.hasWeightField(name)) return
    var text by remember(workout.id, name) { mutableStateOf(workout.defaultWeights[name]?.let(::fmtWU) ?: "") }
    DefaultWeightField(text) { text = it; store.setDefaultWeight(workout.id, name, parseDefaultWeight(it)) }
}
