package de.stressapp.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.stressapp.domain.Band
import de.stressapp.domain.DayBar
import de.stressapp.domain.MOOD_WORDS

private val Round = RoundedCornerShape(16.dp)
private val CardShape = RoundedCornerShape(20.dp)
private val colors @Composable get() = MaterialTheme.colorScheme
private val type @Composable get() = MaterialTheme.typography

/** Ab hier passen Beschriftungen nicht mehr nebeneinander und rücken untereinander. */
val largeFont @Composable get() = LocalDensity.current.fontScale >= 1.4f

/**
 * Gerüst der Übung: Inhalt oben, Knöpfe unten in Daumennähe. Bei großer Schrift scrollt alles
 * zusammen, damit nichts abgeschnitten wird.
 */
@Composable
fun Frame(
    modifier: Modifier = Modifier,
    actions: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing), Alignment.TopCenter) {
    val minHeight = maxHeight
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = 600.dp).heightIn(min = minHeight)
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), content = content)
        if (actions != null) Column(Modifier.fillMaxWidth().padding(top = 28.dp), Arrangement.spacedBy(10.dp), content = actions)
    }
}

/** Einer der vier Bereiche. Die Scrollposition merkt sich [App], sie bleibt beim Wechseln erhalten. */
@Composable
fun TabFrame(
    title: String,
    scroll: ScrollState,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    actions: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.weight(1f).verticalScroll(scroll).widthIn(max = 600.dp).fillMaxWidth().padding(20.dp, 12.dp, 20.dp, 24.dp), Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Heading(title)
                if (subtitle != null) Body(subtitle, muted = true)
            }
            trailing?.invoke()
        }
        content()
    }
    if (actions != null) Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(20.dp, 8.dp, 20.dp, 12.dp), Arrangement.spacedBy(8.dp), content = actions)
}

/**
 * Schritt in einem Ablauf: Schließen oben rechts, an der Kopfzeile nach unten wischen schließt auch.
 *
 * @param step Seite und Zahl der Seiten für den Fortschrittsbalken
 */
@Composable
fun FlowFrame(
    title: String,
    onClose: () -> Unit,
    step: Pair<Int, Int>? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var pull by remember { mutableFloatStateOf(0f) }
    val limit = with(LocalDensity.current) { 110.dp.toPx() }
    val drag = rememberDraggableState { pull = (pull + it).coerceAtLeast(0f) }
    Sheet(
        Modifier.graphicsLayer { translationY = pull },
        header = {
            Column(
                Modifier.draggable(drag, Orientation.Vertical, onDragStopped = {
                    if (pull > limit) onClose() else animate(pull, 0f) { value, _ -> pull = value }
                }).padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(36.dp, 4.dp).background(colors.outlineVariant, CircleShape))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) IconButton(onBack) { Icon(Icons.Back, "Zurück", tint = colors.onBackground) } else Spacer(Modifier.width(8.dp))
                    Text(title, Modifier.weight(1f), style = type.titleSmall, color = colors.onBackground)
                    IconButton(onClose) { Icon(Icons.Close, "Schließen", tint = colors.onBackground) }
                }
                if (step != null) Steps(step.first, step.second)
            }
        },
        actions = actions, content = content,
    )
}

@Composable
private fun Steps(current: Int, total: Int) = Row(
    Modifier.fillMaxWidth().padding(8.dp, 2.dp, 8.dp, 4.dp).clearAndSetSemantics { contentDescription = "Schritt $current von $total" }, Arrangement.spacedBy(4.dp),
) { repeat(total) { Box(Modifier.weight(1f).height(4.dp).background(if (it < current) colors.primary else colors.outlineVariant, CircleShape)) } }

/** Unterseite mit Zurück-Pfeil. */
@Composable
fun DetailFrame(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
    actions: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Sheet(
    header = {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Back, "Zurück", tint = colors.onBackground) }
            Text(title, Modifier.weight(1f), style = type.titleSmall, color = colors.onBackground)
            trailing?.invoke()
        }
    },
    actions = actions, content = content,
)

