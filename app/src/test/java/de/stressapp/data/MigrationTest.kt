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

/** Baut die Datenbank so nach, wie Version 1.0 der App sie angelegt hat, und öffnet sie mit dem heutigen Code. */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `Eintraege aus Version 1 bleiben beim Update vollstaendig erhalten`() = runBlocking {
        createVersion1("alt.db") {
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

    private fun createVersion1(name: String, fill: SQLiteDatabase.() -> Unit) {
        val schema = JSONObject(File("schemas/de.stressapp.data.AppDatabase/1.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath(name).also { it.parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) entities.getJSONObject(i).let { db.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", it.getString("tableName"))) }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.fill()
            db.version = 1
        }
    }
}
