package de.stressapp.ui

import de.stressapp.domain.Delivery
import de.stressapp.data.Reminder
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.stressapp.data.AppDatabase
import de.stressapp.data.CheckIn
import de.stressapp.data.DiaryItem
import de.stressapp.data.SkillRun
import de.stressapp.domain.Playback
import de.stressapp.domain.ReminderPlan
import de.stressapp.llm.Dictation
import de.stressapp.llm.EntryReader
import de.stressapp.llm.LanguageModel
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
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
    private val model = FakeModel()
    private val dictation = FakeDictation()
    private lateinit var db: AppDatabase
    private lateinit var vm: AppViewModel

    @Before fun setUp() {
        val dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }.build()
        vm = AppViewModel(db.dao(), alarms, clock, EntryReader(model), dictation)
        vm.finishWelcome()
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
        AppViewModel(db.dao(), alarms, clock, EntryReader(model), dictation)
        assertEquals(2, alarms.rescheduled)
    }

    @Test fun `Start aus der Nachfrage heraus fuehrt mit Zurueck auf die Startseite`() {
        startCalm("muskeln")
        vm.finishPlayer(true)
        val run = runs().single().id
        vm = AppViewModel(db.dao(), alarms, clock, EntryReader(model), dictation)
        vm.openAfter(run)
        screen<Screen.After>()
        vm.back()
        screen<Screen.Home>()
    }

    @Test fun `niedriger Stress wird gespeichert und fuehrt zur Stimmung`() {
        vm.quick(2)
        screen<Screen.Mood>()
        vm.setMood(3)
        screen<Screen.Saved>()
        assertEquals(listOf(2 to 3), checkIns().map { it.stress to it.mood })
    }

    @Test fun `Zahl aendern ersetzt den Eintrag statt einen neuen anzulegen`() {
        vm.quick(2)
        vm.changeStress()
        vm.quick(5)
        assertEquals(listOf(5), checkIns().map { it.stress })
        screen<Screen.Suggest>()
    }

    @Test fun `mittlerer Stress zeigt zwei Uebungen, aber hoechstens drei Mal am Tag`() {
        repeat(3) {
            vm.quick(5)
            assertEquals(2, screen<Screen.Suggest>().skillIds.size)
            vm.goHome()
            clock.plusMinutes(30)
        }
        vm.quick(5)
        screen<Screen.Mood>()
    }

    @Test fun `am naechsten Tag gibt es wieder Vorschlaege`() {
        repeat(3) { vm.quick(5); vm.goHome() }
        clock.plusMinutes(24 * 60)
        vm.quick(5)
        screen<Screen.Suggest>()
    }

    @Test fun `ab sieben kommt sofort der erste Skill der Kette, auch nach drei Vorschlaegen`() {
        repeat(3) { vm.quick(5); vm.goHome() }
        vm.quick(7)
        val s = screen<Screen.Chain>()
        assertEquals("kaltes-wasser", s.skillId)
        assertEquals(1, s.position)
    }

    @Test fun `vor dem ersten kalten Wasser steht einmal der Gesundheitshinweis`() {
        vm.quick(8)
        vm.startChainSkill()
        screen<Screen.Caution>()
        vm.acceptCaution()
        screen<Screen.Player>()
        vm.finishPlayer(completed = true)
        vm.goHome()
        vm.quick(8)
        vm.startChainSkill()
        screen<Screen.Player>()
    }

    @Test fun `Kette fragt nach jedem Skill und geht dann weiter`() {
        vm.quick(9)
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
        vm.quick(9)
        startWithoutCaution()
        vm.finishPlayer(true)
        vm.enterChainAfter(6)
        vm.nextChainSkill()
        vm.startChainSkill()
        assertEquals(6, runs().last().before)
    }

    @Test fun `ein korrigierter Wert nach dem Skill ersetzt den ersten`() {
        vm.quick(9)
        startWithoutCaution()
        vm.finishPlayer(true)
        vm.enterChainAfter(6)
        vm.enterChainAfter(8)
        assertEquals(8, runs().single().after)
        assertEquals(8, screen<Screen.AfterChain>().after)
    }

    @Test fun `ueberspringen zaehlt nicht als Durchgang`() {
        vm.quick(8)
        vm.otherChainSkill()
        assertEquals("muskeln", screen<Screen.Chain>().skillId)
        assertEquals(emptyList<SkillRun>(), runs())
    }

    @Test fun `am Ende der Kette fragt die App nach Stimmung und Ausloeser`() {
        vm.quick(8)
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
        assertEquals(Screen.Result(1, 5, 3), vm.screen.value)
        vm.finishResult()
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
        vm.quick(5)
        vm.startSuggested("muskeln")
        vm.back()
        screen<Screen.Home>()
        assertFalse(runs().single().completed)
    }

    @Test fun `Abbrechen in der Kette fuehrt zum selben Skill zurueck, dort geht ein anderer`() {
        vm.quick(8)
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

    @Test fun `die Probe klingelt nach einer Minute`() {
        vm.probeReminder()
        assertEquals(listOf(clock.zoned().plusMinutes(1)), alarms.probes)
    }

    @Test fun `das Protokoll zeigt, was aus den Fragen von heute wurde`() {
        val eight = clock.zoned().toLocalDate().atTime(8, 0).atZone(clock.zone).toInstant().toEpochMilli()
        runBlocking { db.dao().upsert(Reminder(eight, eight + 500, Delivery.DND.name)) }
        assertEquals(8 to Delivery.DND.text, vm.state.value.remindersToday.first())
    }

    // --- Startseite ---

    @Test fun `die Frage steht auf der Startseite, bis sie fuer diese Zeit beantwortet ist`() {
        assertEquals(14, vm.state.value.slot)
        assertTrue(vm.state.value.questionDue)
        vm.quick(2)
        vm.goHome()
        assertFalse(vm.state.value.questionDue)
        clock.plusMinutes(121)
        vm.refresh()
        assertTrue(vm.state.value.questionDue)
        clock.now = clock.now.withHour(21)
        vm.refresh()
        assertNull(vm.state.value.slot)
        assertFalse(vm.state.value.questionDue)
    }

    @Test fun `die Nachfrage laesst sich direkt auf der Startseite beantworten`() {
        startCalm("ausatmen")
        vm.finishPlayer(true)
        vm.goHome()
        vm.enterAfter(2, runId = 1)
        assertEquals(2, runs().single().after)
        screen<Screen.Result>()
    }

    @Test fun `wer von Version 1 kommt, sieht einmal die Einfuehrung und behaelt alles`() {
        vm.setPerson("Beispiel")
        runBlocking { db.dao().upsert(de.stressapp.data.Setting("introduced", "false")) }
        vm = newModel()
        screen<Screen.Welcome>()
        vm.finishWelcome()
        assertEquals("Beispiel", vm.state.value.settings.person)
        vm = newModel()
        screen<Screen.Home>()
    }

    // --- Tagebuch ---

    private fun entries() = vm.state.value.diary.filterIsInstance<DiaryItem.Entry>()

    private fun write(vararg text: String) {
        vm.write()
        text.forEachIndexed { i, t -> vm.editDraft(i, t) }
        vm.saveEntry()
    }

    @Test fun `ein Eintrag geht durch drei Seiten, Zurueck geht je eine Seite`() {
        vm.write()
        vm.nextWritePage()
        assertEquals("ohne Text geht es nicht weiter", Screen.Write(0), vm.screen.value)
        vm.editDraft(0, "Streit mit dem Nachbarn")
        vm.nextWritePage()
        vm.nextWritePage()
        assertEquals(Screen.Write(2), vm.screen.value)
        vm.back()
        assertEquals(Screen.Write(1), vm.screen.value)
        vm.saveEntry()
        screen<Screen.Understood>()
        assertEquals("Streit mit dem Nachbarn", entries().single().entry.happened)
        vm.back()
        screen<Screen.Diary>()
    }

    @Test fun `erkannte Themen zaehlen erst nach der Bestaetigung`() {
        model.themes = "Streit, Schlaf"
        write("Beispiel")
        val id = screen<Screen.Understood>().entryId
        assertEquals(listOf("Streit", "Schlaf").toSet(), entries().single().themes.map { it.label }.toSet())
        assertEquals(emptyList<String>(), entries().single().confirmed)
        vm.answerTheme(id, "Streit", true)
        vm.answerTheme(id, "Schlaf", false)
        assertEquals(listOf("Streit"), entries().single().confirmed)
        assertFalse(vm.reading.value!!.crisis)
    }

    @Test fun `bei Anzeichen von Suizidgedanken kommt der Hinweis und wird vermerkt`() {
        model.crisis = "Ja"
        write("Beispiel")
        assertTrue(vm.reading.value!!.crisis)
        assertTrue(entries().single().entry.hintShown)
    }

    @Test fun `der Hinweis kommt auch, wenn der Eintrag schon geschlossen ist`() {
        model.crisis = "Ja"
        model.gate = CompletableDeferred()
        write("Beispiel")
        vm.close()
        screen<Screen.Diary>()
        model.gate!!.complete(Unit)
        screen<Screen.Understood>()
        assertTrue(vm.reading.value!!.crisis)
    }

    @Test fun `der Hinweis kommt auch ohne Sprachmodell`() {
        model.ready = false
        write("Ich will nicht mehr leben.")
        assertTrue(vm.reading.value!!.crisis)
    }

    @Test fun `angefangener Text ueberlebt Schliessen und Neustart, nach dem Speichern ist er weg`() {
        vm.write()
        vm.editDraft(0, "Angefangen\nzweite Zeile")
        vm.keepDraft()
        vm.close()
        assertEquals("Gemerkt. Du kannst später weiterschreiben.", vm.message.value?.text)
        vm = newModel()
        assertEquals("Angefangen\nzweite Zeile", vm.draft[0])
        vm.write()
        vm.saveEntry()
        assertEquals("", newModel().draft[0])
    }

    @Test fun `ein geloeschter Eintrag laesst sich mit Themen zurueckholen`() {
        model.themes = "Streit"
        write("Beispiel")
        val id = screen<Screen.Understood>().entryId
        vm.answerTheme(id, "Streit", true)
        vm.back()
        vm.open(Screen.EntryView(id))
        val before = entries()
        vm.deleteEntry(id)
        screen<Screen.Diary>()
        assertEquals(0, entries().size)
        vm.undo()
        assertEquals(before, entries())
    }

    @Test fun `der Eintrag traegt den letzten Stresswert der drei Stunden davor`() {
        vm.quick(8)
        clock.plusMinutes(60)
        write("Beispiel")
        assertEquals(8, entries().first().stress)
        clock.plusMinutes(180)
        write("Spaeter")
        assertNull(entries().first().stress)
    }

    // --- Abendkarte ---

    @Test fun `die Abendkarte ist ab 19 Uhr dran, bis sie ausgefuellt ist`() {
        assertFalse(vm.state.value.eveningDue)
        clock.now = clock.now.withHour(19)
        vm.refresh()
        assertTrue(vm.state.value.eveningDue)
        vm.openEvening()
        vm.editEvening { it.copy(urge = 0) }
        vm.nextEveningPage()
        assertEquals("ohne Drang entfällt die zweite Frage", Screen.Evening(2), vm.screen.value)
        vm.back()
        assertEquals(Screen.Evening(0), vm.screen.value)
        repeat(4) { vm.nextEveningPage() }
        screen<Screen.Home>()
        assertFalse(vm.state.value.eveningDue)
        assertEquals(1, vm.state.value.diary.size)
    }

    // --- Verhaltensanalyse ---

    @Test fun `die Analyse wird nach der Spitze angeboten, auch wenn erst der Skill sie beendet`() {
        vm.quick(9)
        assertNull(vm.state.value.peak)
        startWithoutCaution()
        clock.plusMinutes(2)
        vm.finishPlayer(true)
        vm.enterChainAfter(4)
        val peak = vm.state.value.peak!!
        assertEquals(9, peak.stress)
        vm.openAnalysis(peak.id)
        vm.editAnalysis(0, "Ein Gespräch")
        repeat(5) { vm.nextAnalysisPage() }
        vm.editAnalysis(5, "Früher Pause machen")
        vm.nextAnalysisPage()
        assertEquals("Früher Pause machen", screen<Screen.AnalysisSaved>().prevention)
        assertNull(vm.state.value.peak)
        assertEquals(1, vm.state.value.diary.size)
    }

    @Test fun `eine leere Analyse wird nicht gespeichert`() {
        vm.quick(9)
        vm.openAnalysis(1)
        repeat(6) { vm.nextAnalysisPage() }
        screen<Screen.Home>()
        assertEquals(0, vm.state.value.diary.size)
    }

    // --- Woche ---

    @Test fun `ein Muster laesst sich ausblenden und wieder zurueckholen`() {
        repeat(3) {
            vm.quick(8); vm.endChain(); vm.toggleTrigger("Streit"); vm.goHome()
            // Dazwischen ruhige Tage und andere Uhrzeiten, sonst fallen noch andere Muster auf.
            repeat(4) { clock.plusMinutes(13 * 60); vm.quick(1); vm.goHome() }
        }
        assertEquals("Streit", vm.state.value.week?.pattern?.title)
        vm.mutePattern("Streit")
        assertNull(vm.state.value.week?.pattern)
        vm.undo()
        assertEquals("Streit", vm.state.value.week?.pattern?.title)
    }

    @Test fun `die Woche laesst sich zurueckblaettern, aber nicht in die Zukunft`() {
        vm.quick(3)
        clock.plusMinutes(7 * 24 * 60)
        vm.refresh()
        assertTrue(vm.state.value.hasEarlierWeek)
        vm.moveWeek(-1)
        assertEquals(3.0, vm.state.value.week?.mean)
        assertFalse(vm.state.value.hasEarlierWeek)
        vm.moveWeek(1)
        vm.moveWeek(1)
        assertEquals(0, vm.state.value.weeksBack)
    }

    // --- Aus dem Code-Review ---

    @Test fun `die Kette noch einmal vergleicht mit der zuletzt gemessenen Zahl`() {
        vm.quick(9)
        while (vm.screen.value is Screen.Chain) {
            startWithoutCaution(); clock.plusMinutes(2); vm.finishPlayer(true); vm.enterChainAfter(7); vm.nextChainSkill()
        }
        assertTrue(screen<Screen.Closing>().chainDone)
        vm.startChainNow()
        assertEquals(7, screen<Screen.Chain>().stress)
        vm.goHome()
        clock.plusMinutes(1)
        vm.quick(8)
        vm.goHome()
        vm.startChainNow()
        assertEquals("Ein neuer Eintrag zählt wieder mehr", 8, screen<Screen.Chain>().stress)
    }

    @Test fun `ein Eintrag laesst sich loeschen, waehrend die App ihn liest, der Hinweis kommt trotzdem`() {
        readingCrisis("Streit")
        val id = entries().single().entry.id
        vm.open(Screen.EntryView(id))
        vm.deleteEntry(id)
        model.gate!!.complete(Unit)
        screen<Screen.Understood>()
        assertTrue(vm.reading.value!!.crisis)
        assertEquals(0, entries().size)
    }

    @Test fun `der Hinweis wartet eine Uebung ab und gilt erst dann als gezeigt`() {
        readingCrisis()
        vm.startPractice("muskeln")
        model.gate!!.complete(Unit)
        screen<Screen.Player>()
        assertFalse(entries().single().entry.hintShown)
        vm.finishPlayer(true)
        screen<Screen.Understood>()
        assertTrue(vm.reading.value!!.crisis)
        assertTrue(entries().single().entry.hintShown)
        vm.close()
        screen<Screen.Practiced>()
        vm.close()
        screen<Screen.Diary>()
    }

    @Test fun `nach dem Hinweis geht die Skillskette weiter`() {
        readingCrisis()
        vm.quick(9)
        startWithoutCaution()
        model.gate!!.complete(Unit)
        vm.finishPlayer(true)
        screen<Screen.Understood>()
        vm.close()
        screen<Screen.AfterChain>()
        vm.enterChainAfter(6)
        assertEquals(6, runs().single().after)
    }

    @Test fun `ein Doppeltipp auf die Zahl legt nur einen Eintrag an`() {
        vm.enterStress(5)
        vm.enterStress(5)
        assertEquals(1, checkIns().size)
    }

    /** Ein Eintrag mit Anzeichen ist gespeichert und geschlossen, die App liest noch. */
    private fun readingCrisis(themes: String = "keins") {
        model.themes = themes
        model.crisis = "Ja"
        model.gate = CompletableDeferred()
        write("Beispiel")
        vm.close()
    }

    // --- Sprechen ---

    @Test fun `Gesprochenes haengt sich an den Text an und bleibt danach aenderbar`() {
        vm.write()
        vm.editDraft(0, "Heute Morgen.")
        vm.checkSpeech()
        vm.speak()
        assertEquals(Speech.LISTENING, vm.speech)
        dictation.hear("streit mit")
        assertEquals("Heute Morgen. streit mit", vm.draft[0])
        dictation.hear("Streit mit einem Freund.", done = true)
        dictation.hear("Dann war", done = false)
        dictation.hear("Dann war Ruhe.", done = true)
        vm.stopSpeaking()
        assertEquals(Speech.READY, vm.speech)
        assertEquals("Heute Morgen. Streit mit einem Freund. Dann war Ruhe.", vm.draft[0])
        vm.editDraft(0, "Streit mit einem Freund.")
        vm.saveEntry()
        assertEquals("Streit mit einem Freund.", entries().single().entry.happened)
    }

    @Test fun `die letzten Woerter kommen auch noch nach dem Stopp`() {
        dictation.lastWords = "Bis zum Schluss."
        vm.write()
        vm.checkSpeech()
        vm.speak()
        dictation.hear("Bis zum")
        vm.stopSpeaking()
        assertEquals("Bis zum Schluss.", vm.draft[0])
    }

    @Test fun `wer die Seite oder die App verlaesst, schaltet das Mikrofon aus und verliert nichts`() {
        for (leave in listOf({ vm.close() }, { vm.openQuestion() }, { vm.keepDraft() })) {
            vm.goHome()
            vm.write()
            vm.editDraft(0, "")
            vm.checkSpeech()
            vm.speak()
            dictation.hear("Halber Satz")
            assertTrue(dictation.listening)
            leave()
            assertFalse(dictation.listening)
            assertEquals(Speech.READY, vm.speech)
            assertEquals("Halber Satz", vm.draft[0])
        }
    }

    @Test fun `das Sprachpaket laedt nur auf Wunsch, ohne Erkennung gibt es keinen Knopf`() {
        dictation.state = LanguageModel.Status.UNAVAILABLE
        vm.write()
        vm.checkSpeech()
        vm.speak()
        assertEquals(Speech.UNAVAILABLE, vm.speech)
        dictation.state = LanguageModel.Status.NEEDS_DOWNLOAD
        vm.checkSpeech()
        assertEquals(Speech.NEEDS_DOWNLOAD, vm.speech)
        assertEquals(0, dictation.downloads)
        vm.loadSpeech()
        assertEquals(1, dictation.downloads)
        assertEquals(Speech.READY, vm.speech)
    }

    @Test fun `bricht die Erkennung ab, bleibt der Text und ein neuer Versuch geht`() {
        vm.write()
        vm.checkSpeech()
        vm.speak()
        dictation.hear("Erster Teil", done = true)
        dictation.fail()
        assertEquals(Speech.READY, vm.speech)
        assertEquals("Erster Teil", vm.draft[0])
        assertEquals("Das Zuhören hat nicht geklappt. Was schon dasteht, bleibt.", vm.message.value?.text)
        vm.speak()
        assertEquals(Speech.LISTENING, vm.speech)
    }

    private fun newModel() = AppViewModel(db.dao(), alarms, clock, EntryReader(model), dictation)

    class FakeDictation(var state: LanguageModel.Status = LanguageModel.Status.READY) : Dictation {
        var lastWords: String? = null
        var downloads = 0
        var listening = false
        private var channel = Channel<Dictation.Heard>(Channel.UNLIMITED)
        fun hear(text: String, done: Boolean = false) { channel.trySend(Dictation.Heard(text, done)) }
        fun fail() { channel.close(IllegalStateException("Probe")) }
        override suspend fun status() = state
        override suspend fun download(onBytes: (Long) -> Unit) { downloads++ }
        override fun listen() = flow {
            channel = Channel(Channel.UNLIMITED)
            listening = true
            try { emitAll(channel) } finally { listening = false }
        }
        override suspend fun stop() {
            lastWords?.let { hear(it, done = true) }
            channel.close()
        }
    }

    class FakeModel : LanguageModel {
        var themes = "keins"
        var crisis = "Nein"
        var ready = true
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun status() = if (ready) LanguageModel.Status.READY else LanguageModel.Status.UNAVAILABLE
        override suspend fun download(onBytes: (Long) -> Unit) = error("Nie ungefragt laden")
        override suspend fun name() = "Probe"
        override suspend fun answer(prompt: String): String {
            gate?.await()
            return if ("Ja oder Nein" in prompt) crisis else themes
        }
        override fun close() = Unit
    }

    private fun startWithoutCaution() {
        vm.startChainSkill()
        if (vm.screen.value is Screen.Caution) vm.acceptCaution()
    }

    private fun startCalm(id: String) {
        vm.quick(5)
        vm.startSuggested(id)
        screen<Screen.Player>()
    }

    class FakeAlarms : Alarms {
        var rescheduled = 0
        val followUps = mutableListOf<Pair<Long, ZonedDateTime>>()
        val cancelled = mutableListOf<Long>()
        val probes = mutableListOf<ZonedDateTime>()
        override suspend fun reschedule(plan: ReminderPlan) { rescheduled++ }
        override fun followUp(runId: Long, at: ZonedDateTime) { followUps += runId to at }
        override fun cancelFollowUp(runId: Long) { cancelled += runId }
        override fun probe(at: ZonedDateTime) { probes += at }
    }

    class MutableClock(var now: ZonedDateTime) : Clock() {
        override fun getZone(): ZoneId = now.zone
        override fun withZone(zone: ZoneId) = this
        override fun instant(): Instant = now.toInstant()
        fun plusMinutes(m: Long) { now = now.plusMinutes(m) }
        fun zoned() = now
    }
}
