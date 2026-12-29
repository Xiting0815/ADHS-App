package de.stressapp.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

data class StressPoint(val at: LocalDateTime, val stress: Int, val triggers: List<String> = emptyList(), val mood: Int? = null)

/** Ein Thema aus dem Tagebuch, das bestätigt wurde. Unbestätigte Vorschläge zählen nie. */
data class TopicPoint(val at: LocalDateTime, val label: String)

data class RunPoint(val at: LocalDateTime, val outcome: Outcome)

enum class Sleep(val label: String) { SHORT("unter 6 Stunden"), NORMAL("6 bis 8 Stunden"), LONG("über 8 Stunden") }

/** @param nights Schlaf der Nacht, die am Morgen dieses Tages endete */
data class History(
    val stress: List<StressPoint> = emptyList(),
    val themes: List<TopicPoint> = emptyList(),
    val nights: Map<LocalDate, Sleep> = emptyMap(),
    val runs: List<RunPoint> = emptyList(),
    val practiced: Set<String> = emptySet(),
) {
    /** Mittlerer Stress je Tag, nur Tage mit Einträgen. */
    fun dailyStress(days: ClosedRange<LocalDate>): Map<LocalDate, Double> =
        stress.filter { it.at.toLocalDate() in days }.groupBy { it.at.toLocalDate() }.mapValues { (_, p) -> p.map { it.stress }.average() }
}

/** In der Reihenfolge, in der die App sie zeigt. */
enum class PatternKind { HIGH, TRIGGER, TOPIC, SLEEP, HOUR, NO_EFFECT }

/**
 * @param title kurzer Name, unter dem sich das Muster auch ausblenden lässt
 * @param skillId passender Skill, bei [PatternKind.NO_EFFECT] der Skill ohne Wirkung
 * @param evidence Zeitpunkte der Einträge, aus denen das Muster stammt
 */
data class Pattern(val kind: PatternKind, val title: String, val text: String, val skillId: String?, val evidence: List<LocalDateTime>)

private const val WINDOW_DAYS = 14L
private const val TIMES = 3
private const val HIGH_STRESS = 7
private const val WEEK_MEAN = 6.0
private const val WEEK_MIN_DAYS = 4

/** „Wenig Schlaf“ beim Eintragen und „Schlaf“ im Tagebuch meinen dasselbe. */
private fun topic(label: String) = if (label == "Wenig Schlaf") "Schlaf" else label

private val SKILL_FOR = mapOf(
    "Ablehnung" to "fakten-pruefen", "Streit" to "stop", "Zeitdruck" to "ausatmen", "Überforderung" to "ausatmen",
    "Grübeln" to "wahrnehmen", "Schlaf" to "muskeln", "Alleinsein" to "gefuehl-benennen",
    "Zu viele Reize" to "fuenf-sinne", "Selbstabwertung" to "nicht-bewerten",
)

/** Ein Skill, der zu einem Thema oder Auslöser passt. */
fun skillFor(label: String): String? = SKILL_FOR[topic(label)]

internal fun oneDecimal(value: Double): String = String.format(Locale.GERMANY, "%.1f", value).removeSuffix(",0")

/** Feste Regeln über die letzten 14 Tage. Sie zeigen Zusammenhänge, keine Ursachen und keine Diagnose. */
fun patterns(history: History, today: LocalDate): List<Pattern> {
    val window = today.minusDays(WINDOW_DAYS - 1)..today
    val stress = history.stress.filter { it.at.toLocalDate() in window }.sortedBy { it.at }
    val triggers = triggerPatterns(stress)
    val named = triggers.map { it.first }.toSet()
    return listOfNotNull(highPattern(history, stress, today)) +
        triggers.map { it.second } +
        topicPatterns(stress, history.themes.filter { it.at.toLocalDate() in window }, named) +
        listOfNotNull(sleepPattern(history, stress, window)) +
        hourPatterns(stress) +
        noEffectPatterns(history.runs, window)
}

