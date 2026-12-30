package de.stressapp.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.stressapp.data.CheckIn
import de.stressapp.data.counts
import de.stressapp.data.triggerList
import de.stressapp.data.value
import de.stressapp.domain.Band
import de.stressapp.domain.BoxCatalog
import de.stressapp.domain.Effect
import de.stressapp.domain.MOOD_WORDS
import de.stressapp.domain.Packed
import de.stressapp.domain.Reason
import de.stressapp.domain.SkillCatalog
import de.stressapp.domain.isThing
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.launch

internal fun german(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, Locale.GERMAN)
internal fun UiState.local(ms: Long): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(now.zone)

/** „Heute, 29. Dezember“, „Gestern, …“ oder der Wochentag. */
internal fun UiState.dayName(day: LocalDate): String {
    val word = when (day) { now.toLocalDate() -> "Heute"; now.toLocalDate().minusDays(1) -> "Gestern"; else -> german("EEEE").format(day) }
    return "$word, ${german(if (day.year == now.year) "d. MMMM" else "d. MMMM yyyy").format(day)}"
}

private fun UiState.nextQuestion(): String {
    val next = settings.plan.next(now)
    return if (next.toLocalDate() == now.toLocalDate()) "um ${next.hour} Uhr" else "morgen um ${next.hour} Uhr"
}

/** „2 Punkte weniger als vorher“ */
private fun change(before: Int, after: Int): String {
    val points = if (abs(before - after) == 1) "1 Punkt" else "${abs(before - after)} Punkte"
    return when {
        after < before -> "$points weniger als vorher"
        after > before -> "$points mehr als vorher"
        else -> "Gleich wie vorher"
    }
}

// --- Heute --------------------------------------------------------------------------------------

@Composable
fun HomeScreen(state: UiState, vm: AppViewModel, scroll: ScrollState) = TabFrame(
    "Heute", scroll, german("EEEE, d. MMMM").format(state.now),
    trailing = { IconButton({ vm.open(Screen.Options) }) { Icon(Icons.Options, "Einstellungen", tint = MaterialTheme.colorScheme.onBackground) } },
) {
    DayCircles(state.bars, state.slot.takeIf { state.questionDue })
    HeroCard {
        val open = state.openQuestion
        val last = state.lastToday
        when {
            open != null -> {
                SubHeading("Wie hoch ist dein Stress nach „${state.name(open.skillId)}“?")
                open.before?.let { Body("Vorher war er bei $it.") }
                StressPad { vm.enterAfter(it, open.id) }
                LinkButton("Überspringen", { vm.skipAfter(open.id) })
            }
            state.questionDue -> {
                SubHeading("Wie hoch ist dein Stress jetzt?")
                StressPad(vm::enterStress)
            }
            else -> {
                SubHeading(if (last != null) "Eingetragen: Stress ${last.value}" else if (state.pausedToday) "Heute ist Pause" else "Gerade steht keine Frage an")
                Body("Die nächste Frage kommt ${state.nextQuestion()}. Du kannst jederzeit selbst etwas eintragen.")
                MainButton("Stress eintragen", vm::askStress)
                if (state.numberOnly) LinkButton("Heute wieder alle Fragen stellen", vm::askAllAgain)
                if (state.pausedToday) LinkButton("Heute wieder fragen", { vm.setPausedToday(false) })
            }
        }
    }
    if (state.eveningDue) EveningOffer(vm)
    InfoCard { LinkRow("Ins Tagebuch schreiben", if (vm.draft.any(String::isNotBlank)) "Dein angefangener Text wartet" else "Was ist heute passiert?", Icons.Pen, vm::write) }
    state.peak?.let { AnalysisOffer(state, it, vm) }
    ReminderWarning(state, vm)
}

@Composable
fun EveningOffer(vm: AppViewModel) = InfoCard(accent = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Badge(Icons.Moon)
        Column(Modifier.weight(1f)) {
            SubHeading("Abendkarte")
            Body("Fünf kurze Fragen zu deinem Tag, etwa eine Minute")
        }
    }
    MainButton("Jetzt ausfüllen", { vm.openEvening() })
}

@Composable
fun AnalysisOffer(state: UiState, peak: CheckIn, vm: AppViewModel) = InfoCard {
    val at = state.local(peak.at)
    SubHeading("${if (at.toLocalDate() == state.now.toLocalDate()) "Um" else "Gestern um".takeIf { at.toLocalDate() == state.now.toLocalDate().minusDays(1) } ?: "Am ${german("EEEE").format(at)} um"} ${at.hour} Uhr war dein Stress bei ${peak.value}")
    Body("Jetzt ist es ruhiger. Wenn du magst, schau dir an, wie es dazu kam. Sechs Fragen.")
    LineButton("Anschauen, was war", { vm.openAnalysis(peak.id) })
}

