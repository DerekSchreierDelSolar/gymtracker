package com.example.gymtracker

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.mutableIntStateOf

/**
 * Laufendes Training und Pausen-Timer als Benachrichtigung (nur Android):
 * - Training läuft, App im Hintergrund → „Training läuft · Workout“ mit mitlaufender Dauer und
 *   „Übung 3/6 · Bankdrücken“ (Roadmap 62, ID 2). In der App selbst nicht, dort gibt es die Trainingsleiste.
 * - Pause → dieselbe Benachrichtigung (ID 2) zeigt still den Countdown (das System zählt selbst herunter).
 * - Pause vorbei, App nicht sichtbar → kurz „Pause vorbei“ mit Ton/Vibration (ID 4, verschwindet von selbst),
 *   ID 2 zeigt wieder das Training.
 * Das Ende der Pause meldet ein exakter Wecker ([RestDoneReceiver]): Android friert Apps im Hintergrund nach
 * wenigen Sekunden ein, ein Handler oder Compose-Timer liefe dann nicht mehr.
 * Antippen öffnet das Training ([openRequests]). Ohne Benachrichtigungs-Erlaubnis (ab Android 13 nötig)
 * passiert einfach nichts – Timer und Training in der App laufen trotzdem.
 */
object RestTimer {
    private const val CH_RUNNING = "rest_running"
    private const val CH_DONE_PREFIX = "rest_done" // + Signal/Ton, siehe doneChannel()
    private const val CH_TRAINING = "training_running"
    private const val ID = 2       // Pause bzw. laufendes Training (1 = Trainings-Erinnerung, 3 = Maß-Erinnerung)
    private const val DONE_ID = 4  // „Pause vorbei“
    private const val DONE_VISIBLE_MS = 15_000L
    const val EXTRA_OPEN_TRAINING = "openTraining"

    /** Was die Trainings-Benachrichtigung zeigt; `start` in App-Uhr (nowMs) */
    data class TrainingNote(val title: String, val start: Long, val text: String)

    private var restEnd: Long? = null // echte Uhr; null = keine Pause läuft
    private var training: TrainingNote? = null

    /** Wird von MainActivity in onStart/onStop gesetzt. Startet der Wecker die App neu, ist sie nicht sichtbar. */
    @Volatile var appVisible = false

    /** Hochgezählt, wenn die Benachrichtigung angetippt wurde → GymApp öffnet das Training */
    val openRequests = mutableIntStateOf(0)

