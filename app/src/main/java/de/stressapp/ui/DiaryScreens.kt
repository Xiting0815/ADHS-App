package de.stressapp.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.stressapp.data.CheckIn
import de.stressapp.data.DiaryEntry
import de.stressapp.data.DiaryItem
import de.stressapp.data.EveningCard
import de.stressapp.data.answers
import de.stressapp.data.joinAnswer
import de.stressapp.data.splitAnswer
import de.stressapp.data.value
import de.stressapp.domain.Band
import de.stressapp.domain.SkillCatalog
import de.stressapp.domain.Sleep
import de.stressapp.domain.skillFor
import de.stressapp.llm.Theme
import java.time.LocalDate

/** Frage und Beispiel je Seite eines Eintrags. */
private val QUESTIONS = listOf(
    "Was ist passiert?" to "Zum Beispiel: Freund hat abgesagt.",
    "Was hast du gedacht und gefühlt?" to "Zum Beispiel: Dachte, ich bin egal. War traurig.",
    "Was hat geholfen oder hätte helfen können?" to "Zum Beispiel: Spazieren gehen.",
)
private val DiaryEntry.texts get() = listOf(happened, thought, helped)

private const val PAGE = 40

// --- Übersicht ----------------------------------------------------------------------------------

@Composable
fun DiaryScreen(state: UiState, vm: AppViewModel, scroll: ScrollState) {
    var shown by rememberSaveable { mutableIntStateOf(PAGE) }
    TabFrame("Tagebuch", scroll, "Nur du kannst das lesen", actions = { MainButton("Eintrag schreiben", vm::write, icon = Icons.Pen) }) {
        if (state.eveningDue) EveningOffer(vm)
        state.peak?.let { AnalysisOffer(state, it, vm) }
        if (state.diary.isEmpty()) InfoCard {
            Badge(Icons.Diary)
            SubHeading("Noch kein Eintrag")
            Body("Schreib auf, was passiert ist. Die App sucht darin nach Themen, die sich wiederholen.")
        }
        state.diary.take(shown).groupBy { state.local(it.at).toLocalDate() }.forEach { (day, items) ->
            Column {
                SubHeading(state.dayName(day))
                items.forEach { DiaryRow(it, state, vm) }
            }
        }
        if (state.diary.size > shown) LineButton("Ältere anzeigen", { shown += PAGE })
    }
}