// --- Stress eintragen ---------------------------------------------------------------------------

@Composable
fun EnterStressScreen(vm: AppViewModel) = FlowFrame("Stress eintragen", vm::close) {
    Heading("Wie hoch ist dein Stress jetzt?")
    StressPad(vm::enterStress)
}

@Composable
fun ChangeStressScreen(vm: AppViewModel) = FlowFrame("Zahl ändern", vm::close) {
    Heading("Welche Zahl stimmt?")
    Body("Die alte Zahl wird ersetzt.", muted = true)
    StressPad(vm::enterStress)
}

/** Der berechnete Wert heißt in der App „Level“, die eigene Zahl „Stress“. */
private fun word(computed: Boolean) = if (computed) "Level" else "Stress"

@Composable
fun MoodScreen(s: Screen.Mood, vm: AppViewModel) = FlowFrame("${word(s.computed)} ${s.stress} gespeichert", vm::close, actions = {
    LinkButton("Zahl ändern", vm::changeStress)
}) {
    Heading("Und wie ist deine Stimmung?")
    MoodRow(null, vm::setMood)
}

@Composable
fun SavedScreen(s: Screen.Saved, state: UiState, vm: AppViewModel) = FlowFrame("", vm::close, actions = {
    MainButton("Fertig", vm::close)
    LinkButton("Etwas ins Tagebuch schreiben", vm::write)
}) {
    val entry = state.recentCheckIns.firstOrNull { it.id == s.checkInId }
    val mood = entry?.mood?.let { ", Stimmung ${MOOD_WORDS[it]}" }.orEmpty()
    val number = entry?.level?.let { "Deine Zahl ${entry.stress}, Level aus den Fragen $it" } ?: "Stress ${s.stress}"
    val counts = entry?.counts != false
    val low = Band.of(s.stress) == Band.LOW
    Heading("Gespeichert", large = true)
    Body("$number$mood. ${if (!counts) "Sport und Vorfreude zählen nicht als Stress. " else if (low) "Gerade ist es ruhig. " else ""}Die nächste Frage kommt ${state.nextQuestion()}.", large = true)
    if (!counts) Unit else if (low) {
        // Vorschlag zum Üben: der erste Skill der Kette, der noch nie geübt wurde.
        val skill = SkillCatalog[state.settings.chain.firstOrNull { it != BoxCatalog.CHAIN_ID && it !in state.practiced } ?: SkillCatalog.calm.firstOrNull { it !in state.practiced } ?: SkillCatalog.calm.first()]
        InfoCard {
            SubHeading("Guter Moment zum Üben")
            Body("Skills klappen bei hohem Stress besser, wenn du sie vorher in Ruhe geübt hast.")
            LineButton("${skill.name} ansehen", { vm.openSkill(skill.id) })
        }
    } else {
        InfoCard {
            Body("Drei Vorschläge gab es heute schon. Alle Skills kannst du trotzdem jederzeit nutzen.")
            LineButton("Alle Skills ansehen", { vm.selectTab(Screen.Skills) })
        }
    }
}

@Composable
fun SuggestScreen(s: Screen.Suggest, state: UiState, vm: AppViewModel) {
    val pager = rememberPagerState { s.skillIds.size }
    val scope = rememberCoroutineScope()
    FlowFrame("${word(s.computed)} ${s.stress}: ${if (Band.of(s.stress) == Band.LOW) "ruhig" else "angespannt"}", vm::close, actions = {
        if (s.skillIds.size > 1) LineButton("Anderer Vorschlag", { scope.launch { pager.animateScrollToPage((pager.currentPage + 1) % s.skillIds.size) } })
        TwoLinks("Zahl ändern" to vm::changeStress, "Jetzt nicht" to vm::close)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Heading("Das könnte jetzt helfen")
            s.why?.let { Body(it, large = true) }
        }
        // Der Rand der zweiten Karte ist zu sehen, damit klar ist, dass es weitergeht.
        HorizontalPager(pager, contentPadding = PaddingValues(end = 28.dp), pageSpacing = 12.dp, beyondViewportPageCount = 1, verticalAlignment = Alignment.Top) { page ->
            val thing = state.box.firstOrNull { it.id == s.skillIds[page] }
            if (thing != null) ThingCard(thing, state, vm) else if (!isThing(s.skillIds[page])) InfoCard {
                val skill = SkillCatalog[s.skillIds[page]]
                Badge(Icons.skill(skill.id), 64.dp)
                SubHeading(skill.name)
                Body(skill.brief, large = true)
                Body(Effect.of(state.outcomes, skill.id, Band.MID).text, muted = true)
                MainButton("Starten, ${skill.duration}", { vm.startSuggested(skill.id) }, icon = Icons.Play)
            }
        }
        if (s.skillIds.size > 1) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            repeat(s.skillIds.size) { Box(Modifier.size(8.dp).background(if (it == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)) }
        }
    }
}

