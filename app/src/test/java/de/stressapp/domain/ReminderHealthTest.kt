package de.stressapp.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderHealthTest {
    private val min = 60_000L
    private val now = 1_000 * min

    @Test fun `ausgebliebene und stark verspaetete Fragen zaehlen als Problem`() = assertEquals(
        2,
        missedReminders(listOf(now - 300 * min to null, now - 200 * min to now - 160 * min, now - 100 * min to now - 99 * min), now),
    )

    @Test fun `gerade faellige Fragen sind noch kein Problem`() =
        assertEquals(0, missedReminders(listOf(now - 5 * min to null, now + 60 * min to null), now))

    @Test fun `nach einem Eintrag fragt die App dreissig Minuten nicht noch einmal`() =
        assertEquals(listOf(true, true, false, false), listOf(now - min, now - 30 * min, now - 31 * min, null).map { justAnswered(it, now) })

    private fun at(hour: Int, minute: Int = 0) = ZonedDateTime.of(2026, 12, 30, hour, minute, 0, 0, ZoneId.of("Europe/Berlin"))

    @Test fun `zeigt fuer jede faellige Frage von heute, was daraus wurde`() = assertEquals(
        listOf(
            8 to "Wecker hat ausgelöst",
            10 to "Der Wecker hat nicht ausgelöst",
            12 to "erst um 12:40 Uhr, Benachrichtigung gezeigt",
            14 to "nichts aufgezeichnet",
            16 to "noch nicht da",
        ),
        todaysReminders(
            listOf(8, 10, 12, 14, 16, 18),
            listOf(
                ReminderLog(at(8).minusDays(1), at(8).minusDays(1), Delivery.BLOCKED),
                ReminderLog(at(8), at(8), null), ReminderLog(at(10), null, null),
                ReminderLog(at(12), at(12, 40), Delivery.SHOWN), ReminderLog(at(16), null, null),
            ),
            at(16, 5),
        ),
    )
}
