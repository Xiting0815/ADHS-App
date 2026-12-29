package de.stressapp.domain

private const val TOLERANCE_MS = 15 * 60_000L

/** Zählt Fragen, die gar nicht oder mehr als 15 Minuten zu spät kamen (geplant, ausgelöst). */
fun missedReminders(reminders: List<Pair<Long, Long?>>, now: Long): Int =
    reminders.count { (planned, fired) -> (fired ?: now) - planned > TOLERANCE_MS }
