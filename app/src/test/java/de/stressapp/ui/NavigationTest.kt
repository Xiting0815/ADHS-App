package de.stressapp.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.stressapp.data.AppDatabase
import de.stressapp.llm.EntryReader
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tippen, Wischen und Zurück am echten Bildschirm. Jede Wischgeste gibt es auch als Knopf. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "de-w384dp-h832dp-xhdpi")
class NavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: AppDatabase
    private lateinit var vm: AppViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val clock = AppViewModelTest.MutableClock(ZonedDateTime.of(2026, 12, 29, 14, 2, 0, 0, ZoneId.of("Europe/Berlin")))
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        vm = AppViewModel(db.dao(), AppViewModelTest.FakeAlarms(), clock, EntryReader(AppViewModelTest.FakeModel()), AppViewModelTest.FakeDictation())
        vm.finishWelcome()
        compose.setContent { StressTheme(dark = false) { App(vm) } }
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun tab(name: String) = compose.onNode(hasText(name) and hasClickAction())
    private fun swipe(left: Boolean) {
        compose.onRoot().performTouchInput { if (left) swipeLeft() else swipeRight() }
        compose.waitForIdle()
    }

    @Test fun `seitlich wischen wechselt den Bereich, die Leiste unten geht mit`() {
        swipe(left = true)
        assertEquals(Screen.Diary, vm.screen.value)
        tab("Tagebuch").assertIsSelected()
        swipe(left = true)
        assertEquals(Screen.Skills, vm.screen.value)
        swipe(left = false)
        assertEquals(Screen.Diary, vm.screen.value)
    }

    @Test fun `ein Tipp unten springt auch ueber mehrere Bereiche`() {
        tab("Woche").performClick()
        compose.waitForIdle()
        assertEquals(Screen.Week, vm.screen.value)
        compose.onNodeWithText("Am Sonntag siehst du hier deine erste Woche").assertIsDisplayed()
        tab("Heute").performClick()
        compose.onNodeWithText("Wie hoch ist dein Stress jetzt?").assertIsDisplayed()
        assertEquals(Screen.Home, vm.screen.value)
    }

    @Test fun `nach einem Ablauf steht der Bereich wieder da, aus dem er kam`() {
        tab("Tagebuch").performClick()
        compose.onNodeWithText("Eintrag schreiben").performClick()
        compose.onNodeWithContentDescription("Schließen").performClick()
        compose.waitForIdle()
        assertEquals(Screen.Diary, vm.screen.value)
        compose.onNodeWithText("Eintrag schreiben").assertIsDisplayed()
    }

    @Test fun `gespeichert wird aus jedem Bereich, danach steht das Tagebuch offen`() {
        compose.onNodeWithText("Ins Tagebuch schreiben").performClick()
        compose.onNodeWithContentDescription("Was ist passiert?").performTextInput("Freund hat abgesagt")
        compose.onNodeWithText("Jetzt speichern").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Schließen").performClick()
        compose.waitForIdle()
        assertEquals(Screen.Diary, vm.screen.value)
        compose.onNodeWithText("Freund hat abgesagt").assertIsDisplayed()
    }

    @Test fun `an der Kopfzeile nach unten wischen schliesst, ein kurzer Zug nicht`() {
        vm.write()
        vm.editDraft(0, "Angefangen")
        compose.waitForIdle()
        val header = compose.onNodeWithText("Tagebuch")
        header.performTouchInput { swipeDown(startY = centerY, endY = centerY + 60) }
        compose.waitForIdle()
        assertEquals(Screen.Write(0), vm.screen.value)
        header.performTouchInput { swipeDown(startY = centerY, endY = centerY + 900) }
        compose.waitForIdle()
        assertEquals(Screen.Home, vm.screen.value)
        assertEquals("Angefangen", vm.draft[0])
        compose.onNodeWithText("Dein angefangener Text wartet").assertIsDisplayed()
    }

    @Test fun `Zurueck geht eine Frage zurueck und aus einem Bereich nach Heute`() {
        fun back() {
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
        }
        tab("Tagebuch").performClick()
        vm.write()
        vm.editDraft(0, "Text")
        vm.nextWritePage()
        compose.waitForIdle()
        back()
        assertEquals(Screen.Write(0), vm.screen.value)
        back()
        assertEquals(Screen.Diary, vm.screen.value)
        back()
        assertEquals(Screen.Home, vm.screen.value)
        compose.onNodeWithText("Wie hoch ist dein Stress jetzt?").assertIsDisplayed()
    }
}
