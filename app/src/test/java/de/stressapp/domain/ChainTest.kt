package de.stressapp.domain

import de.stressapp.domain.Kind.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChainTest {
    private val kinds = mapOf("kalt" to KAELTE, "gehen" to BEWEGUNG, "muskeln" to BEWEGUNG, "sinne" to SINNE)

    @Test fun `die Kette laeuft in ihrer Reihenfolge`() {
        assertEquals("kalt", nextInChain(listOf("kalt", "sinne"), emptyList(), true, kinds::getValue))
        assertEquals("sinne", nextInChain(listOf("kalt", "sinne"), listOf("kalt"), true, kinds::getValue))
    }

    @Test fun `ohne Wirkung folgt ein Skill anderer Art`() {
        val chain = listOf("gehen", "muskeln", "sinne")
        assertEquals("sinne", nextInChain(chain, listOf("gehen"), false, kinds::getValue))
        assertEquals("muskeln", nextInChain(chain, listOf("gehen"), true, kinds::getValue))
        assertEquals("muskeln", nextInChain(chain, listOf("gehen", "sinne"), false, kinds::getValue))
    }

    @Test fun `gleiche Art ist besser als kein Skill`() =
        assertEquals("muskeln", nextInChain(listOf("gehen", "muskeln"), listOf("gehen"), false, kinds::getValue))

    @Test fun `am Ende der Kette gibt es keinen naechsten Skill`() =
        assertNull(nextInChain(listOf("kalt"), listOf("kalt"), true, kinds::getValue))
}
