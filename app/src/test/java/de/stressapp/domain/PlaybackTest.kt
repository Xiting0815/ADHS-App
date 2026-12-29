package de.stressapp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTest {
    private val steps = listOf(Step("eins", "", 10), Step("zwei", "", null), Step("drei", "", 5))

    @Test fun `zaehlt sekundenweise herunter und beginnt beim vollen Wert`() {
        val p = Playback(steps)
        assertEquals(10, p.secondsLeft)
        assertEquals(10, p.tick(900).secondsLeft)
        assertEquals(9, p.tick(1000).secondsLeft)
    }

    @Test fun `geht nach Ablauf zum naechsten Schritt`() =
        assertEquals("zwei", p(10_000).step.title)

    @Test fun `ein Schritt ohne Zeit wartet auf Weiter`() {
        val waiting = p(10_000).tick(60_000)
        assertEquals("zwei", waiting.step.title)
        assertEquals(null, waiting.secondsLeft)
        assertEquals("drei", waiting.next().step.title)
    }

    @Test fun `eine lange Unterbrechung ueberspringt keine Wartestelle`() =
        assertEquals("zwei", p(500_000).step.title)

    @Test fun `nach dem letzten Schritt ist die Uebung fertig`() {
        assertFalse(p(10_000).next().tick(4_999).finished)
        assertTrue(p(10_000).next().tick(5_000).finished)
        assertTrue(p(10_000).next().next().finished)
    }

    @Test fun `mehrere kurze Schritte laufen in einem Rutsch durch`() {
        val short = Playback(List(4) { Step("$it", "", 2) })
        assertEquals("2", short.tick(5_000).step.title)
        assertEquals(1, short.tick(5_000).secondsLeft)
    }

    private fun p(ms: Long) = Playback(steps).tick(ms)
}
