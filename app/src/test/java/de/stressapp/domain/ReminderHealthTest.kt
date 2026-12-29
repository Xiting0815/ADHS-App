package de.stressapp.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderHealthTest {
    private val min = 60_000L
    private val now = 1_000 * min

    @Test fun `ausgebliebene und stark verspaetete Fragen zaehlen als Problem`() = assertEquals(
        2,
        missedReminders(listOf(now - 300 * min to null, now - 200 * min to now - 160 * min, now - 100 * min to now - 99 * min), now),
    )

    @Test fun `gerade faellige Fragen sind noch kein Problem`() =
        assertEquals(0, missedReminders(listOf(now - 5 * min to null, now + 60 * min to null), now))
}
