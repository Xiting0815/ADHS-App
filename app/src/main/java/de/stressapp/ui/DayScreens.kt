package de.stressapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.stressapp.domain.Band
import de.stressapp.domain.Effect
import de.stressapp.domain.SkillCatalog
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val TRIGGERS = listOf("Ablehnung", "Streit", "Zeitdruck", "Überforderung", "Grübeln", "Wenig Schlaf", "Alleinsein", "Zu viele Reize")

private fun dayAndHour(t: ZonedDateTime): String = DateTimeFormatter.ofPattern("EEEE, H:mm 'Uhr'", Locale.GERMAN).format(t)

private fun nextQuestion(state: UiState): String {
    val next = state.settings.plan.next(state.now)
    return if (next.toLocalDate() == state.now.toLocalDate()) "um ${next.hour} Uhr" else "am ${DateTimeFormatter.ofPattern("EEEE", Locale.GERMAN).format(next)} um ${next.hour} Uhr"
}

/** „2 Punkte weniger als vorher.“ */
private fun change(before: Int, after: Int): String {
    val diff = before - after
    val points = if (kotlin.math.abs(diff) == 1) "1 Punkt" else "${kotlin.math.abs(diff)} Punkte"
    return when {
        diff > 0 -> "$points weniger als vorher."
        diff < 0 -> "$points mehr als vorher."
        else -> "Gleich wie vorher."
    }
}

@Composable
fun HomeScreen(state: UiState, vm: AppViewModel, insets: WindowInsets) = Frame(insets = insets) {
    state.openQuestion?.let { run ->
        InfoCard(accent = true) {
            SubHeading("Offene Nachfrage")
            Body("Wie hoch ist dein Stress nach „${SkillCatalog[run.skillId].name}“?")
            MainButton("Jetzt angeben", { vm.openAfter(run.id) })
        }
    }
    Heading("Wie hoch ist dein Stress gerade?", dayAndHour(state.now))
    StressPad(null, vm::enterStress)
    InfoCard {
        SubHeading("Dein Tag bisher")
        DayChart(state.bars)
    }
    if (state.pausedToday) InfoCard {
        SubHeading("Heute pausiert")
        Body("Die nächste Frage kommt ${nextQuestion(state)}. Eintragen kannst du trotzdem.")
        LineButton("Heute wieder fragen", { vm.setPausedToday(false) })
    }
    ReminderWarning(state)
}

@Composable
fun SavedScreen(s: Screen.Saved, state: UiState, vm: AppViewModel) = Frame(actions = {
    MainButton("Fertig", vm::goHome)
    LinkButton("Zahl ändern", vm::changeStress)
}) {
    Heading("Gespeichert: Stress ${s.stress}", dayAndHour(state.now))
    Body((if (Band.of(s.stress) == Band.LOW) "Gerade ist es ruhig. " else "") + "Die nächste Frage kommt ${nextQuestion(state)}.", large = true)
    MoodQuestion(state, s.checkInId, "Und wie ist deine Stimmung?", vm::setMood)
    if (Band.of(s.stress) == Band.LOW) {
        // Vorschlag zum Üben: der erste Skill der Kette, der noch nie geübt wurde.
        val skill = SkillCatalog[state.settings.chain.firstOrNull { it !in state.practiced } ?: SkillCatalog.calm.firstOrNull { it !in state.practiced } ?: SkillCatalog.calm.first()]
        InfoCard {
            SubHeading("Guter Moment zum Üben")
            Body("Skills sitzen bei hohem Stress besser, wenn du sie vorher in Ruhe geübt hast. Zum Beispiel: ${skill.name}, ${skill.duration}.")
            LineButton("Skill ansehen", { vm.openSkill(skill.id) })
        }
    } else {
        InfoCard {
            Body("Drei Vorschläge gab es heute schon. Alle Skills kannst du trotzdem jederzeit nutzen.")
            LineButton("Alle Skills ansehen", { vm.selectTab(Screen.Skills) })
        }
    }
}

@Composable
private fun MoodQuestion(state: UiState, checkInId: Long?, question: String, onSelect: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SubHeading(question)
    MoodRow(state.recentCheckIns.firstOrNull { it.id == checkInId }?.mood, onSelect)
}

@Composable
fun ChangeStressScreen(vm: AppViewModel) = Frame(actions = { LinkButton("Abbrechen", vm::goHome) }) {
    Heading("Welche Zahl stimmt?", "Die alte Zahl wird ersetzt.")
    StressPad(null, vm::enterStress)
}

@Composable
fun SuggestScreen(s: Screen.Suggest, state: UiState, vm: AppViewModel) = Frame(actions = {
    LinkButton("Alle Skills ansehen", { vm.selectTab(Screen.Skills) })
    LinkButton("Zahl ändern", vm::changeStress)
    LinkButton("Jetzt nicht", vm::goHome)
}) {
    Heading("Was passt gerade?", "Dein Stress: ${s.stress}")
    s.skillIds.forEachIndexed { i, id ->
        val skill = SkillCatalog[id]
        InfoCard(outlined = i > 0) {
            SubHeading(skill.name)
            Body(skill.duration, muted = true)
            Body("${Effect.of(state.outcomes, id, Band.MID).text} ${skill.fits}")
            if (i == 0) MainButton("Starten", { vm.startSuggested(id) }, icon = Icons.Play)
            else LineButton("Starten", { vm.startSuggested(id) }, icon = Icons.Play)
        }
    }
}

