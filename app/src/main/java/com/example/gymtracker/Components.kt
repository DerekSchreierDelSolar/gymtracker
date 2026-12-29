package com.example.gymtracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import java.text.SimpleDateFormat
import java.util.Date

/** Schmale Fenster und große Systemschrift brauchen mehr Platz pro Beschriftung. */
@Composable
fun compactLayout(): Boolean =
    LocalConfiguration.current.screenWidthDp < 360 * LocalDensity.current.fontScale.coerceAtLeast(1f)

@Composable
fun screenInset() = if (LocalConfiguration.current.screenWidthDp < 360) 12.dp else 16.dp

/** Überschrift einer Kategorie: farbiger Punkt + Name (Übungsliste und Katalog). */
@Composable
fun GroupHeader(group: MuscleGroup) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(group.color)
        )
        Spacer(Modifier.width(8.dp))
        Text(group.label, style = MaterialTheme.typography.titleMedium)
    }
}


// ---------- Diagramme (Trainingsübersicht & Körper) ----------

/** Überschrift + Inhalt in einer Karte – einheitlicher Rahmen für alle Diagramme. */
@Composable
fun ChartCard(title: String, subtitle: String? = null, colors: CardColors = CardDefaults.cardColors(), content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = colors) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/**
 * Waagerechte Balken (z. B. Volumen pro Übung). Eine Datenreihe → eine Farbe;
 * jede Zeile ist direkt beschriftet (Name links, Wert rechts), daher keine Legende nötig.
 * Gebaut aus normalen Layout-Bausteinen statt Canvas: Balkenlänge = Anteil am größten Wert.
 * `wide` = Name + Wert über dem Balken in voller Breite (für lange Übungsnamen, sonst abgeschnitten).
 */
@Composable
fun HorizontalBars(items: List<Pair<String, Double>>, wide: Boolean = false, format: (Double) -> String) {
    val max = items.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: return
    val barColor = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    if (wide) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items.forEach { (label, value) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(format(value), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp))
                    }
                    Box(
                        Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(4.dp)).background(track)
                    ) {
                        Box(
                            Modifier.fillMaxHeight()
                                .fillMaxWidth((value / max).toFloat().coerceIn(0.02f, 1f))
                                .clip(RoundedCornerShape(4.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (label, value) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(104.dp)
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(track)
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((value / max).toFloat().coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor)
                    )
                }
                Text(
                    format(value),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(72.dp)
                )
            }
        }
    }
}

/**
 * Senkrechte Säulen über die Zeit (z. B. Volumen der letzten Trainings).
 * Die letzte Säule (= aktuelles Training) ist in voller Akzentfarbe, die älteren gedämpft.
 * Oben rechts steht der Wert der gewählten Säule mit Bezeichnung („Diese Woche: …“ bzw. „KW 47: …“),
 * sonst sähe es so aus, als gehöre die Zahl zur höchsten Säule. Säule antippen = auswählen,
 * erneut antippen = zurück zur aktuellen. Web: historyBars (ui.js).
 */
