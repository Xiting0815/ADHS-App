package de.stressapp.data

import de.stressapp.domain.History
import de.stressapp.domain.Outcome
import de.stressapp.domain.RunPoint
import de.stressapp.domain.Sleep
import de.stressapp.domain.StressPoint
import de.stressapp.domain.TopicPoint
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

fun CheckIn.triggerList(): List<String> = triggers.split(",").filter(String::isNotEmpty)

/** Vorher und nachher, nur bei zu Ende geführten Skills mit beiden Werten. */
fun SkillRun.outcome(): Outcome? =
    if (completed && before != null && after != null) Outcome(skillId, before, after) else null

/** Alles, was Muster und Wochenrückblick brauchen. */
fun historyOf(checkIns: List<CheckIn>, runs: List<SkillRun>, entries: List<DiaryEntry>, themes: List<EntryTheme>, evenings: List<EveningCard>, zone: ZoneId): History {
    fun local(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
    val byId = entries.associateBy { it.id }
    return History(
        stress = checkIns.map { StressPoint(local(it.at), it.stress, it.triggerList(), it.mood) },
        themes = themes.filter { it.confirmed == true }.mapNotNull { t -> byId[t.entryId]?.let { TopicPoint(local(it.at), t.label) } }.sortedBy { it.at },
        nights = evenings.mapNotNull { c -> Sleep.entries.firstOrNull { it.name == c.sleep }?.let { LocalDate.ofEpochDay(c.day) to it } }.toMap(),
        runs = runs.mapNotNull { r -> r.outcome()?.let { RunPoint(local(r.startedAt), it) } },
        practiced = runs.filter { it.completed }.map { it.skillId }.toSet(),
    )
}

private const val PEAK = 7
private const val OFFER_MS = 48 * 3_600_000L

/** Der Eintrag, zu dem die App jetzt eine Verhaltensanalyse anbietet: die letzte Spitze, sobald sie vorbei ist. */
fun analysisDue(checkIns: List<CheckIn>, analyses: List<ChainAnalysis>, now: Long): CheckIn? {
    val sorted = checkIns.sortedBy { it.at }
    if (sorted.isEmpty() || sorted.last().stress >= PEAK) return null
    val peak = sorted.dropLastWhile { it.stress < PEAK }.takeLastWhile { it.stress >= PEAK }.maxByOrNull { it.stress } ?: return null
    return peak.takeIf { now - it.at <= OFFER_MS && analyses.none { a -> a.checkInId == it.id } }
}

/** Eine Zeile im Tagebuch. */
sealed interface DiaryItem {
    val at: Long

    /** @param stress letzter Wert in den drei Stunden davor */
    data class Entry(val entry: DiaryEntry, val stress: Int?, val themes: List<EntryTheme>) : DiaryItem {
        override val at get() = entry.at
        val confirmed get() = themes.filter { it.confirmed == true }.map { it.label }
    }

    data class Analysis(val analysis: ChainAnalysis, val peak: CheckIn) : DiaryItem {
        override val at get() = analysis.at
    }

    data class Evening(val card: EveningCard, override val at: Long) : DiaryItem
}

private const val NEAR_MS = 3 * 3_600_000L

/** Alles aus dem Tagebuch, Neuestes zuerst. */
fun diaryItems(entries: List<DiaryEntry>, themes: List<EntryTheme>, analyses: List<ChainAnalysis>, evenings: List<EveningCard>, checkIns: List<CheckIn>, zone: ZoneId): List<DiaryItem> {
    val byEntry = themes.groupBy { it.entryId }
    val byId = checkIns.associateBy { it.id }
    return (
        entries.map { e -> DiaryItem.Entry(e, checkIns.lastOrNull { it.at in e.at - NEAR_MS..e.at }?.stress, byEntry[e.id].orEmpty()) } +
            analyses.mapNotNull { a -> byId[a.checkInId]?.let { DiaryItem.Analysis(a, it) } } +
            evenings.map { DiaryItem.Evening(it, LocalDate.ofEpochDay(it.day).atTime(19, 30).atZone(zone).toInstant().toEpochMilli()) }
        ).sortedByDescending { it.at }
}

val ChainAnalysis.answers: List<String> get() = listOf(trigger, vulnerability, course, consequences, exit, prevention)

fun ChainAnalysis.with(page: Int, answer: String): ChainAnalysis = when (page) {
    0 -> copy(trigger = answer)
    1 -> copy(vulnerability = answer)
    2 -> copy(course = answer)
    3 -> copy(consequences = answer)
    4 -> copy(exit = answer)
    else -> copy(prevention = answer)
}

/** Angetippte Antworten und eigene Worte stehen zusammen in einem Feld. */
fun joinAnswer(tapped: List<String>, own: String): String = (tapped + own.trim()).filter(String::isNotEmpty).joinToString(", ")

fun splitAnswer(answer: String, options: List<String>): Pair<List<String>, String> {
    val parts = answer.split(", ")
    val tapped = parts.takeWhile { it in options }
    return tapped to parts.drop(tapped.size).joinToString(", ")
}
