package com.example.gymtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** Eingabeformulare behalten ihre eigene Scroll- und Tastatursteuerung. */
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
    symbol: Ico? = null,
    destructive: Boolean = false,
    scrollMessage: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismissRequest, properties = properties, modifier = modifier,
        shape = RoundedCornerShape(24.dp), containerColor = colors.surfaceContainerHigh,
        icon = icon, confirmButton = confirmButton, dismissButton = dismissButton,
        title = title?.let { heading -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (symbol != null) {
                    val tint = if (destructive) colors.error else colors.primary
                    AppIcon(symbol, Modifier.background(tint.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        .padding(9.dp).size(21.dp), tint)
                }
                ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) { heading() }
            }
        } },
        text = text?.let { body -> {
            if (scrollMessage) Column(Modifier.verticalScroll(rememberScrollState())) { body() } else body()
        } }
    )
}

@Composable
fun DangerButton(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        content = content)
}

/** Gemeinsame Hinweise in Listen und Formularen. */
@Composable
fun StatusNotice(message: String, symbol: Ico = Ico.SEARCH, error: Boolean = false, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val accent = if (error) colors.error else colors.primary
    Row(modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
        .background(if (error) colors.errorContainer else colors.surfaceContainer, RoundedCornerShape(18.dp))
        .padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon(symbol, Modifier.background(accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(9.dp).size(20.dp), if (error) colors.onErrorContainer else accent)
        Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = if (error) colors.onErrorContainer else colors.onSurface)
    }
}
