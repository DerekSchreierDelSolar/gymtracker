package com.example.gymtracker

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Was am Ende der Pause passiert (Roadmap 82); `sound`/`vibrate` = was davon an ist */
enum class RestAlertMode(val de: String, val en: String, val key: String, val sound: Boolean, val vibrate: Boolean) {
    BOTH("🔔📳 Beides", "🔔📳 Both", "both", true, true),
    VIBRATE("📳 Vibration", "📳 Vibration", "vibrate", false, true),
    SOUND("🔔 Ton", "🔔 Sound", "sound", true, false),
    SILENT("🔕 Lautlos", "🔕 Silent", "silent", false, false);

    val label: String get() = tr(de, en)
}

/**
 * Signal am Ende der Pause (Roadmap 82 + 57, nur Android): Ton und/oder Vibration bzw. lautlos, Ton wählbar.
 * Gerätegebunden in SharedPreferences `rest_alert` (Töne sind je Handy verschieden, nicht im Export).
 * Gilt in der App (RestTimerEffect spielt per [play], auch das kurze Vibrieren bei 3-2-1) und für „Pause vorbei“
 * im Hintergrund (RestTimer.done) – dort kommen Ton/Vibration aus einem passenden Benachrichtigungskanal
 * (`RestTimer.doneChannel`), weil Android Töne von Apps im Hintergrund stummschaltet („AudioHardening“).
 */
object RestAlert {
    private const val PREFS = "rest_alert"
    private var loaded = false

    /** Standard: nur Vibration (Wunsch des Nutzers) */
    var mode by mutableStateOf(RestAlertMode.VIBRATE)
        private set
    /** Gewählter Ton (content-URI als Text); null = Standard-Benachrichtigungston */
    var sound by mutableStateOf<String?>(null)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Lädt einmal (auch wenn der Wecker die App ohne Activity startet) */
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(context)
        mode = RestAlertMode.entries.firstOrNull { it.key == p.getString("mode", null) } ?: RestAlertMode.VIBRATE
        sound = p.getString("sound", null)
    }

    fun setMode(context: Context, m: RestAlertMode) {
        mode = m
        prefs(context).edit().putString("mode", m.key).apply()
    }

    fun setSound(context: Context, uri: Uri?) {
        // Auswahl „Standard“ = keine eigene Einstellung
        sound = uri?.takeIf { it != Settings.System.DEFAULT_NOTIFICATION_URI }?.toString()
        prefs(context).edit().apply { if (sound == null) remove("sound") else putString("sound", sound) }.apply()
    }

    private fun soundUri(): Uri = sound?.let(Uri::parse) ?: Settings.System.DEFAULT_NOTIFICATION_URI

    /** Name des gewählten Tons (z. B. „Pixel Ping“), „Standard“ ohne eigene Wahl */
    fun soundTitle(context: Context): String =
        if (sound == null) tr("Standard", "Default")
        else runCatching { RingtoneManager.getRingtone(context, soundUri())?.getTitle(context) }.getOrNull() ?: tr("Standard", "Default")

    /** Kurzes Vibrieren bei 3-2-1 nur, wenn Vibration an ist */
    fun countdownTick(context: Context) {
        load(context)
        if (mode.vibrate) tick(context)
    }

    /** Ende der Pause melden – Ton (respektiert den Lautlos-Modus des Handys) und/oder Vibration */
    fun play(context: Context) {
        load(context)
        if (mode.vibrate) vibrate(context)
        if (mode.sound) runCatching {
            RingtoneManager.getRingtone(context, soundUri())?.apply {
                if (Build.VERSION.SDK_INT >= 21) audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                play()
            }
        }
    }

}

/** Abschnitt auf der Unterseite Pausen-Timer: Signal am Ende + Ton wählen */
@Composable
fun RestAlertSettings() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RestAlert.load(context) }
    val mode = RestAlert.mode
    // Android-Auswahl der Benachrichtigungstöne (mit Vorhören), ohne Bibliothek
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI) ?: return@rememberLauncherForActivityResult
        RestAlert.setSound(context, uri)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text(tr("Am Ende der Pause", "When the rest ends"), style = MaterialTheme.typography.titleSmall)
        RestAlertMode.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { m -> SegmentChip(m.label, mode == m, { RestAlert.setMode(context, m) }, Modifier.weight(1f)) }
            }
        }
        if (mode.sound) {
            val title = remember(RestAlert.sound) { RestAlert.soundTitle(context) }
            OutlinedButton(
                onClick = {
                    pick.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, tr("Ton am Ende der Pause", "Sound when the rest ends"))
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                            RestAlert.sound?.let(Uri::parse) ?: Settings.System.DEFAULT_NOTIFICATION_URI)
                    })
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(tr("Ton: $title", "Sound: $title")) }
        }
        Text(
            tr("Gilt in der App und für die Meldung „Pause vorbei“, wenn die App im Hintergrund ist. Nur auf diesem Gerät gespeichert.",
                "Applies in the app and to the \"Rest over\" notification when the app is in the background. Saved on this device only."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