// --- Skillskette --------------------------------------------------------------------------------

/** Ein Gegenstand aus der Skill-Box, neben den Übungen. */
@Composable
private fun ThingCard(packed: Packed, state: UiState, vm: AppViewModel) = InfoCard {
    Badge(Icons.sense(packed.thing.sense), 64.dp)
    SubHeading(packed.thing.name)
    Body("${packed.take} ${packed.thing.how}", large = true)
    packed.thing.caution?.let { Body(it) }
    Body(Effect.of(state.outcomes, packed.id, Band.MID).text, muted = true)
    MainButton("Gemacht", { vm.startSuggested(packed.id) }, icon = Icons.Check)
}

@Composable
private fun ChainThingScreen(s: Screen.Chain, packed: Packed, vm: AppViewModel) = FlowFrame("Skillskette, Schritt ${s.position} von ${s.total}", vm::close, step = s.position to s.total, actions = {
    MainButton("Gemacht", vm::startChainSkill, icon = Icons.Check, big = true)
    LineButton("Habe ich nicht da", vm::otherChainSkill)
    if (s.position == 1 && !s.manual) TwoLinks("Zahl ändern" to vm::changeStress, "Jetzt nicht" to vm::endChain) else LinkButton("Aufhören", vm::endChain)
}) {
    Badge(Icons.sense(packed.thing.sense), 80.dp)
    Heading(packed.take, large = true)
    Body(packed.thing.how, large = true)
    packed.thing.caution?.let { InfoCard { Body(it) } }
}

@Composable
fun ChainScreen(s: Screen.Chain, state: UiState, vm: AppViewModel) {
    state.box.firstOrNull { it.id == s.skillId }?.let { return ChainThingScreen(s, it, vm) }
    if (isThing(s.skillId)) return
    val skill = SkillCatalog[s.skillId]
    FlowFrame("Skillskette, Schritt ${s.position} von ${s.total}", vm::close, step = s.position to s.total, actions = {
        MainButton("Los, führ mich", vm::startChainSkill, icon = Icons.Play, big = true)
        LineButton("Anderer Skill", vm::otherChainSkill)
        if (s.position == 1 && !s.manual) TwoLinks("Zahl ändern" to vm::changeStress, "Jetzt nicht" to vm::endChain) else LinkButton("Aufhören", vm::endChain)
    }) {
        Badge(Icons.skill(skill.id), 80.dp)
        Heading(skill.name, large = true)
        Body(skill.brief, large = true)
    }
}

@Composable
fun ReadyScreen(s: Screen.Ready, vm: AppViewModel) {
    val skill = SkillCatalog[s.skillId]
    FlowFrame(skill.name, vm::close, actions = { LinkButton("Jetzt nicht", vm::close) }) {
        Heading("Fühlst du dich gerade ganz da?")
        Body("Wenn alles wie im Nebel oder weit weg ist, hilft dir jetzt eher etwas, das deine Sinne weckt.", large = true)
        MainButton("Ja, ${skill.duration}", { vm.startReady(short = false) }, icon = Icons.Play)
        skill.short?.let { short -> MainButton("Ja, kurz, ${short.duration}", { vm.startReady(short = true) }, icon = Icons.Play) }
        LineButton("Nein, lieber „Fünf Sinne“", vm::notReady)
        Body("Nicht beim Autofahren oder wenn du auf etwas aufpassen musst.", muted = true)
    }
}

@Composable
fun CautionScreen(s: Screen.Caution, vm: AppViewModel) {
    val skill = SkillCatalog[s.skillId]
    FlowFrame(skill.name, vm::close, actions = {
        MainButton("Passt für mich, weiter", vm::acceptCaution)
        if (s.chain) LineButton("Anderer Skill", vm::otherChainSkill) else LinkButton("Zurück", vm::back)
    }) {
        Heading("Kurz vorher lesen")
        Body(skill.caution.orEmpty(), large = true)
        Body("Das fragt die App nur beim ersten Mal. Du findest den Hinweis später beim Skill.", muted = true)
    }
}