/** Die Knöpfe stehen fest unten. Bei großer Schrift scrollen sie mit, sonst bliebe kein Platz für den Inhalt. */
@Composable
private fun Sheet(modifier: Modifier = Modifier, header: @Composable () -> Unit, actions: @Composable (ColumnScope.() -> Unit)?, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally,
) {
    val fixed = !largeFont
    val buttons: @Composable () -> Unit = { if (actions != null) Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), content = actions) }
    Box(Modifier.widthIn(max = 600.dp).padding(horizontal = 8.dp)) { header() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = 600.dp).fillMaxWidth().padding(20.dp, 12.dp, 20.dp, 24.dp), Arrangement.spacedBy(20.dp)) {
        content()
        if (!fixed) buttons()
    }
    if (fixed && actions != null) Box(Modifier.widthIn(max = 600.dp).padding(20.dp, 12.dp)) { buttons() }
}

@Composable
fun Heading(text: String, over: String? = null, large: Boolean = false) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (over != null) Body(over, muted = true)
    Text(text, Modifier.semantics { heading() }, style = if (large) type.headlineLarge else type.headlineMedium, color = colors.onBackground)
}

@Composable
fun SubHeading(text: String) = Text(text, Modifier.semantics { heading() }, style = type.titleMedium, color = colors.onBackground)

@Composable
fun Body(text: String, modifier: Modifier = Modifier, muted: Boolean = false, large: Boolean = false, center: Boolean = false) = Text(
    text, modifier,
    style = if (large) type.bodyLarge else type.bodyMedium,
    color = if (muted) colors.onSurfaceVariant else colors.onBackground,
    textAlign = if (center) TextAlign.Center else null,
)

@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, big: Boolean = false, enabled: Boolean = true) = Button(
    onClick, modifier.fillMaxWidth().heightIn(min = if (big) 72.dp else 52.dp), enabled = enabled, shape = Round, contentPadding = PaddingValues(16.dp, 12.dp),
) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = if (big) type.titleLarge else type.labelLarge, textAlign = TextAlign.Center)
}

@Composable
fun LineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) = OutlinedButton(
    onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), shape = Round, border = BorderStroke(1.5.dp, colors.outline), contentPadding = PaddingValues(16.dp, 12.dp),
    colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.surface, contentColor = colors.primary),
) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = type.titleSmall, textAlign = TextAlign.Center)
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = TextButton(onClick, modifier.fillMaxWidth().heightIn(min = 48.dp)) {
    Text(text, style = type.titleSmall, textDecoration = TextDecoration.Underline, textAlign = TextAlign.Center)
}

@Composable
fun InfoCard(modifier: Modifier = Modifier, accent: Boolean = false, outlined: Boolean = false, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier.fillMaxWidth(), CardShape,
    color = if (outlined) colors.surface else if (accent) colors.tertiaryContainer else colors.surfaceContainer,
    contentColor = if (accent) colors.onTertiaryContainer else colors.onSurface,
    border = if (outlined) BorderStroke(1.5.dp, colors.outline) else null,
) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp), content = content) }

private val INK = Color(0xFF12282C)

/** Zahlen 0 bis 10, nach ruhig, angespannt und sehr hoch geordnet. Die Farben sind hell und dunkel gleich. */
@Composable
fun StressPad(onSelect: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    listOf(Triple("ruhig", 0..3, Color(0xFFCFE2DF)), Triple("angespannt", 4..6, Color(0xFFF8DCC8)), Triple("sehr hoch", 7..10, Color(0xFFF3B48B))).forEach { (word, numbers, color) ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(word, Modifier.padding(horizontal = 4.dp), style = type.titleSmall, color = colors.onBackground)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                numbers.forEach { n ->
                    Box(
                        Modifier.weight(1f).heightIn(min = 52.dp).clip(Round).background(color).clickable(role = Role.Button) { onSelect(n) }.semantics { contentDescription = "Stress $n von 10, $word" },
                        Alignment.Center,
                    ) { Text("$n", Modifier.clearAndSetSemantics {}, style = type.titleLarge, color = INK) }
                }
            }
        }
    }
}

@Composable
fun bandColor(stress: Int): Color = with(LocalPalette.current) { when (Band.of(stress)) { Band.LOW -> low; Band.MID -> mid; Band.HIGH -> high } }

