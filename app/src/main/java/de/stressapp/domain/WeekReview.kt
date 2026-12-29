package de.stressapp.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters.previousOrSame
import java.util.Locale

data class Helped(val skillId: String, val meanDrop: Double, val count: Int)

/** @param days mittlerer Stress von Montag bis Sonntag, null ohne Eintrag */
data class WeekReview(
    val from: LocalDate,
    val days: List<Double?>,
    val headline: String,
    val mood: String?,
    val pattern: Pattern?,
    val helped: List<Helped>,
    val nextSkillId: String,
)

private val MOOD_WORDS = listOf("sehr schlecht", "schlecht", "mittel", "gut", "sehr gut")

fun weekReview(history: History, day: LocalDate): WeekReview {
    val from = day.with(previousOrSame(DayOfWeek.MONDAY))
    val week = from..from.plusDays(6)
    val daily = history.dailyStress(week)
    val pattern = patterns(history, week.endInclusive).firstOrNull()
    val fitting = patterns(history, week.endInclusive).firstNotNullOfOrNull { p -> p.skillId.takeIf { p.kind != PatternKind.NO_EFFECT } }
    return WeekReview(
        from = from,
        days = (0L..6L).map { daily[from.plusDays(it)] },
        headline = headline(daily),
        mood = mood(history, from),
        pattern = pattern,
        helped = helped(history.runs.filter { it.at.toLocalDate() in week }.map { it.outcome }),
        nextSkillId = fitting ?: freshSkill(history),
    )
}

private fun headline(daily: Map<LocalDate, Double>): String {
    if (daily.isEmpty()) return "Noch keine Einträge in dieser Woche"
    val sorted = daily.entries.sortedByDescending { it.value }
    // Erst ab drei Tagen und einem Punkt Abstand sagt ein Tag etwas aus.
    if (sorted.size < 3 || sorted[0].value - sorted[1].value < 1) return "Deine Woche"
    return "Der ${sorted[0].key.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.GERMAN)} war am schwersten"
}

private fun mood(history: History, from: LocalDate): String? {
    fun usual(start: LocalDate): String? = history.stress
        .filter { it.at.toLocalDate() in start..start.plusDays(6) }.mapNotNull { it.mood }
        .groupingBy { it }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).firstOrNull()?.let { MOOD_WORDS[it.key] }
    val now = usual(from) ?: return null
    val before = usual(from.minusWeeks(1)) ?: return "Meist $now"
    return if (before == now) "Meist $now, wie in der Vorwoche" else "Meist $now, in der Vorwoche meist $before"
}

private fun helped(outcomes: List<Outcome>): List<Helped> =
    outcomes.groupBy { it.skillId }
        .map { (id, o) -> Helped(id, o.map { it.before - it.after }.average(), o.size) }
        .filter { it.meanDrop > 0 }
        .sortedByDescending { it.meanDrop }

/** Ein noch nicht geübter Skill. Sind alle geübt, der am seltensten gemessene. */
private fun freshSkill(history: History): String {
    val used = history.runs.groupingBy { it.outcome.skillId }.eachCount()
    val ids = SkillCatalog.all.map { it.id }
    return ids.firstOrNull { it !in history.practiced && it !in used } ?: ids.minBy { used[it] ?: 0 }
}
