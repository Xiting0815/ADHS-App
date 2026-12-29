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
import kotlinx.coroutines.flow.first

fun CheckIn.triggerList(): List<String> = triggers.split(",").filter(String::isNotEmpty)

/** Vorher und nachher, nur bei zu Ende geführten Skills mit beiden Werten. */
fun SkillRun.outcome(): Outcome? =
    if (completed && before != null && after != null) Outcome(skillId, before, after) else null

/** Alles, was Muster und Wochenrückblick brauchen. */
suspend fun AppDao.history(since: Long, zone: ZoneId): History {
    fun local(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
    val entries = diarySince(since).first().associateBy { it.id }
    val runs = runs().first()
    return History(
        stress = checkInsSince(since).first().map { StressPoint(local(it.at), it.stress, it.triggerList(), it.mood) },
        themes = themes().first().filter { it.confirmed == true }
            .mapNotNull { t -> entries[t.entryId]?.let { TopicPoint(local(it.at), t.label) } }.sortedBy { it.at },
        nights = evenings().first().mapNotNull { c ->
            Sleep.entries.firstOrNull { it.name == c.sleep }?.let { LocalDate.ofEpochDay(c.day) to it }
        }.toMap(),
        runs = runs.filter { it.startedAt >= since }.mapNotNull { r -> r.outcome()?.let { RunPoint(local(r.startedAt), it) } },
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