@Composable
fun HistoryBars(values: List<Double>, labels: List<String>, currentLabel: String, format: (Double) -> String) {
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: return
    // remember(values): bei neuen Daten (z. B. Umschalten Volumen/kcal) wieder die aktuelle Säule
    var selected by remember(values) { mutableIntStateOf(values.lastIndex) }
    val strong = MaterialTheme.colorScheme.primary
    // Gedämpfte Farbe deckend mischen (statt halbtransparent), damit nichts durchscheint
    val muted = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
        .compositeOver(MaterialTheme.colorScheme.surfaceContainerHighest)
    val grid = MaterialTheme.colorScheme.outlineVariant
    // Nur oben abgerundet: die Säule steht auf der Grundlinie
    val barShape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
    fun week(i: Int) = if (i == values.lastIndex) currentLabel else labels[i]
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(week(selected), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(format(values[selected]), style = MaterialTheme.typography.titleLarge, color = strong)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(tr("Max.", "Max.") + " · " + labels[values.indexOf(max)], style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(format(max), style = MaterialTheme.typography.titleSmall)
            }
        }
        Row(Modifier.fillMaxWidth().height(116.dp).drawBehind {
            for (step in 0..2) {
                val y = size.height * step / 3
                drawLine(grid.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
        }) {
            values.forEachIndexed { i, v ->
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .semantics { contentDescription = week(i) + ": " + format(v) }
                        .clickable { selected = if (selected == i) values.lastIndex else i },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    if (v > 0) Box(
                        Modifier.fillMaxWidth(0.65f).fillMaxHeight((v / max).toFloat().coerceIn(0.01f, 1f))
                            .clip(barShape).background(if (i == selected) strong else muted)
                    )
                }
            }
        }
        // Dezente Grundlinie
        HorizontalDivider(color = grid)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                Text(
                    label, style = MaterialTheme.typography.labelSmall,
                    color = if (i == selected) strong else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).background(
                        if (i == selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                        MaterialTheme.shapes.extraSmall
                    ).padding(vertical = 3.dp)
                )
            }
        }
    }
}

/** Kalenderwoche nach ISO 8601 (Woche beginnt Montag, KW 1 = Woche mit dem ersten Donnerstag): „KW 47“ bzw. „W47“. */
fun fmtWeek(t: Long): String {
    val c = nowCal().apply {
        firstDayOfWeek = java.util.Calendar.MONDAY
        minimalDaysInFirstWeek = 4
        timeInMillis = t
    }
    val w = c.get(java.util.Calendar.WEEK_OF_YEAR)
    return tr("KW $w", "W$w")
}

/** Kurzes Datum für Achsen-Beschriftungen („18.11.“ bzw. „18/11“). */
fun fmtShortDate(t: Long): String =
    SimpleDateFormat(if (isGerman) "dd.MM." else if (dateDots) "dd.MM" else "dd/MM", appLocale()).format(Date(t))

// ---------- Diagramm ----------

@Composable
fun ProgressChart(values: List<Double>, title: String, unit: String, colors: CardColors = CardDefaults.cardColors(),
                  periodLabel: (Int) -> String) {
    var selected by remember(title, values) { mutableIntStateOf(values.lastIndex) }
    ChartCard(title, subtitle = "${fmtW(values.min())} – ${fmtW(values.max())} $unit", colors = colors) {
        LineChart(values, unit, onTapPoint = { selected = it }, selectedIndex = selected,
            headline = periodLabel(selected) + " · " + fmtW(values[selected]) + " " + unit)
    }
}

/**
 * Liniendiagramm: 2 dp Linie, kleine Punkte mit Hintergrund-Ring, dezente Hilfslinien.
 * Links die Werte der drei Hilfslinien (Achse), oben rechts der letzte (aktuelle) Wert.
 * onTapPoint: Antippen wählt den nächstgelegenen Punkt (Index); dann reicht auch ein einzelner Punkt.
 */
