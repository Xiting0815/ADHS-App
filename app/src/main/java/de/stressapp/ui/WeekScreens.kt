package de.stressapp.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.stressapp.data.DiaryItem
import de.stressapp.data.value
import de.stressapp.domain.DayReview
import de.stressapp.domain.Helped
import de.stressapp.domain.MOOD_WORDS
import de.stressapp.domain.Pattern
import de.stressapp.domain.PatternKind
import de.stressapp.domain.SkillCatalog
import de.stressapp.domain.WeekReview
import java.time.LocalDate
import java.util.Locale

private fun one(value: Double) = String.format(Locale.GERMANY, "%.1f", value)
private fun week(from: LocalDate): String {
    val to = from.plusDays(6)
    return "${german(if (from.month == to.month) "d." else "d. MMMM").format(from)} bis ${german("d. MMMM").format(to)}"
}

/** Themen und Auslöser wiederholen sich, der Rest fällt auf. */
private val Pattern.headline get() = if (kind == PatternKind.TRIGGER || kind == PatternKind.TOPIC) "Das wiederholt sich: $title" else "Das fällt auf: $title"

@Composable
fun WeekScreen(state: UiState, vm: AppViewModel, scroll: ScrollState) = TabFrame("Woche", scroll) {
    val review = state.week
    if (!state.hasEntries || review == null) return@TabFrame FirstWeek()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ vm.moveWeek(-1) }, enabled = state.hasEarlierWeek) { Icon(Icons.Back, "Woche davor") }
        Text(week(review.from), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        IconButton({ vm.moveWeek(1) }, enabled = state.weeksBack > 0) { Icon(Icons.Right, "Woche danach") }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Heading(review.headline)
        review.mean?.let { mean ->
            Body("Im Schnitt ${if (state.weeksBack == 0) "liegt" else "lag"} dein Stress bei ${one(mean)}." + review.previousMean?.let { " In der Woche davor bei ${one(it)}." }.orEmpty(), muted = true)
        }
        review.mood?.let { Body("Stimmung: ${it.replaceFirstChar(Char::lowercase)}.", muted = true) }
    }
    if (review.mean != null) {
        Days(review, state, vm)
        HelpedList(review.helped, state)
    }
    review.pattern?.let { pattern ->
        InfoCard(accent = true) {
            SubHeading(pattern.headline)
            Body(pattern.text)
            MainButton("Einträge dazu ansehen", { vm.open(Screen.PatternView(pattern)) })
        }
    }
    if (state.weeksBack == 0) state.gap?.let { GapOffer(it, vm) }
    if (state.weeksBack == 0) InfoCard {
        val skill = SkillCatalog[review.next.skillId]
        SubHeading("Vorschlag für diese Woche")
        Body("Übe „${skill.name}“ zweimal, wenn es ruhig ist. " + when {
            review.next.reason != null -> "Der Skill passt zu dem, was sich wiederholt: ${review.next.reason}."
            skill.id !in state.practiced -> "Den Skill hast du noch nicht ausprobiert."
            else -> "Dazu hat die App bisher am wenigsten Antworten von dir."
        })
        LineButton("Skill ansehen", { vm.openSkill(skill.id) })
    }
}

