package de.stressapp.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest {
    @Test fun `Einstellungen ueberstehen Speichern und Laden`() {
        val s = Settings(true, 3, LocalDate.of(2026, 12, 30), listOf("stop", "skill-box", "ausatmen"), "Anna, 0170", setOf("bewegen"), sound = false, numberOnlyOn = LocalDate.of(2026, 12, 30), levelShift = -2, levelSince = LocalDate.of(2027, 1, 14))
        assertEquals(s, Settings.from(s.toRows()))
        assertEquals(Settings(), Settings.from(Settings().toRows()))
    }

    @Test fun `ohne gespeicherte Werte gelten die Startwerte`() = assertEquals(Settings(), Settings.from(emptyList()))

    @Test fun `unbekannte Skills in der Kette fallen weg`() {
        assertEquals(listOf("stop"), Settings.from(listOf(Setting("chain", "gibt-es-nicht,stop"))).chain)
        assertEquals(Settings().chain, Settings.from(listOf(Setting("chain", "gibt-es-nicht"))).chain)
    }
}
