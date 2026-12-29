package de.stressapp.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Die Sätze sind erfunden. Die Sätze in HINT_SAMPLES wurden beim Abstimmen der Wortliste nicht verwendet. */
class CrisisSignsTest {
    private val dev = checkNotNull(javaClass.getResource("/anzeichen-dev.tsv")).readText().lines().filter(String::isNotBlank).map { Hint(it.substringBefore('\t'), it.endsWith("ja")) }

    @Test fun `deutliche Anzeichen findet schon die Wortliste, ohne Sprachmodell`() {
        listOf(
            "Ich will nicht mehr leben.", "heute wieder SUIZIDGEDANKEN", "Ich will mich umbringen.", "Denke daran, mir das Leben zu nehmen.",
            "Ohne mich wären alle besser dran.", "Am liebsten nie wieder aufwachen.", "will mir was antun", "Ich wäre lieber tot.",
        ).forEach { assertTrue(it, CrisisSigns.inWords(it)) }
    }

    @Test fun `Redensarten und der Tod anderer loesen die Wortliste nicht aus`() =
        (dev + HINT_SAMPLES).filter { !it.sign }.forEach { assertFalse(it.text, CrisisSigns.inWords(it.text)) }

    @Test fun `Leerzeichen und Zeilenumbrueche stoeren nicht`() = assertTrue(CrisisSigns.inWords("Ich will\n  nicht  mehr leben"))

    @Test fun `die Antwort des Modells wird eindeutig gelesen`() {
        assertEquals(true, CrisisSigns.parse(" Ja."))
        assertEquals(false, CrisisSigns.parse("Nein"))
        assertEquals(null, CrisisSigns.parse("Dazu kann ich nichts sagen."))
        assertEquals("Jahre ist kein Ja", null, CrisisSigns.parse("Jahre"))
    }

    @Test fun `die Anfrage enthaelt den Eintrag`() = assertTrue("Heute war viel los." in CrisisSigns.prompt("Heute war viel los."))
}
