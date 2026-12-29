package de.stressapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import de.stressapp.data.triggerList
import de.stressapp.domain.ANSWER_WORDS
import de.stressapp.domain.Area
import de.stressapp.domain.LevelGap
import de.stressapp.domain.Reason
import de.stressapp.domain.Sleep
import de.stressapp.domain.Vulnerable
import java.util.Locale
import kotlin.math.abs

@Composable
fun QuestionScreen(s: Screen.Question, state: UiState, vm: AppViewModel) {
    val area = Area.entries[s.index]
    val total = Area.entries.size
    val picked = vm.survey.answer(area)
    FlowFrame("Frage ${s.index + 1} von $total", vm::close, step = s.index + 1 to total, onBack = vm::back, actions = {
        if (s.index == 0) TwoLinks("Weiß ich nicht" to { vm.answerQuestion(0, null) }, "Heute nur die Zahl" to vm::numberOnlyToday)
        else LinkButton("Weiß ich nicht", { vm.answerQuestion(s.index, null) })
    }) {
        Heading(area.versions[vm.survey.version], over = area.label)
        Answers(ANSWER_WORDS, picked?.let(ANSWER_WORDS::get)) { vm.answerQuestion(s.index, ANSWER_WORDS.indexOf(it)) }
        if (s.index == 0 && state.checkIns.none { it.level != null }) Body("Deine Zahl ist gespeichert. Sechs kurze Fragen ergeben dazu dein Level, das dauert etwa eine Minute.", muted = true)
    }
}

@Composable
fun CompareScreen(s: Screen.Compare, vm: AppViewModel) = FlowFrame("Was passt besser?", vm::close, onBack = vm::back, actions = { LinkButton("Zahl ändern", vm::changeStress) }) {
    Heading("Deine Zahl ist ${s.own}, aus den Antworten ergibt sich Level ${s.level}")
    Body(
        if (s.level > s.own) "Anspannung merkt man manchmal erst, wenn man genauer hinschaut. Was passt gerade besser?"
        else "In den Fragen zeigt sich weniger Anspannung, als du angegeben hast. Was passt gerade besser?",
        large = true,
    )
    Answers(listOf("Meine Zahl: ${s.own}", "Das Level: ${s.level}"), null) { vm.choose(own = it.startsWith("Meine")) }
}

@Composable
fun NoteScreen(s: Screen.Note, vm: AppViewModel) = FlowFrame("Einmal am Tag", vm::close, onBack = vm::back, actions = { LinkButton("Überspringen", { vm.answerNote(null) }) }) {
    Heading(s.kind.question)
    when (s.kind) {
        Vulnerable.SLEEP -> Answers(Sleep.entries.map { it.label }, null) { a -> vm.answerNote { it.copy(sleep = Sleep.entries.first { e -> e.label == a }.name) } }
        Vulnerable.FOOD -> Answers(listOf("Ja", "Nein, kaum"), null) { a -> vm.answerNote { it.copy(hungry = a != "Ja") } }
        Vulnerable.PAIN -> Answers(listOf("Ja", "Nein"), null) { a -> vm.answerNote { it.copy(pain = a == "Ja") } }
    }
    Body("Das kann anfälliger für Stress machen. Der Wochenrückblick zeigt, ob das bei dir so ist.", muted = true)
}

@Composable
fun ReasonsScreen(s: Screen.Reasons, state: UiState, vm: AppViewModel) {
    val picked = state.recentCheckIns.firstOrNull { it.id == s.checkInId }?.triggerList().orEmpty()
    FlowFrame(if (s.computed) "Dein Level ist ${s.stress}" else "Dein Stress ist ${s.stress}", vm::close, onBack = vm::back, actions = {
        MainButton("Weiter", { vm.finishReasons(known = true) }, enabled = picked.isNotEmpty())
        LinkButton("Weiß ich nicht", { vm.finishReasons(known = false) })
    }) {
        Heading("Was war in den letzten zwei Stunden los?")
        Body("Tipp an, was passt, auch mehreres.", muted = true)
        Chips(Reason.entries.map { it.label }, picked, onToggle = vm::toggleTrigger)
    }
}

// --- Wie gut passt das Level? -------------------------------------------------------------------

private fun one(value: Double) = String.format(Locale.GERMANY, "%.1f", value)
private fun points(n: Int) = if (abs(n) == 1) "1 Punkt" else "${abs(n)} Punkte"

/** Die App ändert den Rechenweg nie von selbst. */
@Composable
fun GapOffer(gap: LevelGap, vm: AppViewModel) = InfoCard(accent = true) {
    val higher = gap.mean > 0
    SubHeading("Dein Level liegt meist ${if (higher) "höher" else "niedriger"} als deine Zahl")
    Body("In den letzten zwei Wochen im Schnitt um ${one(abs(gap.mean))}. Soll die App das Level ab jetzt um ${points(gap.shift)} ${if (higher) "senken" else "anheben"}?")
    if (higher) Body("Es kann auch sein, dass du Anspannung erst spät bemerkst. Dann lass es, wie es ist.")
    LineButton("Um ${points(gap.shift)} ${if (higher) "senken" else "anheben"}", { vm.adjustLevel(gap.shift) })
    LinkButton("So lassen", { vm.adjustLevel(null) })
}

@Composable
fun LevelInfoScreen(state: UiState, vm: AppViewModel) = DetailFrame("Einstellungen", vm::back) {
    Heading("So entsteht dein Level")
    Body("Die App zählt deine drei stärksten Antworten zusammen und rechnet sie auf 0 bis 10 um. Ein Durchschnitt aller sechs würde es kleinrechnen, wenn sich die Anspannung nur an ein paar Stellen zeigt.", large = true)
    InfoCard(outlined = true) {
        SubHeading("Was das Level nicht kann")
        Body("Die Fragen und die Rechnung sind für diese App erdacht und nicht wissenschaftlich geprüft. Das Level ist keine Diagnose. Auch bei einem niedrigen Level kann es dir schlecht gehen, dann zählt dein Gefühl.")
    }
    if (state.settings.levelShift != 0) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubHeading("Angepasst")
        Body("Das Level ist um ${points(state.settings.levelShift)} ${if (state.settings.levelShift < 0) "gesenkt" else "angehoben"}.")
        LineButton("Anpassung aufheben", { vm.adjustLevel(-state.settings.levelShift) })
    }
    state.gap?.let { GapOffer(it, vm) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubHeading("Wie gut passen die Fragen?")
        val stats = state.surveys
        if (stats == null) Body("Hier steht nach den ersten Abfragen, wie lange sie dauern und wie weit Level und Zahl auseinanderliegen.", muted = true)
        else {
            Body("Bisher ${stats.count} ${if (stats.count == 1) "Abfrage" else "Abfragen"} mit Fragen.")
            stats.seconds?.let { Body("Dauer: meist $it Sekunden.") }
            Body("Ausgelassen: ${Math.round(stats.skipped * 100)} % der Fragen.")
            stats.higher?.let { Body(if (abs(it) < 0.05) "Level und Zahl sind im Schnitt gleich." else "Das Level liegt im Schnitt ${one(abs(it))} ${if (it > 0) "über" else "unter"} deiner Zahl.") }
            if (stats.versions.size > 1) Body("Mittlere Antwort je Fassung: ${stats.versions.entries.joinToString(", ") { "${it.key + 1}. ${one(it.value)}" }}. Liegen sie dauerhaft weit auseinander, fragt eine Fassung zu streng oder zu mild.")
        }
    }
}
