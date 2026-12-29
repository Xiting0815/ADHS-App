package de.stressapp.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestionTest {
    private val order = listOf("a", "b", "c", "d")
    private fun runs(id: String, n: Int, drop: Int) = List(n) { Outcome(id, 5, 5 - drop) }

    @Test fun `ohne Daten gilt die Startreihenfolge`() =
        assertEquals(listOf("a", "b"), suggest(order, emptyList()))

    @Test fun `der wirksamste Skill kommt zuerst, der seltenste daneben`() =
        assertEquals(listOf("c", "d"), suggest(order, runs("a", 3, 1) + runs("b", 1, 2) + runs("c", 3, 3)))

    @Test fun `ein Skill ohne Wirkung wird nicht bevorzugt`() =
        assertEquals(listOf("b", "c"), suggest(order, runs("a", 3, 0)))

    @Test fun `Durchgaenge bei hohem Stress zaehlen hier nicht`() =
        assertEquals(listOf("a", "b"), suggest(order, List(3) { Outcome("d", 9, 5) }))
}