@Composable
fun LineChart(values: List<Double>, unit: String, onTapPoint: ((Int) -> Unit)? = null, headline: String? = null, dots: Boolean = true, selectedIndex: Int = values.lastIndex) {
    if (values.size < (if (onTapPoint != null) 1 else 2)) return
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest
    val min = values.min()
    val max = values.max()
    // Etwas Luft oben/unten, damit eine fast flache Linie nicht am Rand klebt
    val span = (max - min).takeIf { it > 0 } ?: 1.0
    val lo = min - span * 0.1
    val hi = max + span * 0.1
    Column {
        Text(
            headline ?: "${fmtW(values.last())} $unit",   // Standard: letzter Wert (z. B. aktuelles Gewicht)
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.End)
        )
        Row(Modifier.height(140.dp).padding(vertical = 8.dp)) {
            // Achse: Werte auf Höhe der Hilfslinien (oben, Mitte, unten)
            Column(
                Modifier.fillMaxHeight().padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                listOf(hi, (hi + lo) / 2, lo).forEach {
                    Text(fmtW(Math.round(it * 10) / 10.0), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val tap = rememberUpdatedState(onTapPoint)
            val n = values.size
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (onTapPoint == null) Modifier else Modifier.pointerInput(n) {
                        // nächster Punkt in x-Richtung (gleiche Abstände wie beim Zeichnen)
                        detectTapGestures { pos ->
                            val pad = 6.dp.toPx()
                            val i = if (n == 1) 0 else Math.round((pos.x - pad) / ((size.width - 2 * pad) / (n - 1))).coerceIn(0, n - 1)
                            tap.value?.invoke(i)
                        }
                    })
            ) {
                val pad = 6.dp.toPx()
                val usableH = size.height - 2 * pad
                // Drei dezente horizontale Hilfslinien
                for (k in 0..2) {
                    val y = pad + usableH * k / 2f
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                val stepX = if (values.size > 1) (size.width - 2 * pad) / (values.size - 1) else 0f
                val points = values.mapIndexed { i, v ->
                    Offset(if (values.size > 1) pad + i * stepX else size.width / 2, (pad + usableH - (v - lo) / (hi - lo) * usableH).toFloat())
                }
                if (dots && points.size > 1) {
                    val baseline = size.height - pad
                    val area = Path().apply {
                        moveTo(points.first().x, baseline)
                        points.forEach { lineTo(it.x, it.y) }
                        lineTo(points.last().x, baseline)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.20f), color.copy(alpha = 0f))))
                }
                points.zipWithNext { a, b -> drawLine(color, a, b, 2.dp.toPx(), StrokeCap.Round) }
                if (dots) points.forEachIndexed { i, pt ->   // dots = false: nur Linie (viele Werte, z. B. Puls)
                    if (i == selectedIndex) return@forEachIndexed
                    val r = 3.5.dp.toPx()
                    drawCircle(surface, r + 2.dp.toPx(), pt) // Ring in Hintergrundfarbe trennt Punkt von Linie
                    drawCircle(color, r, pt)
                }
                if (dots) points.getOrNull(selectedIndex)?.let { pt ->
                    drawCircle(surface, 7.dp.toPx(), pt)
                    drawCircle(color, 5.dp.toPx(), pt)
                    drawCircle(surface, 2.dp.toPx(), pt)
                }
            }
        }
    }
}


/**
 * Schlanker Auswahl-Button für Reihen gleich breiter Optionen (Trainingstage, Zeitraum):
 * in einer Row mit Modifier.weight(1f) aufrufen → alle zusammen nutzen die volle Breite.
 */
@Composable
fun SegmentChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Kategorie als große Zeile (beim Hinzufügen von Übungen: erst Kategorie wählen, dann Übung).
 * total = Übungen der Kategorie, added = davon schon in der Liste bzw. im Workout.
 */
@Composable
fun CategoryRow(group: MuscleGroup, total: Int, added: Int, onClick: () -> Unit) {
    OverviewCard(
        icon = { MuscleIcon(group, Modifier.size(44.dp)) },
        title = group.label,
        subtitle = plural(total, tr("Übung", "exercise"), tr("Übungen", "exercises")) +
            (if (added > 0) tr(" · $added ausgewählt", " · $added selected") else ""),
        tint = group.color, accent = added > 0, onClick = onClick
    )
}

/** Emoji statt Symbol in einer OverviewCard (Mahlzeiten, Lebensmittel-Kategorien) */
@Composable
fun EmojiIcon(emoji: String) {
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Text(emoji, style = MaterialTheme.typography.headlineSmall) }
}

/** Große Zeile einer Kategorie-Übersicht: Symbol, Titel, Unterzeile (accent = hervorgehoben), Pfeil; leicht eingefärbt mit tint */
@Composable
fun OverviewCard(icon: @Composable () -> Unit, title: String, subtitle: String, tint: androidx.compose.ui.graphics.Color, accent: Boolean = false, onClick: () -> Unit) {
    Card(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = tint.copy(alpha = 0.14f).compositeOver(MaterialTheme.colorScheme.surfaceContainerHighest)
        )
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AppIcon(Ico.CHEVRON, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
