package de.stressapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.stressapp.data.EncryptedDb
import de.stressapp.data.Settings
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Überspringt die Einführung, damit `.github/wecker.sh` die Erinnerungen prüfen kann. */
@RunWith(AndroidJUnit4::class)
class SetupTest {
    @Test fun eingerichtet() {
        // Im normalen Testlauf würde das den Test der Einführung stören.
        assumeTrue(InstrumentationRegistry.getArguments().getString("einrichten") == "ja")
        val db = EncryptedDb.open(InstrumentationRegistry.getInstrumentation().targetContext)
        runBlocking { Settings(welcomed = true, introduced = true).toRows().forEach { db.dao().upsert(it) } }
        db.close()
    }
}
