package de.stressapp.domain

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternsTest {
    private val today = LocalDate.of(2026, 12, 29)
    private fun at(daysAgo: Long, hour: Int = 10): LocalDateTime = today.minusDays(daysAgo).atTime(hour, 5)
    private fun stress(daysAgo: Long, value: Int, vararg triggers: String, hour: Int = 10) = StressPoint(at(daysAgo, hour), value, triggers.toList())
    private fun find(kind: PatternKind, history: History) = patterns(history, today).filter { it.kind == kind }

    @Test fun `ohne Eintraege gibt es kein Muster`() = assertEquals(emptyList<Pattern>(), patterns(History(), today))

    @Test fun `derselbe Ausloeser dreimal ab 7 in 14 Tagen ist ein Muster mit Belegen`() {
        val history = History(stress = listOf(stress(1, 8, "Ablehnung"), stress(5, 7, "Ablehnung"), stress(13, 9, "Ablehnung", "Streit")))
        val p = find(PatternKind.TRIGGER, history).single()
        assertEquals("Ablehnung war in 14 Tagen 3 Mal der Auslöser, jedes Mal mit Stress ab 7.", p.text)
        assertEquals("fakten-pruefen", p.skillId)
        assertEquals("Ablehnung", p.title)
        assertEquals(listOf(at(13), at(5), at(1)), p.evidence)
    }

    @Test fun `zu alte, zu niedrige oder zu wenige Ausloeser zaehlen nicht`() {
        assertEquals(0, find(PatternKind.TRIGGER, History(stress = listOf(stress(1, 8, "Zeitdruck"), stress(5, 7, "Zeitdruck"), stress(14, 9, "Zeitdruck")))).size)
        assertEquals(0, find(PatternKind.TRIGGER, History(stress = listOf(stress(1, 8, "Zeitdruck"), stress(5, 7, "Zeitdruck"), stress(6, 6, "Zeitdruck")))).size)
    }

    @Test fun `Themen aus Tagebuch und Ausloeser zaehlen zusammen, aber je Tag nur einmal`() {
        val themes = listOf(TopicPoint(at(1, 19), "Grübeln"), TopicPoint(at(3, 19), "Grübeln"))
        assertEquals(0, find(PatternKind.TOPIC, History(themes = themes, stress = listOf(stress(1, 5, "Grübeln")))).size)
        val p = find(PatternKind.TOPIC, History(themes = themes, stress = listOf(stress(6, 5, "Grübeln")))).single()
        assertEquals("Grübeln kam in 14 Tagen an 3 Tagen vor.", p.text)
        assertEquals("wahrnehmen", p.skillId)
    }

    @Test fun `ein Ausloeser wird nicht zusaetzlich als Thema gemeldet`() {
        val history = History(stress = listOf(stress(1, 8, "Streit"), stress(2, 8, "Streit"), stress(3, 8, "Streit")))
        assertEquals(listOf(PatternKind.TRIGGER), patterns(history, today).filter { it.kind == PatternKind.TRIGGER || it.kind == PatternKind.TOPIC }.map { it.kind })
    }

    @Test fun `dreimal hoher Stress zur selben Abfrage ist eine schwierige Uhrzeit`() {
        val history = History(stress = listOf(stress(1, 8, hour = 16), stress(4, 7, hour = 17), stress(9, 7, hour = 16), stress(2, 8, hour = 10)))
        val p = find(PatternKind.HOUR, history).single()
        assertEquals("Um 16 Uhr war dein Stress in 14 Tagen an 3 Tagen bei 7 oder mehr.", p.text)
        assertEquals("Um 16 Uhr", p.title)
    }

    @Test fun `kurze Naechte werden mit den uebrigen Tagen verglichen`() {
        val nights = (0L..5L).associate { today.minusDays(it) to if (it < 3) Sleep.SHORT else Sleep.NORMAL }
        val history = History(stress = (0L..5L).map { stress(it, if (it < 3) 6 else 4) }, nights = nights)
        val p = find(PatternKind.SLEEP, history).single()
        assertEquals("Nach Nächten unter 6 Stunden war dein Stress im Schnitt 2 Punkte höher.", p.text)
        assertEquals(0, find(PatternKind.SLEEP, history.copy(nights = nights - today)).size)
        assertEquals(0, find(PatternKind.SLEEP, history.copy(stress = (0L..5L).map { stress(it, 5) })).size)
    }

    @Test fun `ein Skill, der dreimal hintereinander nicht hilft, wird gemeldet`() {
        fun run(daysAgo: Long, before: Int, after: Int) = RunPoint(at(daysAgo), Outcome("fuenf-sinne", before, after))
        val p = find(PatternKind.NO_EFFECT, History(runs = listOf(run(9, 8, 5), run(3, 8, 8), run(2, 7, 8), run(1, 8, 8)))).single()
        assertEquals("„Fünf Sinne“ hat die letzten 3 Mal nicht geholfen.", p.text)
        assertEquals("fuenf-sinne", p.skillId)
        assertEquals(0, find(PatternKind.NO_EFFECT, History(runs = listOf(run(3, 8, 8), run(2, 7, 8), run(1, 8, 7)))).size)
    }

    @Test fun `drei Tage in Folge im Schnitt ab 7 oder ein Wochenschnitt ab 6 raten zum Gespraech`() {
        val row = find(PatternKind.HIGH, History(stress = listOf(stress(2, 7), stress(1, 8), stress(0, 7)))).single()
        assertNull(row.skillId)
        assertTrue(row.text, row.text.contains("Behandlung"))
        assertEquals(1, find(PatternKind.HIGH, History(stress = (0L..6L).map { stress(it, 6) })).size)
        assertEquals("eine Spitze am Tag reicht nicht", 0, find(PatternKind.HIGH, History(stress = (0L..2L).flatMap { listOf(stress(it, 7), stress(it, 2)) })).size)
        assertEquals("ein einzelner Tag ist keine Woche", 0, find(PatternKind.HIGH, History(stress = listOf(stress(0, 9)))).size)
    }

    @Test fun `dauerhaft hoher Stress steht zuerst`() =
        assertEquals(PatternKind.HIGH, patterns(History(stress = (0L..3L).map { stress(it, 8, "Streit") }), today).first().kind)
}
