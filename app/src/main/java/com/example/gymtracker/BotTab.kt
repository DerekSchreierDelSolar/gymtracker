package com.example.gymtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/**
 * „Fragen“ als eigener Bildschirm (Knopf in der Navigationsleiste, Wiki). Unten dieselbe Navigationsleiste
 * wie auf der Startseite (`onTab` = zu diesem Tab wechseln), bei offener Tastatur ausgeblendet.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BotScreen(
    store: GymStore,
    onBack: () -> Unit,
    onOpenWorkout: (Long) -> Unit = {},
    onTab: (Int) -> Unit = {},
    /** Leiste „Training läuft“ (minimiertes Training) – über der Navigationsleiste */
    trainingBar: (@Composable () -> Unit)? = null
) {
    // Zuletzt trainierte Übung (Grundübung mit Wiki-Eintrag) → erster Vorschlag „Wie mache ich …?“
    val recent = store.sets.maxByOrNull { it.time }?.exercise
        ?.let { ex -> catalogOf(ex)?.base }
        ?.takeIf { Wiki.entries.containsKey(it) }
        ?.let { baseName(it) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Fragen", "Ask"), fontWeight = FontWeight.Bold) },
                actions = {
                    if (Bot.history.size > 1) {
                        val label = tr("Zur letzten Antwort", "Latest answer")
                        IconButton(onClick = { scope.launch { list.animateScrollToItem(Bot.history.lastIndex) } },
                            modifier = Modifier.semantics { contentDescription = label }) {
                            AppIcon(Ico.CHEVRON, Modifier.rotate(90f).size(24.dp))
                        }
                    }
                },
                navigationIcon = { IconAction(Ico.BACK, onClick = onBack) }
            )
        },
        bottomBar = {
            if (!WindowInsets.isImeVisible) Column {
                trainingBar?.invoke()
                MainNavBar(selected = -1, onSelect = { i -> if (i >= 0) onTab(i) })
            }
        }
    ) { padding ->
        // consumeWindowInsets: imePadding im Chat rechnet den schon belegten Platz unten nicht doppelt
        BotTab(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(), list, recent, store, onOpenWorkout)
    }
}

