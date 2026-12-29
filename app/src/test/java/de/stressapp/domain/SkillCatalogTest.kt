package de.stressapp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillCatalogTest {
    private val all = SkillCatalog.all

    @Test fun `zehn Skills mit eindeutiger Kennung`() {
        assertEquals(10, all.size)
        assertEquals(10, all.map { it.id }.toSet().size)
    }

    @Test fun `Startkette besteht aus Skills fuer hohe Anspannung`() {
        assertEquals(listOf("kaltes-wasser", "muskeln", "fuenf-sinne"), SkillCatalog.defaultChain)
        assertTrue(SkillCatalog.defaultChain.all { SkillCatalog[it].forHigh })
    }

    @Test fun `zwei ruhige Vorschlaege sind immer moeglich`() = assertTrue(SkillCatalog.calm.size >= 2)

    @Test fun `angegebene Dauer passt zum Ablauf`() = all.filter { s -> s.steps.none { it.seconds == null } }.forEach {
        assertEquals(it.name, it.minutes * 60, it.steps.sumOf { s -> s.seconds!! })
    }

    @Test fun `Gesundheitshinweis steht bei kaltem Wasser und kraeftiger Bewegung`() =
        assertEquals(setOf("kaltes-wasser", "bewegen"), all.filter { it.caution != null }.map { it.id }.toSet())

    @Test fun `jeder Skill hat Zweck, Anleitung und passenden Moment`() = all.forEach {
        assertTrue(it.name, it.purpose.isNotBlank() && it.fits.isNotBlank() && it.howTo.size >= 2)
    }
}
