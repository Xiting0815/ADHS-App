package de.stressapp.ui

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.stressapp.data.AppDatabase
import de.stressapp.data.CheckIn
import de.stressapp.data.SkillRun
import de.stressapp.data.value
import de.stressapp.domain.BoxCatalog
import de.stressapp.domain.Journey
import de.stressapp.domain.Place
import de.stressapp.domain.Sense
import de.stressapp.domain.SkillCatalog
import de.stressapp.domain.Sleep
import de.stressapp.domain.Strength
import de.stressapp.domain.Vulnerable
import de.stressapp.llm.EntryReader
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

/** Die Abfrage mit Fragen und die Skill-Box, vom ersten Tipp bis zum gespeicherten Wert. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class SurveyFlowTest {
    // 12 Uhr: Zu dieser Zeit kommt keine Zusatzfrage.
    private val clock = AppViewModelTest.MutableClock(ZonedDateTime.of(2026, 12, 29, 12, 0, 0, 0, ZoneId.of("Europe/Berlin")))
    private lateinit var db: AppDatabase
    private lateinit var vm: AppViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        vm = AppViewModel(db.dao(), AppViewModelTest.FakeAlarms(), clock, EntryReader(AppViewModelTest.FakeModel()), AppViewModelTest.FakeDictation())
        vm.finishWelcome()
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun checkIn(): CheckIn = runBlocking { db.dao().checkInsSince(0).first() }.last()
    private fun runs(): List<SkillRun> = runBlocking { db.dao().runs().first() }
    private inline fun <reified T : Screen> screen(): T {
        assertTrue("Bildschirm ist ${vm.screen.value}", vm.screen.value is T)
        return vm.screen.value as T
    }

    // --- Beispiele A bis E ---

    @Test fun `A, ruhiger Vormittag endet ohne Uebung`() {
        vm.enterStress(3)
        clock.now = clock.now.plusSeconds(40)
        vm.answers(1, 0, 0, 1, 0, 2)
        assertEquals(Screen.Mood(1, 3, computed = true), vm.screen.value)
        val c = checkIn()
        assertEquals(listOf<Any?>(3, 3, "1,0,0,1,0,2", 40_000L), listOf(c.stress, c.level, c.answers, c.tookMs))
        assertTrue(c.version in 0..2)
    }

    @Test fun `B, bei 3 und 7 entscheidet die Wahl, 7 startet die Kette`() {
        vm.enterStress(3)
        vm.answers(2, 3, 1, 3)
        assertEquals(Screen.Compare(1, 3, 7), vm.screen.value)
        vm.choose(own = false)
        val s = screen<Screen.Chain>()
        assertEquals("kaltes-wasser", s.skillId)
        assertEquals("vorher und nachher zählt nur die eigene Zahl", 3, s.stress)
        assertEquals(7, checkIn().value)
    }

    @Test fun `B, passt die eigene Zahl besser, gilt sie`() {
        vm.enterStress(3)
        vm.answers(2, 3, 1, 3)
        vm.choose(own = true)
        assertEquals(Screen.Mood(1, 3), vm.screen.value)
        assertEquals(3 to 7, checkIn().value to checkIn().level)
    }

    @Test fun `C, nach einer Absage passt Fakten pruefen`() {
        vm.enterStress(5)
        vm.answers(2, 2, 0, 3, 0, 1)
        assertEquals(6, screen<Screen.Reasons>().stress)
        vm.toggleTrigger("Ablehnung oder Kritik")
        vm.finishReasons(known = true)
        val s = screen<Screen.Suggest>()
        assertEquals("fakten-pruefen", s.skillIds.first())
        assertEquals("Passt zu „Ablehnung oder Kritik“.", s.why)
        vm.startSuggested("fakten-pruefen")
        assertEquals(5, runs().single().before)
        assertTrue(checkIn().suggested)
    }

    @Test fun `D, ab 7 startet die Kette sofort ohne Fragen`() {
        vm.enterStress(8)
        screen<Screen.Chain>()
        assertEquals("" to null, checkIn().answers to checkIn().level)
    }

    @Test fun `E, bei starkem Abstand kommt zuerst Fuenf Sinne`() {
        vm.enterStress(2)
        vm.answers(0, 1, 0, 0, 3, 1)
        val s = screen<Screen.Suggest>()
        assertEquals("fuenf-sinne", s.skillIds.first())
        assertEquals(4, s.stress)
    }

    // --- Sonderfälle ---

    @Test fun `starker Drang bei hohem Level stellt STOP an den Anfang der Kette`() {
        vm.enterStress(5)
        vm.answers(3, 3, 3)
        assertEquals("nach der Rechnung stehen 5 und 8 weit auseinander", Screen.Compare(1, 5, 8), vm.screen.value)
        vm.choose(own = false)
        assertEquals("stop", screen<Screen.Chain>().skillId)
        vm.otherChainSkill()
        assertEquals("kaltes-wasser", screen<Screen.Chain>().skillId)
    }

    @Test fun `eine einzelne sehr starke Antwort bietet auch bei niedrigem Level etwas an`() {
        vm.enterStress(3)
        vm.answers(4, 0, 0, 0, 0, 0)
        assertEquals("muskeln", screen<Screen.Suggest>().skillIds.first())
    }

    @Test fun `ohne bekannten Grund richtet sich der Vorschlag nach dem staerksten Bereich`() {
        vm.enterStress(5)
        vm.answers(2, 2, 0, 3, 0, 1)
        vm.finishReasons(known = false)
        assertEquals("nicht-bewerten", screen<Screen.Suggest>().skillIds.first())
    }

    @Test fun `Sport oder Vorfreude ist kein Stress`() {
        vm.enterStress(6)
        vm.answers(3, 2, 0, 2, 0, 0)
        vm.toggleTrigger("Sport oder Vorfreude")
        vm.finishReasons(known = true)
        screen<Screen.Mood>()
        assertNull(vm.state.value.week?.mean)
        assertFalse("im Tag bleibt der Eintrag sichtbar", vm.state.value.questionDue)
    }

    @Test fun `Heute nur die Zahl gilt bis morgen`() {
        vm.enterStress(3)
        vm.numberOnlyToday()
        screen<Screen.Mood>()
        vm.goHome()
        clock.plusMinutes(120)
        vm.enterStress(5)
        assertEquals("auch ohne Frage nach dem Grund", 2, screen<Screen.Suggest>().skillIds.size)
        vm.goHome()
        clock.now = clock.now.plusDays(1).withHour(12)
        vm.enterStress(3)
        screen<Screen.Question>()
    }

    @Test fun `Zurueck geht Frage fuer Frage, Antworten bleiben stehen`() {
        vm.enterStress(3)
        vm.answers(1, 2)
        vm.back()
        assertEquals(Screen.Question(1, 1), vm.screen.value)
        assertEquals(listOf(1, 2), vm.survey.answers)
        vm.back()
        vm.back()
        assertEquals(Screen.ChangeStress(1), vm.screen.value)
        vm.enterStress(4)
        assertEquals("weiter bei der ersten offenen Frage", Screen.Question(1, 2), vm.screen.value)
        assertEquals(4, checkIn().stress)
    }

    @Test fun `ein doppelter Tipp beantwortet nicht die naechste Frage`() {
        vm.enterStress(3)
        vm.answerQuestion(0, 4)
        vm.answerQuestion(0, 4)
        assertEquals(Screen.Question(1, 1), vm.screen.value)
        assertEquals("4", checkIn().answers)
    }

    @Test fun `wer mittendrin schliesst, verliert nichts`() {
        vm.enterStress(5)
        vm.answers(1, 2)
        vm.close()
        screen<Screen.Home>()
        assertEquals("1,2", checkIn().answers)
        assertEquals(5, checkIn().value)
        assertEquals("Gespeichert", vm.message.value?.text)
    }

    @Test fun `die Zahl laesst sich nach den Fragen aendern, ohne alles neu zu beantworten`() {
        vm.enterStress(5)
        vm.answers(2, 2, 0, 3, 0, 1)
        vm.changeStress()
        vm.enterStress(2)
        assertEquals(Screen.Compare(1, 2, 6), vm.screen.value)
        vm.changeStress()
        vm.enterStress(9)
        screen<Screen.Chain>()
        assertEquals("die alten Antworten gelten nicht mehr", 9, checkIn().value)
    }

    @Test fun `was anfaelliger macht, fragt die App einmal am Tag und die Abendkarte weiss es dann`() {
        clock.now = clock.now.withHour(8)
        vm.enterStress(2)
        vm.answers(0, 0, 0, 0, 0, 0)
        assertEquals(Vulnerable.SLEEP, screen<Screen.Note>().kind)
        vm.answerNote { it.copy(sleep = Sleep.SHORT.name) }
        screen<Screen.Mood>()
        clock.plusMinutes(120)
        vm.askStress(); vm.enterStress(2)
        vm.answers(0, 0, 0, 0, 0, 0)
        screen<Screen.Mood>()
        clock.now = clock.now.withHour(19).withMinute(30)
        vm.openEvening()
        assertEquals(Sleep.SHORT.name, vm.evening.sleep)
    }

    @Test fun `weicht das Level zwei Wochen lang ab, schlaegt die App eine Anpassung vor und wartet auf das Ja`() {
        runBlocking { for (d in 0L..14L) repeat(3) { db.dao().insert(CheckIn(at = clock.now.minusDays(d).toInstant().toEpochMilli() + it, stress = 3, level = 5, answers = "2,2,2,0,0,0")) } }
        vm.refresh()
        val gap = vm.state.value.gap!!
        assertEquals(-2, gap.shift)
        assertEquals(0, vm.state.value.settings.levelShift)
        vm.adjustLevel(gap.shift)
        assertNull(vm.state.value.gap)
        clock.plusMinutes(60)
        vm.enterStress(3)
        vm.answers(2, 2, 2, 0, 0, 0)
        assertEquals(3, checkIn().level)
        vm.undo()
        assertEquals(0, vm.state.value.settings.levelShift)
    }

    // --- Skill-Box ---

    @Test fun `ein Gegenstand kommt erst nach dem Ausprobieren in die Kette, die Aufnahme laesst sich zuruecknehmen`() {
        vm.pack("box:igelball", Place.BAG)
        assertNull(vm.state.value.chainThing)
        vm.triedThing("box:igelball")
        assertEquals(listOf("kaltes-wasser", BoxCatalog.CHAIN_ID, "muskeln", "fuenf-sinne"), vm.state.value.settings.chain)
        vm.enterStress(8)
        vm.otherChainSkill()
        assertEquals("box:igelball", screen<Screen.Chain>().skillId)
        vm.startChainSkill()
        vm.enterChainAfter(5)
        assertEquals("muskeln", screen<Screen.AfterChain>().nextSkillId)
        val run = runs().last()
        assertEquals(listOf<Any?>("box:igelball", 8, 5, true), listOf(run.skillId, run.before, run.after, run.completed))
        assertEquals("Igelball", vm.state.value.name(vm.state.value.week!!.helped.single().skillId))
        assertTrue("Igelball" in vm.state.value.usedToday)
    }

    @Test fun `die Aufnahme in die Kette laesst sich rueckgaengig machen`() {
        vm.pack("box:igelball", Place.BAG)
        vm.triedThing("box:igelball")
        vm.undo()
        assertEquals(listOf("kaltes-wasser", "muskeln", "fuenf-sinne"), vm.state.value.settings.chain)
    }

    @Test fun `Habe ich nicht da zeigt sofort den naechsten Schritt, eine leere Box entfaellt ganz`() {
        vm.pack("box:bonbon", Place.BAG)
        vm.triedThing("box:bonbon")
        vm.moveInChain(BoxCatalog.CHAIN_ID, -1)
        vm.enterStress(9)
        assertEquals("box:bonbon", screen<Screen.Chain>().skillId)
        vm.otherChainSkill()
        assertEquals("kaltes-wasser", screen<Screen.Chain>().skillId)
        vm.goHome()
        vm.pack("box:bonbon", null)
        vm.enterStress(9)
        assertEquals(Screen.Chain("kaltes-wasser", 1, 3, 9), vm.screen.value)
    }

    @Test fun `bei 4 bis 6 steht ein Gegenstand neben den Uebungen`() {
        vm.pack("box:gummiband", Place.BAG)
        vm.triedThing("box:gummiband")
        assertEquals("nicht in der Kette", 3, vm.state.value.settings.chain.size)
        vm.quick(5)
        assertEquals("box:gummiband", screen<Screen.Suggest>().skillIds.last())
        vm.startSuggested("box:gummiband")
        screen<Screen.Waiting>()
        assertEquals("box:gummiband", vm.state.value.openQuestion?.skillId)
    }

    @Test fun `ein eigener Gegenstand behaelt seinen Namen, auch wenn er nicht mehr in der Box ist`() {
        vm.open(Screen.OwnThing)
        vm.addOwn("  ", Sense.TOUCH, Strength.FROM_4, Place.BAG)
        screen<Screen.OwnThing>()
        vm.addOwn("Murmel", Sense.TOUCH, Strength.FROM_4, Place.BAG)
        val id = screen<Screen.BoxThing>().id
        vm.triedThing(id)
        vm.pack(id, null)
        assertEquals(0, vm.state.value.box.size)
        assertEquals("Murmel", vm.state.value.name(id))
        assertEquals(listOf("Murmel"), vm.state.value.usedToday)
    }

    // --- Traumreise ---

    private fun journey(short: Boolean) {
        vm.startPractice(Journey.ID)
        assertEquals(Screen.Ready(Journey.ID), vm.screen.value)
        vm.startReady(short)
    }

    @Test fun `vor der Traumreise fragt die App jedes Mal nach und bietet zwei Laengen an`() {
        journey(short = false)
        val long = vm.playback.value!!.steps.size
        vm.finishPlayer(true)
        journey(short = true)
        assertTrue(vm.playback.value!!.steps.size < long)
        assertTrue(vm.screen.value is Screen.Player)
    }

    @Test fun `wer nicht ganz da ist, kommt zu Fuenf Sinne, mit demselben Eintrag`() {
        vm.startPractice(Journey.ID)
        vm.notReady()
        assertEquals("fuenf-sinne", (vm.screen.value as Screen.Player).skillId)
        assertEquals("fuenf-sinne", runs().single().skillId)
    }

    @Test fun `Aufhoeren fuehrt erst durch den Rueckweg, und die Reise zaehlt nicht als geschafft`() {
        journey(short = false)
        vm.tick(60_000)
        vm.close()
        assertEquals(Journey.HOME, vm.playback.value!!.step.title)
        vm.tick(120_000)
        assertNull(vm.playback.value)
        assertFalse(runs().single().completed)
    }

    @Test fun `ein zweites Schliessen beendet sofort`() {
        journey(short = false)
        vm.close()
        vm.close()
        assertNull(vm.playback.value)
        assertFalse(runs().single().completed)
    }

    @Test fun `bis zum Ende gehoert zaehlt sie als geschafft`() {
        journey(short = true)
        vm.tick(15 * 60_000)
        assertTrue(runs().single().completed)
    }

    @Test fun `wer sich deutlich weit weg fuehlt, bekommt die Traumreise nicht vorgeschlagen`() {
        fun suggested(distance: Int): Boolean {
            // Alle anderen ruhigen Skills sind schon oft genutzt, die Traumreise wäre als neue dran.
            vm.askStress(); vm.enterStress(5)
            vm.answers(2, 2, 2, 2, distance, 2)
            vm.finishReasons(known = false)
            return Journey.ID in (vm.screen.value as Screen.Suggest).skillIds
        }
        runBlocking { (SkillCatalog.calm - Journey.ID).forEach { id -> repeat(2) { db.dao().insert(SkillRun(skillId = id, checkInId = null, startedAt = 1, finishedAt = 2, before = 5, after = 5, completed = true)) } } }
        assertTrue(suggested(distance = 1))
        assertFalse(suggested(distance = 2))
    }

    // --- Benachrichtigung ---

    @Test fun `ein Tipp auf die Meldung fuehrt auch von einer Unterseite zur Frage, danach geht es dort weiter`() {
        vm.open(Screen.Options)
        vm.open(Screen.Punctual)
        vm.openQuestion()
        assertEquals(Screen.EnterStress, vm.screen.value)
        vm.close()
        assertEquals(Screen.Punctual, vm.screen.value)
    }

    @Test fun `ein Tipp auf die Meldung verliert keinen angefangenen Text`() {
        vm.write()
        vm.editDraft(0, "Angefangen")
        vm.openQuestion()
        assertEquals(Screen.EnterStress, vm.screen.value)
        assertEquals("Angefangen", vm.draft[0])
        assertEquals("Gemerkt. Du kannst später weiterschreiben.", vm.message.value?.text)
    }

    @Test fun `wer die App selbst oeffnet, kommt zur wartenden Frage`() {
        for (start in listOf(Screen.Home, Screen.Week)) {
            vm.selectTab(start)
            vm.offerQuestion(clock.millis())
            assertEquals(Screen.EnterStress, vm.screen.value)
        }
        vm.goHome()
        vm.open(Screen.Punctual)
        vm.offerQuestion(clock.millis())
        assertEquals(Screen.EnterStress, vm.screen.value)
    }

    @Test fun `ist die Frage schon beantwortet, bleibt die Seite stehen`() {
        val asked = clock.millis()
        clock.now = clock.now.plusMinutes(1)
        vm.enterStress(2)
        vm.goHome()
        vm.offerQuestion(asked)
        assertEquals(Screen.Home, vm.screen.value)
    }

    @Test fun `beim Oeffnen unterbricht die Frage nichts Angefangenes`() {
        for (open in listOf<() -> Unit>({ vm.write() }, { vm.openEvening() }, { vm.open(Screen.OwnThing) }, { vm.open(Screen.ChainEdit) })) {
            vm.goHome()
            vm.messageShown()
            open()
            val before = vm.screen.value
            vm.offerQuestion(clock.millis())
            assertEquals(before, vm.screen.value)
            assertEquals("Auf „Heute“ wartet noch eine Frage.", vm.message.value?.text)
        }
    }

    @Test fun `eine laufende Uebung bleibt ungestoert`() {
        journey(short = true)
        vm.messageShown()
        vm.offerQuestion(clock.millis())
        screen<Screen.Player>()
        assertNull(vm.message.value)
    }
}
