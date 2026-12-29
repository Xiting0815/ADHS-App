package de.stressapp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EffectTest {
    private fun run(before: Int, after: Int, id: String = "a") = Outcome(id, before, after)

    @Test fun `ohne Durchgang gilt ein Skill als neu`() =
        assertEquals("Neu für dich.", Effect.of(emptyList(), "a", Band.MID).text)

    @Test fun `unter drei Durchgaengen gibt es keine Bewertung`() {
        val e = Effect.of(listOf(run(5, 3), run(5, 3)), "a", Band.MID)
        assertNull(e.meanDrop)
        assertEquals("Noch zu wenig Daten, bisher 2 Mal genutzt.", e.text)
    }

    @Test fun `ab drei Durchgaengen zaehlt der mittlere Rueckgang`() {
        val e = Effect.of(listOf(run(6, 3), run(5, 3), run(4, 4)), "a", Band.MID)
        assertEquals(5.0 / 3, e.meanDrop!!, 0.001)
        assertEquals("Hat 2 von 3 Mal geholfen, im Schnitt 1,7 Punkte weniger.", e.text)
    }

    @Test fun `fehlende Wirkung wird ehrlich genannt`() {
        assertEquals("Hat 0 von 3 Mal geholfen.", Effect.of(List(3) { run(5, 5) }, "a", Band.MID).text)
        assertEquals("Hat 1 von 3 Mal geholfen.", Effect.of(listOf(run(5, 4), run(5, 6), run(5, 6)), "a", Band.MID).text)
    }

    @Test fun `mittlerer und hoher Stress werden getrennt gezaehlt`() {
        val runs = listOf(run(5, 3), run(8, 7), run(9, 7), run(7, 6))
        assertEquals(1, Effect.of(runs, "a", Band.MID).count)
        assertEquals(3, Effect.of(runs, "a", Band.HIGH).count)
    }
}
