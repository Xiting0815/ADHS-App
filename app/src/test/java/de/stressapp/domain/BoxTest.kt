package de.stressapp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxTest {
    private fun packed(id: String, place: Place = Place.BAG, tried: Boolean = true) = Packed(BoxCatalog[id]!!, place, tried)
    private fun run(id: String, before: Int, after: Int) = Outcome(id, before, after)

    @Test fun `zwoelf Gegenstaende fuer alle fuenf Sinne`() {
        assertEquals(12, BoxCatalog.all.map { it.id }.toSet().size)
        assertEquals(Sense.entries.toSet(), BoxCatalog.all.map { it.sense }.toSet())
        assertTrue(BoxCatalog.all.all { it.id.startsWith(Thing.PREFIX) && it.how.isNotBlank() })
        assertEquals(5, BoxCatalog.starter.size)
    }

    @Test fun `das Gummiband ist nur zum Dehnen da`() {
        val band = BoxCatalog["box:gummiband"]!!
        assertTrue(band.how.contains("Dehn"))
        assertTrue(band.caution!!.contains("Nicht"))
        assertFalse("nicht für hohe Anspannung", 7 in band.range)
    }

    @Test fun `ab 7 kommt nur infrage, was dabei, ausprobiert und stark genug ist`() {
        assertNull(pick(listOf(packed("box:igelball", tried = false)), emptyList(), Band.HIGH))
        assertNull(pick(listOf(packed("box:stein")), emptyList(), Band.HIGH))
        assertEquals("box:igelball", pick(listOf(packed("box:stein"), packed("box:igelball")), emptyList(), Band.HIGH)?.id)
    }

    @Test fun `die Tasche geht vor, danach der staerkere Reiz`() {
        assertEquals("box:igelball", pick(listOf(packed("box:kuehlpack", Place.HOME), packed("box:igelball")), emptyList(), Band.HIGH)?.id)
        assertEquals("box:bonbon", pick(listOf(packed("box:igelball"), packed("box:bonbon")), emptyList(), Band.HIGH)?.id)
    }

    @Test fun `was nachweislich hilft, kommt zuerst`() {
        val box = listOf(packed("box:igelball"), packed("box:bonbon"))
        assertEquals("box:igelball", pick(box, List(3) { run("box:igelball", 8, 5) }, Band.HIGH)?.id)
    }

    @Test fun `hilft ein Gegenstand dreimal nicht, kommt ein anderer Sinn dran`() {
        val box = listOf(packed("box:igelball"), packed("box:stressball"), packed("box:bonbon", Place.HOME))
        val failed = List(3) { run("box:igelball", 8, 8) }
        assertEquals("box:bonbon", pick(box, failed, Band.HIGH)?.id)
        assertEquals("lieber derselbe Sinn als gar nichts", "box:stressball", pick(box.take(2), failed, Band.HIGH)?.id)
        assertEquals("box:igelball", pick(box, failed + run("box:igelball", 8, 6), Band.HIGH)?.id)
    }

    @Test fun `bei 4 bis 6 stehen die milden Dinge offen`() =
        assertEquals("box:gummiband", pick(listOf(packed("box:kuehlpack"), packed("box:gummiband")), emptyList(), Band.MID)?.id)

    @Test fun `die Ansage nennt den Gegenstand und wo er liegt`() {
        assertEquals("Nimm den Igelball aus deiner Tasche.", packed("box:igelball").take)
        assertEquals("Hol das Kühlpack. Es liegt bei dir zu Hause.".substringBefore('.'), packed("box:kuehlpack", Place.HOME).take.substringBefore('.'))
        val own = Packed(Thing.own("box:eigen-1", "Murmel", Sense.TOUCH, Strength.FROM_4), Place.BAG, true)
        assertEquals("Nimm aus deiner Tasche: Murmel.", own.take)
        assertTrue(7 in own.thing.range)
    }
}