@Composable
private fun DiaryRow(item: DiaryItem, state: UiState, vm: AppViewModel) {
    val (text, tags) = when (item) {
        is DiaryItem.Entry -> item.entry.texts.filter(String::isNotEmpty).joinToString(" ") to listOfNotNull(item.stress?.let { "Stress $it" }) + item.confirmed
        is DiaryItem.Analysis -> "Angeschaut, was los war." + item.analysis.trigger.let { if (it.isEmpty()) "" else " Auslöser: $it." } to listOf("Stress ${item.peak.value}", "Analyse")
        is DiaryItem.Evening -> item.card.good.ifEmpty { "Abendkarte ausgefüllt" } to listOfNotNull("Abendkarte", item.card.urge?.let { "Drang $it" }, item.card.sleepLabel?.let { "Schlaf $it" })
    }
    val high = when (item) { is DiaryItem.Entry -> item.stress; is DiaryItem.Analysis -> item.peak.value; else -> null }?.takeIf { Band.of(it) == Band.HIGH }
    Column {
        Column(
            Modifier.fillMaxWidth().clickable {
                when (item) {
                    is DiaryItem.Entry -> vm.open(Screen.EntryView(item.entry.id))
                    is DiaryItem.Analysis -> vm.open(Screen.AnalysisView(item.peak.id))
                    is DiaryItem.Evening -> vm.openEvening(item.card.day)
                }
            }.padding(vertical = 14.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Tags(tags, setOfNotNull(high?.let { "Stress $it" }))
        }
        Lines()
    }
}

private val EveningCard.sleepLabel get() = Sleep.entries.firstOrNull { it.name == sleep }?.label

// --- Schreiben ----------------------------------------------------------------------------------

@Composable
fun WriteScreen(s: Screen.Write, vm: AppViewModel) {
    val last = s.page == QUESTIONS.lastIndex
    val (question, example) = QUESTIONS[s.page]
    val listening = vm.speech == Speech.LISTENING || vm.speech == Speech.FINISHING
    LaunchedEffect(Unit) { vm.checkSpeech() }
    FlowFrame("Tagebuch", vm::close, step = s.page + 1 to QUESTIONS.size, onBack = if (s.page > 0) vm::back else null, actions = {
        if (listening) MainButton("Fertig gesprochen", vm::stopSpeaking, icon = Icons.Check, enabled = vm.speech == Speech.LISTENING)
        else if (last) MainButton("Speichern", vm::saveEntry) else {
            MainButton("Weiter", vm::nextWritePage)
            LinkButton("Jetzt speichern", vm::saveEntry)
        }
    }) {
        Heading(question)
        Words(vm.draft[s.page], { vm.editDraft(s.page, it) }, question, example, readOnly = listening)
        if (s.page > 0) Body("Freiwillig.", muted = true)
        Speaking(vm, vm.draft[s.page])
    }
}

/** Sprechen statt tippen. Kann das Handy es nicht selbst, bleibt der Hinweis auf die Tastatur. */
@Composable
private fun Speaking(vm: AppViewModel, text: String) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val inView = remember { BringIntoViewRequester() }
    var denied by rememberSaveable { mutableStateOf(false) }
    val start = {
        focus.clearFocus()
        vm.speak()
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        denied = !granted
        if (granted) start()
    }
    when (vm.speech) {
        Speech.UNAVAILABLE -> Body("Sprechen geht über das Mikrofon deiner Tastatur. Deren Spracherkennung gehört nicht zu dieser App.", muted = true)
        Speech.NEEDS_DOWNLOAD -> InfoCard {
            SubHeading("Sprechen statt tippen")
            Body("Dafür braucht dein Handy einmal ein Sprachpaket. Android lädt es, diese App bleibt ohne Internet.")
            LineButton("Sprachpaket laden", vm::loadSpeech)
        }
        Speech.LOADING -> InfoCard {
            SubHeading("Das Sprachpaket lädt")
            Body(if (vm.speechBytes < MEGABYTE) "Du kannst inzwischen tippen." else "${vm.speechBytes / MEGABYTE} MB sind da. Du kannst inzwischen tippen.")
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Speech.READY -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LineButton("Sprechen", { if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start() else permission.launch(Manifest.permission.RECORD_AUDIO) }, icon = Icons.Mic)
            if (denied) {
                Body("Ohne Mikrofon kann die App dich nicht hören.")
                LinkButton("In den Handy-Einstellungen erlauben", { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())) })
            } else Body("Dein Handy macht daraus selbst Text. Die Aufnahme verlässt es nicht und wird nicht gespeichert.", muted = true)
        }
        Speech.LISTENING, Speech.FINISHING -> {
            // Bei langen Texten rutscht das zuletzt Gesagte sonst aus dem Bild.
            LaunchedEffect(text) { inView.bringIntoView() }
            InfoCard(Modifier.bringIntoViewRequester(inView).semantics { liveRegion = LiveRegionMode.Polite }, accent = true) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Badge(Icons.Mic)
                    Column(Modifier.weight(1f)) {
                        SubHeading(if (vm.speech == Speech.LISTENING) "Ich höre dir zu" else "Einen Moment")
                        Body(if (vm.speech == Speech.LISTENING) "Dein Text erscheint oben. Danach kannst du ihn ändern." else "Die letzten Wörter kommen noch.")
                    }
                }
            }
        }
    }
}

private const val MEGABYTE = 1_000_000L

