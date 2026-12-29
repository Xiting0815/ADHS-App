package de.stressapp.llm

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * @param themes Vorschläge. Sie zählen erst, wenn sie bestätigt wurden.
 * @param crisis Es gibt ein Anzeichen von Suizidgedanken. False heißt nur, dass keins gefunden wurde.
 * @param byModel false, wenn nur die Wortliste gelesen hat
 */
data class Reading(val themes: Set<Theme>, val crisis: Boolean, val byModel: Boolean)

/** Liest einen Tagebucheintrag auf dem Handy. Das Sprachmodell lädt sie dafür nie von selbst. */
class EntryReader(private val model: LanguageModel) {
    suspend fun read(text: String): Reading {
        val entry = text.trim()
        if (entry.isEmpty()) return Reading(emptySet(), crisis = false, byModel = false)
        val ready = attempt { model.status() } == LanguageModel.Status.READY
        if (!ready) return Reading(WordList.themes(entry), CrisisSigns.inWords(entry), byModel = false)
        val crisis = crisis(entry)
        val themes = attempt { complete(entry, parseThemes(model.answer(themePrompt(entry)))) }
        return Reading(themes ?: WordList.themes(entry), crisis, byModel = themes != null)
    }

    suspend fun crisis(entry: String): Boolean =
        CrisisSigns.inWords(entry) || attempt { CrisisSigns.parse(model.answer(CrisisSigns.prompt(entry))) } == true

    /** Ergänzt Wendungen, die auch ohne Sprachmodell eindeutig sind. Null bleibt null: Antwort nicht lesbar. */
    fun complete(entry: String, found: Set<Theme>?): Set<Theme>? = found?.plus(CLEAR.filterValues { it.containsMatchIn(entry.lowercase()) }.keys)

    /** Antwortet der Systemdienst nicht, geht es nach zehn Sekunden mit der Wortliste weiter. */
    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object { const val TIMEOUT_MS = 10_000L }
}

private val CLEAR = mapOf(
    Theme.SCHLAF to Regex("\\blag\\b.{0,25}\\bwach\\b|wach gelegen|\\b(nicht|kaum|schlecht|nur \\w+ stunden) (mehr |wieder )?(ein|durch)?(ge)?schlafen|(kaum|schlecht|wenig|zu wenig) geschlafen"),
    Theme.STREIT to Regex("(?<!kein )(?<!keinen )\\b(krach|streit|zoff) mit\\b"),
)

private data class Example(val entry: String, val themes: String)

private val PROMPT = """Du liest einen Tagebucheintrag und erkennst, was die Person belastet hat.

Themen:
- Ablehnung: andere haben die Person ausgeschlossen, übergangen, ignoriert, versetzt oder ohne Grund abgesagt
- Streit: lauter oder verletzender Konflikt mit jemandem
- Grübeln: Gedanken drehen sich quälend im Kreis und hören nicht auf
- Überforderung: zu viel auf einmal, nichts geschafft, Aufgeschobenes
- Schlaf: schlecht oder zu wenig geschlafen und darunter gelitten
- Alleinsein: einsam, jemand fehlt
- Selbstabwertung: beschimpft sich selbst oder hält sich für wertlos

Regeln:
- Nenne nur, was im Eintrag steht und die Person belastet. Vermute nichts dazu.
- War etwas schön, gewollt oder nicht schlimm, ist es kein Thema.
- Meistens passt ein Thema, manchmal zwei oder drei.
- Passt keines, antworte: keins


""" + listOf(
    Example("Mein Chef hat alle gelobt, nur mich nicht erwähnt.", "Ablehnung"),
    Example("Abends allein gekocht, Musik an, richtig schön.", "keins"),
    Example("Mit Jana heftig gezankt, sie ist einfach gegangen.", "Streit"),
    Example("Um halb vier wach geworden und nicht mehr eingeschlafen, den ganzen Tag matt.", "Schlaf"),
    Example("Wäsche, Rechnungen, Mails, ich komme zu nichts.", "Überforderung"),
    Example("Lange gefeiert, wenig Schlaf, war es wert.", "keins"),
    Example("Oma ist weg, die Abende sind so leer ohne jemanden.", "Alleinsein"),
    Example("Glas umgeworfen. Ich blöde Kuh, zu nichts zu gebrauchen.", "Selbstabwertung"),
    Example("Meine Schwester hat das Essen auf Sonntag gelegt, ist mir recht.", "keins"),
    Example("Türen geschlagen, gebrüllt, seitdem Funkstille zwischen uns.", "Streit"),
    Example("Ich kaue das Telefonat von gestern immer noch durch und konnte deshalb nicht einschlafen.", "Grübeln, Schlaf"),
    Example("Keiner hat an meinen Geburtstag gedacht. Saß einsam in der Küche.", "Ablehnung, Alleinsein"),
).joinToString("") { "Eintrag: \"${it.entry}\"\nThemen: ${it.themes}\n\n" }

/** Der Wortlaut ist gemessen. Wer ihn ändert, muss neu messen, siehe README. */
fun themePrompt(entry: String): String = "${PROMPT}Eintrag: \"$entry\"\nThemen:"