@Composable
fun MoodRow(selected: Int?, onSelect: (Int) -> Unit) = if (largeFont) MoodList(selected, onSelect) else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), Arrangement.spacedBy(6.dp)) {
    MOOD_WORDS.forEachIndexed { i, label ->
        Choice(selected == i, { onSelect(i) }, "Stimmung $label", Modifier.weight(1f).fillMaxHeight().heightIn(min = 76.dp)) { color ->
            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.moods[i], null, Modifier.size(24.dp), tint = color)
                Text(label, style = type.labelMedium, color = color, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun MoodList(selected: Int?, onSelect: (Int) -> Unit) = Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
    MOOD_WORDS.forEachIndexed { i, label ->
        Choice(selected == i, { onSelect(i) }, "Stimmung $label", Modifier.fillMaxWidth().heightIn(min = 54.dp)) { color ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(Icons.moods[i], null, Modifier.size(28.dp), tint = color)
                Text(label, style = type.titleSmall, color = color)
            }
        }
    }
}

@Composable
private fun Choice(on: Boolean, onClick: () -> Unit, description: String, modifier: Modifier, content: @Composable (Color) -> Unit) = Box(
    modifier.clip(Round).background(if (on) colors.primary else colors.surface).border(1.5.dp, if (on) colors.primary else colors.outline, Round)
        .selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = description },
    Alignment.Center,
) { Box(Modifier.clearAndSetSemantics {}) { content(if (on) colors.onPrimary else colors.onSurface) } }

/** @param single nur eine Antwort gilt, TalkBack liest dann „Optionsfeld“ statt „Kästchen“ */
@Composable
fun Chips(options: List<String>, selected: Collection<String>, single: Boolean = false, onToggle: (String) -> Unit) = FlowRow(if (single) Modifier.selectableGroup() else Modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { option ->
        val on = option in selected
        val shape = RoundedCornerShape(24.dp)
        Row(
            Modifier.clip(shape).background(if (on) colors.primary else colors.surface).border(1.5.dp, if (on) colors.primary else colors.outline, shape)
                .then(if (single) Modifier.selectable(on, role = Role.RadioButton) { onToggle(option) } else Modifier.toggleable(on, role = Role.Checkbox) { onToggle(option) })
                .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            val color = if (on) colors.onPrimary else colors.onSurface
            if (on) Icon(Icons.Check, null, Modifier.size(18.dp), tint = color)
            Text(option, style = type.titleSmall, color = color)
        }
    }
}

/** Zwei Nebenwege nebeneinander, bei großer Schrift untereinander. */
@Composable
fun TwoLinks(first: Pair<String, () -> Unit>, second: Pair<String, () -> Unit>) = if (largeFont) {
    LinkButton(first.first, first.second)
    LinkButton(second.first, second.second)
} else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    LinkButton(first.first, first.second, Modifier.weight(1f))
    LinkButton(second.first, second.second, Modifier.weight(1f))
}

@Composable
fun Words(value: String, onChange: (String) -> Unit, label: String, hint: String = "", lines: Int = 5, readOnly: Boolean = false) = OutlinedTextField(
    value, onChange, readOnly = readOnly, modifier = Modifier.fillMaxWidth().semantics { if (hint.isNotEmpty()) contentDescription = label }, minLines = lines, shape = Round, textStyle = type.bodyLarge,
    label = if (hint.isEmpty()) ({ Text(label) }) else null, placeholder = if (hint.isEmpty()) null else ({ Text(hint, style = type.bodyLarge) }),
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
)

/** Zeile, die einen anderen Bildschirm öffnet. */
@Composable
fun LinkRow(title: String, detail: String, icon: ImageVector? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 72.dp).padding(vertical = 10.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    if (icon != null && !largeFont) Badge(icon)
    Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
        Text(title, style = type.titleMedium, color = colors.onBackground)
        Text(detail, style = type.bodySmall, color = colors.onSurfaceVariant)
    }
    Icon(Icons.Right, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
}

@Composable
fun NumberedStep(number: Int, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("$number.", Modifier.widthIn(min = with(LocalDensity.current) { 20.sp.toDp() }), style = type.titleMedium, color = colors.onSurfaceVariant)
    Text(text, Modifier.weight(1f), style = type.bodyLarge, color = colors.onBackground)
}

