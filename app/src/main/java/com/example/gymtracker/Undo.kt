package com.example.gymtracker

import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * „Gelöscht – Rückgängig“: statt Nachfrage-Dialog wird sofort gelöscht und 8 s lang eine Leiste
 * mit „Rückgängig“ gezeigt (wie Gmail). Global, damit die Leiste auch nach Bildschirmwechsel bleibt.
 * Aufruf: Undo.show("Satz gelöscht") { store.restoreSet(set) }
 */
object Undo {
    var message by mutableStateOf<String?>(null)
        private set
    /** Zähler, damit eine neue Meldung den 8-s-Timer neu startet */
    var version by mutableIntStateOf(0)
        private set
    private var action: (() -> Unit)? = null

    fun show(msg: String, undo: () -> Unit) {
        message = msg
        action = undo
        version++
    }

    fun undo() {
        action?.invoke()
        clear()
    }

    fun clear() {
        message = null
        action = null
    }
}

/** Leiste unten über allem (in MainActivity um GymApp gelegt). */
@Composable
fun BoxScope.UndoBar() {
    val msg = Undo.message ?: return
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        8000L, containsText = true, containsControls = true) ?: 8000L
    LaunchedEffect(Undo.version) {
        delay(timeout)
        Undo.clear()
    }
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.medium,
        shadowElevation = 6.dp,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .navigationBarsPadding().imePadding()
            .widthIn(max = 540.dp)
            .padding(start = 16.dp, end = 16.dp, bottom = if (WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0) 8.dp else 96.dp) // über Navigation und schwebendem Button
            .fillMaxWidth()
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(msg, Modifier.weight(1f).padding(vertical = 14.dp), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { Undo.undo() }) {
                Text(tr("Rückgängig", "Undo"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.inversePrimary)
            }
            val close = tr("Schließen", "Close")
            IconButton(onClick = { Undo.clear() }, modifier = Modifier.semantics {
                this.contentDescription = close
            }) { AppIcon(Ico.CLOSE, Modifier.size(18.dp)) }
        }
    }
}