@Composable
fun UnderstoodScreen(s: Screen.Understood, state: UiState, vm: AppViewModel) {
    val reading by vm.reading.collectAsStateWithLifecycle()
    val r = reading
    FlowFrame("Eintrag gespeichert", vm::close, actions = if (r == null) null else ({ MainButton("Fertig", vm::close) })) {
        when {
            r == null -> Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(16.dp)) {
                Heading("Einen Moment")
                Body("Dein Eintrag ist gespeichert. Die App sucht darin nach Themen, nur auf deinem Handy.", large = true)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            r.crisis -> CrisisCard(state)
            r.themes.isEmpty() -> {
                Heading("Kein Thema gefunden")
                Body("Das ist in Ordnung. Dein Eintrag ist trotzdem gespeichert. Themen kannst du beim Eintrag auch selbst antippen.", large = true)
            }
            else -> ThemeQuestions(s.entryId, r.themes.map { it.label }, state, vm)
        }
    }
}

@Composable
private fun ThemeQuestions(entryId: Long, labels: List<String>, state: UiState, vm: AppViewModel) {
    val given = state.diary.filterIsInstance<DiaryItem.Entry>().firstOrNull { it.entry.id == entryId }?.themes.orEmpty().associate { it.label to it.confirmed }
    Heading("Stimmt das so?")
    Body("Das hat die App in deinem Eintrag gelesen. Nur was stimmt, zählt für deinen Rückblick.", large = true)
    labels.forEach { label ->
        InfoCard {
            SubHeading(label)
            Chips(listOf("Stimmt", "Stimmt nicht"), listOfNotNull(given[label]?.let { if (it) "Stimmt" else "Stimmt nicht" }), single = true) { vm.answerTheme(entryId, label, it == "Stimmt") }
        }
    }
    if (labels.all { given[it] != null }) labels.firstNotNullOfOrNull { l -> l.takeIf { given[l] == true }?.let(::skillFor) }?.let { SkillOffer(it, vm) }
}

@Composable
fun SkillOffer(id: String, vm: AppViewModel) = InfoCard(accent = true) {
    val skill = SkillCatalog[id]
    SubHeading("Dazu passt: ${skill.name}")
    Body(skill.purpose)
    LineButton("Skill ansehen", { vm.openSkill(id) })
}

/** Steht bei Anzeichen von Suizidgedanken. Die App gibt nie Entwarnung, wenn sie keine findet. */
@Composable
private fun CrisisCard(state: UiState) = InfoCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, accent = true) {
    val context = LocalContext.current
    fun dial(number: String) = context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$number".toUri()))
    Heading("Das klingt gerade sehr schwer")
    Body("Du musst damit nicht allein bleiben. Hier kannst du sofort mit jemandem reden:", large = true)
    MainButton("Telefonseelsorge 116 123", { dial("116123") })
    Body("Kostenlos, anonym, Tag und Nacht.")
    LineButton("In Gefahr: Notruf 112", { dial("112") })
    if (state.settings.person.isNotEmpty()) Body("Oder melde dich bei ${state.settings.person}.", large = true)
}

// --- Ein Eintrag --------------------------------------------------------------------------------

@Composable
private fun Delete(label: String, onClick: () -> Unit) = IconButton(onClick) { Icon(Icons.Trash, label, tint = MaterialTheme.colorScheme.onBackground) }

@Composable
private fun Answered(question: String, text: String) {
    if (text.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SubHeading(question)
        Body(text, large = true)
    }
}

@Composable
fun EntryScreen(s: Screen.EntryView, state: UiState, vm: AppViewModel) {
    val item = state.diary.filterIsInstance<DiaryItem.Entry>().firstOrNull { it.entry.id == s.entryId }
    DetailFrame("Tagebuch", vm::back, trailing = { Delete("Eintrag löschen") { vm.deleteEntry(s.entryId) } }) {
        if (item == null) return@DetailFrame
        val at = state.local(item.at)
        Column {
            Heading(state.dayName(at.toLocalDate()))
            Body(german("H:mm 'Uhr'").format(at) + item.stress?.let { ", Stress $it" }.orEmpty(), muted = true)
        }
        QUESTIONS.zip(item.entry.texts).forEach { (q, text) -> Answered(q.first, text) }
        val open = item.themes.filter { it.confirmed == null }.map { it.label }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SubHeading("Themen")
            Body((if (open.isEmpty()) "" else "Vorschlag der App: ${open.joinToString(", ")}. ") + "Tippe an, was passt. Nur das zählt für deinen Rückblick.", muted = true)
            Chips(Theme.entries.map { it.label }, item.confirmed) { vm.answerTheme(s.entryId, it, it !in item.confirmed) }
        }
    }
}

