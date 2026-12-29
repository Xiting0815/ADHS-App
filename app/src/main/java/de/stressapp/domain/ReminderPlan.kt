package de.stressapp.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Wann die App fragt. Alle Zeiten gelten in der Zeitzone des Handys. */
data class ReminderPlan(val intervalHours: Int = 2, val pausedOn: LocalDate? = null) {
    val hours: List<Int> get() = (FIRST_HOUR..LAST_HOUR step intervalHours).toList()

    fun next(after: ZonedDateTime): ZonedDateTime =
        generateSequence(after.toLocalDate()) { it.plusDays(1) }
            .filter { it != pausedOn }
            .flatMap { day -> hours.map { day.atTime(LocalTime.of(it, 0)).atZone(after.zone) } }
            .first { it.isAfter(after) }

    /** Null, wenn Verschieben nichts bringt, weil die nächste Frage oder die Ruhezeit kommt. */
    fun snooze(now: ZonedDateTime): ZonedDateTime? =
        now.plusMinutes(SNOOZE_MINUTES).takeIf { it.isBefore(next(now)) && !isQuiet(it) }

    companion object {
        const val FIRST_HOUR = 8
        const val LAST_HOUR = 18
        const val SNOOZE_MINUTES = 30L
        const val FOLLOW_UP_MINUTES = 10L

        fun isQuiet(time: ZonedDateTime): Boolean = time.hour >= 20 || time.hour < 7

        fun followUp(now: ZonedDateTime): ZonedDateTime? =
            now.plusMinutes(FOLLOW_UP_MINUTES).takeUnless(::isQuiet)
    }
}