@Composable
fun ChainScreen(s: Screen.Chain, vm: AppViewModel) {
    val skill = SkillCatalog[s.skillId]
    Frame(top = 40.dp, actions = {
        MainButton("Los, führ mich", vm::startChainSkill, icon = Icons.Play, big = true)
        LineButton("Anderer Skill", vm::otherChainSkill)
        LinkButton("Jetzt nicht", vm::endChain)
    }) {
        Heading(skill.name, "Skillskette, Schritt ${s.position} von ${s.total}", large = true)
        Body(skill.brief, large = true)
        if (s.position == 1) LinkButton("Stress ${s.stress} stimmt nicht? Zahl ändern", vm::changeStress)
    }
}

@Composable
fun CautionScreen(s: Screen.Caution, vm: AppViewModel) {
    val skill = SkillCatalog[s.skillId]
    Frame(actions = {
        MainButton("Passt für mich, weiter", vm::acceptCaution)
        if (s.chain) LineButton("Anderer Skill", vm::otherChainSkill) else LineButton("Zurück", vm::back)
    }) {
        Heading("Kurz vorher", skill.name)
        Body(skill.caution.orEmpty(), large = true)
        Body("Dieser Hinweis kommt nur einmal. Du findest ihn später beim Skill.", muted = true)
    }
}

@Composable
fun AfterChainScreen(s: Screen.AfterChain, vm: AppViewModel) {
    val after = s.after
    Frame(actions = when {
        after == null -> null
        else -> ({
            val next: @Composable (Boolean) -> Unit = { main ->
                if (s.nextSkillId != null) {
                    if (main) MainButton("Nächster Skill", vm::nextChainSkill, big = true) else LineButton("Ruhig weitermachen", vm::nextChainSkill)
                }
            }
            if (after >= 7 && s.nextSkillId != null) {
                next(true)
                LineButton("Reicht für jetzt", vm::endChain)
            } else {
                MainButton(if (s.nextSkillId == null) "Weiter" else "Reicht für jetzt", { if (s.nextSkillId == null) vm.nextChainSkill() else vm.endChain() }, big = true)
                next(false)
            }
        })
    }) {
        Heading("Wie hoch ist dein Stress jetzt?", "Vor dem Skill: ${s.before}")
        StressPad(after, vm::enterChainAfter)
        if (after != null) InfoCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Body(change(s.before, after))
            if (s.nextSkillId != null) {
                Body(if (after >= s.before) "Als Nächstes kommt etwas anderes:" else "Als Nächstes in deiner Kette:")
                SubHeading(SkillCatalog[s.nextSkillId].name)
            }
        }
    }
}

@Composable
fun WaitingScreen(s: Screen.Waiting, vm: AppViewModel) = Frame(actions = {
    MainButton("Fertig", vm::goHome)
    LineButton("Jetzt schon angeben", { vm.openAfter(s.runId) })
}) {
    Heading("Geschafft", SkillCatalog[s.skillId].name)
    Body("In zehn Minuten frage ich dich, wie hoch dein Stress dann ist. So sieht die App, ob dir der Skill hilft.", large = true)
    AnswerSummary(vm)
}

@Composable
fun AfterScreen(s: Screen.After, vm: AppViewModel) = Frame(actions = { LinkButton("Überspringen", vm::skipAfter) }) {
    Heading("Wie hoch ist dein Stress jetzt?", "Vor „${SkillCatalog[s.skillId].name}“: ${s.before}")
    StressPad(null, vm::enterAfter)
    AnswerSummary(vm)
}

@Composable
fun PracticedScreen(s: Screen.Practiced, vm: AppViewModel) = Frame(actions = { MainButton("Fertig", vm::back) }) {
    Heading("Geübt", SkillCatalog[s.skillId].name)
    Body("Je öfter du einen Skill in Ruhe übst, desto leichter fällt er dir bei hohem Stress.", large = true)
    AnswerSummary(vm)
}

@Composable
fun ClosingScreen(s: Screen.Closing, state: UiState, vm: AppViewModel) = Frame(actions = { MainButton("Fertig", vm::goHome) }) {
    val high = Band.of(s.stress) == Band.HIGH
    Heading(if (s.chainDone && high) "Das war deine ganze Kette" else "Dein Stress: ${s.stress}", s.skillId?.let { "Nach „${SkillCatalog[it].name}“" })
    if (s.before != null) Body(change(s.before, s.stress), large = true)
    if (high) {
        val person = state.settings.person
        InfoCard {
            Body(
                (if (s.chainDone) "Dein Stress ist noch bei ${s.stress}. " else "") +
                    if (person.isNotEmpty()) "Vielleicht tut dir jetzt $person gut." else "Vielleicht gibt es jemanden, der dir jetzt guttut und bei dem du dich melden kannst.",
            )
            if (s.chainDone) LineButton("Kette noch einmal", vm::startChainNow)
        }
    }
    if (s.checkInId != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SubHeading("Was war vorher los? (freiwillig)")
            Chips(TRIGGERS, state.recentCheckIns.firstOrNull { it.id == s.checkInId }?.triggers.orEmpty().split(","), onToggle = vm::toggleTrigger)
        }
        MoodQuestion(state, s.checkInId, "Wie ist deine Stimmung?", vm::setMood)
    }
}
