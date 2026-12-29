package de.stressapp.domain

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeekReviewTest {
    private val sunday = LocalDate.of(2026, 12, 27)
    private fun stress(day: Int, value: Int, mood: Int? = null, week: Long = 0) = StressPoint(sunday.minusWeeks(week).with(DayOfWeek.of(day)).atTime(10, 0), value, emptyList(), mood)
    private fun run(day: Int, id: String, before: Int, after: Int) = RunPoint(sunday.with(DayOfWeek.of(day)).atTime(11, 0), Outcome(id, before, after))

    @Test fun `die Woche geht von Montag bis Sonntag und zeigt den mittleren Stress je Tag`() {
        val r = weekReview(History(stress = listOf(stress(1, 3), stress(1, 4), stress(3, 7), stress(5, 2))), sunday)
        assertEquals(LocalDate.of(2026, 12, 21), r.from)
        assertEquals(listOf(3.5, null, 7.0, null, 2.0, null, null), r.days.map { it?.mean })
        assertEquals("Der Mittwoch war am schwersten", r.headline)
    }

    @Test fun `ohne deutlichen Abstand oder mit zu wenig Tagen wird kein Tag herausgehoben`() {
        assertEquals("Deine Woche", weekReview(History(stress = listOf(stress(1, 5), stress(2, 5), stress(3, 5))), sunday).headline)
        assertEquals("Deine Woche", weekReview(History(stress = listOf(stress(1, 2), stress(2, 8))), sunday).headline)
        assertEquals("Noch keine Einträge in dieser Woche", weekReview(History(), sunday).headline)
    }

    @Test fun `geholfen hat, was den Stress in dieser Woche am staerksten gesenkt hat`() {
        val r = weekReview(History(runs = listOf(run(1, "muskeln", 6, 4), run(2, "muskeln", 6, 3), run(2, "kaltes-wasser", 8, 5), run(3, "stop", 7, 7))), sunday)
        assertEquals(listOf("kaltes-wasser" to 3.0, "muskeln" to 2.5), r.helped.map { it.skillId to it.meanDrop })
        assertEquals(listOf(1, 2), r.helped.map { it.count })
    }

    @Test fun `Stimmung wird mit der Vorwoche verglichen`() {
        val both = listOf(stress(1, 3, 2), stress(2, 3, 2), stress(3, 3, 4), stress(1, 3, 1, week = 1))
        assertEquals("Meist mittel, in der Vorwoche meist schlecht", weekReview(History(stress = both), sunday).mood)
        assertEquals("Meist mittel", weekReview(History(stress = both.take(3)), sunday).mood)
        assertNull(weekReview(History(stress = listOf(stress(1, 3))), sunday).mood)
    }

    @Test fun `der Vorschlag folgt dem Muster, sonst kommt ein noch nicht geuebter Skill`() {
        val quarrel = History(stress = (5..7).map { stress(it, 2) } + listOf(stress(1, 8).copy(triggers = listOf("Streit")), stress(2, 8).copy(triggers = listOf("Streit")), stress(3, 3), stress(4, 8).copy(triggers = listOf("Streit"))))
        assertEquals("stop", weekReview(quarrel, sunday).next.skillId)
        assertEquals(PatternKind.TRIGGER, weekReview(quarrel, sunday).pattern?.kind)
        assertEquals("gefuehl-benennen", weekReview(History(practiced = setOf("ausatmen")), sunday).next.skillId)
    }

    @Test fun `ein Skill, der gerade nicht hilft, wird nicht fuer die naechste Woche vorgeschlagen`() {
        val r = weekReview(History(runs = (1..3).map { run(it, "stop", 7, 7) }), sunday)
        assertEquals(PatternKind.NO_EFFECT, r.pattern?.kind)
        assertEquals("ausatmen", r.next.skillId)
    }

    @Test fun `Eintraege nach der Woche zaehlen nicht mit`() =
        assertEquals("Noch keine Einträge in dieser Woche", weekReview(History(stress = listOf(stress(1, 9, week = -1))), sunday).headline)

    @Test fun `jeder Tag nennt den hoechsten Wert, seine Uhrzeit und die haeufigste Stimmung`() {
        val day = weekReview(History(stress = listOf(stress(3, 4, 1), stress(3, 9, 0).copy(at = sunday.with(DayOfWeek.WEDNESDAY).atTime(14, 5)), stress(3, 5, 1))), sunday).days[2]!!
        assertEquals(9, day.max)
        assertEquals(14, day.maxAt.hour)
        assertEquals(1, day.mood)
    }

    @Test fun `der Schnitt der Woche steht neben dem der Vorwoche`() {
        val r = weekReview(History(stress = listOf(stress(1, 2), stress(2, 4), stress(1, 6, week = 1))), sunday)
        assertEquals(3.0 to 6.0, r.mean to r.previousMean)
        assertNull(weekReview(History(), sunday).mean)
    }

    @Test fun `ein ausgeblendetes Muster erscheint nicht und bestimmt auch keinen Vorschlag`() {
        val h = History(stress = (5..7).map { stress(it, 2) } + listOf(1, 2, 4).map { d -> stress(d, 8).let { it.copy(at = it.at.withHour(8 + 2 * d), triggers = listOf("Streit")) } } + stress(3, 3))
        val r = weekReview(h, sunday, muted = setOf("Streit"))
        assertEquals(null, r.pattern?.title.takeIf { it == "Streit" })
        assertNull(r.next.reason)
        assertEquals("Streit", weekReview(h, sunday).next.reason)
    }

    @Test fun `mitten in der Woche zaehlen die letzten 14 Tage bis heute`() {
        val wednesday = sunday.minusDays(4)
        val h = History(stress = listOf(13L, 12L, 1L).map { StressPoint(wednesday.minusDays(it).atTime(10, 0), 8, listOf("Streit")) } + (1L..6L).map { StressPoint(wednesday.minusDays(it).atTime(12, 0), 1) })
        assertEquals("Streit", weekReview(h, wednesday).pattern?.title)
    }

    @Test fun `berechnete Werte werden nicht mit einer Woche ohne Fragen verglichen`() {
        val now = listOf(stress(1, 5).copy(computed = true), stress(2, 4))
        assertNull(weekReview(History(stress = now + stress(1, 6, week = 1)), sunday).previousMean)
        assertEquals(6.0, weekReview(History(stress = now + stress(1, 6, week = 1).copy(computed = true)), sunday).previousMean)
    }
}
