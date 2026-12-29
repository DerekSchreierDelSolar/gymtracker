package com.example.gymtracker

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.MotionDurationScale
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// ---------- Feier im Summary (Roadmap Schritt 3, Peak-End-Regel) ----------
// Erfolge aus Achievements.kt groß oben, Konfetti + Vibration bei großen Erfolgen (nur direkt nach dem Training).
// Web: celebration.js (gleich).

/**
 * Karte „Erfolge“: der wichtigste Erfolg groß, die nächsten darunter, Rest aufklappbar.
 * `fresh` = direkt nach dem Training (Überschrift „Stark!“ statt neutral).
 */
@Composable
fun AchievementsCard(list: List<Achievement>, fresh: Boolean) {
    if (list.isEmpty()) return
    var all by rememberSaveable(list) { mutableStateOf(false) }
    val top = list.first()
    val head = remember(list) { headline(list) }
    val rest = list.drop(1)
    val shown = if (all) rest else rest.take(5)
    val colors = MaterialTheme.colorScheme
    val accent = if (top.big) colors.tertiaryContainer else colors.primaryContainer
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh)) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(accent, colors.surfaceContainerHigh)))
            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (fresh) Text(head, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(top.emoji, style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.background(colors.surface.copy(alpha = 0.65f), RoundedCornerShape(16.dp)).padding(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(top.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    top.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        if (shown.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                shown.forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(a.emoji, style = MaterialTheme.typography.titleMedium, modifier = Modifier
                            .background(if (a.big) accent else colors.surface, RoundedCornerShape(12.dp)).padding(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(a.title, style = MaterialTheme.typography.titleSmall)
                            a.detail?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (rest.size > 5) FilledTonalButton(onClick = { all = !all }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (all) tr("Weniger anzeigen", "Show less") else tr("+${rest.size - 5} weitere", "+${rest.size - 5} more"))
                }
            }
        }
    }
}

/** Kurze Überschrift je nach Anzahl großer Erfolge (zufällig aus wenigen Varianten, damit es nicht gleich klingt). */
private fun headline(list: List<Achievement>): String {
    val big = list.count { it.big }
    val pool = when {
        big >= 2 -> listOf(tr("Was für ein Training! 🔥", "What a workout! 🔥"), tr("Rekordverdächtig!", "Record-breaking!"))
        big == 1 -> listOf(tr("Stark gemacht!", "Well done!"), tr("Das hat sich gelohnt!", "That paid off!"))
        else -> listOf(tr("Gut gemacht!", "Nice work!"), tr("Wieder ein Schritt weiter", "Another step forward"), tr("Jedes Training zählt", "Every workout counts"))
    }
    return pool[Random.nextInt(pool.size)]
}

private data class Particle(
    val x: Float, val delay: Float, val speed: Float, val sway: Float, val phase: Float,
    val spin: Float, val w: Float, val h: Float, val color: Color
)

private val CONFETTI_COLORS = listOf(
    Color(0xFFFFC107), Color(0xFF4CAF50), Color(0xFF2196F3), Color(0xFFE91E63), Color(0xFF9C27B0), Color(0xFFFF5722), Color(0xFF7C83FD)
)

/**
 * Zwei seitliche Konfettiwellen (ca. 2,5 s), ohne Bibliothek: Canvas + Frame-Uhr.
 * Fängt keine Berührungen ab. `onEnd` wird nach dem Durchlauf aufgerufen.
 */
@Composable
fun ConfettiOverlay(modifier: Modifier = Modifier, onEnd: () -> Unit) {
    val particles = remember {
        List(76) { i ->
            Particle(
                x = if (i % 2 == 0) 0f else 1f, delay = (if (i < 44) 0f else 0.32f) + Random.nextFloat() * 0.16f,
                speed = 0.65f + Random.nextFloat() * 0.35f,
                sway = 0.04f + Random.nextFloat() * 0.28f, phase = Random.nextFloat() * 2 * PI.toFloat(),
                spin = (Random.nextFloat() - 0.5f) * 720f, w = 6f + Random.nextFloat() * 6f, h = 10f + Random.nextFloat() * 8f,
                color = CONFETTI_COLORS[Random.nextInt(CONFETTI_COLORS.size)]
            )
        }
    }
    var time by remember { mutableFloatStateOf(0f) } // Sekunden seit Start
    LaunchedEffect(Unit) {
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        if (scale == 0f) { onEnd(); return@LaunchedEffect }
        val start = withFrameNanos { it }
        while (time < 2.5f) time = (withFrameNanos { it } - start) / 1e9f / scale
        onEnd()
    }
    Canvas(modifier.fillMaxSize()) {
        val density = this.density
        particles.forEach { p ->
            val t = time - p.delay
            if (t <= 0f) return@forEach
            val u = t / 2f
            val y = (0.62f - 2.5f * p.speed * u + 2.8f * u * u) * size.height
            val drift = p.sway * (2f * u - u * u) + sin(p.phase + t * 5f) * 0.018f
            val x = (p.x + (1f - 2f * p.x) * drift) * size.width
            // Zur Bildschirmmitte hin ausblenden, damit längere Titel lesbar bleiben.
            val edge = (1.3f - kotlin.math.abs(drift) * 5f).coerceIn(0.15f, 1f)
            val alpha = ((1f - u) * 2.5f).coerceIn(0f, 0.9f) * edge
            if (y > size.height || alpha <= 0f) return@forEach
            rotate(p.spin * t, Offset(x, y)) {
                val width = p.w * density * (0.6f + 0.4f * sin(p.phase + t * 10f))
                drawRect(p.color.copy(alpha = alpha), Offset(x - width / 2, y - p.h * density / 2), Size(width, p.h * density))
            }
        }
    }
}

/** Kurzes Jubel-Vibrieren (dreimal kurz, einmal länger). */
fun celebrateVibration(context: Context) {
    val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    if (vibrator == null || !vibrator.hasVibrator()) return
    val pattern = longArrayOf(0, 40, 70, 40, 70, 40, 90, 160)
    if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
    else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(pattern, -1)
    }
}
