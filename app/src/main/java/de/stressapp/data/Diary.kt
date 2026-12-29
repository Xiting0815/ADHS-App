package de.stressapp.data

import de.stressapp.domain.BoxCatalog
import de.stressapp.domain.History
import de.stressapp.domain.Outcome
import de.stressapp.domain.Packed
import de.stressapp.domain.Place
import de.stressapp.domain.RunPoint
import de.stressapp.domain.Sense
import de.stressapp.domain.Sleep
import de.stressapp.domain.Strength
import de.stressapp.domain.StressPoint
import de.stressapp.domain.Survey
import de.stressapp.domain.SurveyStats
import de.stressapp.domain.Thing
import de.stressapp.domain.TopicPoint
import de.stressapp.domain.noStress
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

fun CheckIn.triggerList(): List<String> = triggers.split(",").filter(String::isNotEmpty)

/** Was gilt: das Level, die eigene Zahl nur ohne Level oder nach ausdrücklicher Wahl. */
val CheckIn.value: Int get() = if (ownCounts) stress else level ?: stress

/** Sport und Vorfreude bleiben im Tag sichtbar, zählen aber nicht als Stress. */
val CheckIn.counts: Boolean get() = !noStress(triggerList())

/** Vorher und nachher, nur bei zu Ende geführten Skills mit beiden Werten. */
fun SkillRun.outcome(): Outcome? =
    if (completed && before != null && after != null) Outcome(skillId, before, after) else null

/** Alles, was Muster und Wochenrückblick brauchen. */
fun historyOf(checkIns: List<CheckIn>, runs: List<SkillRun>, entries: List<DiaryEntry>, themes: List<EntryTheme>, evenings: List<EveningCard>, notes: List<DayNote>, zone: ZoneId): History {
    fun local(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
    val byId = entries.associateBy { it.id }
    return History(
        stress = checkIns.filter { it.counts }.map { StressPoint(local(it.at), it.value, it.triggerList(), it.mood, computed = it.level != null && !it.ownCounts) },
        themes = themes.filter { it.confirmed == true }.mapNotNull { t -> byId[t.entryId]?.let { TopicPoint(local(it.at), t.label) } }.sortedBy { it.at },
        // Die Abendkarte kennt die Antwort vom Morgen schon, wer sie dort ändert, meint die Änderung.
        nights = (notes.map { it.day to it.sleep } + evenings.map { it.day to it.sleep })
            .mapNotNull { (day, sleep) -> Sleep.entries.firstOrNull { it.name == sleep }?.let { LocalDate.ofEpochDay(day) to it } }.toMap(),
        hungry = notes.mapNotNull { n -> n.hungry?.let { LocalDate.ofEpochDay(n.day) to it } }.toMap(),
        pain = notes.mapNotNull { n -> n.pain?.let { LocalDate.ofEpochDay(n.day) to it } }.toMap(),
        runs = runs.mapNotNull { r -> r.outcome()?.let { RunPoint(local(r.startedAt), it) } },
        practiced = runs.filter { it.completed }.map { it.skillId }.toSet(),
    )
}

private const val PEAK = 7
private const val OFFER_MS = 48 * 3_600_000L

/** Der Eintrag, zu dem die App jetzt eine Verhaltensanalyse anbietet: die letzte Spitze, sobald sie vorbei ist. */
fun analysisDue(checkIns: List<CheckIn>, analyses: List<ChainAnalysis>, now: Long): CheckIn? {
    val sorted = checkIns.filter { it.counts }.sortedBy { it.at }
    if (sorted.isEmpty() || sorted.last().value >= PEAK) return null
    val peak = sorted.dropLastWhile { it.value < PEAK }.takeLastWhile { it.value >= PEAK }.maxByOrNull { it.value } ?: return null
    return peak.takeIf { now - it.at <= OFFER_MS && analyses.none { a -> a.checkInId == it.id } }
}

/** Null, wenn der Gegenstand unbekannt ist. */
fun BoxItem.thing(): Thing? = BoxCatalog[id] ?: Sense.entries.firstOrNull { it.name == sense }?.let { s ->
    Thing.own(id, name, s, Strength.entries.firstOrNull { it.name == strength } ?: Strength.FROM_4)
}

fun BoxItem.packed(): Packed? = Place.entries.firstOrNull { it.name == place }?.let { p -> thing()?.let { Packed(it, p, tried) } }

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
        entries.map { e -> DiaryItem.Entry(e, checkIns.lastOrNull { it.at in e.at - NEAR_MS..e.at }?.value, byEntry[e.id].orEmpty()) } +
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

/** Null, solange noch keine Frage beantwortet ist. */
fun surveyStats(checkIns: List<CheckIn>): SurveyStats? {
    val asked = checkIns.filter { it.answers.isNotEmpty() }.map { it to Survey.parse(it.answers) }
    if (asked.isEmpty()) return null
    val all = asked.flatMap { it.second }
    return SurveyStats(
        count = asked.size,
        // Wer mittendrin weggeht, verfälscht den Schnitt, der mittlere Wert bleibt brauchbar.
        seconds = asked.mapNotNull { it.first.tookMs }.sorted().let { t -> t.getOrNull(t.size / 2)?.let { (it / 1000).toInt() } },
        skipped = all.count { it == null } / all.size.toDouble(),
        higher = asked.mapNotNull { (c, _) -> c.level?.minus(c.stress) }.takeIf { it.isNotEmpty() }?.average(),
        versions = asked.groupBy { it.first.version ?: 0 }.mapValues { (_, a) -> a.flatMap { it.second.filterNotNull() } }.filterValues { it.isNotEmpty() }.mapValues { it.value.average() }.toSortedMap(),
    )
}
