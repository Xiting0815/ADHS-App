package de.stressapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.stressapp.domain.DayBar

private val Round = RoundedCornerShape(16.dp)
private val CardShape = RoundedCornerShape(20.dp)
private val colors @Composable get() = MaterialTheme.colorScheme
private val type @Composable get() = MaterialTheme.typography

/** Ab hier passen Beschriftungen nicht mehr nebeneinander und rücken untereinander. */
val largeFont @Composable get() = LocalDensity.current.fontScale >= 1.4f

/**
 * Grundgerüst: Inhalt oben, Knöpfe unten in Daumennähe. Bei großer Schrift scrollt alles
 * zusammen, damit nichts abgeschnitten wird.
 */
@Composable
fun Frame(
    modifier: Modifier = Modifier,
    top: Dp = 28.dp,
    insets: WindowInsets = WindowInsets.safeDrawing,
    actions: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(modifier.fillMaxSize().background(colors.background).windowInsetsPadding(insets), Alignment.TopCenter) {
    val minHeight = maxHeight
    Column(
        Modifier.verticalScroll(rememberScrollState()).widthIn(max = 600.dp).heightIn(min = minHeight)
            .padding(start = 20.dp, end = 20.dp, top = top, bottom = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), content = content)
        if (actions != null) Column(Modifier.fillMaxWidth().padding(top = 28.dp), Arrangement.spacedBy(10.dp), content = actions)
    }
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
fun BackBar(title: String, onBack: () -> Unit) = Row(Modifier.offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onBack) { Icon(Icons.Back, "Zurück", tint = colors.onBackground) }
    Text(title, style = type.titleSmall, color = colors.onBackground)
}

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

/** Zahlen 0 bis 10 in vier Spalten. */
@Composable
fun StressPad(selected: Int?, onSelect: (Int) -> Unit) = Column(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
    (0..10).chunked(4).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { n ->
                Choice(selected == n, { onSelect(n) }, "Stress $n von 10", Modifier.weight(1f).heightIn(min = 54.dp)) { color ->
                    Text("$n", style = type.titleLarge, color = color)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    // Bricht bei großer Schrift in zwei Zeilen um.
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text("0 = ruhig", Modifier.padding(end = 16.dp), style = type.bodySmall, color = colors.onSurfaceVariant)
        Text("10 = kaum auszuhalten", style = type.bodySmall, color = colors.onSurfaceVariant)
    }
}

val MOODS = listOf("sehr schlecht", "schlecht", "mittel", "gut", "sehr gut")

@Composable
fun MoodRow(selected: Int?, onSelect: (Int) -> Unit) = if (largeFont) MoodList(selected, onSelect) else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), Arrangement.spacedBy(6.dp)) {
    MOODS.forEachIndexed { i, label ->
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
    MOODS.forEachIndexed { i, label ->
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

/** Zeile, die einen anderen Bildschirm öffnet. */
@Composable
fun LinkRow(title: String, detail: String, trailing: String? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 68.dp).padding(vertical = 10.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(title, style = type.titleMedium, color = colors.onBackground)
        Text(detail, style = type.bodySmall, color = colors.onSurfaceVariant)
        if (trailing != null && largeFont) Text(trailing, style = type.bodySmall, color = colors.onSurfaceVariant)
    }
    if (trailing != null && !largeFont) Text(trailing, style = type.bodySmall, color = colors.onSurfaceVariant)
    Icon(Icons.Right, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
}

@Composable
fun NumberedStep(number: Int, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("$number.", Modifier.widthIn(min = with(LocalDensity.current) { 20.sp.toDp() }), style = type.titleMedium, color = colors.onSurfaceVariant)
    Text(text, Modifier.weight(1f), style = type.bodyLarge, color = colors.onBackground)
}

/** Balken für heute. Für TalkBack gibt es einen Satz statt vieler Einzelteile. */
@Composable
fun DayChart(bars: List<DayBar>) {
    val spoken = bars.filter { it.stress != null }.joinToString(", ") { "${it.hour} Uhr ${it.stress}" }
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = if (spoken.isEmpty()) "Heute noch keine Einträge" else "Stress heute: $spoken" },
        Arrangement.spacedBy(6.dp), Alignment.Bottom,
    ) {
        bars.forEach { bar ->
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                Text(bar.stress?.toString() ?: "–", style = type.bodySmall, color = colors.onSurface)
                Box(
                    Modifier.width(22.dp).height(((bar.stress ?: 0) * 6 + 3).dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(if (bar.stress == null) colors.outline else colors.primary),
                )
                Text("${bar.hour}", style = type.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