/** Die Abfragen von heute als Kreise. Für TalkBack gibt es einen Satz statt vieler Einzelteile. */
@Composable
fun DayCircles(bars: List<DayBar>, slot: Int?) {
    val shown = bars.takeLast(6)
    val spoken = shown.filter { it.stress != null }.joinToString(", ") { "${it.hour} Uhr ${it.stress}" }
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = if (spoken.isEmpty()) "Heute noch keine Einträge" else "Stress heute: $spoken" },
        Arrangement.spacedBy(4.dp),
    ) {
        shown.forEach { bar ->
            val now = bar.hour == slot
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                CappedFont(1.2f) {
                    val fill = bar.stress?.let { bandColor(it) }
                    Box(
                        Modifier.widthIn(max = 46.dp).fillMaxWidth().aspectRatio(1f).background(fill ?: Color.Transparent, CircleShape)
                            .border(if (now) 3.dp else 2.dp, if (now) colors.primary else fill ?: colors.outlineVariant, CircleShape),
                        Alignment.Center,
                    ) { Text(bar.stress?.toString() ?: if (now) "?" else "", style = type.titleMedium, color = colors.onBackground) }
                    Text(if (now) "jetzt" else "${bar.hour} Uhr", style = type.labelMedium, color = if (now) colors.onBackground else colors.onSurfaceVariant, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Für Beschriftungen, die sich die Breite teilen: Sie wachsen nur begrenzt mit der Systemschrift. */
@Composable
fun CappedFont(max: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(max)), content)
}

@Composable
fun HeroCard(content: @Composable ColumnScope.() -> Unit) = HeroTheme {
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(28.dp), color = colors.background) {
        Column(Modifier.padding(16.dp, 18.dp), Arrangement.spacedBy(12.dp), content = content)
    }
}

/** Symbol auf farbigem Feld, rein schmückend. */
@Composable
fun Badge(icon: ImageVector, size: Dp = 48.dp) = Box(
    Modifier.size(size).background(colors.secondaryContainer, RoundedCornerShape(size / 3)), Alignment.Center,
) { Icon(icon, null, Modifier.size(size / 2), tint = colors.onSecondaryContainer) }

@Composable
fun Tags(texts: List<String>, high: Set<String> = emptySet()) = FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    texts.forEach { text ->
        val strong = text in high
        Text(
            text, Modifier.background(if (strong) LocalPalette.current.high else colors.surfaceContainer, CircleShape).padding(12.dp, 3.dp),
            style = type.bodySmall, color = colors.onBackground,
        )
    }
}

/** Vorher und nachher als zwei Kreise. */
@Composable
fun BeforeAfter(before: Int, after: Int) = Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp).clearAndSetSemantics { contentDescription = "Vorher $before, jetzt $after" }, Arrangement.Center, Alignment.CenterVertically,
) {
    listOf(before to "vorher", after to "jetzt").forEachIndexed { i, (value, word) ->
        if (i == 1) Icon(Icons.Arrow, null, Modifier.padding(horizontal = 16.dp), tint = colors.onBackground)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(88.dp).background(bandColor(value), CircleShape), Alignment.Center) { CappedFont(1.3f) { Text("$value", style = type.headlineLarge, color = colors.onBackground) } }
            Body(word)
        }
    }
}

/** Große Auswahl untereinander, eine Antwort. */
@Composable
fun Answers(options: List<String>, selected: String?, onSelect: (String) -> Unit) = Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
    options.forEach { option ->
        Choice(option == selected, { onSelect(option) }, option, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { color ->
            Text(option, Modifier.padding(16.dp, 12.dp), style = type.labelLarge, color = color, textAlign = TextAlign.Center)
        }
    }
}

/** Zahlen 0 bis 5 nebeneinander, bei großer Schrift in zwei Reihen. */
@Composable
fun NumberRow(numbers: IntRange, selected: Int?, describe: (Int) -> String, onSelect: (Int) -> Unit) = Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
    numbers.chunked(if (largeFont) 3 else 6).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { n -> Choice(n == selected, { onSelect(n) }, describe(n), Modifier.weight(1f).heightIn(min = 52.dp)) { color -> Text("$n", style = type.titleLarge, color = color) } }
        }
    }
}

@Composable
fun Lines() = HorizontalDivider(color = colors.outlineVariant)