// --- Abendkarte ---------------------------------------------------------------------------------

private const val YES = "Ja"
private const val NO = "Nein"

@Composable
fun EveningScreen(s: Screen.Evening, state: UiState, vm: AppViewModel) {
    val card = vm.evening
    val last = s.page == AppViewModel.EVENING_PAGES - 1
    val today = state.now.toLocalDate()
    fun pick(change: (EveningCard) -> EveningCard) {
        vm.editEvening(change)
        vm.nextEveningPage()
    }
    val answered = when (s.page) { 0 -> card.urge; 1 -> card.acted; 2 -> card.sleep; else -> card.moved } != null
    FlowFrame(
        if (card.day == 0L || card.day == today.toEpochDay()) "Abendkarte" else "Abendkarte, ${german("d. MMMM").format(LocalDate.ofEpochDay(card.day))}",
        vm::close, step = s.page + 1 to AppViewModel.EVENING_PAGES, onBack = if (s.page > 0) vm::back else null,
        actions = {
            if (last) MainButton("Speichern", vm::nextEveningPage)
            else if (answered) LineButton("Weiter", vm::nextEveningPage)
            else LinkButton("Frage überspringen", vm::nextEveningPage)
        },
    ) {
        when (s.page) {
            0 -> {
                Heading("Wie stark war dein stärkster Drang heute?")
                Body("Gemeint ist der Drang, etwas zu tun, das dir schadet oder das du später bereust. 0 heißt gar keiner, 5 heißt kaum auszuhalten.", large = true)
                NumberRow(0..5, card.urge, { "Drang $it von 5" }) { n -> pick { it.copy(urge = n) } }
            }
            1 -> {
                Heading("Hast du danach gehandelt?")
                Answers(listOf(NO, YES), card.acted?.let { if (it) YES else NO }) { a -> pick { it.copy(acted = a == YES) } }
            }
            2 -> {
                Heading("Wie viel hast du letzte Nacht geschlafen?")
                Answers(Sleep.entries.map { it.label }, card.sleepLabel) { a -> pick { it.copy(sleep = Sleep.entries.first { s -> s.label == a }.name) } }
            }
            3 -> {
                Heading("Hast du dich heute bewegt?")
                Answers(listOf(YES, NO), card.moved?.let { if (it) YES else NO }) { a -> pick { it.copy(moved = a == YES) } }
            }
            else -> {
                Heading("Was war heute gut?")
                Body("Freiwillig. Auch Kleines zählt.", muted = true)
                Words(card.good, { text -> vm.editEvening { it.copy(good = text) } }, "Was war heute gut?", "Zum Beispiel: Kaffee in der Sonne")
                if (card.day == today.toEpochDay() && state.usedToday.isNotEmpty()) Body("Genutzte Skills merkt sich die App selbst. Heute: ${state.usedToday.joinToString(", ")}.", muted = true)
            }
        }
    }
}

// --- Verhaltensanalyse --------------------------------------------------------------------------

private class AnalysisQuestion(val title: String, val detail: String, val options: List<String>)

