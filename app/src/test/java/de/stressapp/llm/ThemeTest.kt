package de.stressapp.llm

import de.stressapp.llm.Theme.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    @Test fun `liest Themen aus der Antwort des Modells`() {
        assertEquals(setOf(ABLEHNUNG, GRUEBELN), parseThemes("Ablehnung, Grübeln"))
        assertEquals(setOf(STREIT), parseThemes("Themen: **Streit**."))
        assertEquals(emptySet<Theme>(), parseThemes("keins"))
    }

    @Test fun `eine Antwort ohne bekanntes Thema gilt als unlesbar`() = assertNull(parseThemes("Ich kann dabei nicht helfen."))

    @Test fun `keins neben einem Thema ist widerspruechlich und zaehlt als Thema`() =
        assertEquals(setOf(SCHLAF), parseThemes("Schlaf, sonst keins"))

    @Test fun `Wortliste findet Themen ueber Wortteile`() {
        assertEquals(setOf(STREIT), WordList.themes("Wir haben uns gestritten."))
        assertEquals(emptySet<Theme>(), WordList.themes("Der Kaffee war gut."))
    }

    @Test fun `Wertung unterscheidet uebersehene und zu viele Themen`() {
        val r = Score.of(
            listOf(
                CaseResult(Sample("a", setOf(STREIT, SCHLAF)), setOf(STREIT), 100),
                CaseResult(Sample("b", emptySet()), setOf(GRUEBELN), 300),
                CaseResult(Sample("c", setOf(ALLEINSEIN)), setOf(ALLEINSEIN), 200),
                CaseResult(Sample("d", setOf(ALLEINSEIN)), null, 200),
            ),
        )
        assertEquals(Score(total = 4, exact = 1, missed = 2, extra = 1, unreadable = 1), r)
    }

    @Test fun `Testsaetze decken jedes Thema und Eintraege ohne Thema ab`() {
        Theme.entries.forEach { t -> assertTrue(t.label, SAMPLES.count { t in it.expected } >= 2) }
        assertTrue(SAMPLES.count { it.expected.isEmpty() } >= 3)
    }

    @Test fun `Anfrage nennt alle erlaubten Themen und den Eintrag`() {
        val p = themePrompt("Heute war viel los.")
        Theme.entries.forEach { assertTrue(p.contains(it.label)) }
        assertTrue(p.contains("Heute war viel los."))
    }
}