/**
 * Tab „Fragen“: Chat mit dem Bot
 * (Inhalt des Bildschirms BotScreen) (Bot.kt). Antworten mit Übungen zeigen Chips, die das Wiki-Blatt öffnen.
 * Unten Vorschläge der letzten Bot-Antwort und das Eingabefeld.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BotTab(modifier: Modifier, list: LazyListState, recent: String? = null, store: GymStore? = null, onOpenWorkout: (Long) -> Unit = {}) {
    // Für persönliche Antworten (Puls, Health-Connect-Status)
    Bot.store = store
    Bot.appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val messages = Bot.history
    if (messages.isEmpty()) messages.add(Bot.greeting(recent))
    var input by rememberSaveable { mutableStateOf("") }
    var wiki by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    LaunchedEffect(messages.size) {
        val question = messages.lastIndex - 1
        val showQuestion = messages.getOrNull(question)?.let { it.fromUser && it.text.length < 100 && !it.text.contains('\n') } == true
        list.scrollToItem(if (showQuestion) question else messages.lastIndex)
    }

    fun send(text: String) {
        if (text.isBlank()) return
        focus.clearFocus()
        Bot.ask(text)
        input = ""
    }

    Column(modifier.imePadding()) {
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(messages) { i, m ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (m.welcome && messages.size == 1) {
                        WikiPanel {
                            AppIcon(Ico.CHAT, tint = MaterialTheme.colorScheme.primary)
                            Text(tr("Wie kann ich dir helfen?", "How can I help?"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(m.text, style = MaterialTheme.typography.bodyMedium)
                        }
                        m.suggestions.forEachIndexed { index, question ->
                            WikiRow(question, null, { send(question) }, leading = {
                                AppIcon(if (index == 0) Ico.DUMBBELL else Ico.CHAT,
                                    Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
                            })
                        }
                    } else Bubble(m, onExercise = { focus.clearFocus(); wiki = it })
                    // Workout-Assistent: nur der letzte Schritt ist bedienbar
                    val active = i == messages.lastIndex
                    if (m.widget != null) Card(Modifier.fillMaxWidth()) {
                        Box(Modifier.padding(12.dp)) {
                            when (m.widget) {
                                BotWidget.MUSCLES -> WizardMuscleStep(active, onNext = { Bot.wizardMusclesDone() })
                                BotWidget.EQUIPMENT -> store?.let { WizardEquipmentStep(it, active, onCreate = { Bot.wizardCreate(it) }) }
                            }
                        }
                    }
                    m.workoutId?.let { id ->
                        Button(onClick = { onOpenWorkout(id) }) {
                            AppIcon(Ico.LIST, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Workout öffnen", "Open workout"))
                        }
                    }
                }
            }
        }
        // Vorschläge der letzten Antwort
        val suggestions = messages.lastOrNull()?.takeUnless { it.welcome }?.suggestions.orEmpty()
        if (suggestions.isNotEmpty()) Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            suggestions.forEach { s -> SuggestionChip(onClick = { send(s) }, label = { Text(s) }) }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(tr("Frag mich etwas …", "Ask me something …")) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) }),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            val sendLabel = tr("Senden", "Send")
            FilledIconButton(onClick = { send(input) }, enabled = input.isNotBlank(), modifier = Modifier.size(52.dp).semantics { contentDescription = sendLabel }) {
                AppIcon(Ico.SEND)
            }
        }
    }
    wiki?.let { WikiSheet(it) { wiki = null } }
}

private val answerBullet = Regex("""^(\d+\.|[•✓⚠]) (.+)$""")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bubble(m: BotMessage, onExercise: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (m.fromUser) {
        Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.End) {
            Text(m.text, style = MaterialTheme.typography.bodyLarge, color = colors.onPrimary,
                modifier = Modifier.background(colors.primary, RoundedCornerShape(20.dp, 20.dp, 5.dp, 20.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp))
        }
        return
    }

    var open by rememberSaveable { mutableStateOf(false) }
    val linked = m.article != null || m.supplement != null || m.muscle != null || m.groups.isNotEmpty()
    Surface(color = colors.surfaceContainerHigh, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (linked) {
                val lines = m.text.lines()
                Text(lines.first(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val exercise = if (m.muscle == null) m.groups.singleOrNull()?.second?.singleOrNull() else null
                when {
                    m.muscle != null -> WikiLink(muscleLabel(m.muscle)) { open = true }
                    m.article != null || m.supplement != null -> WikiLink { open = true }
                    exercise != null -> WikiLink { onExercise(exercise) }
                }
                lines.drop(1).forEach { line ->
                    val match = answerBullet.matchEntire(line)
                    when {
                        line.isBlank() -> Spacer(Modifier.height(2.dp))
                        match != null -> {
                            val (marker, text) = match.destructured
                            WikiLine(marker.removeSuffix("."), text, if (marker == "⚠") colors.error else colors.primary)
                        }
                        line.endsWith(":") -> Text(line, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        else -> Text(line, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            } else Text(m.text, style = MaterialTheme.typography.bodyLarge)

            for ((title, bases) in m.groups) {
                if (m.muscle != null || m.groups.size > 1 || bases.size > 1) {
                    WikiGroup(title, bases.size)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        bases.forEach { b ->
                            AssistChip(onClick = { onExercise(b) }, label = { Text(baseName(b)) },
                                trailingIcon = { AppIcon(Ico.CHEVRON, Modifier.size(14.dp)) })
                        }
                    }
                }
            }
        }
    }
    if (open) when {
        m.article != null -> KnowledgeSheet(m.article) { open = false }
        m.supplement != null -> SupplementSheet(m.supplement) { open = false }
        m.muscle != null -> MuscleSheet(m.muscle) { open = false }
    }
}

@Composable
private fun WikiLink(title: String? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, color = colors.primaryContainer, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppIcon(Ico.BOOK, Modifier.size(20.dp))
            Text(tr("Im Wiki öffnen", "Open in wiki") + (title?.let { " · $it" } ?: ""), Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge)
            AppIcon(Ico.CHEVRON, Modifier.size(16.dp))
        }
    }
}
