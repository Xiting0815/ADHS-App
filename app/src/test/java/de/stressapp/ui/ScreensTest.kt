package de.stressapp.ui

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
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.stressapp.data.AppDatabase
import de.stressapp.data.CheckIn
import de.stressapp.data.SkillRun
import de.stressapp.domain.Module
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        if (mode == Mode.GROSS) RuntimeEnvironment.setQualifiers("+h1500dp")
        val clock = AppViewModelTest.MutableClock(ZonedDateTime.of(2026, 12, 29, 14, 2, 0, 0, ZoneId.of("Europe/Berlin")))
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        val vm = AppViewModel(db.dao(), AppViewModelTest.FakeAlarms(), clock)
        if (name != "01-willkommen") {
            fill(clock.now)
            vm.finishWelcome("Anna")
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
                assertTrue("$name: Text abgeschnitten: ${node.label()}", !it.isCut())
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

    private fun fill(now: ZonedDateTime) = runBlocking {
        fun ms(h: Int) = now.withHour(h).withMinute(0).toInstant().toEpochMilli()
        listOf(8 to 3, 10 to 4, 12 to 6).forEach { (h, s) -> db.dao().insert(CheckIn(at = ms(h), stress = s)) }
        repeat(3) { db.dao().insert(SkillRun(skillId = "muskeln", checkInId = 1, startedAt = ms(8), finishedAt = ms(9), before = 6, after = 4 - it % 2, completed = true)) }
        repeat(4) { db.dao().insert(SkillRun(skillId = "kaltes-wasser", checkInId = 1, startedAt = ms(8), finishedAt = ms(9), before = 8, after = 6, completed = true, chain = true)) }
    }

    companion object {
        private fun AppViewModel.playChain() { enterStress(8); startChainSkill(); acceptCaution() }

        private val screens: List<Pair<String, AppViewModel.() -> Unit>> = listOf(
            "01-willkommen" to {},
            "02-heute" to {},
            "03-gespeichert" to { enterStress(2); setMood(3) },
            "04-vorschlag" to { enterStress(5) },
            "05-uebung" to { enterStress(5); startSuggested("muskeln"); tick(12_000) },
            "06-atmen" to { enterStress(5); startSuggested("ausatmen"); tick(5_000) },
            "07-gefuehl" to { enterStress(5); startSuggested("gefuehl-benennen"); answer("Wut"); answer("Scham") },
            "08-warten" to { enterStress(5); startSuggested("gefuehl-benennen"); answer("Wut"); nextStep(); answer("stark"); nextStep(); nextStep(); nextStep() },
            "09-danach" to { enterStress(5); startSuggested("muskeln"); finishPlayer(true); openAfter(8); enterAfter(3); toggleTrigger("Zeitdruck"); setMood(2) },
            "10-offene-nachfrage" to { enterStress(5); startSuggested("muskeln"); finishPlayer(true); goHome() },
            "11-kette" to { enterStress(8) },
            "12-vorsicht" to { enterStress(8); startChainSkill() },
            "13-kaltes-wasser" to { playChain(); tick(20_000) },
            "14-nach-kette" to { playChain(); finishPlayer(true); enterChainAfter(7) },
            "15-kette-zu-ende" to { enterStress(8); otherChainSkill(); otherChainSkill(); otherChainSkill() },
            "16-skills" to { selectTab(Screen.Skills) },
            "17-modul" to { selectTab(Screen.Skills); openModule(Module.STRESSTOLERANZ) },
            "18-skill" to { selectTab(Screen.Skills); openSkill("fakten-pruefen") },
            "19-kette-ansehen" to { selectTab(Screen.Skills); open(Screen.ChainView) },
            "20-kette-aendern" to { selectTab(Screen.Skills); toggleInChain("ausatmen"); open(Screen.ChainEdit) },
            "21-einstellungen" to { selectTab(Screen.Options) },
            "22-sprachtest" to { selectTab(Screen.Options); open(Screen.LanguageTest) },
            "23-geuebt" to { startPractice("stop"); finishPlayer(true) },
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun parameters(): List<Array<Any>> = screens.flatMap { (name, open) -> Mode.entries.map { arrayOf(name, it, open) } }
    }
}
