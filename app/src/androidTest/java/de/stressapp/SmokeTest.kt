package de.stressapp

import android.Manifest
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
        tap("Später")
        compose.waitUntilAtLeastOneExists(hasText("Heute"), WAIT)

        // Der Wecker steht wirklich im System.
        for (action in listOf(AlarmReceiver.ASK, AlarmReceiver.EVENING, AlarmReceiver.REVIEW)) {
            assertTrue("Kein Wecker für $action", waitFor { action in shell("dumpsys alarm") })
        }

        // Eintragen. Je nach Uhrzeit steht die Frage schon auf „Heute“, sonst öffnet sie ein Knopf.
        if (compose.onAllNodesWithContentDescription("Stress 2 von 10, ruhig").fetchSemanticsNodes().isEmpty()) tap("Stress eintragen")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Stress 2 von 10, ruhig"), WAIT)
        compose.onNodeWithContentDescription("Stress 2 von 10, ruhig").performScrollTo().performClick()
        for (n in 1..6) {
            compose.waitUntilAtLeastOneExists(hasText("Frage $n von 6"), WAIT)
            compose.waitForIdle()
            compose.onNodeWithContentDescription(if (n == 1) "etwas" else "gar nicht").performScrollTo().performClick()
        }
        // Je nach Uhrzeit kommt noch die Frage nach Schlaf, Essen oder Schmerzen.
        compose.waitUntil(WAIT) { listOf("Stimmung gut", "Ja", "unter 6 Stunden").any { compose.onAllNodesWithContentDescription(it).fetchSemanticsNodes().isNotEmpty() } }
        if (compose.onAllNodesWithContentDescription("Stimmung gut").fetchSemanticsNodes().isEmpty()) tap("Überspringen")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Stimmung gut"), WAIT)
        compose.onNodeWithContentDescription("Stimmung gut").performScrollTo().performClick()
        tap("Fertig")

        // Tagebuch: Der Emulator hat kein Sprachmodell, die Wortliste liest den Eintrag.
        tap("Ins Tagebuch schreiben")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Was ist passiert?"), WAIT)
        compose.onNodeWithContentDescription("Was ist passiert?").performTextInput("Streit mit einem Freund")
        tap("Jetzt speichern")
        compose.waitUntilAtLeastOneExists(hasText("Stimmt das so?"), WAIT)
        tap("Stimmt")
        tap("Fertig")
        compose.waitUntilAtLeastOneExists(hasText("Streit mit einem Freund"), WAIT)

        // Auch der Test des Sprachmodells darf ohne Modell nicht abstürzen.
        tap("Heute")
        compose.waitUntilAtLeastOneExists(hasContentDescription("Einstellungen"), WAIT)
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        tap("Test des Sprachmodells")
        tap("Test starten")
        compose.waitUntilAtLeastOneExists(hasText("Test nicht möglich"), WAIT)

        // Auf dieser Unterseite kommt eine Frage: Der Tipp auf die Meldung führt hin, Schließen wieder zurück.
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        val manager = context.getSystemService(NotificationManager::class.java)
        fun ask() {
            Notifications.ask(context, 60_000, canSnooze = true)
            assertTrue("Keine Benachrichtigung", waitFor { manager.activeNotifications.isNotEmpty() })
        }
        fun questionOpens() {
            compose.waitUntilAtLeastOneExists(hasText("Wie hoch ist dein Stress jetzt?"), WAIT)
            assertTrue("Die Meldung bleibt stehen", waitFor { manager.activeNotifications.isEmpty() })
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Schließen").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Test nicht möglich"), WAIT)
        }
        ask()
        manager.activeNotifications.single().notification.contentIntent.send()
        questionOpens()
        // Dasselbe, wenn man die App verlässt und selbst wieder öffnet.
        shell("input keyevent KEYCODE_HOME")
        ask()
        shell("am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ${context.packageName}/.MainActivity")
        questionOpens()

        // Eine Übung mit Ton läuft von selbst in den zweiten Schritt.
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Skillskette und Person"), WAIT)
        compose.onNodeWithContentDescription("Zurück").performClick()
        tap("Skills")
        tap("Skill-Box packen")
        tap("Igelball")
        tap("In der Tasche")
        tap("Ausprobiert, tut gut")
        // Der Hinweis kommt erst nach dem Speichern und liegt dann zehn Sekunden über den unteren Zeilen.
        compose.waitUntilAtLeastOneExists(hasText("Rückgängig"), WAIT)
        compose.waitUntilAtLeastOneExists(hasText("Ausprobiert. Ob es dir", substring = true), WAIT)
        repeat(2) {
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Zurück").performClick()
        }
        compose.waitUntilAtLeastOneExists(hasText("Igelball aus der Skill-Box"), WAIT)
        compose.waitUntilDoesNotExist(hasText("Rückgängig"), WAIT)
        tap("STOP")
        tap("Üben, 1 Minute")
        compose.waitUntilAtLeastOneExists(hasText("Stehen bleiben"), WAIT)
        assertTrue("Kein Ton", waitFor { context.getSystemService(AudioManager::class.java).isMusicActive })
        compose.waitUntilAtLeastOneExists(hasText("Tief durchatmen"), WAIT)
        compose.onNodeWithContentDescription("Übung beenden").performClick()

        // Die Datei ist verschlüsselt, und ein zweites Öffnen mit dem verpackten Schlüssel liest den Eintrag.
        val file = context.getDatabasePath(EncryptedDb.FILE)
        val head = file.inputStream().use { it.readNBytes(15) }.decodeToString()
        assertFalse("Datenbank ist nicht verschlüsselt", head.startsWith("SQLite format"))
        val second = EncryptedDb.open(context)
        val entries = runBlocking { second.dao().checkInsSince(0).first() }
        val written = runBlocking { second.dao().diarySince(0).first() }
        second.close()
        assertEquals(listOf("Streit mit einem Freund"), written.map { it.happened })
        assertEquals(listOf(Triple(2, 1, 3)), entries.map { Triple(it.stress, it.level, it.mood) })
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
        val button = hasText(text) and hasClickAction()
        try { compose.waitUntilAtLeastOneExists(button, WAIT) } catch (e: ComposeTimeoutException) {
            val shown = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text) ?: it.config.getOrNull(SemanticsProperties.ContentDescription) }
            throw AssertionError("„$text“ fehlt. Zu sehen: $shown", e)
        }
        // Beim Bildschirmwechsel stehen alter und neuer Bildschirm kurz übereinander.
        compose.waitForIdle()
        val node = compose.onNode(button)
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