private val ANALYSIS = listOf(
    AnalysisQuestion("Was war der Auslöser?", "Der Moment, in dem es gekippt ist.", listOf("Ein Gespräch", "Eine Nachricht", "Zeitdruck", "Zu viele Reize", "Ein Gedanke")),
    AnalysisQuestion("Was hat dich vorher anfällig gemacht?", "Was an diesem Tag schon an deiner Kraft gezogen hat.", listOf("Wenig Schlaf", "Nichts gegessen", "Zu viele Termine", "Streit davor", "Nichts davon")),
    AnalysisQuestion("Wie ging es dann weiter?", "Gedanken, Gefühle, Körper, in der Reihenfolge, wie du sie erinnerst.", listOf("Wut", "Angst", "Scham", "Herzklopfen", "Wollte weg")),
    AnalysisQuestion("Was hatte es für Folgen?", "Sofort und später, auch gute.", listOf("Streit", "Rückzug", "Schuldgefühl", "Kurz Erleichterung", "Keine")),
    AnalysisQuestion("Wo hättest du aussteigen können?", "An welcher Stelle hätte ein Skill gepasst?", listOf("Vor dem Gespräch", "Beim ersten Ärger", "Bevor ich geantwortet habe", "Weiß ich nicht")),
    AnalysisQuestion("Was beugt nächstes Mal vor?", "Ein kleiner Schritt reicht.", listOf("Mehr schlafen", "Vorher etwas essen", "Skill davor üben", "Früher Pause machen")),
)

private fun UiState.peakTitle(peak: CheckIn?): String {
    val at = peak?.let { local(it.at) } ?: return "Analyse"
    return "Stress ${peak.value} " + (if (at.toLocalDate() == now.toLocalDate()) "um ${at.hour} Uhr" else "am ${german("d. MMMM, H 'Uhr'").format(at)}")
}

@Composable
fun AnalysisScreen(s: Screen.Analysis, state: UiState, vm: AppViewModel) {
    val q = ANALYSIS[s.page]
    val (tapped, before) = splitAnswer(vm.analysis.answers[s.page], q.options)
    var own by rememberSaveable { mutableStateOf(before) }
    FlowFrame(
        state.peakTitle(state.checkIns.firstOrNull { it.id == vm.analysis.checkInId }), vm::close, step = s.page + 1 to ANALYSIS.size, onBack = if (s.page > 0) vm::back else null,
        actions = { MainButton(if (s.page == ANALYSIS.lastIndex) "Speichern" else "Weiter", vm::nextAnalysisPage) },
    ) {
        Heading(q.title)
        Body(q.detail, large = true)
        Chips(q.options, tapped) { vm.editAnalysis(s.page, joinAnswer(if (it in tapped) tapped - it else tapped + it, own)) }
        Words(own, { own = it; vm.editAnalysis(s.page, joinAnswer(tapped, it)) }, "Oder in deinen Worten", lines = 3)
    }
}

@Composable
fun AnalysisSavedScreen(s: Screen.AnalysisSaved, state: UiState, vm: AppViewModel) {
    val reading by vm.reading.collectAsStateWithLifecycle()
    FlowFrame("", vm::close, actions = { MainButton("Fertig", vm::close) }) {
        if (reading?.crisis == true) CrisisCard(state)
        Heading("Gespeichert", large = true)
        Body("Du findest die Antworten im Tagebuch.", large = true)
        if (s.prevention.isNotEmpty()) InfoCard {
            SubHeading("Dein Schritt fürs nächste Mal")
            Body(s.prevention, large = true)
        }
    }
}

@Composable
fun AnalysisViewScreen(s: Screen.AnalysisView, state: UiState, vm: AppViewModel) {
    val item = state.diary.filterIsInstance<DiaryItem.Analysis>().firstOrNull { it.peak.id == s.checkInId }
    val change: @Composable ColumnScope.() -> Unit = { LineButton("Antworten ändern", { vm.openAnalysis(s.checkInId) }) }
    DetailFrame("Tagebuch", vm::back, trailing = { Delete("Analyse löschen") { vm.deleteAnalysis(s.checkInId) } }, actions = change) {
        if (item == null) return@DetailFrame
        Column {
            Heading("Stress ${item.peak.value}")
            Body(state.local(item.peak.at).let { "${state.dayName(it.toLocalDate())}, ${german("H:mm 'Uhr'").format(it)}" }, muted = true)
        }
        ANALYSIS.zip(item.analysis.answers).forEach { (q, answer) -> Answered(q.title, answer) }
    }
}
