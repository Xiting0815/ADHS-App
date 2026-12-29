package de.stressapp.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    private val breathe = SkillCatalog["ausatmen"]
    private val muscles = SkillCatalog["muskeln"]

    @Test fun `die Stimme liest erst die Anzeige, dann den Text`() =
        assertEquals(listOf("kaltes_wasser_02_titel.ogg", "kaltes_wasser_02_text.ogg"), Voice.files(SkillCatalog["kaltes-wasser"], 1))

    @Test fun `beim Atmen spricht sie nach der ersten Runde nur noch ein Wort`() {
        assertEquals(listOf("ausatmen_02_titel.ogg", "ausatmen_02_text.ogg"), Voice.files(breathe, 1))
        assertEquals(listOf("ausatmen_01_titel.ogg"), Voice.files(breathe, 2))
        assertEquals(listOf("ausatmen_02_titel.ogg"), Voice.files(breathe, 35))
    }

    @Test fun `kurze Schritte zaehlen erst nach dem Sprechen, der Atemtakt laeuft durch`() {
        assertTrue(Voice.timerWaits(muscles, muscles.steps[1]))
        assertFalse(Voice.timerWaits(muscles, muscles.steps[2]))
        assertFalse(Voice.timerWaits(breathe, breathe.steps[0]))
    }

    /** Wer einen Text ändert, muss ihn neu aufnehmen lassen. */
    @Test fun `jede Aufnahme ist da und passt zum angezeigten Text`() {
        val recorded = Regex(""""datei": "([^"]+)",\s*"text": "((?:[^"\\]|\\.)*)"""").findAll(javaClass.getResource("/sprechtexte.json")!!.readText())
            .associate { it.groupValues[1] to it.groupValues[2] }
        SkillCatalog.all.forEach { skill ->
            skill.steps.forEachIndexed { i, step ->
                val files = Voice.files(skill, i)
                assertTrue("${skill.name} $i", files.isNotEmpty())
                assertEquals(listOf(step.title, step.text).take(files.size), files.map { recorded[it] })
                files.forEach { assertTrue(it, File("src/main/assets/stimme/$it").length() > 0) }
            }
        }
        assertTrue(File("src/main/assets/musik.ogg").length() > 0)
    }
}
