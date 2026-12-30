package de.stressapp.domain

import java.time.Duration
import java.time.ZonedDateTime

private const val TOLERANCE_MS = 15 * 60_000L

/** Zählt Fragen, die gar nicht oder mehr als 15 Minuten zu spät kamen (geplant, ausgelöst). */
fun missedReminders(reminders: List<Pair<Long, Long?>>, now: Long): Int =
    reminders.count { (planned, fired) -> (fired ?: now) - planned > TOLERANCE_MS }

private const val RECENT_MS = 30 * 60_000L

/** Wer gerade erst etwas eingetragen hat, wird nicht gleich noch einmal gefragt, auch nicht nach „In 30 Minuten“. */
fun justAnswered(lastEntry: Long?, now: Long): Boolean = lastEntry != null && now - lastEntry <= RECENT_MS

/** Was aus einer fälligen Frage wurde. Die Namen stehen in der Datenbank. */
enum class Delivery(val text: String) {
    SHOWN("Benachrichtigung gezeigt"),
    DND("gezeigt, aber „Nicht stören“ war an"),
    SILENT("gezeigt, aber lautlos"),
    ANSWERED("nicht gezeigt, du hattest gerade erst etwas eingetragen"),
    PAUSED("nicht gezeigt, für heute war Pause"),
    BLOCKED("nicht gezeigt, das Handy hat sie blockiert"),
}

/** @param outcome fehlt bei Fragen aus Versionen vor 1.2.1 */
data class ReminderLog(val planned: ZonedDateTime, val fired: ZonedDateTime?, val outcome: Delivery?)

/** Alle Fragen, die heute schon fällig waren, mit dem, was daraus wurde. */
fun todaysReminders(hours: List<Int>, log: List<ReminderLog>, now: ZonedDateTime): List<Pair<Int, String>> =
    hours.map { now.toLocalDate().atTime(it, 0).atZone(now.zone) }.filter { !it.isAfter(now) }.map { due ->
        val entry = log.firstOrNull { it.planned.toInstant() == due.toInstant() }
        val fired = entry?.fired
        due.hour to when {
            entry == null -> "nichts aufgezeichnet"
            fired == null -> if (Duration.between(due, now).toMillis() > TOLERANCE_MS) "Der Wecker hat nicht ausgelöst" else "noch nicht da"
            else -> {
                val what = entry.outcome?.text ?: "Wecker hat ausgelöst"
                if (Duration.between(due, fired).toMillis() > TOLERANCE_MS) "erst um ${"%d:%02d".format(fired.hour, fired.minute)} Uhr, $what" else what
            }
        }
    }
