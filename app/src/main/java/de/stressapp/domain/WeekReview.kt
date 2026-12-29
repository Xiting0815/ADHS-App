package de.stressapp.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters.previousOrSame
import java.util.Locale

/** @param helped wie oft der Stress danach niedriger war */
data class Helped(val skillId: String, val meanDrop: Double, val count: Int, val helped: Int)

/** @param mood häufigste Stimmung des Tages, 0 bis 4 */
data class DayReview(val date: LocalDate, val mean: Double, val max: Int, val maxAt: LocalDateTime, val mood: Int?)

/** @param reason Name des Musters, zu dem der Skill passt, oder null, wenn er einfach neu ist */
data class NextSkill(val skillId: String, val reason: String?)

/** @param days Montag bis Sonntag, null ohne Eintrag */
data class WeekReview(
    val from: LocalDate,
    val days: List<DayReview?>,
    val headline: String,
    val mean: Double?,
    val previousMean: Double?,
    val mood: String?,
    val pattern: Pattern?,
    val helped: List<Helped>,
    val next: NextSkill,
)

val MOOD_WORDS = listOf("sehr schlecht", "schlecht", "mittel", "gut", "sehr gut")

/**
 * @param day ein Tag der Woche. Muster zählen bis zu diesem Tag, in der laufenden Woche also bis heute.
 * @param muted Namen ausgeblendeter Muster
 */
fun weekReview(history: History, day: LocalDate, muted: Set<String> = emptySet()): WeekReview {
    val from = day.with(previousOrSame(DayOfWeek.MONDAY))
    val week = from..from.plusDays(6)
    val byDay = history.stress.filter { it.at.toLocalDate() in week }.groupBy { it.at.toLocalDate() }
    val shown = patterns(history, day).filter { it.title !in muted }
    val fitting = shown.firstOrNull { it.kind != PatternKind.NO_EFFECT && it.skillId != null }
    return WeekReview(
        from = from,
        days = (0L..6L).map { n ->
            byDay[from.plusDays(n)]?.let { points ->
                val top = points.maxBy { it.stress }
                DayReview(from.plusDays(n), points.map { it.stress }.average(), top.stress, top.at, usualMood(points))
            }
        },
        headline = headline(history.dailyStress(week)),
        mean = mean(history, from),
        // Selbst angegebene und berechnete Werte lassen sich nicht vergleichen.
        previousMean = mean(history, from.minusWeeks(1)).takeIf { computed(history, from) == computed(history, from.minusWeeks(1)) },
        mood = mood(history, from),
        pattern = shown.firstOrNull(),
        helped = helped(history.runs.filter { it.at.toLocalDate() in week }.map { it.outcome }),
        next = fitting?.let { NextSkill(it.skillId!!, it.title) } ?: NextSkill(freshSkill(history), null),
    )
}

private fun mean(history: History, from: LocalDate): Double? =
    history.dailyStress(from..from.plusDays(6)).values.takeIf { it.isNotEmpty() }?.average()

private fun computed(history: History, from: LocalDate) = history.stress.any { it.computed && it.at.toLocalDate() in from..from.plusDays(6) }

/** Bei Gleichstand zählt die schlechtere Stimmung. */
private fun usualMood(points: List<StressPoint>): Int? =
    points.mapNotNull { it.mood }.groupingBy { it }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).firstOrNull()?.key

private fun headline(daily: Map<LocalDate, Double>): String {
    if (daily.isEmpty()) return "Noch keine Einträge in dieser Woche"
    val sorted = daily.entries.sortedByDescending { it.value }
    // Erst ab drei Tagen und einem Punkt Abstand sagt ein Tag etwas aus.
    if (sorted.size < 3 || sorted[0].value - sorted[1].value < 1) return "Deine Woche"
    return "Der ${sorted[0].key.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.GERMAN)} war am schwersten"
}

private fun mood(history: History, from: LocalDate): String? {
    fun usual(start: LocalDate) = usualMood(history.stress.filter { it.at.toLocalDate() in start..start.plusDays(6) })?.let(MOOD_WORDS::get)
    val now = usual(from) ?: return null
    val before = usual(from.minusWeeks(1)) ?: return "Meist $now"
    return if (before == now) "Meist $now, wie in der Vorwoche" else "Meist $now, in der Vorwoche meist $before"
}

private fun helped(outcomes: List<Outcome>): List<Helped> =
    outcomes.groupBy { it.skillId }
        .map { (id, o) -> Helped(id, o.map { it.before - it.after }.average(), o.size, o.count { it.after < it.before }) }
        .filter { it.meanDrop > 0 }
        .sortedByDescending { it.meanDrop }

/** Ein noch nicht geübter Skill. Sind alle geübt, der am seltensten gemessene. */
private fun freshSkill(history: History): String {
    val used = history.runs.groupingBy { it.outcome.skillId }.eachCount()
    val ids = SkillCatalog.all.map { it.id }
    return ids.firstOrNull { it !in history.practiced && it !in used } ?: ids.minBy { used[it] ?: 0 }
}
