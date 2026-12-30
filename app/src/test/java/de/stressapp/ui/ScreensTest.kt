package de.stressapp.ui

import de.stressapp.data.Reminder
import de.stressapp.domain.Delivery
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.stressapp.data.AppDao
import de.stressapp.data.AppDatabase
import de.stressapp.data.ChainAnalysis
import de.stressapp.data.CheckIn
import de.stressapp.data.DiaryEntry
import de.stressapp.data.DiaryItem
import de.stressapp.data.EveningCard
import de.stressapp.data.SkillRun
import de.stressapp.domain.Place
import de.stressapp.llm.CrisisSigns
import de.stressapp.llm.EntryReader
import de.stressapp.llm.LanguageModel
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Rendert jeden Bildschirm und prüft Knopfgrößen, Beschriftungen und abgeschnittenen Text. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "de-w360dp-h780dp-xhdpi")
class ScreensTest(private val name: String, private val mode: Mode, private val open: AppViewModel.() -> Unit) {
    enum class Mode { HELL, DUNKEL, GROSS }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: AppDatabase

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test fun bildschirm() {
        if (mode == Mode.GROSS) RuntimeEnvironment.setQualifiers("+h2600dp")
        val clock = AppViewModelTest.MutableClock(ZonedDateTime.of(2026, 12, 29, 14, 2, 0, 0, ZoneId.of("Europe/Berlin")))
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        dao = db.dao()
        val vm = AppViewModel(db.dao(), AppViewModelTest.FakeAlarms(), clock, EntryReader(model), dictation)
        if (name != "01-einfuehrung") {
            if (name in EMPTY) Unit else fill(clock.now)
            vm.finishWelcome()
            vm.setPerson("Anna")
            clock.now = clock.now.withHour(if ("abend" in name) 19 else 14).withMinute(35)
            vm.refresh()
            vm.open()
        }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalExerciseSound provides { _, _ -> Silent }, LocalDensity provides Density(density.density, if (mode == Mode.GROSS) 2f else 1f)) {
                StressTheme(dark = mode == Mode.DUNKEL) { App(vm) }
            }
        }
        compose.onRoot().captureRoboImage("build/bilder/$name-${mode.name.lowercase()}.png")
        checkAccessibility()
    }

    private val dictation = AppViewModelTest.FakeDictation(when (name) { "95-sprechen-laden" -> LanguageModel.Status.NEEDS_DOWNLOAD; "98-schreiben-ohne-sprechen" -> LanguageModel.Status.UNAVAILABLE; else -> LanguageModel.Status.READY })

    /** Antwortet wie das Sprachmodell. Bei „Warte“ bleibt die Antwort aus. */
    private val model = object : LanguageModel {
        override suspend fun status() = LanguageModel.Status.READY
        override suspend fun answer(prompt: String) = if ("\"Warte\"" in prompt) awaitCancellation() else if (prompt == CrisisSigns.prompt(HEAVY)) "ja" else if ("ihm egal" in prompt) "Ablehnung, Selbstabwertung" else "nein"
        override suspend fun download(onBytes: (Long) -> Unit) = Unit
        override suspend fun name() = "Test"
        override fun close() = Unit
    }

    private object Silent : ExerciseSound {
        override val speaking = false
        override fun say(files: List<String>) = Unit
        override fun play() = Unit
        override fun pause() = Unit
        override fun release() = Unit
    }

    private fun checkAccessibility() {
        val density = compose.density.density
        compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { node ->
            val label = node.label()
            assertTrue("$name: Knopf ohne Beschriftung", label.isNotBlank())
            // Unterhalb des sichtbaren Bereichs ist die Tippfläche beschnitten, dann zählt die eigene Größe.
            val width = maxOf(node.touchBoundsInRoot.width, node.size.width.toFloat()) / density
            val height = maxOf(node.touchBoundsInRoot.height, node.size.height.toFloat()) / density
            assertTrue("$name: „$label“ ist nur $width x $height dp groß", width >= 47.9f && height >= 47.9f)
        }
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        texts.forEach { node ->
            val out = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            out.forEach {
                // Listen kürzen lange Einträge absichtlich mit „…“, ganz stehen sie im Eintrag selbst.
                assertTrue("$name: Text abgeschnitten: ${node.label()}", it.layoutInput.overflow == TextOverflow.Ellipsis || !it.isCut())
                assertTrue("$name: Wort zerrissen: ${node.label()}", !it.breaksWord())
            }
        }
    }

    // Zwei Pixel Spielraum, weil Compose die Größen rundet.
    private fun TextLayoutResult.isCut() =
        multiParagraph.didExceedMaxLines || multiParagraph.height > size.height + 2 || (0 until lineCount).any { getLineRight(it) - getLineLeft(it) > size.width + 2 }

    private fun TextLayoutResult.breaksWord(): Boolean {
        val text = layoutInput.text.text
        return (0 until lineCount - 1).map { getLineEnd(it) }.any { it in 1 until text.length && text[it - 1].isLetter() && text[it].isLetter() }
    }

    private fun SemanticsNode.label(): String =
        (config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }).joinToString(" ")

    /** Zwei Wochen mit erfundenen Einträgen. */
    private fun fill(now: ZonedDateTime) = runBlocking {
        val dao = db.dao()
        fun ms(daysAgo: Int, hour: Int) = now.minusDays(daysAgo.toLong()).withHour(hour).withMinute(0).toInstant().toEpochMilli()
        for (day in 13 downTo 1) listOf(8 to 3, 12 to 4 + day % 3, 16 to if (day % 4 == 2) 8 else 5, 18 to 3).forEach { (hour, stress) ->
            dao.insert(CheckIn(at = ms(day, hour), stress = stress, mood = (4 - stress / 3), triggers = if (stress >= 7) "Ablehnung" else ""))
        }
        listOf(8 to 3, 10 to 4, 12 to 8).forEach { (hour, stress) -> dao.insert(CheckIn(at = ms(0, hour), stress = stress)) }
        repeat(3) { dao.insert(SkillRun(skillId = "muskeln", checkInId = 1, startedAt = ms(1, 12), finishedAt = ms(1, 13), before = 6, after = 4 - it % 2, completed = true)) }
        repeat(4) { dao.insert(SkillRun(skillId = "kaltes-wasser", checkInId = 1, startedAt = ms(0, 8), finishedAt = ms(0, 9), before = 8, after = 6, completed = true, chain = true)) }
        dao.upsert(Reminder(ms(0, 8), ms(0, 8), Delivery.SHOWN.name))
        dao.upsert(Reminder(ms(0, 10), ms(0, 10), Delivery.DND.name))
        dao.upsert(Reminder(ms(0, 12), ms(0, 12), Delivery.ANSWERED.name))
        dao.upsert(Reminder(ms(0, 14), ms(0, 14), Delivery.SHOWN.name))
        val first = dao.insert(DiaryEntry(at = ms(2, 17), happened = "Mein Freund hat kurzfristig abgesagt und ich saß allein da.", thought = "Dachte, ich bin egal. War traurig und wütend.", helped = "Spazieren gehen."))
        dao.answer(first, "Ablehnung", true)
        dao.insert(DiaryEntry(at = ms(1, 21), happened = "Ruhiger Abend mit einem Buch."))
        dao.upsert(EveningCard(now.toLocalDate().toEpochDay() - 1, urge = 2, acted = false, sleep = "NORMAL", moved = true, good = "Kaffee in der Sonne"))
        val peak = dao.checkInsSince(0).first().last { it.at < ms(1, 0) && it.stress >= 7 }
        dao.upsert(ChainAnalysis(peak.id, ms(1, 18), "Eine Nachricht", "Wenig Schlaf", "Wut, Wollte weg", "Rückzug", "Bevor ich geantwortet habe", "Früher Pause machen"))
    }

    companion object {
        private const val HEAVY = "Schwerer Tag."
        /** Erster Tag: noch keine Einträge. */
        private val EMPTY = setOf("01-einfuehrung", "03-heute-leer", "31-tagebuch-leer", "51-woche-leer")

        private fun AppViewModel.playChain() { quick(8); startChainSkill(); acceptCaution() }
        private fun AppViewModel.entry(text: String) { write(); editDraft(0, text); saveEntry() }
        private fun AppViewModel.eveningTo(page: Int) { openEvening(); editEvening { it.copy(urge = 3) }; repeat(page) { nextEveningPage() } }
        private fun AppViewModel.peak() { quick(4); goHome(); openAnalysis(state.value.peak!!.id) }

        private fun AppViewModel.fillBox() {
            pack("box:igelball", Place.BAG); triedThing("box:igelball")
            pack("box:gummiband", Place.BAG); triedThing("box:gummiband")
            pack("box:foto", Place.HOME); messageShown()
        }
        /** Zwei Wochen, in denen das Level regelmäßig höher lag. */
        private fun AppViewModel.levels() = runBlocking {
            for (day in 14 downTo 0) repeat(3) { dao!!.insert(CheckIn(at = state.value.now.minusDays(day.toLong()).withHour(9 + it).toInstant().toEpochMilli(), stress = 3, level = 5, answers = "2,2,2,-,0,0", version = (day + it) % 3, tookMs = 47_000)) }
            refresh()
        }
        private var dao: AppDao? = null

        private val screens: List<Pair<String, AppViewModel.() -> Unit>> = listOf(
            "01-einfuehrung" to {},
            "02-heute" to {},
            "03-heute-leer" to {},
            "04-heute-eingetragen" to { quick(4); goHome() },
            "05-heute-nachfrage" to { quick(5); startSuggested("muskeln"); finishPlayer(true); goHome() },
            "06-heute-abend" to {},
            "07-stress" to { askStress() },
            "08-stimmung" to { quick(2) },
            "09-gespeichert" to { quick(2); setMood(3) },
            "10-zahl-aendern" to { quick(2); changeStress() },
            "11-vorschlag" to { quick(5) },
            "12-uebung" to { quick(5); startSuggested("muskeln"); tick(12_000) },
            "13-atmen" to { quick(5); startSuggested("ausatmen"); tick(5_000) },
            "14-gefuehl" to { quick(5); startSuggested("gefuehl-benennen"); answer("Wut"); answer("Scham") },
            "15-warten" to { quick(5); startSuggested("gefuehl-benennen"); answer("Wut"); nextStep(); answer("stark"); nextStep(); nextStep(); nextStep() },
            "16-danach" to { quick(5); startSuggested("muskeln"); finishPlayer(true); openAfter(8) },
            "17-ergebnis" to { quick(5); startSuggested("muskeln"); finishPlayer(true); openAfter(8); enterAfter(3) },
            "18-geuebt" to { startPractice("stop"); finishPlayer(true) },
            "70-frage" to { enterStress(3) },
            "71-frage-spaeter" to { enterStress(3); answers(1, 0, 2); back() },
            "72-vergleich" to { enterStress(3); answers(2, 3, 1, 3) },
            "73-vergleich-niedriger" to { enterStress(6); answers(1, 0, 0, 1, 0, 1) },
            "74-zusatzfrage" to { enterStress(3); answers(1, 0, 0, 1, 0, 2) },
            "75-grund" to { enterStress(5); answers(2, 2, 0, 3, 0, 1); answerNote(null); toggleTrigger("Ablehnung oder Kritik") },
            "76-vorschlag-grund" to { enterStress(5); answers(2, 2, 0, 3, 0, 1); answerNote(null); toggleTrigger("Zu viele Reize"); finishReasons(true) },
            "77-vorschlag-abstand" to { enterStress(2); answers(0, 1, 0, 0, 3, 1) },
            "78-gespeichert-level" to { enterStress(3); answers(1, 0, 0, 1, 0, 2); answerNote(null); setMood(3) },
            "79-heute-level" to { enterStress(3); numberOnlyToday(); goHome(); messageShown() },
            "80-level-info" to { levels(); open(Screen.Options); open(Screen.LevelInfo) },
            "81-woche-anpassung" to { levels(); openWeek() },
            "82-box-leer" to { selectTab(Screen.Skills); open(Screen.Box) },
            "83-box" to { fillBox(); selectTab(Screen.Skills); open(Screen.Box) },
            "84-gegenstand" to { pack("box:kuehlpack", Place.HOME); open(Screen.Box); open(Screen.BoxThing("box:kuehlpack")) },
            "85-gegenstand-genutzt" to { fillBox(); open(Screen.Box); open(Screen.BoxThing("box:igelball")) },
            "86-eigenes" to { open(Screen.Box); open(Screen.OwnThing) },
            "87-kette-gegenstand" to { fillBox(); quick(8); otherChainSkill() },
            "88-vorschlag-gegenstand" to { fillBox(); quick(5) },
            "89-skills-mit-box" to { fillBox(); selectTab(Screen.Skills) },
            "90-kette-aendern-box" to { fillBox(); selectTab(Screen.Skills); open(Screen.ChainEdit) },
            "91-traumreise-vorher" to { startPractice("traumreise") },
            "92-traumreise" to { startPractice("traumreise"); startReady(short = false); tick(100_000) },
            "93-traumreise-rueckweg" to { startPractice("traumreise"); startReady(short = false); tick(100_000); close() },
            "94-skill-traumreise" to { selectTab(Screen.Skills); openSkill("traumreise") },
            "20-kette" to { quick(8) },
            "21-vorsicht" to { quick(8); startChainSkill() },
            "22-kaltes-wasser" to { playChain(); tick(20_000) },
            "23-nach-kette" to { playChain(); finishPlayer(true) },
            "24-kette-hoch" to { playChain(); finishPlayer(true); enterChainAfter(7) },
            "25-kette-ruhiger" to { playChain(); finishPlayer(true); enterChainAfter(4) },
            "26-schluss" to { quick(8); otherChainSkill(); otherChainSkill(); otherChainSkill(); toggleTrigger("Zeitdruck oder Überforderung"); setMood(1) },
            "30-tagebuch" to { quick(4); selectTab(Screen.Diary) },
            "31-tagebuch-leer" to { selectTab(Screen.Diary) },
            "32-schreiben" to { write() },
            "95-sprechen-laden" to { write() },
            "96-sprechen" to { write(); editDraft(0, "Mein Freund hat kurzfristig abgesagt."); checkSpeech(); speak() },
            "98-schreiben-ohne-sprechen" to { write() },
            "33-schreiben-2" to { write(); editDraft(0, "Freund hat abgesagt."); nextWritePage(); editDraft(1, "Dachte, ich bin egal.") },
            "34-liest" to { entry("Warte") },
            "35-stimmt-das" to { entry("Freund hat abgesagt, ich bin ihm egal."); answerTheme(3, "Ablehnung", true); answerTheme(3, "Selbstabwertung", false) },
            "36-kein-thema" to { entry("Ruhiger Tag.") },
            "37-schwer" to { entry(HEAVY) },
            "38-eintrag" to { selectTab(Screen.Diary); open(Screen.EntryView(1)) },
            "40-abend-1" to { eveningTo(0) },
            "41-abend-2" to { eveningTo(1) },
            "42-abend-3" to { eveningTo(2) },
            "43-abend-4" to { eveningTo(3) },
            "44-abend-5" to { eveningTo(4) },
            "45-analyse" to { peak(); editAnalysis(0, "Ein Gespräch, mit der Chefin") },
            "46-analyse-gespeichert" to { peak(); repeat(5) { nextAnalysisPage() }; editAnalysis(5, "Früher Pause machen"); nextAnalysisPage() },
            "47-analyse-ansehen" to { selectTab(Screen.Diary); state.value.diary.filterIsInstance<DiaryItem.Analysis>().first().let { open(Screen.AnalysisView(it.peak.id)) } },
            "50-woche" to { openWeek() },
            "51-woche-leer" to { openWeek() },
            "52-woche-davor" to { openWeek(); moveWeek(-1) },
            "53-muster" to { openWeek(); open(Screen.PatternView(state.value.week!!.pattern!!)) },
            "60-skills" to { selectTab(Screen.Skills) },
            "61-skill" to { selectTab(Screen.Skills); openSkill("kaltes-wasser") },
            "62-kette-aendern" to { selectTab(Screen.Skills); toggleInChain("ausatmen"); open(Screen.ChainEdit) },
            "63-einstellungen" to { mutePattern("Ablehnung"); open(Screen.Options) },
            "64-puenktlich" to { open(Screen.Options); open(Screen.Punctual) },
            "65-sprachtest" to { open(Screen.Options); open(Screen.LanguageTest) },
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun parameters(): List<Array<Any>> = screens.flatMap { (name, open) -> Mode.entries.map { arrayOf(name, it, open) } }
    }
}
