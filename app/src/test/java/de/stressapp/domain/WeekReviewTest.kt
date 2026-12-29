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
        assertEquals(listOf(3.5, null, 7.0, null, 2.0, null, null), r.days)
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
        assertEquals("stop", weekReview(quarrel, sunday).nextSkillId)
        assertEquals(PatternKind.TRIGGER, weekReview(quarrel, sunday).pattern?.kind)
        assertEquals("gefuehl-benennen", weekReview(History(practiced = setOf("ausatmen")), sunday).nextSkillId)
    }

    @Test fun `ein Skill, der gerade nicht hilft, wird nicht fuer die naechste Woche vorgeschlagen`() {
        val r = weekReview(History(runs = (1..3).map { run(it, "stop", 7, 7) }), sunday)
        assertEquals(PatternKind.NO_EFFECT, r.pattern?.kind)
        assertEquals("ausatmen", r.nextSkillId)
    }

    @Test fun `Eintraege nach der Woche zaehlen nicht mit`() =
        assertEquals("Noch keine Einträge in dieser Woche", weekReview(History(stress = listOf(stress(1, 9, week = -1))), sunday).headline)
}