private fun highPattern(history: History, stress: List<StressPoint>, today: LocalDate): Pattern? {
    val ask = "Sprich das am besten in deiner Behandlung an."
    fun since(day: LocalDate) = stress.filter { it.at.toLocalDate() >= day }.map { it.at }
    val daily = history.dailyStress(today.minusDays(6)..today)
    // Heute fehlt morgens noch, deshalb darf die Reihe auch gestern enden.
    val end = listOf(today, today.minusDays(1)).firstOrNull { d -> (0L until TIMES).all { (daily[d.minusDays(it)] ?: 0.0) >= HIGH_STRESS } }
    return when {
        end != null -> Pattern(PatternKind.HIGH, "Viel Stress", "Dein Stress lag 3 Tage in Folge im Schnitt bei 7 oder höher. $ask", null, since(end.minusDays(2)))
        daily.size >= WEEK_MIN_DAYS && daily.values.average() >= WEEK_MEAN ->
            Pattern(PatternKind.HIGH, "Viel Stress", "Dein Stress lag in den letzten 7 Tagen im Schnitt bei ${oneDecimal(daily.values.average())}. $ask", null, since(today.minusDays(6)))
        else -> null
    }
}

private fun triggerPatterns(stress: List<StressPoint>): List<Pair<String, Pattern>> =
    stress.filter { it.stress >= HIGH_STRESS }
        .flatMap { p -> p.triggers.map { it to p.at } }
        .groupBy({ it.first }, { it.second })
        .filterValues { it.size >= TIMES }
        .toList().sortedByDescending { it.second.size }
        .map { (label, at) ->
            topic(label) to Pattern(
                PatternKind.TRIGGER, topic(label), "$label war in 14 Tagen ${at.size} Mal der Auslöser, jedes Mal mit Stress ab 7.", SKILL_FOR[topic(label)], at,
            )
        }

private fun topicPatterns(stress: List<StressPoint>, themes: List<TopicPoint>, named: Set<String>): List<Pattern> =
    (themes.map { topic(it.label) to it.at } + stress.flatMap { p -> p.triggers.map { topic(it) to p.at } })
        .groupBy({ it.first }, { it.second })
        .filterKeys { it !in named }
        .mapValues { (_, at) -> at.sorted() to at.map { it.toLocalDate() }.distinct().size }
        .filterValues { it.second >= TIMES }
        .toList().sortedByDescending { it.second.second }
        .map { (label, found) -> Pattern(PatternKind.TOPIC, label, "$label kam in 14 Tagen an ${found.second} Tagen vor.", SKILL_FOR[label], found.first) }

private fun sleepPattern(history: History, stress: List<StressPoint>, window: ClosedRange<LocalDate>): Pattern? {
    val known = history.dailyStress(window).filterKeys { it in history.nights }
    val (short, other) = known.entries.partition { history.nights[it.key] == Sleep.SHORT }
    if (short.size < TIMES || other.size < TIMES) return null
    val more = short.map { it.value }.average() - other.map { it.value }.average()
    if (more < 1) return null
    val points = oneDecimal(more).let { if (it == "1") "1 Punkt" else "$it Punkte" }
    val days = short.map { it.key }.toSet()
    return Pattern(
        PatternKind.SLEEP, "Kurze Nächte", "Nach Nächten unter 6 Stunden war dein Stress im Schnitt $points höher.", SKILL_FOR["Schlaf"],
        stress.map { it.at }.filter { it.toLocalDate() in days },
    )
}

private fun hourPatterns(stress: List<StressPoint>): List<Pattern> =
    stress.filter { it.stress >= HIGH_STRESS }
        .groupBy { it.at.hour / 2 * 2 }
        .mapValues { (_, p) -> p.map { it.at } to p.map { it.at.toLocalDate() }.distinct().size }
        .filterValues { it.second >= TIMES }
        .toList().sortedByDescending { it.second.second }
        .map { (hour, found) ->
            Pattern(PatternKind.HOUR, "Um $hour Uhr", "Um $hour Uhr war dein Stress in 14 Tagen an ${found.second} Tagen bei 7 oder mehr.", "ausatmen", found.first)
        }

private fun noEffectPatterns(runs: List<RunPoint>, window: ClosedRange<LocalDate>): List<Pattern> =
    runs.sortedBy { it.at }.groupBy { it.outcome.skillId }.mapNotNull { (id, all) ->
        val last = all.takeLast(TIMES)
        val name = SkillCatalog.all.firstOrNull { it.id == id }?.name
        if (name == null || last.size < TIMES || last.last().at.toLocalDate() !in window || last.any { it.outcome.after < it.outcome.before }) null
        else Pattern(PatternKind.NO_EFFECT, name, "„$name“ hat die letzten $TIMES Mal nicht geholfen.", id, last.map { it.at })
    }
