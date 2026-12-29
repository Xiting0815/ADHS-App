package de.stressapp.domain

import java.time.LocalTime

data class DayBar(val hour: Int, val stress: Int?)

/** Balken für „Dein Tag bisher“: je Abfrage der höchste Wert, Einträge außerhalb des Tages extra. */
fun dayBars(hours: List<Int>, entries: List<Pair<LocalTime, Int>>): List<DayBar> {
    val byHour = entries.groupBy({ (time, _) ->
        when (time.hour) {
            hours.first() - 1 -> hours.first()
            in hours.first()..hours.last() + 1 -> hours.last { it <= time.hour }
            else -> time.hour
        }
    }, { it.second })
    return (hours + byHour.keys).distinct().sorted().map { DayBar(it, byHour[it]?.max()) }
}
