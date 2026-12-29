package de.stressapp.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** @param computed aus den sechs Fragen berechnet, nicht selbst angegeben */
data class StressPoint(val at: LocalDateTime, val stress: Int, val triggers: List<String> = emptyList(), val mood: Int? = null, val computed: Boolean = false)

/** Ein Thema aus dem Tagebuch, das bestätigt wurde. Unbestätigte Vorschläge zählen nie. */
data class TopicPoint(val at: LocalDateTime, val label: String)

data class RunPoint(val at: LocalDateTime, val outcome: Outcome)

enum class Sleep(val label: String) { SHORT("unter 6 Stunden"), NORMAL("6 bis 8 Stunden"), LONG("über 8 Stunden") }

/**
 * @param nights Schlaf der Nacht, die am Morgen dieses Tages endete
 * @param hungry Tage, an denen bis zum Nachmittag wenig gegessen wurde
 * @param pain Tage mit Schmerzen oder Krankheit
 */
data class History(
    val stress: List<StressPoint> = emptyList(),
    val themes: List<TopicPoint> = emptyList(),
    val nights: Map<LocalDate, Sleep> = emptyMap(),
    val hungry: Map<LocalDate, Boolean> = emptyMap(),
    val pain: Map<LocalDate, Boolean> = emptyMap(),
    val runs: List<RunPoint> = emptyList(),
    val practiced: Set<String> = emptySet(),
) {
    /** Mittlerer Stress je Tag, nur Tage mit Einträgen. */
    fun dailyStress(days: ClosedRange<LocalDate>): Map<LocalDate, Double> =
        stress.filter { it.at.toLocalDate() in days }.groupBy { it.at.toLocalDate() }.mapValues { (_, p) -> p.map { it.stress }.average() }
}

/** In der Reihenfolge, in der die App sie zeigt. */
enum class PatternKind { HIGH, TRIGGER, TOPIC, SLEEP, FOOD, PAIN, HOUR, NO_EFFECT }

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

/** Gründe aus Abfrage und älteren Versionen und Themen aus dem Tagebuch heißen verschieden, meinen aber dasselbe. */
private fun topic(label: String) = when (label) {
    "Wenig Schlaf" -> "Schlaf"
    Reason.REJECTION.label -> "Ablehnung"
    Reason.PRESSURE.label, "Zeitdruck" -> "Überforderung"
    else -> label
}

private val SKILL_FOR = Reason.entries.filter { it.skillIds.isNotEmpty() }.associate { topic(it.label) to it.skillIds.first() } +
    mapOf("Schlaf" to "muskeln", "Selbstabwertung" to "nicht-bewerten")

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
        dayPatterns(history, stress, window) +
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

private fun triggerPatterns(stress: List<StressPoint>): List<Pair<String, Pattern>> {
    val high = stress.filter { it.stress >= HIGH_STRESS }
    return high.flatMap { p -> p.triggers.map(::topic).distinct().map { it to p.at } }
        .groupBy({ it.first }, { it.second })
        .filterValues { it.size >= TIMES }
        .toList().sortedByDescending { it.second.size }
        .map { (label, at) -> label to Pattern(PatternKind.TRIGGER, label, "$label stand in 14 Tagen bei ${at.size} von ${high.size} hohen Werten dabei.", SKILL_FOR[label], at) }
}

private fun topicPatterns(stress: List<StressPoint>, themes: List<TopicPoint>, named: Set<String>): List<Pattern> =
    (themes.map { topic(it.label) to it.at } + stress.flatMap { p -> p.triggers.map(::topic).distinct().map { it to p.at } })
        .groupBy({ it.first }, { it.second })
        .filterKeys { it !in named }
        .mapValues { (_, at) -> at.sorted() to at.map { it.toLocalDate() }.distinct().size }
        .filterValues { it.second >= TIMES }
        .toList().sortedByDescending { it.second.second }
        .map { (label, found) -> Pattern(PatternKind.TOPIC, label, "$label kam in 14 Tagen an ${found.second} Tagen vor.", SKILL_FOR[label], found.first) }

/** Tage mit wenig Schlaf, wenig Essen oder Schmerzen, jeweils verglichen mit den übrigen. */
private fun dayPatterns(history: History, stress: List<StressPoint>, window: ClosedRange<LocalDate>): List<Pattern> {
    val daily = history.dailyStress(window)
    fun compare(kind: PatternKind, title: String, days: Map<LocalDate, Boolean>, text: String, skillId: String?): Pattern? {
        val (hit, other) = daily.entries.filter { it.key in days }.partition { days.getValue(it.key) }
        if (hit.size < TIMES || other.size < TIMES) return null
        val more = hit.map { it.value }.average() - other.map { it.value }.average()
        if (more < 1) return null
        val points = oneDecimal(more).let { if (it == "1") "1 Punkt" else "$it Punkte" }
        val dates = hit.map { it.key }.toSet()
        return Pattern(kind, title, "$text war dein Stress im Schnitt $points höher.", skillId, stress.map { it.at }.filter { it.toLocalDate() in dates })
    }
    return listOfNotNull(
        compare(PatternKind.SLEEP, "Kurze Nächte", history.nights.mapValues { it.value == Sleep.SHORT }, "Nach Nächten unter 6 Stunden", SKILL_FOR["Schlaf"]),
        compare(PatternKind.FOOD, "Wenig gegessen", history.hungry, "An Tagen, an denen du bis nachmittags kaum gegessen hast,", null),
        compare(PatternKind.PAIN, "Schmerzen oder Krankheit", history.pain, "An Tagen mit Schmerzen oder Krankheit", null),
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
