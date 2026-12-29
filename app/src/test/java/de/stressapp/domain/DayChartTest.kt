package de.stressapp.domain

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DayChartTest {
    private val hours = listOf(8, 10, 12, 14, 16, 18)
    private fun e(h: Int, m: Int, s: Int) = LocalTime.of(h, m) to s

    @Test fun `ein leerer Tag zeigt alle Abfragen ohne Wert`() =
        assertEquals(hours.map { DayBar(it, null) }, dayBars(hours, emptyList()))

    @Test fun `Eintraege landen bei ihrer Abfrage`() =
        assertEquals(DayBar(10, 4), dayBars(hours, listOf(e(11, 40, 4)))[1])

    @Test fun `bei mehreren Eintraegen zaehlt der hoechste`() =
        assertEquals(DayBar(8, 7), dayBars(hours, listOf(e(8, 1, 3), e(9, 0, 7), e(9, 30, 5)))[0])

    @Test fun `Eintraege in der Nacht bekommen einen eigenen Balken`() {
        assertEquals(listOf(5, 8, 10, 12, 14, 16, 18, 22), dayBars(hours, listOf(e(22, 30, 8), e(5, 10, 6))).map { it.hour })
        assertEquals(DayBar(22, 8), dayBars(hours, listOf(e(22, 30, 8))).last())
    }

    @Test fun `kurz vor acht zaehlt zu acht`() =
        assertEquals(DayBar(8, 2), dayBars(hours, listOf(e(7, 15, 2)))[0])
}
