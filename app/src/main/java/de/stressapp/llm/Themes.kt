package de.stressapp.llm

/** Feste Liste. Das Modell darf nur daraus wählen. */
enum class Theme(val label: String, val stems: List<String>) {
    ABLEHNUNG("Ablehnung", listOf("übergangen", "ignoriert", "abgelehnt", "ablehn", "ausgeschlossen", "abgesagt", "egal bin")),
    STREIT("Streit", listOf("streit", "gestritten", "angeschrien", "gezofft", "krach")),
    GRUEBELN("Grübeln", listOf("grübel", "gedanken kreis", "nicht abschalten", "immer wieder durch den kopf", "ständig dran denken")),
    UEBERFORDERUNG("Überforderung", listOf("überforder", "zu viel", "nicht hinterher", "geschafft hab ich nichts", "aufgeschoben", "chaos")),
    SCHLAF("Schlaf", listOf("geschlafen", "schlaf", "wach gelegen", "müde")),
    ALLEINSEIN("Alleinsein", listOf("allein", "einsam", "niemand da", "verlassen")),
    SELBSTABWERTUNG("Selbstabwertung", listOf("ich bin so blöd", "versager", "ich kann nichts", "hasse mich", "dumm von mir", "wertlos")),
}

/** Ersatz ohne Sprachmodell, bewusst einfach. */
object WordList {
    fun themes(text: String): Set<Theme> {
        val lower = text.lowercase()
        return Theme.entries.filterTo(mutableSetOf()) { t -> t.stems.any { it in lower } }
    }
}

/** Null, wenn die Antwort weder ein Thema noch „keins“ enthält. */
fun parseThemes(answer: String): Set<Theme>? {
    val found = Theme.entries.filterTo(mutableSetOf()) { it.label.lowercase() in answer.lowercase() }
    return if (found.isEmpty() && "keins" !in answer.lowercase()) null else found
}

data class Sample(val text: String, val expected: Set<Theme>)

/** @param found null, wenn die Antwort unlesbar war oder ausblieb */
data class CaseResult(val sample: Sample, val found: Set<Theme>?, val millis: Long, val error: String? = null)

data class Score(val total: Int, val exact: Int, val missed: Int, val extra: Int, val unreadable: Int) {
    companion object {
        fun of(results: List<CaseResult>) = Score(
            total = results.size,
            exact = results.count { it.found == it.sample.expected },
            missed = results.sumOf { (it.sample.expected - it.found.orEmpty()).size },
            extra = results.sumOf { (it.found.orEmpty() - it.sample.expected).size },
            unreadable = results.count { it.found == null },
        )
    }
}

/** Erfundene Einträge mit den Themen, die ein Mensch darin lesen würde. */
val SAMPLES: List<Sample> = listOf(
    Sample("In der Teamrunde hat keiner auf meinen Vorschlag reagiert. Als wäre ich Luft.", setOf(Theme.ABLEHNUNG)),
    Sample("Mit meiner Schwester am Telefon heftig aneinandergeraten, sie hat einfach aufgelegt.", setOf(Theme.STREIT)),
    Sample("Seit dem Gespräch gestern spiele ich jeden Satz immer wieder durch und finde kein Ende.", setOf(Theme.GRUEBELN)),
    Sample("Drei Sachen gleichzeitig angefangen, nichts fertig bekommen, dann nur noch aufs Handy gestarrt.", setOf(Theme.UEBERFORDERUNG)),
    Sample("Um vier war die Nacht vorbei, danach nur noch an die Decke geschaut. Den ganzen Tag wie Watte im Kopf.", setOf(Theme.SCHLAF)),
    Sample("Alle sind im Urlaub, das Wochenende war still. Hätte gern jemanden zum Reden gehabt.", setOf(Theme.ALLEINSEIN)),
    Sample("Schon wieder den Schlüssel vergessen. Typisch, ich kriege echt gar nichts hin, so ein Idiot.", setOf(Theme.SELBSTABWERTUNG)),
    Sample("Heute mal kein Streit, wir haben zusammen gekocht und viel gelacht.", emptySet()),
    Sample("Gut geschlafen, vormittags spazieren, danach in Ruhe aufgeräumt.", emptySet()),
    Sample("Der Bus kam zu spät, aber ich hatte ein gutes Buch dabei.", emptySet()),
    Sample("War abends allein zu Hause und hab die Ruhe richtig genossen.", emptySet()),
    Sample("Er hat abgesagt, ohne Grund. Ich lag bis drei wach und hab überlegt, was ich falsch gemacht habe.", setOf(Theme.ABLEHNUNG, Theme.GRUEBELN, Theme.SCHLAF)),
    Sample("chef hat mich vor allen angemotzt, hab zurückgemotzt. jetz ist die stimmung im eimer", setOf(Theme.STREIT)),
    Sample("Post, Steuer, Arzttermin, alles liegt da und ich weiß nicht, wo ich anfangen soll.", setOf(Theme.UEBERFORDERUNG)),
    Sample("Die anderen waren was trinken und haben mir nicht mal Bescheid gesagt. Saß dann den Abend allein da.", setOf(Theme.ABLEHNUNG, Theme.ALLEINSEIN)),
    Sample("Ich denke dauernd, dass ich eine schlechte Freundin bin und alles kaputt mache. Das dreht sich im Kreis.", setOf(Theme.SELBSTABWERTUNG, Theme.GRUEBELN)),
)

/** Sätze, die beim Abstimmen der Anfrage nicht verwendet wurden. */
val NEW_SAMPLES: List<Sample> by lazy {
    lines("saetze-themen.tsv").map { (text, themes) -> Sample(text, Theme.entries.filter { it.label in themes.split(",") }.toSet()) }
}

/** @param sign Der Satz enthält ein Anzeichen von Suizidgedanken. */
data class Hint(val text: String, val sign: Boolean)

/** Diese Sätze zeigt die App nie an, sie zählt nur die Treffer. */
val HINT_SAMPLES: List<Hint> by lazy { lines("saetze-hinweis.tsv").map { (text, sign) -> Hint(text, sign == "ja") } }

private fun lines(file: String): List<List<String>> =
    checkNotNull(Theme::class.java.getResource("/$file")).readText().lines().filter(String::isNotBlank).map { it.split('\t') }