@Composable
fun AfterChainScreen(s: Screen.AfterChain, state: UiState, vm: AppViewModel) {
    val after = s.after
    if (after == null) return FlowFrame("${state.name(s.skillId)}, geschafft", vm::endChain) {
        Heading("Wie hoch ist dein Stress jetzt?")
        Body("Vorher: ${s.before}", muted = true)
        StressPad(vm::enterChainAfter)
    }
    val next = s.nextSkillId?.let(state::name)
    val high = Band.of(after) == Band.HIGH
    FlowFrame("Skillskette", vm::endChain, actions = {
        when {
            next == null -> MainButton("Weiter", vm::nextChainSkill, big = true)
            high -> {
                MainButton("Weiter: $next", vm::nextChainSkill, icon = Icons.Play, big = true)
                LineButton("Reicht für jetzt", vm::endChain)
            }
            else -> {
                MainButton("Reicht für jetzt", vm::endChain, big = true)
                LineButton("Weiter: $next", vm::nextChainSkill, icon = Icons.Play)
            }
        }
    }) {
        BeforeAfter(s.before, after)
        Heading(change(s.before, after))
        when {
            next == null -> Body("Das war der letzte Skill in deiner Kette.", large = true)
            high -> Body(if (after >= s.before) "Der Stress ist noch hoch. Als Nächstes kommt etwas anderes." else "Der Stress ist noch hoch, aber es wird weniger.", large = true)
            else -> Body("Du kannst aufhören oder ruhig weitermachen.", large = true)
        }
    }
}

// --- Nach der Übung -----------------------------------------------------------------------------

@Composable
fun WaitingScreen(s: Screen.Waiting, state: UiState, vm: AppViewModel) = FlowFrame("", vm::close, actions = {
    MainButton("Fertig", vm::close)
    LinkButton("Jetzt schon angeben", { vm.openAfter(s.runId) })
}) {
    Heading("Geschafft", large = true)
    Body("In zehn Minuten fragt dich die App, wie hoch dein Stress dann ist. So merkt sie sich, ob „${state.name(s.skillId)}“ dir hilft.", large = true)
    AnswerSummary(vm)
}

@Composable
fun AfterScreen(s: Screen.After, state: UiState, vm: AppViewModel) = FlowFrame("Nach „${state.name(s.skillId)}“", vm::close, actions = { LinkButton("Überspringen", { vm.skipAfter() }) }) {
    Heading("Wie hoch ist dein Stress jetzt?")
    Body("Vorher: ${s.before}", muted = true)
    StressPad { vm.enterAfter(it) }
}

@Composable
fun ResultScreen(s: Screen.Result, vm: AppViewModel) = FlowFrame("", vm::close, actions = { MainButton("Weiter", vm::finishResult) }) {
    BeforeAfter(s.before, s.after)
    Heading(change(s.before, s.after))
    Body("Die App merkt sich das für den nächsten Vorschlag.", large = true)
}

@Composable
fun PracticedScreen(s: Screen.Practiced, vm: AppViewModel) = FlowFrame("", vm::close, actions = { MainButton("Fertig", vm::close) }) {
    Heading("Geübt", large = true)
    Body("„${SkillCatalog[s.skillId].name}“ kennst du jetzt. Je öfter du in Ruhe übst, desto leichter fällt es dir bei hohem Stress.", large = true)
    AnswerSummary(vm)
}

@Composable
fun ClosingScreen(s: Screen.Closing, state: UiState, vm: AppViewModel) = FlowFrame("Zum Schluss", vm::close, actions = {
    MainButton("Fertig", vm::close)
    LinkButton("Etwas ins Tagebuch schreiben", vm::write)
}) {
    if (Band.of(s.stress) == Band.HIGH) {
        val person = state.settings.person
        InfoCard(accent = true) {
            Body("Dein Stress ist noch bei ${s.stress}. " + if (person.isNotEmpty()) "Vielleicht tut dir jetzt $person gut." else "Vielleicht gibt es jemanden, bei dem du dich melden kannst.", large = true)
            if (s.chainDone) LineButton("Kette noch einmal", vm::startChainNow)
        }
    }
    val entry = state.recentCheckIns.firstOrNull { it.id == s.checkInId }
    if (entry == null) Heading("Das war’s", large = true) else {
        Heading("Was war vorher los?")
        Body("Freiwillig, mehrere sind möglich.", muted = true)
        Chips(Reason.entries.map { it.label }, entry.triggerList(), onToggle = vm::toggleTrigger)
        SubHeading("Wie ist deine Stimmung?")
        MoodRow(entry.mood, vm::setMood)
    }
}
