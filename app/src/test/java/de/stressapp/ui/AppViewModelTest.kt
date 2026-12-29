package de.stressapp.ui

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.stressapp.data.AppDatabase
import de.stressapp.data.CheckIn
import de.stressapp.data.SkillRun
import de.stressapp.domain.Playback
import de.stressapp.domain.ReminderPlan
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class AppViewModelTest {
    private val clock = MutableClock(ZonedDateTime.of(2026, 12, 29, 14, 0, 0, 0, ZoneId.of("Europe/Berlin")))
    private val alarms = FakeAlarms()
    private lateinit var db: AppDatabase
    private lateinit var vm: AppViewModel

    @Before fun setUp() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        vm = AppViewModel(db.dao(), alarms, clock)
        vm.finishWelcome("")
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun runs(): List<SkillRun> = runBlocking { db.dao().runs().first() }
    private fun checkIns(): List<CheckIn> = runBlocking { db.dao().checkInsSince(0).first() }
    private inline fun <reified T : Screen> screen(): T {
        assertTrue("Bildschirm ist ${vm.screen.value}", vm.screen.value is T)
        return vm.screen.value as T
    }

    @Test fun `nach dem Einrichten sind Erinnerungen geplant`() {
        screen<Screen.Home>()
        assertEquals(1, alarms.rescheduled)
    }

    @Test fun `jeder Start plant neu, falls Android den Wecker geloescht hat`() {
        AppViewModel(db.dao(), alarms, clock)
        assertEquals(2, alarms.rescheduled)
    }

    @Test fun `Start aus der Nachfrage heraus fuehrt mit Zurueck auf die Startseite`() {
        startCalm("muskeln")
        vm.finishPlayer(true)
        val run = runs().single().id
        vm = AppViewModel(db.dao(), alarms, clock)
        vm.openAfter(run)
        screen<Screen.After>()
        vm.back()
        screen<Screen.Home>()
    }

    @Test fun `niedriger Stress wird gespeichert und fuehrt zur Stimmung`() {
        vm.enterStress(2)
        screen<Screen.Saved>()
        vm.setMood(3)
        assertEquals(listOf(2 to 3), checkIns().map { it.stress to it.mood })
    }

    @Test fun `Zahl aendern ersetzt den Eintrag statt einen neuen anzulegen`() {
        vm.enterStress(2)
        vm.changeStress()
        vm.enterStress(5)
        assertEquals(listOf(5), checkIns().map { it.stress })
        screen<Screen.Suggest>()
    }

    @Test fun `mittlerer Stress zeigt zwei Uebungen, aber hoechstens drei Mal am Tag`() {
        repeat(3) {
            vm.enterStress(5)
            assertEquals(2, screen<Screen.Suggest>().skillIds.size)
            vm.goHome()
            clock.plusMinutes(30)
        }
        vm.enterStress(5)
        screen<Screen.Saved>()
    }

    @Test fun `am naechsten Tag gibt es wieder Vorschlaege`() {
        repeat(3) { vm.enterStress(5); vm.goHome() }
        clock.plusMinutes(24 * 60)
        vm.enterStress(5)
        screen<Screen.Suggest>()
    }

    @Test fun `ab sieben kommt sofort der erste Skill der Kette, auch nach drei Vorschlaegen`() {
        repeat(3) { vm.enterStress(5); vm.goHome() }
        vm.enterStress(7)
        val s = screen<Screen.Chain>()
        assertEquals("kaltes-wasser", s.skillId)
        assertEquals(1, s.position)
    }

    @Test fun `vor dem ersten kalten Wasser steht einmal der Gesundheitshinweis`() {
        vm.enterStress(8)
        vm.startChainSkill()
        screen<Screen.Caution>()
        vm.acceptCaution()
        screen<Screen.Player>()
        vm.finishPlayer(completed = true)
        vm.goHome()
        vm.enterStress(8)
        vm.startChainSkill()
        screen<Screen.Player>()
    }

    @Test fun `Kette fragt nach jedem Skill und geht dann weiter`() {
        vm.enterStress(9)
        startWithoutCaution()
        vm.finishPlayer(completed = true)
        assertEquals(9, screen<Screen.AfterChain>().before)
        vm.enterChainAfter(8)
        assertEquals("muskeln", screen<Screen.AfterChain>().nextSkillId)
        vm.nextChainSkill()
        assertEquals(2, screen<Screen.Chain>().position)
        val run = runs().single()
        assertEquals(Triple(9, 8, true), Triple(run.before, run.after, run.completed))
    }

    @Test fun `der naechste Skill der Kette startet mit dem neuen Wert`() {
        vm.enterStress(9)
        startWithoutCaution()
        vm.finishPlayer(true)
        vm.enterChainAfter(6)
        vm.nextChainSkill()
        vm.startChainSkill()
        assertEquals(6, runs().last().before)
    }

    @Test fun `ein korrigierter Wert nach dem Skill ersetzt den ersten`() {
        vm.enterStress(9)
        startWithoutCaution()
        vm.finishPlayer(true)
        vm.enterChainAfter(6)
        vm.enterChainAfter(8)
        assertEquals(8, runs().single().after)
        assertEquals(8, screen<Screen.AfterChain>().after)
    }

    @Test fun `ueberspringen zaehlt nicht als Durchgang`() {
        vm.enterStress(8)
        vm.otherChainSkill()
        assertEquals("muskeln", screen<Screen.Chain>().skillId)
        assertEquals(emptyList<SkillRun>(), runs())
    }

    @Test fun `am Ende der Kette fragt die App nach Stimmung und Ausloeser`() {
        vm.enterStress(8)
        vm.otherChainSkill()
        vm.otherChainSkill()
        vm.otherChainSkill()
        val end = screen<Screen.Closing>()
        assertTrue(end.chainDone)
        assertEquals(8, end.stress)
        vm.setMood(1)
        vm.toggleTrigger("Streit")
        vm.toggleTrigger("Zeitdruck")
        vm.toggleTrigger("Streit")
        assertEquals(CheckIn(1, clock.millis(), 8, 1, "Zeitdruck"), checkIns().single())
    }

    @Test fun `Nachfrage kommt zehn Minuten nach einer ruhigen Uebung`() {
        startCalm("ausatmen")
        vm.finishPlayer(true)
        screen<Screen.Waiting>()
        assertEquals(listOf(1L to clock.zoned().plusMinutes(10)), alarms.followUps)
        assertEquals(1L, vm.state.value.openQuestion?.id)
        vm.openAfter(1)
        vm.enterAfter(3)
        assertEquals(3, runs().single().after)
        assertNull(vm.state.value.openQuestion)
        assertEquals(3, screen<Screen.Closing>().stress)
        assertEquals(listOf(1L), alarms.cancelled)
    }

    @Test fun `in der Ruhezeit fragt die App sofort statt spaeter zu klingeln`() {
        clock.now = clock.now.withHour(21)
        startCalm("ausatmen")
        vm.finishPlayer(true)
        screen<Screen.After>()
        assertEquals(0, alarms.followUps.size)
    }

    @Test fun `abgebrochene Uebung zaehlt nicht fuer die Wirkung`() {
        startCalm("ausatmen")
        vm.finishPlayer(completed = false)
        screen<Screen.Home>()
        assertFalse(runs().single().completed)
        assertEquals(0, vm.state.value.outcomes.size)
        assertNull(vm.state.value.openQuestion)
    }

    @Test fun `Ueben ohne Stressangabe fragt danach nichts, zaehlt aber als geuebt`() {
        vm.startPractice("stop")
        vm.finishPlayer(true)
        screen<Screen.Practiced>()
        assertEquals(setOf("stop"), vm.state.value.practiced)
        assertNull(runs().single().askAt)
    }

    @Test fun `alte offene Nachfragen verschwinden nach drei Stunden`() {
        startCalm("ausatmen")
        vm.finishPlayer(true)
        clock.plusMinutes(181)
        vm.refresh()
        assertNull(vm.state.value.openQuestion)
    }

    @Test fun `Zurueck geht einen Schritt und endet auf der Startseite`() {
        vm.selectTab(Screen.Skills)
        vm.openSkill("stop")
        vm.back()
        screen<Screen.Skills>()
        vm.back()
        screen<Screen.Home>()
        assertFalse(vm.canGoBack.value)
    }

    @Test fun `Zurueck aus einer laufenden Uebung bricht sie ab`() {
        vm.enterStress(5)
        vm.startSuggested("muskeln")
        vm.back()
        screen<Screen.Home>()
        assertFalse(runs().single().completed)
    }

    @Test fun `Abbrechen in der Kette fuehrt zum selben Skill zurueck, dort geht ein anderer`() {
        vm.enterStress(8)
        startWithoutCaution()
        vm.back()
        assertEquals(Screen.Chain("kaltes-wasser", 1, 3, 8), vm.screen.value)
        assertFalse(runs().single().completed)
        vm.otherChainSkill()
        assertEquals("muskeln", screen<Screen.Chain>().skillId)
    }

    @Test fun `bei der Staerke gilt nur die letzte Antwort, bei Gefuehlen mehrere`() {
        vm.startPractice("gefuehl-benennen")
        vm.answer("Wut")
        vm.answer("Scham")
        vm.nextStep()
        vm.answer("mittel")
        vm.answer("stark")
        assertEquals(listOf(listOf("Wut", "Scham"), listOf("stark")), vm.answers.value.values.toList())
    }

    @Test fun `Kette aendern haelt mindestens einen und hoechstens vier Skills`() {
        listOf("ausatmen", "stop").forEach(vm::toggleInChain)
        assertEquals(listOf("kaltes-wasser", "muskeln", "fuenf-sinne", "ausatmen"), vm.state.value.settings.chain)
        vm.moveInChain("ausatmen", -1)
        assertEquals(listOf("kaltes-wasser", "muskeln", "ausatmen", "fuenf-sinne"), vm.state.value.settings.chain)
        listOf("kaltes-wasser", "muskeln", "ausatmen", "fuenf-sinne").forEach(vm::toggleInChain)
        assertEquals(listOf("fuenf-sinne"), vm.state.value.settings.chain)
    }

    @Test fun `heute pausieren und fortsetzen plant neu`() {
        vm.setPausedToday(true)
        assertEquals(clock.zoned().toLocalDate(), vm.state.value.settings.pausedOn)
        vm.setPausedToday(false)
        assertNull(vm.state.value.settings.pausedOn)
        assertEquals(3, alarms.rescheduled)
    }

    private fun startWithoutCaution() {
        vm.startChainSkill()
        if (vm.screen.value is Screen.Caution) vm.acceptCaution()
    }

    private fun startCalm(id: String) {
        vm.enterStress(5)
        vm.startSuggested(id)
        screen<Screen.Player>()
    }

    class FakeAlarms : Alarms {
        var rescheduled = 0
        val followUps = mutableListOf<Pair<Long, ZonedDateTime>>()
        val cancelled = mutableListOf<Long>()
        override suspend fun reschedule(plan: ReminderPlan) { rescheduled++ }
        override fun followUp(runId: Long, at: ZonedDateTime) { followUps += runId to at }
        override fun cancelFollowUp(runId: Long) { cancelled += runId }
    }

    class MutableClock(var now: ZonedDateTime) : Clock() {
        override fun getZone(): ZoneId = now.zone
        override fun withZone(zone: ZoneId) = this
        override fun instant(): Instant = now.toInstant()
        fun plusMinutes(m: Long) { now = now.plusMinutes(m) }
        fun zoned() = now
    }
}
