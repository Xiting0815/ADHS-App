package de.stressapp.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPlanTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val plan = ReminderPlan()

    private fun at(date: String, h: Int, m: Int = 0) =
        ZonedDateTime.of(LocalDate.parse(date), java.time.LocalTime.of(h, m), berlin)

    @Test fun `fragt von 8 bis 18 Uhr alle zwei Stunden`() =
        assertEquals(listOf(8, 10, 12, 14, 16, 18), plan.hours)

    @Test fun `Abstand von drei Stunden bleibt innerhalb des Tages`() =
        assertEquals(listOf(8, 11, 14, 17), ReminderPlan(intervalHours = 3).hours)

    @Test fun `naechste Frage liegt echt in der Zukunft`() {
        assertEquals(at("2026-12-30", 10), plan.next(at("2026-12-30", 8)))
        assertEquals(at("2026-12-30", 8), plan.next(at("2026-12-30", 7, 59)))
    }

    @Test fun `nach 18 Uhr kommt erst der naechste Morgen`() =
        assertEquals(at("2026-12-31", 8), plan.next(at("2026-12-30", 18)))

    @Test fun `pausierter Tag wird uebersprungen`() {
        val paused = plan.copy(pausedOn = LocalDate.parse("2026-12-30"))
        assertEquals(at("2026-12-31", 8), paused.next(at("2026-12-30", 9)))
        assertEquals(at("2026-12-30", 8).plusDays(1), paused.next(at("2026-12-29", 19)))
    }

    @Test fun `acht Uhr bleibt acht Uhr bei der Zeitumstellung`() =
        assertEquals(at("2027-03-28", 8), plan.next(at("2027-03-27", 20)))

    @Test fun `Ruhezeit gilt von 20 bis 7 Uhr`() {
        assertFalse(ReminderPlan.isQuiet(at("2026-12-30", 19, 59)))
        assertTrue(ReminderPlan.isQuiet(at("2026-12-30", 20)))
        assertTrue(ReminderPlan.isQuiet(at("2026-12-30", 6, 59)))
        assertFalse(ReminderPlan.isQuiet(at("2026-12-30", 7)))
    }

    @Test fun `spaeter verschiebt um 30 Minuten`() =
        assertEquals(at("2026-12-30", 14, 35), plan.snooze(at("2026-12-30", 14, 5)))

    @Test fun `spaeter entfaellt kurz vor der naechsten Frage und in der Ruhezeit`() {
        assertNull(plan.snooze(at("2026-12-30", 15, 40)))
        assertNull(plan.snooze(at("2026-12-30", 19, 40)))
    }

    @Test fun `Nachfrage kommt nach zehn Minuten, aber nie in der Ruhezeit`() {
        assertEquals(at("2026-12-30", 14, 10), ReminderPlan.followUp(at("2026-12-30", 14)))
        assertNull(ReminderPlan.followUp(at("2026-12-30", 19, 55)))
    }

    @Test fun `Abendkarte um halb acht, Rueckblick am Sonntag um 18 Uhr`() {
        val tuesday = ZonedDateTime.of(2026, 12, 29, 14, 0, 0, 0, ZoneId.of("Europe/Berlin"))
        val plan = ReminderPlan()
        assertEquals(tuesday.withHour(19).withMinute(30), plan.nextEvening(tuesday))
        assertEquals(tuesday.plusDays(1).withHour(19).withMinute(30), plan.nextEvening(tuesday.withHour(19).withMinute(30)))
        assertEquals(tuesday.plusDays(1).withHour(19).withMinute(30), plan.copy(pausedOn = tuesday.toLocalDate()).nextEvening(tuesday))
        val sunday = ZonedDateTime.of(2027, 1, 3, 18, 0, 0, 0, ZoneId.of("Europe/Berlin"))
        assertEquals(sunday, plan.nextReview(tuesday))
        assertEquals(sunday.plusWeeks(1), plan.nextReview(sunday))
        assertEquals(sunday.plusWeeks(1), plan.copy(pausedOn = sunday.toLocalDate()).nextReview(tuesday))
    }
}
