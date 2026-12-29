package de.stressapp.domain

import de.stressapp.domain.Area.BODY
import de.stressapp.domain.Area.DISTANCE
import de.stressapp.domain.Area.FEELINGS
import de.stressapp.domain.Area.URGE
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurveyTest {
    /** Antworten in der Reihenfolge Körper, Gefühle, Drang, Gedanken, Abstand, Konzentration. */
    private fun survey(vararg answers: Int?, shift: Int = 0) = Survey(0, answers.toList(), shift)

    @Test fun `die Summe der drei staerksten Antworten ergibt das Level`() {
        val levels = (0..12).map { sum -> survey(minOf(4, sum), (sum - 4).coerceIn(0, 4), (sum - 8).coerceIn(0, 4), 0, 0, 0).level }
        assertEquals(listOf(0, 1, 2, 3, 3, 4, 5, 6, 7, 8, 8, 9, 10), levels)
    }

    // Die Beispiele aus dem freigegebenen Vorschlag.
    @Test fun `Beispiel A, ruhiger Vormittag`() = survey(1, 0, 0, 1, 0, 2).let {
        assertEquals(3, it.level)
        assertFalse(it.differsFrom(3))
        assertNull(it.urgent)
    }

    @Test fun `Beispiel B, Anspannung nicht bemerkt`() = survey(2, 3, 1, 3).let {
        assertFalse("nach drei Fragen geht es weiter", survey(2, 3, 1).done)
        assertTrue(it.done)
        assertEquals(7, it.level)
        assertTrue(it.differsFrom(3))
    }

    @Test fun `Beispiel C, Absage von einem Freund`() = survey(2, 2, 0, 3, 0, 1).let {
        assertEquals(6, it.level)
        assertFalse(it.differsFrom(5))
        assertNull(it.urgent)
    }

    @Test fun `Beispiel E, wie weggetreten`() = survey(0, 1, 0, 0, 3, 1).let {
        assertEquals(4, it.level)
        assertEquals(DISTANCE, it.urgent)
    }

    @Test fun `der Abbruch aendert nie, ob das Level unter 4, bis 6 oder ab 7 liegt`() {
        var checked = 0
        fun all(answers: List<Int>) {
            if (answers.size == Area.entries.size) {
                val full = Band.of(Survey.levelOf(answers.sortedDescending().take(3).sum()))
                val asked = answers.indices.map { answers.take(it + 1) }.first { Survey(0, it).done }
                assertEquals("$answers", full, Band.of(Survey(0, asked).level!!))
                checked++
            } else (0..4).forEach { all(answers + it) }
        }
        all(emptyList())
        assertEquals(15_625, checked)
    }

    @Test fun `unter vier Antworten gibt es kein Level, ausser es steht schon fest`() {
        assertNull(survey(3, 2, null, null, 2, null).level)
        assertEquals(6, survey(3, 2, null, null, 2, 0).level)
        assertEquals(7, survey(4, null, 4).level)
        assertNull("noch nicht fertig", survey(1, 1, 1, 1).level)
    }

    @Test fun `starker Drang geht vor starkem Abstand`() {
        assertEquals(URGE, survey(0, 0, 3, 0, 4, 0).urgent)
        assertEquals("stop", URGE.skillId)
        assertEquals("fuenf-sinne", DISTANCE.skillId)
    }

    @Test fun `eine einzelne sehr starke Antwort zaehlt auch bei niedrigem Level`() {
        val s = survey(4, 0, 0, 0, 0, 0)
        assertEquals(3, s.level)
        assertEquals(BODY, s.extreme)
        assertNull(survey(3, 0, 0, 0, 0, 0).extreme)
        assertEquals(FEELINGS, survey(1, 2, 0, 2, 0, 0).strongest)
        assertNull(survey(0, 0, 0, 0, 0, 0).strongest)
    }

    @Test fun `eine angenommene Anpassung verschiebt das Level und bleibt in der Skala`() {
        assertEquals(4, survey(2, 2, 0, 3, 0, 1, shift = -2).level)
        assertEquals(0, survey(0, 0, 0, 0, 0, 0, shift = -2).level)
        assertEquals(10, survey(4, 4, 4, shift = 2).level)
        assertFalse("8 von 12 reicht dann nicht mehr für 7", survey(2, 3, 1, 3, shift = -1).done)
    }

    @Test fun `Antworten ueberstehen Speichern und Laden`() {
        listOf(survey(), survey(2, null, 1), survey(0, 1, 0, 0, 3, 1)).forEach { assertEquals(it.answers, Survey.parse(it.text)) }
    }

    @Test fun `um dieselbe Uhrzeit kommt am naechsten Tag eine andere Fassung`() {
        val day = LocalDate.of(2026, 12, 30)
        assertEquals(setOf(0, 1, 2), (0L..2L).map { Survey.versionFor(day.plusDays(it), 14) }.toSet())
        assertEquals("auch von Abfrage zu Abfrage", 3, listOf(8, 10, 12).map { Survey.versionFor(day, it) }.toSet().size)
        Area.entries.forEach { assertEquals(3, it.versions.toSet().size) }
    }

    // --- Vergleich mit der eigenen Zahl ---

    private val today = LocalDate.of(2027, 1, 20)
    private fun pairs(days: Int, own: Int, level: Int) = (0 until days).flatMap { d -> List(3) { LevelPoint(today.minusDays(d.toLong()), own, level) } }

    @Test fun `erst nach zwei Wochen mit genug Abfragen sagt die App, dass das Level regelmaessig abweicht`() {
        assertEquals(LevelGap(2.0, -2), levelGap(pairs(15, 3, 5), today))
        assertNull(levelGap(pairs(10, 3, 5), today))
        assertNull(levelGap(pairs(15, 4, 4), today))
        assertNull(levelGap(pairs(15, 4, 4).mapIndexed { i, p -> p.copy(level = if (i % 2 == 0) 8 else 2) }, today))
        assertEquals(1, levelGap(pairs(15, 5, 4), today)?.shift)
    }
}
