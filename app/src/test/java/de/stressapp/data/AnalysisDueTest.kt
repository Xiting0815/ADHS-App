package de.stressapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnalysisDueTest {
    private val hour = 3_600_000L
    private val peak = CheckIn(1, 10 * hour, 9)
    private val calm = CheckIn(2, 12 * hour, 4)

    @Test fun `nach einer Spitze kommt die Verhaltensanalyse erst, wenn der Stress unter 7 liegt`() {
        assertNull(analysisDue(listOf(peak), emptyList(), 11 * hour))
        assertNull(analysisDue(listOf(peak, CheckIn(2, 11 * hour, 7)), emptyList(), 12 * hour))
        assertEquals(peak, analysisDue(listOf(peak, calm), emptyList(), 13 * hour))
    }

    @Test fun `sie wird nur einmal und hoechstens zwei Tage lang angeboten`() {
        assertNull(analysisDue(listOf(peak, calm), listOf(ChainAnalysis(1, at = 13 * hour)), 14 * hour))
        assertNull(analysisDue(listOf(peak, calm), emptyList(), peak.at + 49 * hour))
    }

    @Test fun `bei mehreren hohen Werten hintereinander zaehlt der hoechste`() =
        assertEquals(9, analysisDue(listOf(CheckIn(3, 9 * hour, 7), peak, CheckIn(4, 11 * hour, 8), calm), emptyList(), 13 * hour)?.stress)
}

class AnswerTest {
    private val options = listOf("Wut", "Angst", "Scham")

    @Test fun `angetippte und eigene Antworten lassen sich wieder trennen`() {
        assertEquals("Wut, Angst, mir war heiß, sehr", joinAnswer(listOf("Wut", "Angst"), " mir war heiß, sehr "))
        assertEquals(listOf("Wut", "Angst") to "mir war heiß, sehr", splitAnswer("Wut, Angst, mir war heiß, sehr", options))
        assertEquals(emptyList<String>() to "", splitAnswer("", options))
        assertEquals("", joinAnswer(emptyList(), " "))
    }
}
