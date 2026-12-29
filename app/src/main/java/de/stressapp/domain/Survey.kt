package de.stressapp.domain

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ein Bereich, in dem sich Anspannung zeigen kann. Alle Fragen sind selbst formuliert. Fragen aus
 * Tests wie ASRS, BSL-23 oder DSS-4 gehören nicht hierher.
 *
 * @param skillId passender Skill, wenn der Grund unklar ist
 */
enum class Area(val label: String, val skillId: String, val versions: List<String>) {
    BODY("Körper", "muskeln", listOf(
        "Wie angespannt sind gerade Kiefer, Nacken oder Hände?",
        "Wie unruhig ist dein Körper gerade?",
        "Wie sehr spürst du gerade Herzklopfen, Druck oder Enge?",
    )),
    FEELINGS("Gefühle", "gefuehl-benennen", listOf(
        "Wie sehr belastet dich gerade ein Gefühl, zum Beispiel Wut, Angst oder Scham?",
        "Wie gereizt bist du gerade?",
        "Wie sehr ziehen dich deine Gefühle gerade hin und her?",
    )),
    URGE("Drang", "stop", listOf(
        "Wie stark ist der Drang, jetzt etwas zu tun, das du später bereuen könntest?",
        "Fällt es dir gerade schwerer als sonst, kurz zu warten, bevor du reagierst?",
        "Wie stark möchtest du gerade alles hinwerfen oder weglaufen?",
    )),
    THOUGHTS("Gedanken", "nicht-bewerten", listOf(
        "Wie sehr kreisen deine Gedanken gerade um dasselbe?",
        "Wie sehr rasen deine Gedanken gerade?",
        "Wie hart gehst du gerade in Gedanken mit dir um?",
    )),
    DISTANCE("Abstand", "fuenf-sinne", listOf(
        "Wie sehr fühlst du dich gerade wie neben dir?",
        "Wie unwirklich kommt dir deine Umgebung gerade vor?",
        "Wie taub fühlt sich dein Körper gerade an?",
    )),
    FOCUS("Konzentration", "wahrnehmen", listOf(
        "Fällt es dir gerade schwerer als sonst, bei einer Sache zu bleiben?",
        "Verlierst du gerade öfter als sonst den Faden?",
        "Fallen dir einfache Entscheidungen gerade schwerer als sonst?",
    )),
}

/** Die Stufen 0 bis 4. */
val ANSWER_WORDS = listOf("gar nicht", "etwas", "deutlich", "stark", "sehr stark")

/**
 * Die Antworten einer Abfrage. Der Rechenweg ist nicht wissenschaftlich geprüft und stellt keine
 * Diagnose. Ein niedriges Level heißt nie, dass keine Gefahr besteht.
 *
 * @param version welche der drei Fassungen gezeigt wurde
 * @param answers in der Reihenfolge der Bereiche, null für „Weiß ich nicht“
 * @param shift von Hand angenommene Anpassung des Levels
 */
data class Survey(val version: Int, val answers: List<Int?> = emptyList(), val shift: Int = 0) {
    private val sum = answers.filterNotNull().sortedDescending().take(COUNTED).sum()

    /** Ab hier können weitere Antworten das Level nicht mehr unter 7 senken. */
    private val certain = shifted(sum) in Band.HIGH.range
    val done = certain || answers.size == Area.entries.size

    /** Null, solange Fragen offen sind oder zu viele ausgelassen wurden. */
    val level: Int? = if (certain || done && answers.count { it != null } >= MIN_ANSWERS) shifted(sum) else null

    /** Hier hilft zuerst ein bestimmter Skill, egal wie hoch das Level ist. */
    val urgent: Area? = listOf(Area.URGE, Area.DISTANCE).firstOrNull { (answer(it) ?: 0) >= STRONG }
    val extreme: Area? = Area.entries.firstOrNull { answer(it) == ANSWER_WORDS.lastIndex }
    val strongest: Area? = Area.entries.filter { (answer(it) ?: 0) > 0 }.maxByOrNull { answer(it)!! }

    val text: String get() = answers.joinToString(",") { it?.toString() ?: SKIPPED }

    fun answer(area: Area): Int? = answers.getOrNull(area.ordinal)

    fun differsFrom(own: Int): Boolean = level != null && abs(level - own) >= FAR

    private fun shifted(sum: Int) = (levelOf(sum) + shift).coerceIn(0, 10)

    companion object {
        private const val COUNTED = 3
        private const val MIN_ANSWERS = 4
        private const val STRONG = 3
        private const val FAR = 3
        private const val SKIPPED = "-"

        fun levelOf(sum: Int): Int = (sum * 10 / 12.0).roundToInt()

        fun parse(text: String): List<Int?> = text.split(",").filter(String::isNotEmpty).map(String::toIntOrNull)

        /** Wechselt von Abfrage zu Abfrage und verschiebt sich jeden Tag um eine. */
        fun versionFor(day: LocalDate, hour: Int): Int = ((day.toEpochDay() + hour / 2) % 3).toInt()
    }
}

/** Eigene Zahl und berechnetes Level derselben Abfrage. */
data class LevelPoint(val day: LocalDate, val own: Int, val level: Int)

/** @param mean wie viel höher das Level im Schnitt liegt, @param shift Vorschlag zur Anpassung */
data class LevelGap(val mean: Double, val shift: Int)

private const val GAP_DAYS = 14L
private const val GAP_MIN = 20
private const val GAP_SHARE = 0.7

/** Liegt das Level seit zwei Wochen regelmäßig auf derselben Seite der eigenen Zahl? Die App schlägt nur vor. */
fun levelGap(points: List<LevelPoint>, today: LocalDate): LevelGap? {
    val first = points.minOfOrNull { it.day } ?: return null
    if (first > today.minusDays(GAP_DAYS)) return null
    val recent = points.filter { it.day > today.minusDays(GAP_DAYS) }.map { it.level - it.own }
    if (recent.size < GAP_MIN) return null
    val mean = recent.average()
    val sameSide = recent.count { it != 0 && (it > 0) == (mean > 0) }
    return if (abs(mean) >= 1 && sameSide >= recent.size * GAP_SHARE) LevelGap(mean, -mean.roundToInt()) else null
}