    private fun channels(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT < 26) return
        nm.createNotificationChannel(NotificationChannel(CH_RUNNING, tr("Pause läuft", "Rest running"), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_TRAINING, tr("Laufendes Training", "Workout in progress"), NotificationManager.IMPORTANCE_LOW))
    }

    /**
     * Kanal für „Pause vorbei“ passend zur Einstellung (RestAlert): Android spielt im Hintergrund nur den Ton
     * der Benachrichtigung (eigene Wiedergabe wird stummgeschaltet), und ab Android 8 lässt sich der Ton eines
     * Kanals nach dem Anlegen nicht mehr ändern → je Signal + Ton ein eigener Kanal, die übrigen werden gelöscht.
     */
    private fun doneChannel(context: Context, nm: NotificationManager): String {
        RestAlert.load(context)
        val mode = RestAlert.mode
        val sound = RestAlert.sound
        val id = CH_DONE_PREFIX + "_" + mode.key + (if (mode.sound && sound != null) "_" + Integer.toHexString(sound.hashCode()) else "")
        if (Build.VERSION.SDK_INT < 26) return id
        nm.notificationChannels.filter { it.id.startsWith(CH_DONE_PREFIX) && it.id != id }.forEach { nm.deleteNotificationChannel(it.id) }
        if (nm.getNotificationChannel(id) == null) {
            nm.createNotificationChannel(NotificationChannel(id, tr("Pause vorbei", "Rest over"), NotificationManager.IMPORTANCE_HIGH).apply {
                if (mode.sound) setSound(
                    sound?.let(android.net.Uri::parse) ?: android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                    android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                ) else setSound(null, null)
                enableVibration(mode.vibrate)
                if (mode.vibrate) vibrationPattern = longArrayOf(0, 300, 150, 300)
            })
        }
        return id
    }

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 1,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_TRAINING, true),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    @Suppress("DEPRECATION")
    private fun builder(context: Context, channel: String) =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channel) else Notification.Builder(context)

    private fun nm(context: Context) = context.getSystemService(NotificationManager::class.java)

    // ---------- Wecker fürs Pausen-Ende ----------

    private fun alarmIntent(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, RestDoneReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun scheduleAlarm(context: Context, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmIntent(context)
        runCatching {
            when {
                Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                Build.VERSION.SDK_INT >= 23 -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                else -> am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context))
    }

    // ---------- Training ----------

    /**
     * Stand des laufenden Trainings (null = keins). Von GymApp bei jeder Änderung aufgerufen;
     * ist die App gerade im Hintergrund und keine Pause läuft, wird die Anzeige sofort angepasst.
     */
    fun setTraining(context: Context, note: TrainingNote?) {
        if (note == training) return
        training = note
        saveNote(context.applicationContext, note)
        if (!appVisible && restEnd == null) showTraining(context.applicationContext)
    }

    // Stand dauerhaft (SharedPreferences `training` wie TrainingPrefs, gerätegebunden, nicht im Backup): Hat Android die
    // App im Hintergrund beendet, startet der Wecker am Pausen-Ende einen frischen Prozess – der zeigt damit wieder das Training.
    private const val NOTE_PREFS = "training"

    private fun saveNote(context: Context, note: TrainingNote?) {
        val p = context.getSharedPreferences(NOTE_PREFS, Context.MODE_PRIVATE).edit()
        if (note == null) p.remove("note")
        else p.putString("note", org.json.JSONObject().put("title", note.title).put("start", note.start).put("text", note.text).toString())
        p.apply()
    }

    private fun loadNote(context: Context): TrainingNote? = runCatching {
        val s = context.getSharedPreferences(NOTE_PREFS, Context.MODE_PRIVATE).getString("note", null) ?: return null
        val o = org.json.JSONObject(s)
        TrainingNote(o.getString("title"), o.getLong("start"), o.getString("text"))
    }.getOrNull()

    /** Trainings-Zeile anzeigen (bzw. entfernen, wenn kein Training läuft) */
    private fun showTraining(context: Context) {
        val nm = nm(context) ?: return
        val t = training ?: run { nm.cancel(ID); return }
        channels(nm)
        val b = builder(context, CH_TRAINING)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF4F46E5.toInt())
            .setContentTitle(tr("Training läuft · ${t.title}", "Workout in progress · ${t.title}"))
            .setContentText(t.text)
            .setStyle(Notification.BigTextStyle().bigText(t.text))
            .setWhen(t.start - clockOffset) // App-Uhr → echte Uhr des Chronometers
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(openApp(context))
        runCatching { nm.notify(ID, b.build()) }
    }

    /** App geht in den Hintergrund: Training anzeigen, sofern keine Pause läuft */
    fun onAppHidden(context: Context) {
        appVisible = false
        if (restEnd == null && training != null) showTraining(context.applicationContext)
    }

    /** App wieder sichtbar: Trainings-Zeile und „Pause vorbei“ braucht es nicht mehr (der Pausen-Countdown bleibt) */
    fun onAppVisible(context: Context) {
        appVisible = true
        val nm = nm(context) ?: return
        nm.cancel(DONE_ID)
        if (restEnd == null) nm.cancel(ID)
    }

    // ---------- Pause ----------

    /** Countdown bis `end` anzeigen und das Ende planen (ersetzt eine laufende Anzeige, z. B. nach +15 s). */
    fun show(context: Context, appEnd: Long, exercise: String) {
        val end = appEnd - clockOffset // App-Uhr (nowMs) → echte Uhr, die Chronometer und Wecker nutzen
        val nm = nm(context) ?: return
        channels(nm)
        nm.cancel(DONE_ID)
        restEnd = end
        scheduleAlarm(context.applicationContext, end)
        val b = builder(context, CH_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF4F46E5.toInt())
            .setContentTitle(tr("Pause", "Rest"))
            .setWhen(end)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(openApp(context))
        if (exercise.isNotBlank()) {
            val next = tr("Danach: ", "Next: ") + exName(exercise)
            b.setContentText(next).setStyle(Notification.BigTextStyle().bigText(next))
        }
        if (Build.VERSION.SDK_INT >= 24) b.setChronometerCountDown(true)
        // Sicherheitsnetz, falls der Wecker nicht kommt: Countdown verschwindet von selbst
        if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter((end - System.currentTimeMillis()).coerceAtLeast(1000))
        runCatching { nm.notify(ID, b.build()) }
    }

    /**
     * Pause zu Ende (vom Wecker bzw. aus RestTimerEffect – kommt also oft doppelt, nur einmal melden):
     * Countdown weg; im Hintergrund „Pause vorbei“ melden und wieder das Training zeigen.
     */
    fun done(context: Context) {
        val nm = nm(context) ?: return
        if (restEnd == null && training != null) return // schon gemeldet
        restEnd = null
        if (training == null) training = loadNote(context.applicationContext) // Prozess vom Wecker neu gestartet
        cancelAlarm(context.applicationContext)
        if (appVisible) { nm.cancel(ID); return }
        channels(nm)
        // Ton/Vibration laut Einstellung kommen aus dem Kanal (ab Android 8) bzw. den Defaults (davor)
        val mode = RestAlert.mode
        @Suppress("DEPRECATION")
        val b = builder(context, doneChannel(context, nm))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF16845B.toInt())
            .setContentTitle(tr("Pause vorbei 💪", "Rest over 💪"))
            .setContentText(tr("Weiter mit dem nächsten Satz.", "On to the next set."))
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_HIGH) // vor Android 8: oben einblenden
            .setContentIntent(openApp(context))
        if (Build.VERSION.SDK_INT < 26) {
            @Suppress("DEPRECATION")
            if (mode.sound) b.setSound(RestAlert.sound?.let(android.net.Uri::parse) ?: android.provider.Settings.System.DEFAULT_NOTIFICATION_URI)
            @Suppress("DEPRECATION")
            if (mode.vibrate) b.setVibrate(longArrayOf(0, 300, 150, 300))
        }
        if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter(DONE_VISIBLE_MS)
        runCatching { nm.notify(DONE_ID, b.build()) }
        showTraining(context.applicationContext) // ohne Training: Countdown entfernen
    }

    /** Pause übersprungen / Training beendet: Countdown weg; läuft das Training im Hintergrund weiter, wieder dessen Zeile */
    fun cancel(context: Context) {
        restEnd = null
        cancelAlarm(context.applicationContext)
        if (!appVisible && training != null) showTraining(context.applicationContext)
        else nm(context)?.cancel(ID)
    }
}

/** Wecker am Ende der Pause (RestTimer.show) – weckt auch eine eingefrorene oder beendete App */
class RestDoneReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = RestTimer.done(context)
}
