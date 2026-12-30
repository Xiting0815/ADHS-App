package de.stressapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.stressapp.data.CheckIn
import de.stressapp.data.DiaryEntry
import de.stressapp.data.EncryptedDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Update mit der echten Verschlüsselung und dem Schlüssel aus dem Keystore des Geräts. */
@RunWith(AndroidJUnit4::class)
class UpdateTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun verschluesselteEintraegeAusVersion1Bleiben() = update(1)
    @Test fun verschluesselteEintraegeAusVersion2Bleiben() = update(2)
    @Test fun verschluesselteEintraegeAusVersion3Bleiben() = update(3)

    private fun update(from: Int) {
        context.deleteDatabase(FILE)
        System.loadLibrary("sqlcipher")
        val json = instrumentation.context.assets.open("de.stressapp.data.AppDatabase/$from.json").use { it.readBytes().decodeToString() }
        val schema = JSONObject(json).getJSONObject("database")
        val path = context.getDatabasePath(FILE).also { it.parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, EncryptedDb.databaseKey(context), null, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) tables.getJSONObject(i).let { old.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", it.getString("tableName"))) }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL("INSERT INTO CheckIn (id, at, stress, mood, triggers, suggested) VALUES (1, 1000, 8, 1, 'Streit,Zeitdruck', 1)")
            old.version = from
        }

        val db = EncryptedDb.open(context, FILE)
        runBlocking {
            assertEquals(listOf(CheckIn(1, 1000, 8, 1, "Streit,Zeitdruck", true)), db.dao().checkInsSince(0).first())
            db.dao().insert(DiaryEntry(at = 2000, happened = "Neu"))
            assertEquals(listOf("Neu"), db.dao().diarySince(0).first().map { it.happened })
        }
        db.close()
        context.deleteDatabase(FILE)
    }

    private companion object { const val FILE = "update-test.db" }
}
