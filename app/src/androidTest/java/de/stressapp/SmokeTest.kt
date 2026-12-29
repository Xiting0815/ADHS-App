package de.stressapp

import android.Manifest
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.stressapp.data.EncryptedDb
import de.stressapp.reminder.AlarmReceiver
import de.stressapp.reminder.Notifications
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Prüft auf einem echten Android, was sich am Rechner nicht prüfen lässt. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun einrichtenEintragenErinnern() {
        // Einrichten
        tap("Weiter")
        tap("Weiter")
        tap("Los geht's")
        compose.waitUntilAtLeastOneExists(hasText("Wie hoch ist dein Stress gerade?"), WAIT)

        // Der Wecker steht wirklich im System.
        assertTrue("Kein Wecker geplant", waitFor { AlarmReceiver.ASK in shell("dumpsys alarm") })

        // Eintragen, danach über „Skills“ und den Test des Sprachmodells: Der Emulator hat keins, abstürzen darf nichts.
        compose.onNodeWithContentDescription("Stress 2 von 10").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("Gespeichert: Stress 2"), WAIT)
        compose.onNodeWithContentDescription("Stimmung gut").performScrollTo().performClick()
        tap("Fertig")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Stress 2 von 10"), WAIT)
        tap("Einstellungen")
        tap("Test des Sprachmodells")
        tap("Test starten")
        compose.waitUntilAtLeastOneExists(hasText("Test nicht möglich"), WAIT)

        // Eine Übung mit Ton läuft von selbst in den zweiten Schritt.
        compose.onNodeWithContentDescription("Zurück").performClick()
        tap("Skills")
        tap("Stresstoleranz")
        tap("STOP")
        tap("Üben, 1 Minute")
        compose.waitUntilAtLeastOneExists(hasText("Stehen bleiben"), WAIT)
        assertTrue("Kein Ton", waitFor { context.getSystemService(AudioManager::class.java).isMusicActive })
        compose.waitUntilAtLeastOneExists(hasText("Tief durchatmen"), WAIT)
        tap("Beenden")

        // Die Datei ist verschlüsselt, und ein zweites Öffnen mit dem verpackten Schlüssel liest den Eintrag.
        val file = context.getDatabasePath(EncryptedDb.FILE)
        val head = file.inputStream().use { it.readNBytes(15) }.decodeToString()
        assertFalse("Datenbank ist nicht verschlüsselt", head.startsWith("SQLite format"))
        val second = EncryptedDb.open(context)
        val entries = runBlocking { second.dao().checkInsSince(0).first() }
        second.close()
        assertEquals(listOf(2 to 3), entries.map { it.stress to it.mood })
    }

    @Test fun benachrichtigungKommtUndLaesstSichUeberspringen() {
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(NotificationManager::class.java)
        Notifications.ask(context, 60_000, canSnooze = true)
        assertTrue("Keine Benachrichtigung", waitFor { manager.activeNotifications.size == 1 })
        val shown = manager.activeNotifications.single().notification
        assertEquals("Kurze Frage an dich", shown.extras.getString("android.title"))
        assertEquals(listOf("In 30 Minuten", "Überspringen"), shown.actions.map { it.title.toString() })
        shown.actions.last().actionIntent.send()
        assertTrue("Überspringen wirkt nicht", waitFor { manager.activeNotifications.isEmpty() })
    }

    @Test fun keineInternetBerechtigung() {
        val wanted = context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            .requestedPermissions.orEmpty().toList()
        assertFalse(wanted.toString(), Manifest.permission.INTERNET in wanted)
        assertFalse(wanted.toString(), Manifest.permission.ACCESS_NETWORK_STATE in wanted)
    }

    private fun tap(text: String) {
        compose.waitUntilAtLeastOneExists(hasText(text), WAIT)
        val node = compose.onNodeWithText(text)
        try { node.performScrollTo() } catch (_: AssertionError) { /* Liegt fest unten, ohne Scrollen erreichbar. */ }
        node.performClick()
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    private fun waitFor(condition: () -> Boolean): Boolean {
        repeat(150) {
            if (condition()) return true
            SystemClock.sleep(200)
        }
        return false
    }

    private companion object { const val WAIT = 60_000L }
}
