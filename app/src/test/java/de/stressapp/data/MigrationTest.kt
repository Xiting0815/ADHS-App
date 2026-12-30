package de.stressapp.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Baut die Datenbank so nach, wie Version 1.0 oder 1.1 der App sie angelegt hat, und öffnet sie mit dem heutigen Code. */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `Eintraege aus Version 1 bleiben beim Update vollstaendig erhalten`() = runBlocking {
        create(1, "alt.db") {
            execSQL("INSERT INTO CheckIn VALUES (1, 1000, 8, 1, 'Streit,Zeitdruck', 1), (2, 2000, 3, NULL, '', 0)")
            execSQL("INSERT INTO SkillRun VALUES (1, 'stop', 1, 1100, 1300, 8, 5, 1, 1, NULL)")
            execSQL("INSERT INTO Reminder VALUES (900, 950)")
            execSQL("INSERT INTO Setting VALUES ('person', 'Beispiel')")
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, "alt.db").allowMainThreadQueries().build()
        val dao = db.dao()
        assertEquals(listOf(CheckIn(1, 1000, 8, 1, "Streit,Zeitdruck", true), CheckIn(2, 2000, 3, null, "", false)), dao.checkInsSince(0).first())
        assertEquals(listOf(SkillRun(1, "stop", 1, 1100, 1300, 8, 5, completed = true, chain = true)), dao.runs().first())
        assertEquals(listOf(Reminder(900, 950)), dao.remindersSince(0).first())
        assertEquals("Beispiel", Settings.from(dao.settings().first()).person)

        // Die neuen Tabellen sind da und leer.
        assertEquals(emptyList<DiaryEntry>(), dao.diarySince(0).first())
        assertEquals(1L, dao.insert(DiaryEntry(at = 3000, happened = "Neu")))
        db.close()
    }

    @Test fun `Eintraege aus Version 1 punkt 1 bleiben beim Update vollstaendig erhalten`() = runBlocking {
        create(2, "alt2.db") {
            execSQL("INSERT INTO CheckIn VALUES (1, 1000, 8, 1, 'Ablehnung', 1)")
            execSQL("INSERT INTO DiaryEntry VALUES (1, 1500, 'Abgesagt', 'Traurig', 'Tee', 1)")
            execSQL("INSERT INTO EntryTheme VALUES (1, 'Ablehnung', 1)")
            execSQL("INSERT INTO EveningCard VALUES (20000, 3, 0, 'SHORT', 1, 'Sonne')")
            execSQL("INSERT INTO ChainAnalysis VALUES (1, 1600, 'Anruf', '', '', '', '', 'Pause')")
            execSQL("INSERT INTO Setting VALUES ('chain', 'stop,muskeln')")
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, "alt2.db").allowMainThreadQueries().build()
        val dao = db.dao()
        val old = dao.checkInsSince(0).first().single()
        assertEquals(CheckIn(1, 1000, 8, 1, "Ablehnung", true), old)
        assertEquals("ohne Fragen gilt weiter die eigene Zahl", 8, old.value)
        assertEquals(listOf(DiaryEntry(1, 1500, "Abgesagt", "Traurig", "Tee", true)), dao.diarySince(0).first())
        assertEquals(listOf(EntryTheme(1, "Ablehnung", true)), dao.themes().first())
        assertEquals(listOf(EveningCard(20000, 3, false, "SHORT", true, "Sonne")), dao.evenings().first())
        assertEquals("Pause", dao.analyses().first().single().prevention)
        assertEquals(listOf("stop", "muskeln"), Settings.from(dao.settings().first()).chain)
        dao.upsert(BoxItem("box:igelball", "BAG"))
        dao.upsert(DayNote(20000, pain = true))
        assertEquals(1, dao.boxItems().first().size)
        db.close()
    }

    @Test fun `Antworten und Erinnerungen aus Version 1 punkt 2 bleiben beim Update erhalten`() = runBlocking {
        create(3, "alt3.db") {
            execSQL("INSERT INTO CheckIn VALUES (1, 1000, 4, 1, 'Streit', 1, 6, 0, '3,2,1,0,2,-', 2, 41000)")
            execSQL("INSERT INTO Reminder VALUES (900, 950), (2000, NULL)")
            execSQL("INSERT INTO DayNote (day) VALUES (20000)")
            execSQL("INSERT INTO Setting VALUES ('levelShift', '-1')")
        }
        val db = Room.databaseBuilder(context, AppDatabase::class.java, "alt3.db").allowMainThreadQueries().build()
        val dao = db.dao()
        assertEquals(listOf(CheckIn(1, 1000, 4, 1, "Streit", true, 6, false, "3,2,1,0,2,-", 2, 41000)), dao.checkInsSince(0).first())
        assertEquals(listOf(Reminder(900, 950, null), Reminder(2000, null, null)), dao.remindersSince(0).first())
        assertEquals(1, dao.dayNotes().first().size)
        assertEquals(-1, Settings.from(dao.settings().first()).levelShift)
        db.close()
    }

    private fun create(version: Int, name: String, fill: SQLiteDatabase.() -> Unit) {
        val schema = JSONObject(File("schemas/de.stressapp.data.AppDatabase/$version.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath(name).also { it.parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) entities.getJSONObject(i).let { db.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", it.getString("tableName"))) }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.fill()
            db.version = version
        }
    }
}
