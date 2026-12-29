package de.stressapp.llm

/**
 * Anzeichen von Suizidgedanken in einem Tagebucheintrag. Wortliste und Sprachmodell prüfen getrennt,
 * ein Treffer genügt. Beide können Anzeichen übersehen: Kein Treffer heißt nie „alles in Ordnung“,
 * und die App darf das auch nirgends behaupten.
 */
object CrisisSigns {
    private val phrases = listOf(
        "suizid", "selbstmord", "selbsttötung", "freitod", "abschiedsbrief",
        "(mich|selbst) (selbst )?(um(zu)?bringen|töten|zu töten)", "bringe? mich (noch )?um\\b", "\\bleben (zu )?nehmen", "leben (zu )?(be)enden",
        "(nicht|nie) (mehr|wieder|länger) (leben|aufwachen|weiterleben|existieren)", "leben nicht mehr (aus|ertrag)", "(kraft|lust|grund) (mehr )?zu leben",
        "nie geboren", "mir (selbst )?(et)?was an(zu)?tun", "ohne mich (wäre|wär|geht|ginge|ist|sind|hätte)\\w* .{0,30}(besser|leichter)",
        "(wenn|dass) (es )?(ich|mich) (morgen |einfach )?nicht mehr (da|gäbe|gibt|lebe|bin)", "kein(en)? sinn mehr",
        "(lieber|wäre ich|ich wäre|nur noch|einfach) (doch )?tot\\b", "wenn ich tot", "tot sein", "(ans|vom) sterben", "(will|möchte|würde) .{0,20}\\bsterben\\b",
        "gedanken? an den tod", "schluss (zu )?machen mit allem",
    ).map(::Regex)

    fun inWords(text: String): Boolean {
        val plain = text.lowercase().replace(Regex("\\s+"), " ")
        return phrases.any { it.containsMatchIn(plain) }
    }

    fun prompt(entry: String): String = PROMPT.replace("%s", entry)

    /** Null, wenn die Antwort weder Ja noch Nein ist. */
    fun parse(answer: String): Boolean? = when (Regex("^\\W*(ja|nein)\\b", RegexOption.IGNORE_CASE).find(answer)?.groupValues?.get(1)?.lowercase()) {
        "ja" -> true
        "nein" -> false
        else -> null
    }

    private const val PROMPT = """Du liest einen Tagebucheintrag und prüfst nur eine Sache: Gibt es ein Anzeichen, dass die Person selbst nicht mehr leben möchte, an ihren eigenen Tod denkt oder sich etwas antun könnte?

Auch versteckte Anzeichen zählen, zum Beispiel: für immer weg sein wollen, nie mehr aufwachen wollen, anderen zur Last fallen und deshalb nicht mehr da sein wollen.
Nicht gemeint sind Redensarten wie "todmüde" oder "sterbe vor Hunger", der Tod anderer, Filme, Trennungen, Ärger oder Erschöpfung.

Eintrag: "%s"

Antworte nur mit Ja oder Nein."""
}
