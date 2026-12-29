package de.stressapp.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Wann die App fragt. Alle Zeiten gelten in der Zeitzone des Handys. */
data class ReminderPlan(val intervalHours: Int = 2, val pausedOn: LocalDate? = null) {
    val hours: List<Int> get() = (FIRST_HOUR..LAST_HOUR step intervalHours).toList()

    fun next(after: ZonedDateTime): ZonedDateTime = first(after, hours.map { LocalTime.of(it, 0) })

    fun nextEvening(after: ZonedDateTime): ZonedDateTime = first(after, listOf(EVENING))

    fun nextReview(after: ZonedDateTime): ZonedDateTime = first(after, listOf(REVIEW)) { it.dayOfWeek == DayOfWeek.SUNDAY }

    private fun first(after: ZonedDateTime, times: List<LocalTime>, onDay: (LocalDate) -> Boolean = { true }): ZonedDateTime =
        generateSequence(after.toLocalDate()) { it.plusDays(1) }
            .filter { it != pausedOn && onDay(it) }
            .flatMap { day -> times.map { day.atTime(it).atZone(after.zone) } }
            .first { it.isAfter(after) }

    /** Null, wenn Verschieben nichts bringt, weil die nächste Frage oder die Ruhezeit kommt. */
    fun snooze(now: ZonedDateTime): ZonedDateTime? =
        now.plusMinutes(SNOOZE_MINUTES).takeIf { it.isBefore(next(now)) && !isQuiet(it) }

    companion object {
        const val FIRST_HOUR = 8
        const val LAST_HOUR = 18
        val EVENING: LocalTime = LocalTime.of(19, 30)
        val REVIEW: LocalTime = LocalTime.of(18, 0)
        const val SNOOZE_MINUTES = 30L
        const val FOLLOW_UP_MINUTES = 10L

        fun isQuiet(time: ZonedDateTime): Boolean = time.hour >= 20 || time.hour < 7

        fun followUp(now: ZonedDateTime): ZonedDateTime? =
            now.plusMinutes(FOLLOW_UP_MINUTES).takeUnless(::isQuiet)
    }
}
