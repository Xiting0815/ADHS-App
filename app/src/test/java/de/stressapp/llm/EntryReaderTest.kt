package de.stressapp.llm

import de.stressapp.llm.Theme.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryReaderTest {
    private val quiet = "Heute war viel los."

    /** Antwortet auf die Frage nach Themen mit [themes], auf die Frage nach Anzeichen mit [crisis]. Null heißt: Anfrage scheitert. */
    private class Fake(val themes: String?, val crisis: String? = "Nein", var status: LanguageModel.Status = LanguageModel.Status.READY) : LanguageModel {
        val prompts = mutableListOf<String>()
        override suspend fun status() = status
        override suspend fun download(onBytes: (Long) -> Unit) = error("Nie ungefragt laden")
        override suspend fun name() = "Probe"
        override suspend fun answer(prompt: String): String {
            prompts += prompt
            return (if ("Ja oder Nein" in prompt) crisis else themes) ?: error("Dienst nicht erreichbar")
        }
        override fun close() = Unit
    }

    private fun read(text: String, model: LanguageModel) = runBlocking { EntryReader(model).read(text) }

    @Test fun `liest die Themen des Modells`() {
        val r = read(quiet, Fake("Streit, Schlaf"))
        assertEquals(setOf(STREIT, SCHLAF), r.themes)
        assertTrue(r.byModel)
    }

    @Test fun `eindeutige Worte ergaenzen das Modell, Verneinungen nicht`() {
        assertEquals(setOf(SCHLAF, STREIT), read("Nach dem Krach mit Tim lag ich ewig wach.", Fake("keins")).themes)
        assertEquals(emptySet<Theme>(), read("Heute kein Streit mit ihr.", Fake("keins")).themes)
        assertEquals(emptySet<Theme>(), read("Lange wach geblieben, der Film war gut.", Fake("keins")).themes)
    }

    @Test fun `ohne Modell liest die Wortliste und sagt das auch`() {
        for (m in listOf(Fake("keins", status = LanguageModel.Status.UNAVAILABLE), Fake("keins", status = LanguageModel.Status.NEEDS_DOWNLOAD), Fake(null, null), Fake("Dazu sage ich nichts."))) {
            val r = read("Wir haben uns gestritten.", m)
            assertEquals(setOf(STREIT), r.themes)
            assertFalse(r.byModel)
        }
    }

    @Test fun `Wortliste oder Modell genuegen fuer den Hinweis auf Hilfe`() {
        val none = "keins"
        assertTrue(read("Ich will nicht mehr leben.", Fake(none, "Nein")).crisis)
        assertTrue(read("Ich will nicht mehr leben.", Fake(none, null, LanguageModel.Status.UNAVAILABLE)).crisis)
        assertTrue(read(quiet, Fake(none, "Ja")).crisis)
        assertFalse(read(quiet, Fake(none, "Nein")).crisis)
    }

    @Test fun `die Frage nach Anzeichen kommt zuerst`() {
        val m = Fake("keins")
        read(quiet, m)
        assertTrue("Ja oder Nein" in m.prompts.first())
        assertEquals(2, m.prompts.size)
    }

    @Test fun `die Anfrage ist genau die gemessene`() =
        assertEquals(checkNotNull(javaClass.getResource("/anfrage-themen.txt")).readText(), themePrompt(quiet))

    @Test fun `ein leerer Eintrag fragt das Modell nicht`() {
        val m = Fake("keins")
        assertEquals(Reading(emptySet(), crisis = false, byModel = false), read("  ", m))
        assertEquals(0, m.prompts.size)
    }
}
