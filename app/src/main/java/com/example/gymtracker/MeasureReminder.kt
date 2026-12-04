package com.example.gymtracker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// ---------- Erinnerung „Körpermaße aktualisieren“ (Roadmap 40, nur Android) ----------
// Läuft über den täglichen Wecker der Trainings-Erinnerung (Reminder in Plan.kt, gleiche Uhrzeit): ist die letzte Messung
// (store.measures) mindestens N Wochen her und kam seit N Wochen keine Maß-Erinnerung, gibt es eine Benachrichtigung.
// Nur wenn es schon eine Messung gibt. Einstellungen in SharedPreferences „reminder“ (gerätegebunden, nicht im Export).

object MeasureReminder {
    private const val PREFS = "reminder"
    private const val CHANNEL = "measure_reminder"
    const val DEFAULT_WEEKS = 4
    val WEEK_RANGE = 1..12

    fun enabled(context: Context) = prefs(context).getBoolean("measureOn", false)
    fun weeks(context: Context) = prefs(context).getInt("measureWeeks", DEFAULT_WEEKS)

    fun set(context: Context, on: Boolean, weeks: Int) {
        prefs(context).edit().putBoolean("measureOn", on).putInt("measureWeeks", weeks.coerceIn(WEEK_RANGE)).apply()
        Reminder.schedule(context) // täglicher Wecker läuft, solange eine der beiden Erinnerungen an ist
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Letzte Messung (beliebiges Maß), null = noch keine */
    fun lastMeasure(store: GymStore): Long? = store.measures.maxOfOrNull { it.time }

    /** Fällig: an, Messung vorhanden, ≥ N Wochen her und seit N Wochen nicht erinnert */
    fun due(context: Context, store: GymStore, now: Long = nowMs()): Boolean {
        if (!enabled(context) || store.isPaused) return false
        val last = lastMeasure(store) ?: return false
        val span = weeks(context) * 7L * 86_400_000
        val notified = prefs(context).getLong("measureNotified", 0L)
        return now - last >= span && now - notified >= span
    }

    /** Vom ReminderReceiver: bei Fälligkeit benachrichtigen und den Zeitpunkt merken */
    fun check(context: Context, store: GymStore) {
        if (!due(context, store)) return
        notify(context, store)
        prefs(context).edit().putLong("measureNotified", nowMs()).apply()
    }

    fun notify(context: Context, store: GymStore) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Erinnerung Körpermaße", "Body measurement reminder"), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, 2, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val since = lastMeasure(store)?.let { fmtDate(it) } ?: ""
        val text = tr("Letzte Messung am $since – kurz Taille & Co. messen, dann siehst du deinen Fortschritt (Tab „Körper“).",
            "Last measured on $since – take a quick waist & co. measurement to see your progress (\"Body\" tab).")
        @Suppress("DEPRECATION")
        val b = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, CHANNEL) else android.app.Notification.Builder(context)
        val n = b.setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(tr("📏 Zeit für neue Körpermaße", "📏 Time for new body measurements"))
            .setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(3, n) // 1 = Trainings-Erinnerung, 2 = Pause / laufendes Training (RestTimer)
    }
}

/** Abschnitt unter der Trainings-Erinnerung: Schalter + −/+ Wochen */
@Composable
fun MeasureReminderSettings(store: GymStore) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(MeasureReminder.enabled(context)) }
    var weeks by remember { mutableIntStateOf(MeasureReminder.weeks(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        on = granted
        MeasureReminder.set(context, granted, weeks)
    }
    fun enable(value: Boolean) {
        if (value && Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        on = value
        MeasureReminder.set(context, value, weeks)
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("📏 Körpermaße messen", "📏 Body measurements"), style = MaterialTheme.typography.titleSmall)
                val w = plural(weeks, tr("Woche", "week"), tr("Wochen", "weeks"))
                Text(
                    tr("Erinnert $w nach der letzten Messung (zur selben Uhrzeit).", "Reminds you $w after your last measurement (same time of day)."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = on, onCheckedChange = ::enable)
        }
        if (on) Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { weeks = (weeks - 1).coerceIn(MeasureReminder.WEEK_RANGE); MeasureReminder.set(context, on, weeks) },
                enabled = weeks > MeasureReminder.WEEK_RANGE.first) { Text("−") }
            Text(plural(weeks, tr("Woche", "week"), tr("Wochen", "weeks")), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { weeks = (weeks + 1).coerceIn(MeasureReminder.WEEK_RANGE); MeasureReminder.set(context, on, weeks) },
                enabled = weeks < MeasureReminder.WEEK_RANGE.last) { Text("+") }
        }
        if (on && MeasureReminder.lastMeasure(store) == null) Text(
            tr("Noch keine Messung – die Erinnerung startet nach deiner ersten (Tab „Körper“).",
                "No measurement yet – reminders start after your first one (\"Body\" tab)."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