@Composable
private fun FirstWeek() = InfoCard {
    Badge(Icons.Week)
    SubHeading("Am Sonntag siehst du hier deine erste Woche")
    Body("Bis dahin sammelt die App deine Antworten. Im Rückblick steht dann:")
    listOf(
        Icons.Week to "welcher Tag schwer war und welcher leicht",
        Icons.Check to "nach welchem Skill dein Stress niedriger war",
        Icons.Search to "was sich wiederholt, zum Beispiel Ablehnung oder wenig Schlaf",
    ).forEach { (icon, text) ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Body(text, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Days(review: WeekReview, state: UiState, vm: AppViewModel) {
    val top = review.days.indices.filter { review.days[it] != null }.maxBy { review.days[it]!!.mean }
    var picked by rememberSaveable(review.from) { mutableIntStateOf(top) }
    val selected = picked.takeIf { review.days[it] != null } ?: top
    Row(Modifier.fillMaxWidth().height(226.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) {
        review.days.forEachIndexed { i, day -> DayBarColumn(review.from.plusDays(i.toLong()), day, i == selected, i == top, Modifier.weight(1f)) { picked = i } }
    }
    val day = review.days[selected] ?: return
    InfoCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        SubHeading(state.dayName(day.date))
        Body("Höchster Stress: ${day.max} um ${day.maxAt.hour} Uhr." + day.mood?.let { " Stimmung: ${MOOD_WORDS[it]}." }.orEmpty(), large = true)
        val entry = state.diary.filterIsInstance<DiaryItem.Entry>().lastOrNull { state.local(it.at).toLocalDate() == day.date }
        if (entry == null) Body("Kein Tagebucheintrag an diesem Tag.", muted = true)
        else LinkRow("Tagebuch", "„${entry.quote}“") { vm.open(Screen.EntryView(entry.entry.id)) }
    }
}

private val DiaryItem.Entry.quote: String
    get() = listOf(entry.happened, entry.thought, entry.helped).first(String::isNotEmpty).let { if (it.length > 90) it.take(90).substringBeforeLast(' ') + " …" else it }

@Composable
private fun DayBarColumn(date: LocalDate, day: DayReview?, selected: Boolean, top: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = german("EEEE").format(date)
    val spoken = if (day == null) "$name: kein Eintrag" else "$name: Stress im Schnitt ${one(day.mean)}" + day.mood?.let { ", Stimmung ${MOOD_WORDS[it]}" }.orEmpty()
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(if (selected) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.background)
            .then(if (day == null) Modifier else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)).clearDescription(spoken).padding(vertical = 8.dp),
        Arrangement.spacedBy(4.dp, Alignment.Bottom), Alignment.CenterHorizontally,
    ) {
        CappedFont(1.2f) {
            val ink = MaterialTheme.colorScheme.onBackground
            Text(day?.let { one(it.mean) } ?: "–", style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1, softWrap = false)
            Box(Modifier.widthIn(max = 30.dp).fillMaxWidth(0.7f).height(((day?.mean ?: 0.0) * 12 + 4).dp).background(if (day == null) MaterialTheme.colorScheme.outlineVariant else if (top) LocalPalette.current.high else LocalPalette.current.bar, RoundedCornerShape(6.dp)))
            Text(german("EEE").format(date).removeSuffix("."), style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, softWrap = false)
            val mood = day?.mood
            if (mood != null) Icon(Icons.moods[mood], null, Modifier.size(22.dp), tint = ink) else Spacer(Modifier.size(22.dp))
        }
    }
}

/** TalkBack liest den Satz, die Auswahl bleibt bedienbar. */
private fun Modifier.clearDescription(text: String) = semantics(mergeDescendants = true) { contentDescription = text }

@Composable
private fun HelpedList(helped: List<Helped>, state: UiState) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
    SubHeading("Das hat geholfen")
    if (helped.isEmpty()) return@Column Body("In dieser Woche hat die App noch nach keinem Skill einen niedrigeren Stress gemessen.", muted = true)
    val most = maxOf(3.0, helped.first().meanDrop)
    helped.forEach { h ->
        Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(4.dp)) {
            Text(state.name(h.skillId), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Box(Modifier.fillMaxWidth().height(10.dp).background(MaterialTheme.colorScheme.surfaceContainer, CircleShape).clearAndSetSemantics {}) {
                Box(Modifier.fillMaxWidth((h.meanDrop / most).toFloat()).fillMaxHeight().background(LocalPalette.current.bar, CircleShape))
            }
            Body("Im Schnitt ${one(h.meanDrop)} weniger, ${h.helped} von ${h.count} Mal niedriger", muted = true)
        }
    }
    Body("Punkte auf der Skala von 0 bis 10. Stress sinkt oft auch von allein, das ist also kein Beweis.", muted = true)
}

private const val SHOWN = 12

@Composable
fun PatternScreen(s: Screen.PatternView, state: UiState, vm: AppViewModel) {
    val p = s.pattern
    DetailFrame("Woche", vm::back, actions = if (p.kind == PatternKind.HIGH) null else ({ LinkButton("Das ist für mich kein Thema", { vm.mutePattern(p.title) }) })) {
        Heading(p.title, large = true)
        Body(p.text, large = true)
        Body("Das zeigt, was zusammen vorkam. Ob das eine am anderen liegt, weiß die App nicht.", muted = true)
        Column {
            SubHeading("Diese Einträge stecken dahinter")
            p.evidence.sortedDescending().take(SHOWN).forEach { at ->
                val ms = at.atZone(state.now.zone).toInstant().toEpochMilli()
                val stress = state.checkIns.firstOrNull { it.at == ms }?.value
                val entry = state.diary.filterIsInstance<DiaryItem.Entry>().firstOrNull { it.at == ms }
                Column(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(6.dp)) {
                    Text("${state.dayName(at.toLocalDate())}, ${at.hour} Uhr", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                    if (entry != null) Body("„${entry.quote}“")
                    (stress ?: entry?.stress)?.let { Tags(listOf("Stress $it"), if (it >= 7) setOf("Stress $it") else emptySet()) }
                }
                Lines()
            }
        }
        if (p.skillId != null && p.kind != PatternKind.NO_EFFECT) SkillOffer(p.skillId, vm)
    }
}
