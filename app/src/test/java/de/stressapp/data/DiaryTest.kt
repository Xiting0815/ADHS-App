package de.stressapp.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.stressapp.domain.Outcome
import de.stressapp.domain.RunPoint
import de.stressapp.domain.Sleep
import de.stressapp.domain.TopicPoint
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class DiaryTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
    private val dao = db.dao()
    private fun ms(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private suspend fun history() = historyOf(dao.checkInsSince(0).first(), dao.runs().first(), dao.diarySince(0).first(), dao.themes().first(), dao.evenings().first(), dao.dayNotes().first(), zone)

    @After fun close() = db.close()

    @Test fun `nur bestaetigte Themen zaehlen fuer Muster`() = runBlocking {
        val id = dao.insert(DiaryEntry(at = ms(28, 19), happened = "Beispiel"))
        dao.suggest(id, listOf("Streit", "Grübeln", "Schlaf"))
        dao.answer(id, "Streit", true)
        dao.answer(id, "Grübeln", false)
        assertEquals(listOf(TopicPoint(LocalDateTime.of(2026, 12, 28, 19, 0), "Streit")), history().themes)
    }

    @Test fun `eine neue Erkennung ueberschreibt keine Antwort`() = runBlocking {
        val id = dao.insert(DiaryEntry(at = ms(28, 19), happened = "Beispiel"))
        dao.suggest(id, listOf("Streit", "Schlaf"))
        dao.answer(id, "Streit", false)
        dao.suggest(id, listOf("Streit", "Grübeln"))
        val themes = dao.themes().first().associate { it.label to it.confirmed }
        assertEquals("offene alte Vorschläge verschwinden, Antworten bleiben", mapOf("Streit" to false, "Grübeln" to null), themes)
    }

    @Test fun `ein selbst gewaehltes Thema gilt sofort`() = runBlocking {
        val id = dao.insert(DiaryEntry(at = ms(28, 19), happened = "Beispiel"))
        dao.answer(id, "Alleinsein", true)
        assertEquals(listOf("Alleinsein"), history().themes.map { it.label })
    }

    @Test fun `beim Loeschen eines Eintrags gehen seine Themen mit`() = runBlocking {
        val id = dao.insert(DiaryEntry(at = ms(28, 19), happened = "Beispiel"))
        dao.answer(id, "Streit", true)
        dao.deleteDiary(id)
        assertEquals(0, dao.themes().first().size)
        assertEquals(0, dao.diarySince(0).first().size)
    }

    @Test fun `die Abendkarte gibt es einmal am Tag und alles darin ist freiwillig`() = runBlocking {
        val day = LocalDate.of(2026, 12, 28)
        dao.upsert(EveningCard(day.toEpochDay(), sleep = Sleep.SHORT.name))
        dao.upsert(EveningCard(day.toEpochDay(), sleep = Sleep.LONG.name, urge = 3, acted = false, moved = true, good = "Tee"))
        val card = dao.evenings().first().single()
        assertEquals(3, card.urge)
        assertNull(EveningCard(1).urge)
        assertEquals(mapOf(day to Sleep.LONG), history().nights)
    }

    @Test fun `Verlauf enthaelt Stress mit Ausloesern und nur vollstaendig gemessene Skills`() = runBlocking {
        dao.insert(CheckIn(at = ms(28, 10), stress = 8, mood = 1, triggers = "Streit,Zeitdruck"))
        dao.insert(SkillRun(skillId = "stop", checkInId = 1, startedAt = ms(28, 11), before = 8, after = 5, completed = true))
        dao.insert(SkillRun(skillId = "bewegen", checkInId = 1, startedAt = ms(28, 12), before = 8, after = null, completed = true))
        dao.insert(SkillRun(skillId = "muskeln", checkInId = 1, startedAt = ms(28, 13), before = 8, after = 7, completed = false))
        val h = history()
        assertEquals(listOf("Streit", "Zeitdruck"), h.stress.single().triggers)
        assertEquals(1, h.stress.single().mood)
        assertEquals(listOf(RunPoint(LocalDateTime.of(2026, 12, 28, 11, 0), Outcome("stop", 8, 5))), h.runs)
        assertEquals(setOf("stop", "bewegen"), h.practiced)
    }

    @Test fun `Verhaltensanalyse gehoert zu einem Eintrag und laesst sich ergaenzen`() = runBlocking {
        val checkIn = dao.insert(CheckIn(at = ms(28, 10), stress = 9))
        dao.upsert(ChainAnalysis(checkIn, at = ms(28, 15), trigger = "Anruf"))
        dao.upsert(ChainAnalysis(checkIn, at = ms(28, 16), trigger = "Anruf", exit = "Rausgehen"))
        assertEquals("Rausgehen", dao.analyses().first().single().exit)
    }

    @Test fun `es gilt das Level, ausser die eigene Zahl passte besser`() = runBlocking {
        dao.insert(CheckIn(at = ms(28, 8), stress = 3, level = 7))
        dao.insert(CheckIn(at = ms(28, 10), stress = 3, level = 7, ownCounts = true))
        dao.insert(CheckIn(at = ms(28, 12), stress = 5))
        dao.insert(CheckIn(at = ms(28, 14), stress = 6, level = 8, triggers = "Sport oder Vorfreude"))
        assertEquals(listOf(7 to true, 3 to false, 5 to false), history().stress.map { it.stress to it.computed })
    }

    @Test fun `Schlaf vom Morgen gilt, bis die Abendkarte etwas anderes sagt`() = runBlocking {
        val day = LocalDate.of(2026, 12, 28)
        dao.upsert(DayNote(day.toEpochDay(), sleep = Sleep.SHORT.name, hungry = true, pain = false))
        assertEquals(mapOf(day to Sleep.SHORT), history().nights)
        assertEquals(mapOf(day to true) to mapOf(day to false), history().hungry to history().pain)
        dao.upsert(EveningCard(day.toEpochDay(), sleep = Sleep.NORMAL.name))
        assertEquals(mapOf(day to Sleep.NORMAL), history().nights)
        dao.upsert(EveningCard(day.toEpochDay()))
        assertEquals("eine leere Abendkarte löscht nichts", mapOf(day to Sleep.SHORT), history().nights)
    }

    @Test fun `eigene und vorgegebene Gegenstaende lassen sich aus der Box lesen`() {
        assertEquals("Igelball", BoxItem("box:igelball", "BAG", true).packed()?.thing?.name)
        assertEquals("Murmel", BoxItem("box:eigen-1", "HOME", name = "Murmel", sense = "TOUCH", strength = "MILD").packed()?.thing?.name)
        val gone = BoxItem("box:eigen-1", null, name = "Murmel", sense = "TOUCH", strength = "MILD")
        assertNull(gone.packed())
        assertEquals("der Name bleibt für alte Durchgänge", "Murmel", gone.thing()?.name)
    }
}
